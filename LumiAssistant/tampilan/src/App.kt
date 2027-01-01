package lumi.assistant.ui

import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import lumi.assistant.inti.*

/** Where the app can go. */
sealed interface Place {
    data class Work(val id: String) : Place
    data class New(val from: String = "") : Place
    data object Setup : Place
    data class Keys(val provider: String) : Place
    data object Teams : Place
    /** All chats there have been */
    data object Chats : Place
    /** Folders of this device the AI may read */
    data object Folders : Place
}

/** What the screens share. Outside of the window, so a turned phone or a changed look keeps your place. */
object App {
    lateinit var k: Keeper
    var settings by mutableStateOf(Settings()); private set
    /** The mode that suits this device, until you choose */
    var weak = false
    val fast get() = (settings.mode ?: if (weak) Mode.Performance else Mode.Balance) == Mode.Performance
    var loaded by mutableStateOf(false)
    var online by mutableStateOf(true)
    var projects by mutableStateOf<List<Project>>(emptyList()); private set
    var providers by mutableStateOf<List<Provider>>(emptyList()); private set
    var templates by mutableStateOf<List<Template>>(emptyList()); private set
    /** Changes with the keys */
    var turn by mutableIntStateOf(0); private set
    var tab by mutableIntStateOf(0)
    val places = mutableStateListOf<Place>()
    /** You don't want to hear about search keys, for now */
    var quietSearch by mutableStateOf(false)
    var said by mutableStateOf<String?>(null)
    /** What was typed and not sent, by project: never lost. Only a new chat ("baru") begins empty each time the app is opened */
    val drafts = mutableStateMapOf<String, String>()

    fun start(keeper: Keeper) {
        k = keeper; settings = k.settings.value; projects = k.projects.value; providers = k.providers.value; templates = k.templates.value
        runCatching { (parse(java.io.File(k.home, "draf.json").readText()) as? kotlinx.serialization.json.JsonObject)?.forEach { (a, b) -> if (a != "baru") drafts[a] = b.s.orEmpty() } }
        fun <T> on(f: kotlinx.coroutines.flow.Flow<T>, g: (T) -> Unit) = k.scope.launch(main) { f.collect(g) }
        on(k.settings) { settings = it }; on(k.projects) { projects = it }; on(k.providers) { providers = it }; on(k.templates) { templates = it }; on(k.turn) { turn = it }
        k.scope.launch { k.wake(); loaded = true }
        k.scope.launch(main) { snapshotFlow { drafts.toMap() }.collect { d -> delay(400); runCatching { java.io.File(k.home, "draf.json").writeText(obj(*d.filter { it.value.isNotBlank() && it.key != "baru" }.map { it.key to it.value }.toTypedArray()).toString()) } } }
    }
    fun go(p: Place) { if (places.lastOrNull() != p) places += p }
    private var blank: Live? = null
    /** The chat that waits for its first words */
    fun chat(): Live = blank ?: k.sketch(Project(newId(), "Chat baru", "tanya", team = listOf(k.lastChat?.takeIf { x -> k.provider(x.provider)?.let(k::ready) == true }?.let { Member("m", it.name.ifEmpty { it.model }, "", it.provider, it.model, it.effort, "", true) } ?: talker()))).also { blank = it }
    fun talker(): Member = (projects.firstOrNull { it.place == "tanya" }?.lead?.takeIf { x -> k.provider(x.provider)?.let(k::ready) == true } ?: firstModel()?.let { (p, m) -> Member("m", m.title, "", p.id, m.id) } ?: Member("m", "AI")).copy(id = "m", lead = true, md = "")
    fun begun() { blank = null }
    /** Folders you were asked about and didn't want opened */
    val declined = HashSet<String>()
    /** Opens a folder to the AI, to read only; what lies within it already needs no line of its own */
    fun open(folder: String) = k.set { s -> s.copy(folders = (s.folders.filter { it != folder && !it.startsWith(folder.trimEnd('/', '\\') + java.io.File.separator) } + folder)) }
    /** What was sent last, and when */
    val sent = arrayOf<Any>("", 0L)
    fun back() { places.removeLastOrNull() }
    fun open(i: Int) { places.clear(); tab = i; top++ }
    /** Counts up when a page should begin at its top */
    var top by mutableIntStateOf(0)
    fun fresh() { places.clear(); tab = 0; top++; empty() }
    /** Opened again: what was begun in a new chat and not sent is gone */
    fun empty() { drafts.remove("baru"); blank = null; renewed++ }
    var renewed by mutableIntStateOf(0); private set
    fun say(s: String) { said = s }
    fun act(f: suspend () -> Unit) { k.scope.launch(main) { try { f() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { say(whyNot(e)) } } }
    fun model(p: String, m: String): Pair<Provider, Model>? = providers.firstOrNull { it.id == p }?.let { x -> x to (x.models.firstOrNull { it.id == m } ?: Kinds.guess(m, p)) }
}

fun ago(t: Long): String { val d = (now() - t) / 60_000; return when { d < 1 -> "baru saja"; d < 60 -> "$d menit lalu"; d < 24 * 60 -> "${d / 60} jam lalu"; d < 48 * 60 -> "kemarin"; else -> java.text.SimpleDateFormat("d MMM", java.util.Locale.forLanguageTag("id")).format(java.util.Date(t)) } }
fun stateOf(p: Project): String = when (p.state) { "jalan" -> p.note.ifEmpty { "Sedang dikerjakan" }; "tunggu" -> "Butuh izin Anda"; "rencana" -> "Rencana menunggu Anda"; "kering" -> "Menunggu jatah AI" + (p.dry.mapNotNull { it.until.takeIf { t -> t > now() } }.minOrNull()?.let { ", sekitar ${Crew.clock(it)}" } ?: ""); "selesai" -> "Selesai"; "henti" -> "Dihentikan"; "galat" -> "Berhenti karena galat"; else -> p.note.ifEmpty { "Belum dimulai" } }
fun effortName(e: String) = when (e) { "" -> "Bawaan"; "minimal" -> "Minimal"; "low" -> "Low"; "medium" -> "Medium"; "high" -> "High"; "xhigh" -> "Extra high"; "max" -> "Max"; else -> e.replaceFirstChar { it.uppercase() } }
fun count(n: Long) = when { n >= 1_000_000 -> "%.1f jt".format(n / 1e6); n >= 1000 -> "%.1f rb".format(n / 1e3); else -> "$n" }.replace('.', ',')
