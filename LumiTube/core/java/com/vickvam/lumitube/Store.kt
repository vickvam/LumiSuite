package com.vickvam.lumitube

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vickvam.lumitube.yt.Account
import com.vickvam.lumitube.yt.Channel
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.Videos
import com.vickvam.lumitube.yt.whyNot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.io.File

enum class Mode { Performance, Balance }
enum class Look { System, Dark, Light }

@Serializable
data class Settings(
    /** Null until chosen: then the phone's memory decides. */
    val mode: Mode? = null,
    val look: Look = Look.Dark,
    val wifiQuality: Int = if (BuildConfig.TV) 1080 else 720,
    val mobileQuality: Int = 720,
    val skip: Int = 10,
    val autoplay: Boolean = true,
    val background: Boolean = true,
    val pip: Boolean = true,
    val captions: String = "",
    val downloadQuality: Int = 720,
    val downloadWifiOnly: Boolean = false,
    val keepHistory: Boolean = true,
    val updateOnStart: Boolean = true,
    val region: String = "ID",
    /** Closing the small window closes the app too */
    val closeWithPip: Boolean = true,
    /** The screen stays on while something plays in sight, in the small window too */
    val awake: Boolean = true,
    /** Videos on the home page play by themselves, without sound, when you stop scrolling. Null: not in the performance mode. */
    val previews: Boolean? = null,
    val partyName: String = "",
    /** Downloads are put into the gallery too */
    val toGallery: Boolean = !BuildConfig.TV,
    /** The version that ran last */
    val ran: String = "",
)

@Serializable
data class Playlist(val id: String, val name: String, val clips: List<Clip> = emptyList(), val fromYouTube: Boolean = false,
    /** Put into a playlist of YouTube here: LumiTube only reads your account, so these stay on the phone */
    val added: List<String> = emptyList(),
    /** Taken out of it here; YouTube still has them */
    val removed: List<String> = emptyList(),
    /** The order you gave it here; empty: as it came */
    val order: List<String> = emptyList())

@Serializable
data class Me(val name: String = "", val picture: String? = null, val syncedAt: Long = 0)

/** Everything kept about you, on this phone only. */
@Serializable
data class Library(
    val channels: List<Channel> = emptyList(),
    val history: List<Clip> = emptyList(),
    val liked: List<Clip> = emptyList(),
    val later: List<Clip> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val searches: List<String> = emptyList(),
    val me: Me? = null,
    /** Not to be recommended again: videos, and channels by id or name */
    val hidden: List<String> = emptyList(),
    /** What you took out of a list here, and when: YouTube still has it, and a sync must not bring it back.
     *  "later:", "liked:", "channel:" or "history:" with the id; "history:*" for all of it */
    val dropped: Map<String, Long> = emptyMap(),
)

/** Notes what a change took out of the lists, and forgets what it put in again. */
fun noted(old: Library, new: Library, now: Long): Library {
    val out = LinkedHashMap(new.dropped)
    fun look(kind: String, before: List<String>, after: List<String>) { val a = after.toSet(); val b = before.toSet(); (b - a).forEach { out["$kind:$it"] = now }; (a - b).forEach { out.remove("$kind:$it") } }
    look("later", old.later.map { it.id }, new.later.map { it.id })
    look("liked", old.liked.map { it.id }, new.liked.map { it.id })
    look("channel", old.channels.map { it.id }, new.channels.map { it.id })
    if (new.history.isEmpty() && old.history.isNotEmpty()) { out.keys.removeAll { it.startsWith("history:") }; out["history:*"] = now } else look("history", old.history.map { it.id }, new.history.map { it.id })
    return new.copy(dropped = if (out.size > 5000) out.entries.sortedByDescending { it.value }.take(5000).associate { it.key to it.value } else out)
}

/** What a sync found new, before what's here; without what was taken out. */
fun Library.withNew(kind: String, own: List<Clip>, theirs: List<Clip>): List<Clip> { val there = own.mapTo(HashSet()) { it.id }; return (theirs.filter { it.id !in there && "$kind:${it.id}" !in dropped } + own).distinctBy { it.id }.take(3000) }
fun Library.unseen(theirs: List<Clip>): List<Clip> = theirs.filter { c -> maxOf(dropped["history:*"] ?: 0, dropped["history:${c.id}"] ?: 0).let { it == 0L || c.seen * 1000 > it } }

/** Adds what YouTube has to what's here. What you did in LumiTube stays, and nothing comes twice. */
fun merged(own: List<Clip>, theirs: List<Clip>, most: Int = 3000): List<Clip> = (own + theirs).distinctBy { it.id }.take(most)

/** Your history with YouTube's: the later watching of each video counts. */
fun mergedHistory(own: List<Clip>, theirs: List<Clip>, most: Int = 3000): List<Clip> {
    val all = LinkedHashMap<String, Clip>()
    for (c in own) all[c.id] = c
    for (c in theirs) { val o = all[c.id]; all[c.id] = if (o == null) c else if (c.seen > o.seen) c.copy(stopped = maxOf(c.stopped, o.stopped)) else o }
    return all.values.sortedByDescending { it.seen }.take(most)
}

/** A playlist anew from YouTube, with what was added to it on this phone. */
fun joined(new: Playlist, old: Playlist?): Playlist {
    val own = old?.clips.orEmpty().filter { c -> c.id in old!!.added && new.clips.none { it.id == c.id } }
    val out = old?.removed.orEmpty().filter { id -> new.clips.any { it.id == id } }
    val all = new.clips.filter { it.id !in out } + own
    val place = old?.order.orEmpty().withIndex().associate { it.value to it.index }
    // what is new in it stands after what you arranged
    return new.copy(clips = if (place.isEmpty()) all else all.sortedBy { place[it.id] ?: Int.MAX_VALUE }, order = old?.order.orEmpty(), added = own.map { it.id }, removed = out)
}

object Store {
    /** Puts a video into a playlist or takes it out again. LumiTube only reads your account, so YouTube's own playlist stays as it is. */
    fun togglePlaylist(id: String, c: Clip) = update { l -> l.copy(playlists = l.playlists.map { p ->
        if (p.id != id) p else if (p.clips.none { it.id == c.id }) p.copy(clips = p.clips + c, added = if (p.fromYouTube && c.id !in p.removed) p.added + c.id else p.added, removed = p.removed - c.id) else p.without(setOf(c.id))
    }) }
    private fun Playlist.without(ids: Set<String>) = copy(clips = clips.filter { it.id !in ids }, added = added - ids, removed = if (fromYouTube) (removed + (ids - added.toSet())).distinct() else removed)
    /** Takes videos out of one of your lists: "later", "liked", or a playlist by its id. */
    fun takeOut(list: String, ids: Set<String>) = edit { l -> when (list) {
        "later" -> l.copy(later = l.later.filter { it.id !in ids }); "liked" -> l.copy(liked = l.liked.filter { it.id !in ids })
        else -> l.copy(playlists = l.playlists.map { if (it.id == list.removePrefix("p:")) it.without(ids) else it })
    } }
    /** Gives one of your lists another order. */
    fun arrange(list: String, clips: List<Clip>) = update { l -> if (list == "later") l.copy(later = clips) else l.copy(playlists = l.playlists.map { if (it.id == list.removePrefix("p:")) it.copy(clips = clips, order = clips.map { c -> c.id }) else it }) }
    fun newPlaylist(name: String, c: Clip? = null) = update { l -> l.copy(playlists = listOf(Playlist("own" + System.currentTimeMillis(), name.trim().take(80), listOfNotNull(c))) + l.playlists) }
    fun kept(id: String) = isLater(id) || lib.playlists.any { p -> p.clips.any { it.id == id } }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    /** The first value of a setting can change with a version. Files from before left out whatever stood at its first value,
     *  so what isn't in one stood at the value of then; from now on every setting is written down. */
    private val before = JsonObject(mapOf("mobileQuality" to JsonPrimitive(480), "closeWithPip" to JsonPrimitive(false)))
    private val whole = Json { encodeDefaults = true }
    fun settingsOf(text: String): Settings = json.decodeFromJsonElement(Settings.serializer(), JsonObject(before + json.parseToJsonElement(text).jsonObject))
    /** Every setting as on a new installation. Your account, library, history and downloads aren't settings. */
    fun reset() = set { Settings(ran = it.ran, partyName = it.partyName) }
    lateinit var ctx: Context; private set
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    var lib by mutableStateOf(Library()); private set
    var settings by mutableStateOf(Settings()); private set
    private var weak = false
    private var saving: Job? = null

    /** Performance: no moving backgrounds, light pictures, H.264 and smaller buffers. */
    val fast get() = (settings.mode ?: usual) == Mode.Performance
    /** What suits this device when nothing was chosen */
    val usual get() = if (weak) Mode.Performance else Mode.Balance

    fun start(context: Context) {
        ctx = context.applicationContext
        val am = ctx.getSystemService(ActivityManager::class.java)
        weak = ActivityManager.MemoryInfo().also(am::getMemoryInfo).totalMem.let { if (BuildConfig.TV) it < 1_400_000_000L else am.isLowRamDevice || it < 3_600_000_000L }
        val fresh = !File(ctx.filesDir, "settings.json").exists()
        // a library without settings: from before, when nothing was written down until you changed something
        settings = File(ctx.filesDir, "settings.json").let { f -> if (fresh) (if (File(ctx.filesDir, "library.json").exists()) settingsOf("{}") else Settings()) else runCatching { settingsOf(f.readText()) }.getOrElse { f.renameTo(File(ctx.filesDir, "settings.json.rusak")); Settings() } }
        lib = read("library.json", Library())
        // where the last video stood when the app was closed all of a sudden
        runCatching { File(ctx.filesDir, "place.json").takeIf { it.exists() }?.let { f -> val c = json.decodeFromString<Clip>(f.readText()); f.delete(); watched(c, c.stopped) } }
        Videos.region = settings.region
        if (fresh) set { it }
    }

    private inline fun <reified T> read(name: String, none: T): T {
        val f = File(ctx.filesDir, name)
        if (!f.exists()) return none
        return runCatching { json.decodeFromString<T>(f.readText()) }.getOrElse { f.renameTo(File(ctx.filesDir, "$name.rusak")); none }
    }

    private fun write(name: String, text: String) {
        val new = File(ctx.filesDir, "$name.new")
        new.writeText(text)
        new.renameTo(File(ctx.filesDir, name))
    }

    /** A list as it was last time, to stand there at once while the new one is fetched. */
    fun keepList(name: String, clips: List<Clip>) { scope.launch(Dispatchers.IO) { runCatching { synchronized(this@Store) { write("list-$name.json", json.encodeToString(clips)) } } } }
    fun keptList(name: String): List<Clip> = File(ctx.filesDir, "list-$name.json").let { f -> if (System.currentTimeMillis() - f.lastModified() > 7 * 86400_000L) emptyList() else runCatching { json.decodeFromString<List<Clip>>(f.readText()) }.getOrDefault(emptyList()) }
    fun forgetLists() { ctx.filesDir.listFiles().orEmpty().filter { it.name.startsWith("list-") }.forEach { it.delete() } }

    fun set(change: (Settings) -> Settings) {
        settings = change(settings)
        Videos.region = settings.region
        val now = settings
        scope.launch(Dispatchers.IO) { synchronized(this@Store) { write("settings.json", whole.encodeToString(Settings.serializer(), now)) } }
    }

    /** A change you made yourself: what it takes out stays out. */
    fun edit(change: (Library) -> Library) = update { l -> noted(l, change(l), System.currentTimeMillis()) }
    fun update(change: (Library) -> Library) {
        lib = change(lib)
        saving?.cancel()
        saving = scope.launch { delay(600); save() }
    }

    suspend fun save() { val now = lib; withContext(Dispatchers.IO) { synchronized(this@Store) { write("library.json", json.encodeToString(now)) } } }

    val previews get() = settings.previews ?: !fast

    /** Where a video is while it plays. Kept aside: changing the library each time would redraw every list. */
    fun place(c: Clip, at: Double) { scope.launch(Dispatchers.IO) { runCatching { write("place.json", json.encodeToString(c.copy(stopped = at, seen = System.currentTimeMillis() / 1000))) } } }

    private var indexed: List<Clip>? = null
    private var index = emptyMap<String, Clip>()
    /** A video of the history by its id. */
    fun seen(id: String): Clip? { val h = lib.history; if (h !== indexed) { index = h.associateBy { it.id }; indexed = h }; return index[id] }

    fun isHidden(c: Clip) = lib.hidden.isNotEmpty() && (c.id in lib.hidden || c.channelId.isNotEmpty() && c.channelId in lib.hidden || c.channel.isNotEmpty() && "@" + c.channel in lib.hidden)
    fun hide(what: String) = update { l -> l.copy(hidden = (listOf(what) + l.hidden).distinct().take(2000)) }

    // ---------- what you do ----------

    fun watched(c: Clip, at: Double) {
        if (!settings.keepHistory) return
        val now = System.currentTimeMillis() / 1000
        update { l -> l.copy(history = (listOf(c.copy(stopped = at, seen = now)) + l.history.filter { it.id != c.id }).take(3000)) }
    }
    fun stoppedAt(id: String): Double = seen(id)?.let { if (it.stopped < 10 || it.length > 0 && it.stopped > it.length - 15) 0.0 else it.stopped } ?: 0.0
    fun isLiked(id: String) = lib.liked.any { it.id == id }
    fun isLater(id: String) = lib.later.any { it.id == id }
    fun follows(id: String) = lib.channels.any { it.id == id }
    fun toggleLike(c: Clip) = edit { l -> l.copy(liked = if (l.liked.any { it.id == c.id }) l.liked.filter { it.id != c.id } else listOf(c) + l.liked) }
    fun toggleLater(c: Clip) = edit { l -> l.copy(later = if (l.later.any { it.id == c.id }) l.later.filter { it.id != c.id } else listOf(c) + l.later) }
    fun toggleFollow(c: Channel) = edit { l -> l.copy(channels = if (l.channels.any { it.id == c.id }) l.channels.filter { it.id != c.id } else listOf(c) + l.channels) }
    fun searched(q: String) = update { l -> l.copy(searches = (listOf(q) + l.searches.filter { !it.equals(q, true) }).take(30)) }

    val onWifi: Boolean get() = ctx.getSystemService(ConnectivityManager::class.java).let { cm ->
        cm.getNetworkCapabilities(cm.activeNetwork)?.let { it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || it.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) } == true
    }
    /** Follows the network, so screens can say it and go on by themselves once it's back. */
    var online by mutableStateOf(true); private set
    private fun reaches(c: NetworkCapabilities?) = c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    fun followNetwork() {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        online = reaches(cm.getNetworkCapabilities(cm.activeNetwork))
        fun say(on: Boolean) { scope.launch(Dispatchers.Main) { if (on == online) return@launch; online = on; if (on) { if (Now.open && Now.problem != null) Now.retry() else if (Now.open && Now.pageProblem != null) Now.loadPage(); Downloads.again() } } }
        runCatching { cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(n: android.net.Network, c: NetworkCapabilities) = say(reaches(c))
            override fun onLost(n: android.net.Network) = say(false)
        }) }
    }

    /** The tallest picture to stream now. */
    val quality: Int get() = if (BuildConfig.TV) settings.wifiQuality else (if (onWifi) settings.wifiQuality else settings.mobileQuality).let { if (fast) minOf(it, 480) else it }
}

/** Reads your YouTube library after the sign-in, and again now and then. Nothing is ever changed on YouTube. */
object Sync {
    var step by mutableStateOf<String?>(null); private set
    var problem by mutableStateOf<String?>(null); private set
    var signedIn by mutableStateOf(false); private set

    /** At every opening of the app, unless it was done just before. */
    fun check() {
        signedIn = Account.signedIn
        // lists read by an older version are read anew
        val new = Store.settings.ran != BuildConfig.VERSION_NAME
        if (new) Store.set { it.copy(ran = BuildConfig.VERSION_NAME) }
        if (signedIn && new || signedIn && System.currentTimeMillis() - (Store.lib.me?.syncedAt ?: 0) > 2 * 60_000L) Store.scope.launch {
            // what you look at first comes first
            kotlinx.coroutines.withTimeoutOrNull(8000) { while (!com.vickvam.lumitube.ui.Feeds.ready) delay(200) }
            delay(2500); run()
        }
    }

    fun run() {
        signedIn = Account.signedIn
        if (step != null || !signedIn) return
        step = "Menyambung…"
        problem = null
        // everything once a day, else what is new: that takes a few seconds
        val most = if (System.currentTimeMillis() - (Store.lib.me?.syncedAt ?: 0) > 24 * 3600_000L) 1000 else 200
        Store.scope.launch {
            val failed = mutableListOf<String>()
            var why: Throwable? = null
            suspend fun <T> part(name: String, read: () -> T, keep: (T) -> Unit) {
                step = "Mengambil $name…"
                runCatching { withContext(Dispatchers.IO) { read() } }.onSuccess(keep).onFailure { failed += name; why = it }
            }
            part("profil", { Videos.me() }) { (name, pic) -> Store.update { it.copy(me = Me(name, pic, it.me?.syncedAt ?: 0)) } }
            part("subscription", { Videos.ownChannels() }) { all -> Store.update { l -> l.copy(channels = (all.filter { "channel:${it.id}" !in l.dropped } + l.channels).distinctBy { it.id }) } }
            part("riwayat", { Videos.ownHistory(most) }) { all -> Store.update { l -> l.copy(history = mergedHistory(l.history, l.unseen(all))) } }
            part("video disukai", { Videos.playlist("LL", true, most).second }) { all -> Store.update { l -> l.copy(liked = l.withNew("liked", l.liked, all)) } }
            part("Tonton Nanti", { Videos.playlist("WL", true, most).second }) { all -> Store.update { l -> l.copy(later = l.withNew("later", l.later, all)) } }
            part("playlist", {
                Videos.ownPlaylists().mapNotNull { (id, name) -> runCatching { Playlist(id, name, Videos.playlist(id, true, 1000).second, true) }.getOrNull() }
            }) { all -> Store.update { l -> l.copy(playlists = l.playlists.filter { !it.fromYouTube } + all.map { p -> joined(p, l.playlists.firstOrNull { it.id == p.id }) }) } }
            // without any answer it isn't done, and is tried again at the next start
            if (failed.size < 6) Store.update { l -> l.copy(me = (l.me ?: Me()).copy(syncedAt = System.currentTimeMillis())) }
            problem = if (failed.isEmpty()) null else "Belum terambil: ${failed.joinToString()}. ${whyNot(why)}"
            step = null
        }
    }

    fun signOut(alsoData: Boolean) {
        Account.signOut()
        signedIn = false
        Store.forgetLists(); News.forget()
        Store.update { if (alsoData) Library(searches = it.searches) else it.copy(me = null) }
    }
}

/** New videos of the channels you follow, read a few channels at a time. */
object News {
    var clips by mutableStateOf<List<Clip>>(emptyList()); private set
    var busy by mutableStateOf(false); private set
    private var at = 0L
    private var of = 0

    var shorts by mutableStateOf<List<Clip>>(emptyList()); private set
    var problem by mutableStateOf<String?>(null); private set
    private var more: String? = null

    /** Last time's, till the new ones are here. */
    fun start() { if (clips.isEmpty() && Sync.signedIn) Store.scope.launch { val (c, s) = withContext(Dispatchers.IO) { Store.keptList("news") to Store.keptList("news-shorts") }; if (clips.isEmpty()) { clips = c; shorts = s } } }
    fun forget() { clips = emptyList(); shorts = emptyList(); more = null; at = 0 }

    fun load(force: Boolean = false) {
        if (busy || !force && System.currentTimeMillis() - at < 20 * 60_000 && clips.isNotEmpty()) return
        if (!Sync.signedIn) return byChannel(force)
        busy = true; problem = null
        Store.scope.launch {
            runCatching { withContext(Dispatchers.IO) { Videos.ownNews() } }.onSuccess { f ->
                busy = false
                if (f.clips.isEmpty()) byChannel(true) else { clips = f.clips; shorts = f.shorts; more = f.more; at = System.currentTimeMillis(); Store.keepList("news", f.clips.take(40)); Store.keepList("news-shorts", f.shorts.take(20)) }
            }.onFailure { busy = false; byChannel(true) }
        }
    }

    fun further() {
        val m = more ?: return
        if (busy) return
        busy = true
        Store.scope.launch {
            runCatching { withContext(Dispatchers.IO) { Videos.ownNews(m) } }.onSuccess { f -> val all = (clips + f.clips).distinctBy { it.id }; more = f.more?.takeIf { all.size > clips.size }; clips = all }
            busy = false
        }
    }

    /** Signed out: from each channel's own page, shown as they come in. */
    private fun byChannel(force: Boolean) {
        val all = Store.lib.channels.take(60)
        if (busy || !force && of == all.size && System.currentTimeMillis() - at < 20 * 60_000) return
        busy = true
        Store.scope.launch {
            val gate = Semaphore(if (Store.fast) 4 else 8)
            val now = System.currentTimeMillis() / 1000
            val got = java.util.concurrent.ConcurrentLinkedQueue<Clip>()
            fun show() { val sorted = got.distinctBy { it.id }.sortedByDescending { it.published }.take(300); if (sorted.isNotEmpty()) clips = sorted }
            val watch = launch { while (true) { delay(1500); show() } }
            var why: Throwable? = null
            withContext(Dispatchers.IO) {
                all.map { ch -> async { gate.withPermit {
                    val list = runCatching { Videos.latest(ch.id, now) }.onFailure { why = it }.getOrDefault(emptyList())
                    got += list.take(8).map { it.copy(avatar = ch.avatar) }
                } } }.awaitAll()
            }
            watch.cancel(); show()
            if (got.isEmpty() && all.isNotEmpty()) problem = whyNot(why) else { at = System.currentTimeMillis(); of = all.size }
            busy = false
        }
    }
}

// ---------- words in Indonesian ----------

private val UNITS = mapOf("second" to "detik", "minute" to "menit", "hour" to "jam", "day" to "hari", "week" to "minggu", "month" to "bulan", "year" to "tahun")

/** "3 hours ago" as "3 jam lalu". */
fun ageWords(age: String): String {
    if (age == "just now") return "baru saja"
    val w = age.split(' ').dropWhile { it.toLongOrNull() == null }
    val unit = UNITS[w.getOrNull(1)?.removeSuffix("s")] ?: return age
    return (if (age.startsWith("Streamed")) "Live " else "") + "${w[0]} $unit lalu"
}

private val MONTHS = mapOf("May" to "Mei", "Aug" to "Agu", "Oct" to "Okt", "Dec" to "Des")

/** "Nov 10, 2014" as "10 Nov 2014". */
fun dateWords(date: String): String {
    val m = Regex("([A-Z][a-z]{2}) (\\d{1,2}), (\\d{4})").find(date) ?: return Regex("\\d+ \\w+ ago").find(date)?.let { ageWords(it.value) } ?: date
    val (month, day, year) = m.destructured
    val before = when { date.startsWith("Streamed") -> "Live "; date.startsWith("Premiere") -> "Tayang perdana "; else -> "" }
    return "$before$day ${MONTHS[month] ?: month} $year"
}

/** "1.2M views" as "1,2 jt". */
fun countWords(count: String): String {
    val first = count.trim().substringBefore(' ')
    if (first.equals("No", true)) return "0"
    val n = first.replace(",", "")
    return when (n.lastOrNull()) {
        'K' -> n.dropLast(1).replace('.', ',') + " rb"
        'M' -> n.dropLast(1).replace('.', ',') + " jt"
        'B' -> n.dropLast(1).replace('.', ',') + " M"
        else -> n.toLongOrNull()?.let { shortNumber(it) } ?: count
    }
}

fun shortNumber(n: Long): String {
    fun one(unit: Long, name: String) = (if (n / unit < 10 && n % unit / (unit / 10) > 0) "${n / unit},${n % unit / (unit / 10)}" else "${n / unit}") + " $name"
    return when { n < 1000 -> "$n"; n < 1_000_000 -> one(1000, "rb"); n < 1_000_000_000 -> one(1_000_000, "jt"); else -> one(1_000_000_000, "M") }
}

fun about(c: Clip, withChannel: Boolean = true): String = listOf(
    if (withChannel) c.channel else "",
    if (c.views.isEmpty()) "" else if ("watching" in c.views) countWords(c.views) + " sedang menonton" else countWords(c.views) + " ditonton",
    c.aged(System.currentTimeMillis() / 1000).let(::ageWords),
).filter { it.isNotEmpty() }.joinToString(" · ")

fun clock(seconds: Double): String {
    val s = seconds.toLong().coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

fun bytes(n: Long): String = when { n <= 0 -> ""; n < 1_000_000 -> "<1 MB"; n < 1_000_000_000 -> "${n / 1_000_000} MB"; else -> "%.1f GB".format(n / 1e9) }
