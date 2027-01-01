package lumi.assistant.inti

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.*
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** What the app asks of Windows or Android */
interface Ground {
    val home: File
    val wire: Wire
    /** Locks with the key of this device or of your Windows account */
    fun lock(b: ByteArray): ByteArray
    fun unlock(b: ByteArray): ByteArray
    val shell: Shell?
    val starter: ((List<String>, Map<String, String>) -> ProcessBuilder)?
    val claude: ClaudeCode?
    val unpack: Unpack? get() = null
    /** Whether folders can be looked into at all: on a phone it needs your permission */
    val looks: Boolean get() = true
    /** "HP ini" or "PC ini" */
    val place: String get() = "perangkat ini"
    fun small(b: ByteArray): ByteArray? = null
    fun notify(id: String, title: String, text: String)
    fun open(url: String)
    /** Something is at work here: the device should let it finish */
    fun busy(what: String?)
    /** Where the cloud's program is fetched, and what it must be */
    val machine: Pair<String, String>
}

enum class Mode { Performance, Balance }
enum class Look { System, Dark, Light }
@Serializable data class Settings(val mode: Mode? = null, val look: Look = Look.Dark, val notify: Boolean = true, val awake: Boolean = true, val whenDry: String = "tunggu", val updateOnStart: Boolean = true, val folders: List<String> = emptyList())

/** Everything the app keeps: projects, providers, keys, teams. */
class Keeper(val ground: Ground) {
    val home = ground.home.apply { mkdirs() }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val net = Net(ground.wire); val brain = Brain(net)
    private inline fun <reified T> load(name: String, none: T): T { val f = File(home, name); return runCatching { JSON.decodeFromString<T>(f.readText()) }.getOrElse { if (f.exists()) runCatching { f.copyTo(File(home, "$name.rusak"), true) }; none } }
    private inline fun <reified T> store(name: String, v: T) = write(File(home, name), ALL.encodeToString(v).toByteArray())
    /** Never half: an interrupted one leaves the old */
    @Synchronized private fun write(f: File, b: ByteArray) { f.parentFile?.mkdirs(); val n = File(f.path + ".baru"); n.writeBytes(b); if (!n.renameTo(f)) { n.copyTo(f, true); n.delete() } }

    // ---------- settings, keys, providers ----------

    val settings = MutableStateFlow(load("pengaturan.json", Settings()))
    fun set(f: (Settings) -> Settings) { settings.update(f); store("pengaturan.json", settings.value) }

    private val keys = ConcurrentHashMap<String, String>(runCatching { File(home, "kunci.bin").takeIf { it.isFile }?.let { JSON.decodeFromString<Map<String, String>>(String(ground.unlock(it.readBytes()))) } }.onFailure { runCatching { File(home, "kunci.bin").copyTo(File(home, "kunci.bin.rusak"), true) } }.getOrNull().orEmpty())
    /** Grows with each change, so what shows it looks again */
    val turn = MutableStateFlow(0)
    fun key(n: String): String? = keys[n]?.ifEmpty { null }
    fun key(n: String, v: String?) { if (v.isNullOrBlank()) keys.remove(n) else keys[n] = v.trim(); write(File(home, "kunci.bin"), ground.lock(JSON.encodeToString(keys.toMap()).toByteArray())); turn.update { it + 1 } }
    fun keyNames(prefix: String) = keys.keys.filter { it.startsWith(prefix) }.map { it.removePrefix(prefix) }.sorted()
    fun own(): Collection<String> = keys.entries.filter { !it.key.startsWith("chatgpt") }.map { it.value }.flatMap { listOf(it) + it.lines().filter { l -> l.length > 20 } } + keys.entries.filter { it.key.startsWith("chatgpt") }.mapNotNull { runCatching { JSON.decodeFromString<Pass>(it.value) }.getOrNull() }.flatMap { listOf(it.access, it.refresh) }.filter { it.isNotEmpty() }

    /** Known ones and your own; which of them can be used is told by `ready` */
    val providers = MutableStateFlow(load("penyedia.json", emptyList<Provider>()).let { mine -> Kinds.known.map { k -> mine.firstOrNull { it.id == k.id }?.let { k.copy(models = it.models.ifEmpty { k.models }) } ?: k } + mine.filter { m -> Kinds.known.none { it.id == m.id } } })
    fun provider(id: String) = providers.value.firstOrNull { it.id == id }
    fun put(p: Provider) { providers.update { l -> if (l.any { it.id == p.id }) l.map { if (it.id == p.id) p else it } else l + p }; store("penyedia.json", providers.value) }
    fun drop(p: Provider) { providers.update { l -> l.filter { it.id != p.id } }; key(p.id, null); store("penyedia.json", providers.value) }
    fun model(p: String, m: Model) = provider(p)?.let { x -> put(x.copy(models = if (x.models.any { it.id == m.id }) x.models.map { if (it.id == m.id) m else it } else x.models + m)) }
    fun ready(p: Provider) = when (p.kind) { "claudecode" -> ground.claude != null; "chatgpt" -> key("chatgpt") != null; else -> key(p.id) != null || p.url.startsWith("http://") }
    /** Asks for the models; what you said about one yourself stays */
    suspend fun refresh(p: Provider): List<Model> { val k = pass(p); val l = withContext(Dispatchers.IO) { Kinds.models(net, p, k) }; val mine = p.models.filter { it.sure == "kamu" || it.sure == "uji" }; val all = l.map { m -> mine.firstOrNull { it.id == m.id } ?: m } + mine.filter { m -> l.none { it.id == m.id } }; put((provider(p.id) ?: p).copy(models = all)); return all }
    private val gate = kotlinx.coroutines.sync.Mutex()
    suspend fun pass(p: Provider): String? { if (p.kind != "chatgpt") return key(p.id); gate.lock(); try { val old = key("chatgpt")?.let { JSON.decodeFromString<Pass>(it) } ?: return null; val n = withContext(Dispatchers.IO) { ChatGpt(net).fresh(old) }; if (n != old) key("chatgpt", JSON.encodeToString(n)); return n.access } finally { gate.unlock() } }
    /** `name`: "chatgpt" for this device, "chatgpt:id" for one project in the cloud, which renews its own */
    suspend fun enterChatGpt(name: String = "chatgpt") { val old = key(name)?.let { runCatching { JSON.decodeFromString<Pass>(it) }.getOrNull() }; val p = apart { ChatGpt(net).enter(old, ground::open) }; key(name, JSON.encodeToString(p)); if (name == "chatgpt") provider("chatgpt")?.let { x -> runCatching { refresh(x) } } }
    val chatGptName get() = key("chatgpt")?.let { runCatching { JSON.decodeFromString<Pass>(it).name }.getOrNull() }

    fun hub() = Hub(net, key("github"))
    val web = Web(net) { key("cari-$it") }
    val plugins = Plugins(home, net) { key("github") }

    val templates = MutableStateFlow(load("template.json", emptyList<Template>()))
    fun keep(t: Template) { templates.update { l -> l.filter { it.id != t.id } + t }; store("template.json", templates.value) }
    fun forget(t: Template) { templates.update { l -> l.filter { it.id != t.id } }; store("template.json", templates.value) }

    // ---------- projects ----------

    private fun folder(id: String) = File(home, "proyek/$id")
    private val lives = ConcurrentHashMap<String, Live>()
    val projects = MutableStateFlow(File(home, "proyek").listFiles().orEmpty().mapNotNull { d -> runCatching { JSON.decodeFromString<Project>(File(d, "proyek.json").readText()) }.getOrNull() }.sortedByDescending { it.changed })
    /** Once removed it stays so, whatever still happens in there */
    private val gone: MutableSet<String> = ConcurrentHashMap.newKeySet()
    @Synchronized internal fun save(p: Project) { if (p.id in gone) return; write(File(folder(p.id), "proyek.json"), JSON.encodeToString(p).toByteArray()); projects.update { l -> (l.filter { it.id != p.id } + p).sortedByDescending { it.changed } } }
    fun live(id: String): Live? = lives[id] ?: projects.value.firstOrNull { it.id == id }?.let { p -> synchronized(lives) { lives.getOrPut(id) { if (p.place == "cloud") Afar(this, p, folder(id)) else Near(this, p, folder(id)) } } }
    /** A chat that isn't one yet: it's kept from its first message on */
    fun sketch(p: Project): Live { val n = p.copy(made = now(), changed = now(), seen = now()); return Near(this, n, folder(n.id)).also { lives[n.id] = it } }
    private val chat = File(home, "chat.json")
    /** The model you last chose for a chat */
    var lastChat: Pick? = runCatching { JSON.decodeFromString<Pick>(chat.readText()) }.getOrNull(); set(v) { field = v; if (v != null) write(chat, JSON.encodeToString(v).toByteArray()) }
    init { File(home, "proyek").listFiles().orEmpty().filter { it.isDirectory && !File(it, "proyek.json").exists() }.forEach { it.wipe() } }
    fun create(p: Project): Live { val n = p.copy(made = now(), changed = now(), seen = now()); folder(n.id).mkdirs(); save(n); return live(n.id)!! }
    fun remove(vararg ids: String) {
        synchronized(this) { gone += ids; projects.update { l -> l.filter { it.id !in ids } } }
        scope.launch(Dispatchers.IO) {
            ids.forEach { id -> lives.remove(id)?.end(); File(folder(id), "proyek.json").delete() }; work()
            val mine = keys.keys.filter { n -> ids.any { id -> n.startsWith("rahasia:$id:") || n == "proyek:$id" || n == "chatgpt:$id" } }; mine.forEach { key(it, null) }
            // what was still being written comes to its end first
            ids.forEach { folder(it).wipe() }; delay(2500); ids.forEach { folder(it).wipe() }
        }
    }
    /** The folders you opened, as long as they can be looked into */
    val peek: Peek? get() = settings.value.folders.map(::File).filter { it.isDirectory }.takeIf { it.isNotEmpty() && ground.looks }?.let { Peek(it, listOf(ground.home), ::own) }
    /** Goes on with what was cut off here, and looks after what runs in the cloud */
    fun wake() { projects.value.filter { it.busy || it.place == "cloud" && it.state == "siap" && it.msgs.isNotEmpty() }.forEach { p -> live(p.id)?.wake() } }
    val working get() = lives.values.filter { it is Near && it.now.busy }.map { it.now.title }
    internal fun tell(p: Project, title: String, text: String) { if (settings.value.notify) ground.notify(p.id, title, text) }
    internal fun work() = ground.busy(working.let { if (it.isEmpty()) null else if (it.size == 1) it[0] else "${it.size} proyek" })

    /** One small look for each cloud project, for when the app isn't open */
    suspend fun glance() { projects.value.filter { it.place == "cloud" && (it.busy || it.state == "siap" && it.msgs.isNotEmpty()) }.forEach { p -> runCatching { (live(p.id) as? Afar)?.look() } } }

    /** What stands in the way of starting this, or null */
    suspend fun trouble(p: Project): String? {
        for (m in p.team) {
            val x = provider(m.provider) ?: return "Pilih model untuk ${m.name}"
            if (m.model.isEmpty()) return "Pilih model untuk ${m.name}"
            if (p.place == "cloud") { if (x.kind !in Kinds.subscriptions && key(x.id) == null) return "Isi kunci ${x.name} dulu di Pengaturan"; if (x.url.contains("//localhost") || x.url.contains("//127.") || x.url.contains("//192.168.")) return "${x.name} ada di jaringan Anda, jadi tidak terjangkau dari cloud"
                if (x.kind == "chatgpt" && key("chatgpt:${p.id}") == null) return "chatgpt"; if (x.kind == "claudecode" && "CLAUDE_CODE_OAUTH_TOKEN" !in withContext(Dispatchers.IO) { hub().secrets(p.repo) }) return "claude" }
            else if (x.kind == "claudecode" && ground.claude == null) return "Langganan Claude di perangkat ini hanya bisa lewat mode Cloud. Pilih Cloud atau pakai Claude API"
            else if (!ready(x)) return if (x.kind == "chatgpt") "Masuk ke ChatGPT dulu di Pengaturan" else "Isi kunci ${x.name} dulu di Pengaturan"
        }
        if (p.place == "cloud" && p.repo.isEmpty()) return "Mode Cloud butuh repo GitHub"
        return null
    }

    companion object { private val ALL = Json(JSON) { encodeDefaults = true } }
}

/** A project that is open: the same to the screen, wherever it's worked on. */
abstract class Live(protected val k: Keeper, start: Project, protected val home: File) {
    abstract val state: StateFlow<Project>
    val now get() = state.value
    val id = start.id
    abstract fun tell(w: Word)
    fun say(text: String, to: String = "", files: List<Attach> = emptyList()) = tell(Word(newId(), "pesan", text, to, files = files, at = now()))
    fun tell(kind: String, text: String = "", ref: String = "") = tell(Word(newId(), kind, text, ref = ref, at = now()))
    /** Answers the message `id` once more, as it now is */
    fun again(m: Msg, text: String, files: List<Attach>, back: Boolean = false) = tell(Word(newId(), if (back) "ulang+" else "ulang", text, m.to, m.id, files, now()))
    fun pick(member: String, p: Provider, m: Model, effort: String) = tell("model", JSON.encodeToString(Pick(p.id, m.id, effort, m.title)), member)
    abstract fun wake()
    abstract fun end()
    fun attached(a: Attach): File = File(home, "lampiran/${a.id}")
    /** Makes sure it's here to be shown */
    open suspend fun fetch(a: Attach): File? = attached(a).takeIf { it.isFile }
    fun attach(name: String, mime: String, b: ByteArray): Attach { val a = Attach(newId(), name.replace(Regex("[\\\\/\\p{Cntrl}]"), "_").takeLast(90), mime, b.size.toLong()); attached(a).apply { parentFile.mkdirs(); writeBytes(b) }; return a }
    /** A file of any size, as it's read. `done`: how much of it is here already */
    fun attach(p: Picked, done: (Long) -> Unit = {}): Attach {
        val a = Attach(newId(), p.name.replace(Regex("[\\\\/\\p{Cntrl}]"), "_").takeLast(90), p.mime); val f = attached(a); f.parentFile.mkdirs(); val n = File(f.path + ".baru")
        fun room(more: Long) { val free = f.parentFile.usableSpace; if (free in 1 until more + Pack.SPARE) throw Trouble("Ruang penyimpanan tidak cukup untuk ${p.name}") }
        try { room(p.size.coerceAtLeast(0)); var sum = 0L
            p.open().use { i -> n.outputStream().use { o -> val b = ByteArray(256 * 1024); while (true) { if (Thread.interrupted()) throw InterruptedException(); val r = i.read(b); if (r < 0) break; o.write(b, 0, r); if ((sum + r) shr 24 != sum shr 24) room(0); sum += r; done(sum) } } }
            if (!n.renameTo(f)) { n.copyTo(f, true); n.delete() }; return a.copy(size = sum)
        } catch (e: Throwable) { n.delete(); throw e }
    }
    class Change(val path: String, val kind: String, val old: String, val new: String, val image: ByteArray? = null)
    /** What isn't on GitHub yet, or what changed since the point `from` */
    abstract suspend fun changes(from: Point? = null): List<Change>
    /** As last seen, so the page needn't begin empty */
    @Volatile var open: List<Change>? = null
    @Volatile var gone: List<Hub.Sent>? = null
    /** What has been sent to GitHub since this project began */
    suspend fun sent(): List<Hub.Sent> = if (now.repo.isEmpty()) emptyList() else withContext(Dispatchers.IO) { k.hub().sent(now.repo, now.branch, now.made) }.also { gone = it }
    private val pieces = ConcurrentHashMap<String, List<Hub.Piece>>()
    suspend fun sent(sha: String): List<Hub.Piece> = pieces[sha] ?: withContext(Dispatchers.IO) { k.hub().sent(now.repo, sha) }.also { pieces[sha] = it }
    abstract fun edit(f: (Project) -> Project)
    suspend fun settle(tag: String) { withContext(Dispatchers.IO) { k.hub().settle(now.repo, tag) }; edit { p -> p.copy(shipped = p.shipped.map { if (it.tag == tag) it.copy(trial = false) else it }) } }
    suspend fun pull(tag: String) { withContext(Dispatchers.IO) { k.hub().pull(now.repo, tag) }; edit { p -> p.copy(shipped = p.shipped.map { if (it.tag == tag) it.copy(pulled = true) else it }) } }
    protected fun change(path: String, a: ByteArray?, b: ByteArray?): Change { val kind = if (a == null) "baru" else if (b == null) "dihapus" else "diubah"
        val x = b ?: a ?: ByteArray(0); val pic = path.substringAfterLast('.').lowercase() in listOf("png", "jpg", "jpeg", "webp", "gif")
        return if (pic) Change(path, kind, "", "", b) else if (Space.binary(x)) Change(path, kind, "", "(bukan teks, ${x.size} byte)") else Change(path, kind, a?.let { String(Space.unix(it)) }.orEmpty().take(400_000), b?.let { String(Space.unix(it)) }.orEmpty().take(400_000)) }
    fun export(): String = now.let { p -> buildString {
        append("# ${p.title}\n\n"); if (p.repo.isNotEmpty()) append("Repo: https://github.com/${p.repo}\n\n"); if (p.team.size > 1) append("Tim: " + p.team.joinToString { "${it.name} (${it.model}${if (it.effort.isEmpty()) "" else ", ${it.effort}"})" } + "\n\n")
        p.msgs.filter { !it.kind.startsWith("alat") && it.text.isNotBlank() }.forEach { m -> append("## ${p.nameOf(m.from)}${if (m.to.isNotEmpty()) " → ${p.nameOf(m.to)}" else ""} · ${java.text.SimpleDateFormat("yyyy-MM-dd HH.mm").format(java.util.Date(m.at))}\n\n${m.text}\n\n"); m.files.forEach { append("Lampiran: ${it.name}\n\n") } }
        if (p.tasks.isNotEmpty()) append("## Papan tugas\n\n" + p.tasks.joinToString("\n") { "- [${if (it.state == "selesai") "x" else " "}] #${it.no} ${it.title} (${p.nameOf(it.member)}, ${it.state})" } + "\n")
    } }
}

/** Something chosen on the device, not read yet. `size` -1: it doesn't say */
class Picked(val name: String, val mime: String, val size: Long, val open: () -> java.io.InputStream)

/** Worked on right here */
class Near(k: Keeper, start: Project, home: File) : Live(k, start, home) {
    private val site = object : Site {
        override val net = k.net; override val brain = k.brain; override val web = k.web; override val plugins = k.plugins; override val hub get() = k.hub()
        override val shell = k.ground.shell; override val starter = k.ground.starter; override val claude = k.ground.claude; override val borrowed = false
        override val peek get() = k.peek; override val unpack = k.ground.unpack; override val place = k.ground.place; override fun small(b: ByteArray) = k.ground.small(b)
        override fun provider(id: String) = k.provider(id)
        override suspend fun key(p: Provider) = k.pass(p)
        override fun own() = k.own()
        override fun notify(title: String, text: String) = k.tell(crew.now, title, text)
        override suspend fun sent(dir: File, commit: String) { val s = shell; if (s != null && File(dir, ".git").isDirectory) runCatching { s.run("git fetch -q; git reset -q $commit", dir, 60) } }
    }
    val crew: Crew by lazy { Crew(site, start, home, k.scope) }
    override val state: StateFlow<Project> get() = crew.state
    private val saver = k.scope.launch(start = CoroutineStart.LAZY) { crew.state.collect { if (it.place != "tanya" || it.msgs.isNotEmpty()) { k.save(it); k.work() }; delay(600) } }
    init { saver.start() }
    private val setup = kotlinx.coroutines.sync.Mutex()
    /** The files first, the first time */
    private suspend fun prepared() { setup.lock(); try { if (now.repo.isNotEmpty() && now.base.isEmpty() && now.place != "tanya") { crew.edit { it.copy(note = "Mengambil proyek dari GitHub…") }; crew.fetch(); names().forEach { n -> k.key("rahasia:$id:$n")?.let { v -> withContext(Dispatchers.IO) { k.hub().secret(now.repo, n, v) } } }; crew.edit { it.copy(note = "") } } } finally { setup.unlock() } }
    private fun names() = k.keyNames("rahasia:$id:")
    override fun tell(w: Word) { if (w.kind == "henti" || w.kind == "model" || crew.active && w.files.isEmpty() && !w.kind.startsWith("ulang")) { crew.hear(w); return }; k.scope.launch { try { prepared(); crew.hear(w) } catch (e: CancellationException) { throw e } catch (e: Throwable) { crew.edit { p -> p.copy(state = "galat", note = whyNot(e), msgs = if (w.kind == "pesan") p.msgs + Msg(w.id + "x", "kamu", w.text, now(), files = w.files) + Msg(newId(), "sistem", whyNot(e), now(), kind = "galat") else p.msgs) } } } }
    @Synchronized override fun wake() { if (now.busy && !crew.active) crew.resume() }
    override fun end() { crew.stop(); saver.cancel() }
    override fun edit(f: (Project) -> Project) = crew.edit(f)
    override suspend fun changes(from: Point?): List<Change> = withContext(Dispatchers.IO) { val s = crew.space ?: return@withContext emptyList(); s.changes(from?.files ?: s.base).entries.take(300).map { (p, h) -> val was = (from?.files ?: s.base)[p]; change(p, was?.let { s.held(it) ?: if (now.repo.isEmpty()) ByteArray(0) else runCatching { k.hub().blob(now.repo, it) }.getOrDefault(ByteArray(0)) }, if (h == null) null else s.file(p).readBytes()) } }
}

/** Worked on by a machine of GitHub's; seen from here */
class Afar(k: Keeper, start: Project, home: File) : Live(k, start, home) {
    private val flow = MutableStateFlow(start); override val state: StateFlow<Project> = flow
    private val key = k.key("proyek:${start.id}") ?: b64(Locker.newKey()).also { k.key("proyek:${start.id}", it) }
    private val note = File(home, "awan.json")
    /** `words`: all that was said lately; `heard`: what arrived; `mine`: what this device did to releases itself */
    @Serializable private data class Kept(val words: List<Word> = emptyList(), val heard: List<String> = emptyList(), val seed: Project? = null, val ready: String = "", val files: Map<String, String> = emptyMap(), val mine: Map<String, String> = emptyMap(), val parts: Map<String, List<String>> = emptyMap(), val given: Map<String, Attach> = emptyMap())
    @Volatile private var kept = runCatching { JSON.decodeFromString<Kept>(note.readText()) }.getOrDefault(Kept())
    @Synchronized private fun keep(f: (Kept) -> Kept) { kept = f(kept); home.mkdirs(); note.writeText(JSON.encodeToString(kept)) }
    private val far get() = Far(k.hub(), Locker(unb64(key)), id, flow.value.repo, File(home, "awan")).also { it.forget() }
    private val one by lazy { far }
    private val gate = kotlinx.coroutines.sync.Mutex(); private var job: Job? = null; private var roused = 0L; private var sentAt = 0L
    /** The screen shows it: look more often */
    @Volatile var watched = false
    init { if (kept.seed == null) keep { it.copy(seed = start.copy(msgs = emptyList())) } }

    override fun edit(f: (Project) -> Project) { val was = flow.value; flow.update(f); val n = flow.value; val mine = n.shipped.filter { s -> was.shipped.any { it.tag == s.tag && it != s } }.associate { it.tag to if (it.pulled) "ditarik" else "stabil" }; if (mine.isNotEmpty()) keep { it.copy(mine = it.mine + mine) }; k.save(n) }
    override fun tell(w: Word) {
        keep { it.copy(words = (it.words + w).takeLast(300)) }
        if (w.kind == "pesan") edit { p -> p.copy(msgs = p.msgs + Msg(w.id, "kamu", w.text, now(), w.to, files = w.files), state = if (p.busy) p.state else "jalan", note = if (p.busy) "" else "Memanggil mesin cloud…", changed = now(), seen = now()) }
        else if (w.kind.startsWith("ulang")) edit { p -> p.copy(msgs = redone(p.msgs, w), state = "jalan", note = "Memanggil mesin cloud…", changed = now(), seen = now()) }
        else if (w.kind == "setuju" || w.kind == "lanjut") edit { it.copy(state = "jalan", note = "Memanggil mesin cloud…") }
        else if (w.kind == "jawab") edit { p -> p.copy(asks = p.asks.map { if (it.id == w.ref) it.copy(answer = if (w.text == "ya") 1 else 2) else it }) }
        else if (w.kind == "model") { keep { it.copy(seed = it.seed?.with(w)) }; edit { it.with(w) }; if (!flow.value.busy) return }
        else if (w.kind == "habis") edit { it.copy(whenDry = w.text) }
        else if (w.kind == "henti") edit { it.copy(note = "Menghentikan…") }
        k.scope.launch { send(); follow() }
    }
    private fun redone(l: List<Msg>, w: Word) = (l.indexOfFirst { it.id == w.ref }.let { if (it < 0) l else l.take(it) }) + Msg(w.id, "kamu", w.text, w.at, w.to, files = w.files)
    /** Sends a file piece by piece; what has arrived needn't go again. What was sent is found under these names */
    private fun upload(a: Attach, from: File) {
        if (a.id in kept.parts) return
        // the machine over there opens only ZIP by itself, so others are turned into one here
        val z = File(attached(a).path + ".zip"); if (Pack.looks(a.name) && a.mime != RAW) { z.parentFile.mkdirs(); runCatching { Pack.open(from, z, k.ground.unpack).close() } }
        val f = if (z.isFile) z else from; val size = f.length(); val half = a.id + "~"; val l = ArrayList(kept.parts[half].orEmpty()); val big = size > 2L * Far.PART
        f.inputStream().use { i ->
            var skip = l.size.toLong() * Far.PART; while (skip > 0) { val n = i.skip(skip); if (n <= 0) break; skip -= n }
            while (l.isEmpty() || l.size.toLong() * Far.PART < size) { if (big) edit { it.copy(note = "Mengirim ${a.name}… ${l.size * 100L * Far.PART / size}%") }; l += one.part(i.readUpTo(Far.PART)); keep { it.copy(parts = it.parts + (half to l.toList())) } }
        }
        keep { it.copy(parts = it.parts - half + (a.id to l.toList())) }; z.delete()
        if (big) edit { it.copy(note = if (it.state == "jalan" && it.msgs.none { m -> m.live }) "Memanggil mesin cloud…" else "") }
    }
    private fun names(id: String) = kept.parts[id].orEmpty().let { l -> if (l.size == 1) mapOf("f-$id" to l[0]) else l.withIndex().associate { (n, h) -> "f-$id.%04d".format(java.util.Locale.ROOT, n) to h } }
    /** `call`: a machine should come when none is there */
    private suspend fun send(call: Boolean = true, add: () -> Word? = { null }) {
        gate.lock()
        try { withContext(Dispatchers.IO) {
            add()?.let { w -> keep { it.copy(words = (it.words + w).takeLast(300)) } }
            if (call) prepare(); val seed = kept.seed!!; val files = kept.words.flatMap { it.files }.distinctBy { it.id }; files.forEach { a -> if (attached(a).isFile) upload(a, attached(a)) }
            val look = k.peek
            try { one.give(Parcel(seed, kept.words, k.providers.value.filter { p -> seed.team.any { it.provider == p.id } }, k.plugins.own().associate { it.name to (it.dir?.let { d -> File(d, "SKILL.md").readText() } ?: it.text) }, k.plugins.all.filter { it.on }, k.key("chatgpt:$id").orEmpty(), k.plugins.off.toList(), look?.roots?.map { it.path }.orEmpty(), k.ground.place.replace(" ini", " pengguna")), emptyMap(), files.flatMap { names(it.id).entries }.associate { it.key to it.value }) }
            // GitHub may have thrown away pieces that waited too long
            catch (e: Trouble) { if (e.code in listOf(404, 422)) keep { it.copy(parts = emptyMap()) }; throw e }
            sentAt = now(); if (call && (renew || !one.awake)) { renew = false; rouse() }
        }; if (flow.value.note.startsWith("Memanggil")) edit { it.copy(note = "Mesin cloud sedang disiapkan…") } }
        catch (e: CancellationException) { throw e } catch (e: Throwable) { if (call) edit { it.copy(state = "galat", note = whyNot(e)) } else throw e } finally { gate.unlock() }
    }
    /** When the machine last wanted to see something: it waits for the answer, so look often */
    @Volatile private var asked = 0L
    private val served: MutableSet<String> = ConcurrentHashMap.newKeySet()
    /** The machine would like to see something in the folders you opened. What may be shown is decided here */
    private suspend fun serve(w: Wish) {
        try {
            val g = k.peek?.give(w) ?: throw Trouble("Belum ada folder yang diizinkan di ${k.ground.place}"); val f = g.file
            if (f == null) { send(false) { Word(newId(), "beri", g.text, ref = w.id, at = now()) }; return }
            val mark = "${f.path}|${f.length()}|${f.lastModified()}|${w.op}"; val a = kept.given[mark]?.takeIf { it.id in kept.parts } ?: Attach(newId(), f.name, if (w.op == "ambil") RAW else "application/octet-stream", f.length())
            if (a.id !in kept.parts && f.length() > Far.PART) send(false) { Word(newId(), "beri", "", "sebentar", w.id, at = now()) }
            send(false) { upload(a, f); keep { it.copy(given = (it.given + (mark to a)).entries.toList().takeLast(60).associate { e -> e.key to e.value }) }; Word(newId(), "beri", "", ref = w.id, files = listOf(a), at = now()) }
        } catch (e: CancellationException) { throw e }
        catch (e: Trouble) { runCatching { send(false) { Word(newId(), "beri", e.say, "gagal", w.id, at = now()) } }.onFailure { served -= w.id } }
        catch (e: Throwable) { served -= w.id }
    }
    /** The workflow and the keys: only when something about them has changed */
    private fun prepare() {
        val (url, sha) = k.ground.machine; val w = Cloud.workflow(url, sha); val team = kept.seed!!.team.map { it.provider }.toSet()
        val ai = obj(*(team.mapNotNull { t -> k.key(t)?.let { t to it } } + listOf("cari-tavily", "cari-brave").mapNotNull { n -> k.key(n)?.let { n to it } }).filter { it.first != "chatgpt" }.toTypedArray())
        val all = mapOf("LUMI_KUNCI" to key, "LUMI_AI" to ai.toString(), "LUMI_GITHUB" to (k.key("github") ?: throw Trouble("Hubungkan GitHub dulu di Pengaturan"))) + k.keyNames("rahasia:$id:").associateWith { k.key("rahasia:$id:$it")!! }
        val mark = sha256((w + all).toByteArray()).hex(); if (kept.ready == mark) return
        edit { it.copy(note = "Menyiapkan repo…") }
        val fresh = Far.ready(k.hub(), flow.value.repo, w, all); keep { it.copy(ready = mark) }; if (fresh) { renew = runCatching { one.awake }.getOrDefault(false); if (renew) runCatching { one.rest() }; Thread.sleep(6000) }
    }
    /** An older machine was sent home, so another has to come even if that one is still on its way out */
    private var renew = false
    /** Only once everything it needs is in place: a machine called too early would be one of the version before */
    private suspend fun call(says: String? = null) { gate.lock(); try { withContext(Dispatchers.IO) { prepare(); if (renew || !one.awake) { if (says != null) edit { it.copy(note = says) }; renew = false; rouse() } } } finally { gate.unlock() } }
    private fun rouse() { roused = now(); var n = 0; while (true) try { one.rouse(); return } catch (e: Trouble) { if (e.code !in listOf(404, 422) || n++ > 9) throw e; Thread.sleep(5000) } }
    /** Null when nothing is new */
    suspend fun look(): Boolean = withContext(Dispatchers.IO) {
        val r = one.look() ?: return@withContext false
        val was = flow.value; keep { x -> x.copy(words = x.words.filter { it.kind != "beri" || it.id !in r.heard }, heard = r.heard, files = r.files, mine = x.mine.filter { (t, _) -> r.project.shipped.any { s -> s.tag == t } }) }
        r.project.wishes.forEach { w -> asked = now(); if (served.add(w.id) && kept.words.none { it.ref == w.id && it.to != "sebentar" }) k.scope.launch(Dispatchers.IO) { serve(w) } }
        val late = kept.words.filter { (it.kind == "pesan" || it.kind.startsWith("ulang")) && it.id !in r.heard }
        val msgs = late.fold(r.project.msgs) { l, w -> if (l.any { it.id == w.id }) l else if (w.kind == "pesan") l + Msg(w.id, "kamu", w.text, w.at, w.to, files = w.files) else redone(l, w) }
        val team = kept.words.filter { it.kind == "model" && it.id !in r.heard }.fold(r.project) { x, w -> x.with(w) }.team
        val p = r.project.copy(place = "cloud", team = team, title = was.title, seen = was.seen, note = if (late.isEmpty()) r.project.note else was.note, state = if (late.isEmpty()) r.project.state else "jalan", msgs = msgs, shipped = r.project.shipped.map { s -> when (kept.mine[s.tag]) { "stabil" -> s.copy(trial = false); "ditarik" -> s.copy(pulled = true); else -> s } })
        flow.value = p; k.save(p)
        if (p.state != was.state || p.shipped.size > was.shipped.size) when {
            p.shipped.size > was.shipped.size -> k.tell(p, p.title, "${p.shipped.last().tag} sudah dirilis di saluran coba")
            p.state == "selesai" && was.state in listOf("jalan", "kering", "tunggu") -> k.tell(p, p.title, p.msgs.lastOrNull { it.from == p.lead.id && it.text.isNotBlank() }?.text?.lineSequence()?.firstOrNull { it.isNotBlank() }?.take(140) ?: "Selesai")
            p.state == "rencana" -> k.tell(p, p.title, "Rencana siap untuk Anda periksa"); p.state == "tunggu" -> k.tell(p, p.title, "Butuh izin: ${p.asks.lastOrNull { it.answer == 0 }?.title.orEmpty()}")
            p.state == "kering" -> k.tell(p, p.title, p.dry.lastOrNull()?.why ?: "Jatah AI habis"); p.state == "galat" -> k.tell(p, p.title, "Berhenti: ${p.note}")
        }
        true
    }
    private val waiting get() = kept.words.any { it.id !in kept.heard && it.kind != "seen" && it.kind != "beri" && (it.kind != "model" || flow.value.busy) }
    @Synchronized private fun follow() {
        if (job?.isActive == true) return
        job = k.scope.launch {
            var bad = 0; var still = 0; var news = now()
            while (true) {
                val ok = runCatching { look() }.onFailure { if (it is CancellationException) throw it; bad++ }.onSuccess { bad = 0; if (it) { still = 0; news = now() } else still++ }.isSuccess
                val p = flow.value
                // said something, but no machine took it: call one again
                if (ok && waiting && sentAt > 0 && !gate.isLocked && now() - maxOf(sentAt, roused) > 40_000) runCatching { call() }
                // it says it's at work, but nothing has come for long: a machine can be gone without a word
                if (ok && p.state == "jalan" && !waiting && now() - maxOf(news, roused, sentAt) > 180 * Brain.PACE) { news = now(); if (!gate.isLocked) runCatching { call("Mesin cloud terputus. Disambung lagi…") } }
                if (!p.busy && !waiting && !watched) break
                delay(if (bad > 0) minOf(60_000, 5000L * bad) else if (now() - asked < 120_000) 3000 else if (!watched) 20_000 else if (still > 40) 12_000 else 3500)
            }
        }
    }
    override fun wake() { if (waiting && kept.words.isNotEmpty() && sentAt == 0L) k.scope.launch { send(); follow() } else follow() }
    override fun end() { job?.cancel(); k.scope.launch(Dispatchers.IO) { runCatching { val h = k.hub(); listOf(Cloud.into(id), Cloud.out(id)).forEach { b -> runCatching { h.ask("DELETE", "/repos/${flow.value.repo}/git/refs/heads/$b") } } } } }
    override suspend fun fetch(a: Attach): File? = attached(a).takeIf { it.isFile } ?: withContext(Dispatchers.IO) { runCatching { one.look() }; one.file(a)?.let { b -> attached(a).apply { parentFile.mkdirs(); writeBytes(b) } } }
    override suspend fun changes(from: Point?): List<Change> = withContext(Dispatchers.IO) {
        val p = flow.value; if (kept.files.isEmpty()) return@withContext emptyList(); val h = k.hub(); val base = from?.files ?: if (p.base.isEmpty()) return@withContext emptyList() else trunk?.takeIf { it.first == p.base }?.second ?: h.tree(p.repo, p.base).files.also { trunk = p.base to it }; val f = far; f.look(); val room = kotlinx.coroutines.sync.Semaphore(6)
        (kept.files.filter { (q, s) -> base[q] != s }.keys + base.keys.filter { it !in kept.files }).take(200).map { q -> async { room.acquire(); try { change(q, base[q]?.let(f::content), kept.files[q]?.let(f::content)) } finally { room.release() } } }.awaitAll()
    }
    /** The files at the last commit: they never change */
    @Volatile private var trunk: Pair<String, Map<String, String>>? = null
    private companion object { const val RAW = "application/x-asli" }
}
