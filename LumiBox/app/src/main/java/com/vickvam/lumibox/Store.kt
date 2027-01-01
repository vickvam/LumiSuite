package com.vickvam.lumibox

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

enum class Mode { Performance, Balance }
enum class Look { System, Dark, Light }
/** The highest picture that is asked for; `Best` has no limit. */
enum class Quality(val label: String, val sub: String, val most: Int) { Best("Terbaik", "Setajam yang ada", 9999), Good("Tinggi", "Sampai 720p", 720), Fine("Sedang", "Sampai 480p", 480), Low("Hemat", "Paling sedikit kuota", 360) }
enum class Words(val label: String, val size: Int) { Small("Kecil", 15), Normal("Sedang", 19), Large("Besar", 25) }

@Serializable
data class Settings(
    /** Null until chosen: then the phone's memory decides. */
    val mode: Mode? = null,
    val look: Look = Look.Dark,
    val wifi: Quality = Quality.Best,
    val mobile: Quality = Quality.Fine,
    /** The next episode by itself, with a few seconds to stop it */
    val follow: Boolean = true,
    /** A silent scene on the page of a film */
    val previews: Boolean = true,
    /** Seconds of a double tap */
    val skip: Int = 10,
    val floating: Boolean = true,
    /** The cross of the small window closes the whole app */
    val closeWithPip: Boolean = true,
    /** The screen stays on while something plays in sight, in the small window too */
    val awake: Boolean = true,
    /** Asks after a few episodes whether someone still watches */
    val askStill: Boolean = true,
    val words: Words = Words.Normal,
    val wordsBox: Boolean = false,
    val download: Quality = Quality.Good,
    val downloadWifiOnly: Boolean = true,
    /** A downloaded episode that was seen makes place for the next one */
    val smart: Boolean = false,
    /** Downloads are put into the phone's Movies folder too */
    val copyToGallery: Boolean = false,
    val updateOnStart: Boolean = true,
)

/** Someone who watches. `pin`: four digits, or null. */
@Serializable data class Profile(val id: String, val name: String, val face: Int = 0, val kids: Boolean = false, val pin: String? = null)

/** How far something was seen. `key`: the film, or film and episode. */
@Serializable data class Seen(val film: Film, val episode: Episode? = null, val season: String = "", val at: Double = 0.0, val length: Double = 0.0, val on: Long = 0) {
    val part get() = if (length > 0) (at / length).toFloat().coerceIn(0f, 1f) else 0f
    /** Up to the credits */
    val done get() = length > 0 && at > length * 0.94
}
/** Down, up or two thumbs up */
enum class Rate(val label: String) { No("Bukan seleraku"), Yes("Suka"), Love("Suka banget") }

/** Everything kept about one profile, on this phone only. */
@Serializable
data class Mine(
    val list: List<Film> = emptyList(),
    /** The last thing seen of each film, newest first */
    val seen: List<Seen> = emptyList(),
    /** Every episode that was begun, by its id */
    val episodes: Map<String, Seen> = emptyMap(),
    /** Films taken out of "Lanjutkan Menonton" stay in `seen`, only not there */
    val put: Set<String> = emptySet(),
    val rates: Map<String, Rate> = emptyMap(),
    val liked: List<Film> = emptyList(),
    /** Films the user turned down, so suggestions can keep their genres away */
    val disliked: List<Film> = emptyList(),
    val searches: List<String> = emptyList(),
    /** The language of the words under the picture; null: none was chosen; "": off */
    val words: String? = null,
    val sound: String? = null,
)
/** A video of the phone that was opened here */
@Serializable data class Local(val uri: String, val name: String, val length: Double = 0.0)
@Serializable data class People(val all: List<Profile> = listOf(Profile("p1", "Saya")), val now: String = "p1", val files: List<Local> = emptyList())

object Store {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }
    lateinit var ctx: Context; private set
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    var settings by mutableStateOf(Settings()); private set
    var people by mutableStateOf(People()); private set
    var mine by mutableStateOf(Mine()); private set
    /** Who watches now */
    val me: Profile get() = people.all.firstOrNull { it.id == people.now } ?: people.all.first()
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
        settings = read("settings.json", Settings())
        people = read("people.json", People())
        mine = read(file(me.id), Mine())
        // written down at once: when a first value changes with a version, what you have stays
        if (fresh) set { it }
    }
    private fun file(id: String) = "profile-${id.filter { it.isLetterOrDigit() }}.json"

    private inline fun <reified T> read(name: String, none: T): T {
        val f = File(ctx.filesDir, name)
        if (!f.exists()) return none
        return runCatching { json.decodeFromString<T>(f.readText()) }.getOrElse { f.renameTo(File(ctx.filesDir, "$name.rusak")); none }
    }
    private inline fun <reified T> keep(name: String, v: T) { val text = json.encodeToString(v); scope.launch(one) { write(name, text) } }
    /** One after another, so the last one stays */
    private val one = Dispatchers.IO.limitedParallelism(1)
    @Synchronized private fun write(name: String, text: String) { runCatching { val new = File(ctx.filesDir, "$name.new"); new.writeText(text); new.renameTo(File(ctx.filesDir, name)) } }

    fun set(change: (Settings) -> Settings) { settings = change(settings); keep("settings.json", settings) }
    /** Every setting as on a new installation. Profiles, lists and downloads aren't settings. */
    fun reset() = set { Settings() }

    // ---------- who watches ----------

    fun enter(p: Profile) { if (p.id == me.id) return; flush(); people = people.copy(now = p.id); keep("people.json", people); mine = read(file(p.id), Mine()) }
    fun put(p: Profile) { people = people.copy(all = if (people.all.any { it.id == p.id }) people.all.map { if (it.id == p.id) p else it } else people.all + p); keep("people.json", people) }
    fun remove(p: Profile) {
        if (people.all.size < 2) return
        val rest = people.all.filter { it.id != p.id }
        if (p.id == me.id) enter(rest.first())
        people = people.copy(all = rest); keep("people.json", people); File(ctx.filesDir, file(p.id)).delete()
    }
    fun files(change: (List<Local>) -> List<Local>) { people = people.copy(files = change(people.files)); keep("people.json", people) }

    // ---------- what you do ----------

    fun update(change: (Mine) -> Mine) { mine = change(mine); saving?.cancel(); saving = scope.launch { delay(600); flush() } }
    fun flush() { saving?.cancel(); keep(file(me.id), mine) }

    fun inList(id: String) = mine.list.any { it.id == id }
    fun toggleList(f: Film) = update { m -> if (m.list.any { it.id == f.id }) m.copy(list = m.list.filter { it.id != f.id }) else m.copy(list = listOf(f) + m.list) }
    fun rate(f: Film, r: Rate?) = update { m ->
        m.copy(
            rates = if (r == null) m.rates - f.id else m.rates + (f.id to r),
            liked = (if (r == Rate.Yes || r == Rate.Love) listOf(f) else emptyList()) + m.liked.filter { it.id != f.id },
            disliked = (if (r == Rate.No) listOf(f) else emptyList()) + m.disliked.filter { it.id != f.id }.take(39),
        )
    }
    fun searched(q: String) = update { m -> m.copy(searches = (listOf(q) + m.searches.filter { !it.equals(q, true) }).take(12)) }

    fun seen(film: String, episode: String? = null): Seen? = if (episode != null) mine.episodes[episode] else mine.seen.firstOrNull { it.film.id == film }
    fun saw(s: Seen) = update { m ->
        m.copy(seen = (listOf(s) + m.seen.filter { it.film.id != s.film.id }).take(400), episodes = if (s.episode != null) m.episodes + (s.episode.id to s.copy(film = Film(s.film.id, s.film.title))) else m.episodes, put = m.put - s.film.id)
    }
    /** What was begun and isn't over; of a series the next episode follows, so it stays */
    val going get() = mine.seen.filter { it.film.id !in mine.put && (it.at > 5 || it.episode != null) && !(it.done && it.episode == null) }
    fun putAway(id: String) = update { it.copy(put = it.put + id) }
    fun forget(id: String) = update { m -> m.copy(seen = m.seen.filter { it.film.id != id }, episodes = m.episodes.filterValues { it.film.id != id }) }

    // ---------- the home page of last time, for without internet ----------

    fun lastHome(): Home? = read<Home?>("home.json", null)
    fun keepHome(h: Home) { if (!Catalog.free) keep("home.json", h) }

    // ---------- downloads ----------
    fun downloads(): List<Saved> = read("downloads.json", emptyList())
    fun keepDownloads(l: List<Saved>) = keep("downloads.json", l)

    // ---------- the network ----------

    val onWifi: Boolean get() = ctx.getSystemService(ConnectivityManager::class.java).let { cm -> cm.getNetworkCapabilities(cm.activeNetwork)?.let { it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || it.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) } == true }
    val quality get() = if (onWifi) settings.wifi else settings.mobile
    var online by mutableStateOf(true); private set
    private fun reaches(c: NetworkCapabilities?) = c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    fun followNetwork() {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        online = reaches(cm.getNetworkCapabilities(cm.activeNetwork))
        fun say(on: Boolean) { scope.launch(Dispatchers.Main) { if (on) Downloads.again(); if (on == online) return@launch; online = on; if (on && Now.problem != null) Now.retry() } }
        runCatching { cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(n: android.net.Network, c: NetworkCapabilities) = say(reaches(c))
            override fun onLost(n: android.net.Network) = say(false)
        }) }
    }
}

// ---------- words in Indonesian ----------

/** Films the user turned down, and anything that feels like one of them. */
fun List<Film>.tasteFilter(): List<Film> {
    val m = Store.mine
    val bad = m.rates.filterValues { it == Rate.No }.keys + m.disliked.map { it.id }
    val badGenres = m.disliked.flatMap { it.genres }.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
    return filter { f -> f.id !in bad && (badGenres.isEmpty() || f.genres.none { it.trim().lowercase() in badGenres }) }
}
/** Only the films themselves that were turned down are left out. */
fun List<Film>.noDisliked(): List<Film> {
    val m = Store.mine
    val bad = m.disliked.map { it.id }.toSet() + m.rates.filterValues { it == Rate.No }.keys
    return filter { it.id !in bad }
}

fun clock(seconds: Double): String { val s = seconds.toLong().coerceAtLeast(0); return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60) }
fun bytes(n: Long): String = when { n <= 0 -> "0 MB"; n < 1_000_000 -> "<1 MB"; n < 1_000_000_000 -> "${n / 1_000_000} MB"; else -> "%.1f GB".format(n / 1e9) }
fun long(minutes: Int): String = if (minutes >= 60) "${minutes / 60}j" + (if (minutes % 60 > 0) " ${minutes % 60}m" else "") else "${minutes}m"
fun left(s: Seen): String { val m = ((s.length - s.at) / 60).toInt().coerceAtLeast(1); return "Sisa ${long(m)}" }
fun ageOf(n: Int) = if (n <= 0) "SU" else "$n+"
/** "S1:E2" */
fun mark(season: String, e: Episode) = (season.filter { it.isDigit() }.takeIf { it.isNotEmpty() && it.length < 3 }?.let { "S$it:" } ?: "") + "E${e.number}"
