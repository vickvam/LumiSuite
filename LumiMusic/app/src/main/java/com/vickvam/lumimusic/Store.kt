package com.vickvam.lumimusic

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vickvam.lumimusic.yt.Account
import com.vickvam.lumimusic.yt.Card
import com.vickvam.lumimusic.yt.Kind
import com.vickvam.lumimusic.yt.Music
import com.vickvam.lumimusic.yt.Song
import com.vickvam.lumimusic.yt.whyNot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.io.File

enum class Mode { Performance, Balance }
enum class Look { System, Dark, Light }
enum class Quality(val label: String, val sub: String) { High("Tinggi", "Suara terbaik yang ada"), Normal("Normal", "Sekitar 1 MB per menit"), Low("Hemat", "Paling sedikit kuota") }

@Serializable
data class Settings(
    /** Null until chosen: then the phone's memory decides. */
    val mode: Mode? = null,
    val look: Look = Look.Dark,
    val wifi: Quality = Quality.High,
    val mobile: Quality = Quality.Normal,
    val download: Quality = Quality.High,
    val downloadWifiOnly: Boolean = false,
    /** All songs about as loud */
    val even: Boolean = true,
    /** Seconds a song fades at its ends; 0: not */
    val fade: Int = 0,
    val skipSilence: Boolean = false,
    /** Songs like it follow after a song that was chosen by itself */
    val radio: Boolean = true,
    /** They follow after the last one of a playlist or album too */
    val radioList: Boolean = true,
    /** The words go on in a small window over other apps */
    val floating: Boolean = true,
    /** The cross of that window closes the whole app */
    val closeWithPip: Boolean = true,
    /** The screen stays on while something plays in sight, in the small window too */
    val awake: Boolean = true,
    /** Goes on when the app is swiped away from the recent ones */
    val afterClose: Boolean = true,
    val keepHistory: Boolean = true,
    val updateOnStart: Boolean = true,
    val region: String = "ID",
    /** Megabytes of songs heard that stay on the phone */
    val cache: Int = 1024,
    val equalizer: Boolean = false,
    /** The gain of each band in thousandths of a decibel, as the phone counts them; bass 0 to 1000 */
    val bands: List<Int> = emptyList(),
    val preset: String = "Datar",
    val bass: Int = 0,
    /** Downloads are put into the phone's Music folder too */
    val copyToMusic: Boolean = true,
    /** What you are called in a room */
    val partyName: String = "",
    val searchWithVideos: Boolean = true,
    val ran: String = "",
)

@Serializable
data class Playlist(val id: String, val name: String, val songs: List<Song> = emptyList(), val fromYouTube: Boolean = false, val added: Long = 0,
    /** Put in or taken out here: LumiMusic only reads your account, so that stays on the phone */
    val own: List<String> = emptyList(), val gone: List<String> = emptyList())

@Serializable data class Me(val name: String = "", val picture: String? = null, val syncedAt: Long = 0)

/** Everything kept about you, on this phone only. */
@Serializable
data class Library(
    val liked: List<Song> = emptyList(), val songs: List<Song> = emptyList(), val albums: List<Card> = emptyList(), val artists: List<Card> = emptyList(), val lists: List<Card> = emptyList(),
    val playlists: List<Playlist> = emptyList(), val history: List<Song> = emptyList(), val counts: Map<String, Int> = emptyMap(), val searches: List<String> = emptyList(), val me: Me? = null,
    /** Taken out here, so a sync doesn't bring it back: "liked:", "card:" or "history:" with the id */
    val dropped: Set<String> = emptySet(),
)

/** What was playing when the app was closed. */
@Serializable data class Left(val songs: List<Song> = emptyList(), val index: Int = 0, val at: Double = 0.0, val from: String = "", val lone: Boolean = false, val extra: List<Int> = emptyList(), val repeat: Int = 0)

object Store {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    /** The first value of a setting can change with a version. Files from before left out whatever stood at its first value,
     *  so what isn't in one stood at the value of then; from now on every setting is written down. */
    private val before = JsonObject(mapOf("radioList" to JsonPrimitive(false), "floating" to JsonPrimitive(false)))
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

    /** Performance: nothing moves in the background, and pictures are light. */
    val fast get() = (settings.mode ?: usual) == Mode.Performance
    /** What suits this device when nothing was chosen */
    val usual get() = if (weak) Mode.Performance else Mode.Balance

    fun start(context: Context) {
        ctx = context.applicationContext
        val am = ctx.getSystemService(ActivityManager::class.java)
        weak = am.isLowRamDevice || ActivityManager.MemoryInfo().also(am::getMemoryInfo).totalMem < 3_600_000_000L
        val fresh = !File(ctx.filesDir, "settings.json").exists()
        // a library without settings: from before, when nothing was written down until you changed something
        settings = File(ctx.filesDir, "settings.json").let { f -> if (fresh) (if (File(ctx.filesDir, "library.json").exists()) settingsOf("{}") else Settings()) else runCatching { settingsOf(f.readText()) }.getOrElse { f.renameTo(File(ctx.filesDir, "settings.json.rusak")); Settings() } }
        lib = read("library.json", Library())
        Music.region = settings.region
        if (fresh) set { it }
    }

    private inline fun <reified T> read(name: String, none: T): T {
        val f = File(ctx.filesDir, name)
        if (!f.exists()) return none
        return runCatching { json.decodeFromString<T>(f.readText()) }.getOrElse { f.renameTo(File(ctx.filesDir, "$name.rusak")); none }
    }
    private fun write(name: String, text: String) { val new = File(ctx.filesDir, "$name.new"); new.writeText(text); new.renameTo(File(ctx.filesDir, name)) }

    fun left(): Left = read("queue.json", Left())
    fun leave(l: Left) { scope.launch(Dispatchers.IO) { runCatching { synchronized(this@Store) { write("queue.json", json.encodeToString(l)) } } } }

    fun set(change: (Settings) -> Settings) {
        settings = change(settings)
        Music.region = settings.region
        val now = settings
        scope.launch(Dispatchers.IO) { synchronized(this@Store) { write("settings.json", whole.encodeToString(Settings.serializer(), now)) } }
    }
    fun update(change: (Library) -> Library) { lib = change(lib); saving?.cancel(); saving = scope.launch { delay(600); save() } }
    suspend fun save() { val now = lib; withContext(Dispatchers.IO) { synchronized(this@Store) { write("library.json", json.encodeToString(now)) } } }

    // ---------- what you do ----------

    fun isLiked(id: String) = lib.liked.any { it.id == id }
    fun toggleLike(s: Song) = update { l -> if (l.liked.any { it.id == s.id }) l.copy(liked = l.liked.filter { it.id != s.id }, dropped = l.dropped + "liked:${s.id}") else l.copy(liked = listOf(s.copy(at = 0)) + l.liked, dropped = l.dropped - "liked:${s.id}") }

    private fun Library.of(k: Kind) = when (k) { Kind.Album -> albums; Kind.Artist -> artists; else -> lists }
    private fun Library.with(k: Kind, l: List<Card>) = when (k) { Kind.Album -> copy(albums = l); Kind.Artist -> copy(artists = l); else -> copy(lists = l) }
    fun has(c: Card) = lib.of(c.kind).any { it.id == c.id }
    fun toggle(c: Card) = update { l -> if (l.of(c.kind).any { it.id == c.id }) l.with(c.kind, l.of(c.kind).filter { it.id != c.id }).copy(dropped = l.dropped + "card:${c.id}") else l.with(c.kind, listOf(c) + l.of(c.kind)).copy(dropped = l.dropped - "card:${c.id}") }

    fun newPlaylist(name: String, songs: List<Song> = emptyList()): String { val id = "own" + System.currentTimeMillis(); update { l -> l.copy(playlists = listOf(Playlist(id, name.trim().take(80), songs.distinctBy { it.id }, added = System.currentTimeMillis())) + l.playlists) }; return id }
    private fun change(id: String, f: (Playlist) -> Playlist) = update { l -> l.copy(playlists = l.playlists.map { if (it.id == id) f(it) else it }) }
    fun rename(id: String, name: String) = change(id) { it.copy(name = name.trim().take(80)) }
    fun putIn(id: String, songs: List<Song>) = change(id) { p -> val new = songs.filter { s -> p.songs.none { it.id == s.id } }; p.copy(songs = p.songs + new, own = if (p.fromYouTube) p.own + new.map { it.id } else p.own, gone = p.gone - new.map { it.id }.toSet()) }
    fun takeOut(id: String, songs: Set<String>) = change(id) { p -> p.copy(songs = p.songs.filter { it.id !in songs }, own = p.own - songs, gone = if (p.fromYouTube) p.gone + (songs - p.own.toSet()) else p.gone) }
    fun arrange(id: String, songs: List<Song>) = change(id) { it.copy(songs = songs) }
    fun delete(id: String) = update { l -> l.copy(playlists = l.playlists.filter { it.id != id }) }

    /** Heard long enough to count. */
    fun heard(s: Song) {
        if (!settings.keepHistory) return
        update { l -> l.copy(history = (listOf(s.copy(at = System.currentTimeMillis())) + l.history.filter { it.id != s.id }).take(1500), counts = l.counts + (s.id to (l.counts[s.id] ?: 0) + 1)) }
    }
    val most: List<Song> get() { val by = (lib.history + lib.liked).associateBy { it.id }; return lib.counts.entries.filter { it.value > 1 }.sortedByDescending { it.value }.mapNotNull { by[it.key] }.take(100) }
    fun searched(q: String) = update { l -> l.copy(searches = (listOf(q) + l.searches.filter { !it.equals(q, true) }).take(30)) }

    // ---------- the network ----------

    val onWifi: Boolean get() = ctx.getSystemService(ConnectivityManager::class.java).let { cm -> cm.getNetworkCapabilities(cm.activeNetwork)?.let { it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || it.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) } == true }
    val quality get() = if (onWifi) settings.wifi else settings.mobile
    var online by mutableStateOf(true); private set
    private fun reaches(c: NetworkCapabilities?) = c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    fun followNetwork() {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        online = reaches(cm.getNetworkCapabilities(cm.activeNetwork))
        fun say(on: Boolean) { scope.launch(Dispatchers.Main) { if (on == online) return@launch; online = on; if (on) { if (Now.problem != null) Now.retry(); Downloads.again() } } }
        runCatching { cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(n: android.net.Network, c: NetworkCapabilities) = say(reaches(c))
            override fun onLost(n: android.net.Network) = say(false)
        }) }
    }
}

/** What a sync found new before what's here, without what was taken out here. */
fun <T> joined(own: List<T>, theirs: List<T>, dropped: Set<String>, kind: String, id: (T) -> String): List<T> { val there = own.mapTo(HashSet(), id); return (theirs.filter { id(it) !in there && "$kind:${id(it)}" !in dropped } + own).distinctBy(id) }
/** A playlist anew from YouTube, with what you changed in it on this phone. */
fun joined(new: Playlist, old: Playlist?): Playlist = if (old == null) new else new.copy(songs = (new.songs.filter { it.id !in old.gone } + old.songs.filter { it.id in old.own }).distinctBy { it.id }, own = old.own, gone = old.gone, added = old.added)

/** Reads your YouTube Music library after the sign-in and at each opening. Nothing is ever changed on YouTube. */
object Sync {
    var step by mutableStateOf<String?>(null); private set
    var problem by mutableStateOf<String?>(null); private set
    var signedIn by mutableStateOf(false); private set

    fun check() {
        signedIn = Account.signedIn
        if (signedIn && System.currentTimeMillis() - (Store.lib.me?.syncedAt ?: 0) > 10 * 60_000L) Store.scope.launch { delay(4000); run() }
    }

    fun run() {
        signedIn = Account.signedIn
        if (step != null || !signedIn) return
        step = "Menyambung…"; problem = null
        Store.scope.launch {
            val failed = mutableListOf<String>()
            var why: Throwable? = null
            suspend fun <T> part(name: String, read: () -> T, keep: (T) -> Unit) { step = "Mengambil $name…"; runCatching { withContext(Dispatchers.IO) { read() } }.onSuccess(keep).onFailure { failed += name; why = it } }
            part("profil", { Music.me() }) { (name, pic) -> Store.update { it.copy(me = Me(name, pic, it.me?.syncedAt ?: 0)) } }
            part("lagu yang disukai", { Music.whole("LM", true).songs }) { all -> Store.update { l -> l.copy(liked = joined(l.liked, all, l.dropped, "liked") { it.id }) } }
            part("album", { Music.ownCards("FEmusic_liked_albums").filter { it.kind == Kind.Album } }) { all -> Store.update { l -> l.copy(albums = joined(l.albums, all, l.dropped, "card") { it.id }) } }
            part("artis", { Music.ownCards("FEmusic_library_corpus_track_artists").filter { it.kind == Kind.Artist } }) { all -> Store.update { l -> l.copy(artists = joined(l.artists, all, l.dropped, "card") { it.id }) } }
            part("histori", { Music.ownHistory() }) { all -> Store.update { l -> l.copy(history = joined(all.filter { "history:${it.id}" !in l.dropped }, l.history, emptySet(), "") { it.id }.take(1500)) } }
            part("playlist", { Music.ownCards("FEmusic_liked_playlists").filter { it.kind == Kind.Playlist && it.id !in setOf("VLLM", "VLSE") }.mapNotNull { c -> runCatching { Playlist(c.id, c.title, Music.whole(c.id, true).songs, true, System.currentTimeMillis()) }.getOrNull() } }) { all ->
                Store.update { l -> l.copy(playlists = l.playlists.filter { !it.fromYouTube } + all.map { p -> joined(p, l.playlists.firstOrNull { it.id == p.id }) }) }
            }
            if (failed.size < 6) Store.update { l -> l.copy(me = (l.me ?: Me()).copy(syncedAt = System.currentTimeMillis())) }
            problem = if (failed.isEmpty()) null else "Belum terambil: ${failed.joinToString()}. ${whyNot(why)}"
            step = null
        }
    }

    fun signOut(alsoData: Boolean) { Account.signOut(); signedIn = false; Store.update { if (alsoData) Library(searches = it.searches) else it.copy(me = null) } }
}

// ---------- words in Indonesian ----------

fun clock(seconds: Double): String { val s = seconds.toLong().coerceAtLeast(0); return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60) }
fun bytes(n: Long): String = when { n <= 0 -> "0 MB"; n < 1_000_000 -> "<1 MB"; n < 1_000_000_000 -> "${n / 1_000_000} MB"; else -> "%.1f GB".format(n / 1e9) }
fun long(songs: List<Song>): String { val s = songs.sumOf { it.length }.toLong(); return if (s <= 0) "" else if (s >= 3600) "${s / 3600} jam ${s / 60 % 60} menit" else "${(s / 60).coerceAtLeast(1)} menit" }
