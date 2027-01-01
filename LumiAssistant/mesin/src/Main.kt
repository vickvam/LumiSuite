package lumi.assistant.mesin

import kotlinx.coroutines.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.*
import lumi.assistant.inti.*
import java.io.File
import kotlin.system.exitProcess

/** The program that works on a project on a machine of GitHub's. What happens in the project is never written to the log: that may be public. */
private val HOME = File(System.getenv("LUMI_HOME") ?: (System.getProperty("user.home") + "/lumi"))
private val PLACE = File(System.getenv("LUMI_TEMPAT") ?: "/home/kerja")
/** The tests run everything as one user */
private val alone = System.getenv("LUMI_HOME") != null
private val began = now()
private fun note(s: String) = println("[${(now() - began) / 1000} dtk] $s")
/** GitHub ends a job after six hours; before that, the next one takes over */
private val SHIFT = (System.getenv("LUMI_GILIR")?.toLong() ?: (320 * 60)) * 1000

private class Git(private val dir: File, private val remote: String, token: String) {
    private val env = if (remote.startsWith("https://")) mapOf("GIT_CONFIG_COUNT" to "1", "GIT_CONFIG_KEY_0" to "http.https://github.com/.extraheader", "GIT_CONFIG_VALUE_0" to "Authorization: Basic " + b64("x-access-token:$token".toByteArray())) else emptyMap()
    fun run(vararg a: String, at: File = dir, must: Boolean = true): String {
        val p = ProcessBuilder(listOf("git", *a)).directory(at).redirectErrorStream(true).apply { environment().putAll(env + mapOf("GIT_TERMINAL_PROMPT" to "0")) }.start(); p.outputStream.close()
        val o = p.inputStream.readBytes().toString(Charsets.UTF_8); val c = p.waitFor()
        if (c != 0 && must) throw Trouble("git ${a.first()}: ${o.trim().takeLast(300)}"); return if (c == 0) o.trim() else ""
    }
    fun open() { dir.mkdirs(); run("init", "-q"); run("config", "user.name", "LumiAssistant"); run("config", "user.email", "lumiassistant@users.noreply.github.com"); run("config", "gc.auto", "0"); run("remote", "add", "o", remote) }
    fun head(branch: String) = run("ls-remote", "o", "refs/heads/$branch", must = false).substringBefore('\t').ifEmpty { null }
    /** The files of a branch, as they are there */
    fun get(branch: String, name: String): ByteArray? { val p = ProcessBuilder("git", "cat-file", "blob", "refs/ambil/$branch:$name").directory(dir).start(); p.outputStream.close(); val b = p.inputStream.readBytes(); return if (p.waitFor() == 0) b else null }
    fun fetch(branch: String): List<String>? { if (head(branch) == null) return null; run("fetch", "-q", "--depth", "1", "o", "+refs/heads/$branch:refs/ambil/$branch"); return run("ls-tree", "--name-only", "refs/ambil/$branch").lines().filter { it.isNotEmpty() } }
}

private class CloudSite(override val hub: Hub, @Volatile var parcel: Parcel, private var ai: Map<String, String>, private val token: String, private val pass: File, private val git: Git) : Site {
    override val net = Net(JvmWire); override val brain = Brain(net); override val web = Web(net) { ai["cari-$it"] }
    override val plugins = Plugins(File(PLACE, "plugin"), net) { token }
    override val borrowed = true
    private fun user(who: String, cmd: List<String>) = if (alone) cmd else listOf("sudo", "-n", "-H", "-u", who, "--") + cmd
    private val android = System.getenv("ANDROID_HOME").orEmpty()
    private val pass0 = buildMap { for (k in listOf("PATH", "ANDROID_HOME", "ANDROID_SDK_ROOT", "JAVA_HOME", "JAVA_HOME_17_X64", "JAVA_HOME_21_X64", "LANG", "GRADLE_HOME", "CHROME_BIN")) System.getenv(k)?.let { put(k, it) }; put("CI", "true"); put("GIT_CONFIG_COUNT", "1"); put("GIT_CONFIG_KEY_0", "safe.directory"); put("GIT_CONFIG_VALUE_0", "*") }
    private val shield = listOf("env", "-i", "HOME=" + (if (alone) PLACE.path else "/home/kerja"), "TERM=dumb") + pass0.map { "${it.key}=${it.value}" }
    override val shell = Shell("Ubuntu (bash), mesin GitHub dengan Java, Node, Python, dan Android SDK; tanpa sudo dan Docker") { c -> user("kerja", shield + listOf("bash", "-c", "umask 002; $c")) }
    override val starter = { c: List<String>, e: Map<String, String> -> ProcessBuilder(user("kerja", shield + e.map { "${it.key}=${it.value}" } + c)).directory(PLACE) }
    private val hasClaude = alone || File("/home/claude/.masuk").let { runCatching { ProcessBuilder("sudo", "-n", "test", "-f", it.path).start().waitFor() == 0 }.getOrDefault(false) }
    override val claude = if (!hasClaude) null else ClaudeCode(File(if (alone) HOME.path else "/tmp/lumi")) { c -> ProcessBuilder(if (alone) c else listOf("sudo", "-n", "-H", "-u", "claude", "--", "bash", "-c", ". ~/.masuk; export DISABLE_AUTOUPDATER=1 MCP_TOOL_TIMEOUT=14400000 MCP_TIMEOUT=60000; exec \"$0\" \"$@\"") + c) }
    override fun provider(id: String) = parcel.providers.firstOrNull { it.id == id }
    private var chatgpt: Pass? = (if (pass.isFile) pass.readText() else parcel.chatgpt).takeIf { it.isNotEmpty() }?.let { JSON.decodeFromString(it) }
    /** Chosen while this machine was at work, and it has no key for it: the next one will */
    fun lacks(t: List<Member>) = t.any { m -> val p = provider(m.provider) ?: return@any true; when (p.kind) { "claudecode" -> claude == null; "chatgpt" -> chatgpt == null; else -> ai[p.id].isNullOrBlank() && !p.url.startsWith("http://") } }
    private val gate = kotlinx.coroutines.sync.Mutex()
    override suspend fun key(p: Provider): String? {
        if (p.kind != "chatgpt") return ai[p.id]
        gate.lock(); try { val old = chatgpt ?: throw Trouble("ChatGPT belum masuk untuk cloud"); val n = withContext(Dispatchers.IO) { ChatGpt(net).fresh(old) }; if (n != old) { chatgpt = n; pass.writeText(JSON.encodeToString(n)) }; return n.access } finally { gate.unlock() }
    }
    override fun own() = ai.values + token + listOfNotNull(chatgpt?.access, chatgpt?.refresh)
    override val away get() = parcel.folders; override val place get() = parcel.place.ifEmpty { "perangkat pengguna" }
    override fun notify(title: String, text: String) {}
    override suspend fun sent(dir: File, commit: String) { withContext(Dispatchers.IO) { if (File(dir, ".git").isDirectory) { git.run("-c", "safe.directory=*", "fetch", "-q", "o", commit, at = dir, must = false); git.run("-c", "safe.directory=*", "reset", "-q", commit, at = dir, must = false) } } }
}

fun main(args: Array<String>) {
    val repo = args[0]; val secrets = File(HOME, "masuk.json"); val s = parse(secrets.readText()); secrets.delete()
    val key = s["KUNCI"].s.orEmpty(); val token = s["GITHUB"].s.orEmpty(); val ai = (parse(s["AI"].s.orEmpty()) as? JsonObject)?.mapValues { it.value.s.orEmpty() }.orEmpty()
    if (key.isEmpty() || token.isEmpty()) { note("Kunci proyek belum terpasang di Secrets repo ini. Jalankan lagi dari aplikasi LumiAssistant."); exitProcess(1) }
    val hub = Hub(Net(JvmWire), token); val waits = runCatching { parse(hub.find("/repos/$repo/actions/variables/${Cloud.WAITS}")["value"].s.orEmpty()) as? JsonObject }.getOrNull().orEmpty().mapValues { it.value.n ?: 0 }
    val due = waits.filterValues { it <= now() }.keys
    val id = args.getOrNull(1)?.filter { it.isLetterOrDigit() }?.ifEmpty { null } ?: due.firstOrNull() ?: run { note("Belum ada yang perlu dilanjutkan"); exitProcess(0) }
    val code = try { runBlocking { Work(repo, id, Locker(unb64(key)), token, ai, hub).run() } } catch (e: Throwable) { note("Berhenti: ${if (e is Trouble) e.say else e::class.java.simpleName + " " + e.stackTrace.firstOrNull { "lumi" in it.className }}"); 1 }
    exitProcess(code)
}

private class Work(private val repo: String, private val id: String, private val locker: Locker, private val token: String, private val ai: Map<String, String>, private val hub: Hub) {
    private val remote = System.getenv("LUMI_GIT") ?: "https://github.com/$repo.git"
    private val inn = Git(File(HOME, "masuk"), remote, token); private val out = Git(File(HOME, "keluar"), remote, token)
    private val home = File(HOME, "proyek"); private val folder = File(PLACE, "kerjaan/proyek"); private val pass = File(HOME, "chatgpt.json")
    private val heard = LinkedHashSet<String>(); private var seen: String? = null

    private fun wait(at: Long?) = runCatching { val o = (parse(hub.find("/repos/$repo/actions/variables/${Cloud.WAITS}")["value"].s.orEmpty()) as? JsonObject).orEmpty().toMutableMap(); if (at == null) o.remove(id) else o[id] = JsonPrimitive(at); hub.note(repo, Cloud.WAITS, if (o.isEmpty()) null else JsonObject(o).toString()) }.onFailure { note("Penanda tunggu: ${whyNot(it)}") }

    /** What came from the device: it has that already */
    private val given: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    /** Puts the pieces of a file together again */
    private fun whole(f: File, parts: List<String>, get: (String) -> ByteArray?) { if (f.exists()) return; f.parentFile.mkdirs(); val t = File(f.path + ".baru"); t.outputStream().use { o -> parts.sorted().forEach { p -> o.write(locker.open(get(p) ?: throw Trouble("Sebagian file belum sampai"))) } }; t.renameTo(f) }
    private fun parcel(): Parcel? {
        val h = inn.head(Cloud.into(id)); if (h == null || h == seen) return null
        val names = inn.fetch(Cloud.into(id)) ?: return null; seen = h
        File(home, "lampiran").mkdirs()
        names.filter { it.startsWith("f-") }.groupBy { it.drop(2).substringBefore('.') }.forEach { (n, l) -> given += n; whole(File(home, "lampiran/$n"), l) { inn.get(Cloud.into(id), it) } }
        return JSON.decodeFromString(String(locker.open(inn.get(Cloud.into(id), "paket.bin") ?: return null)))
    }
    suspend fun run(): Int = coroutineScope {
        inn.open(); out.open(); home.mkdirs()
        val p = parcel() ?: throw Trouble("Proyek ini tidak ditemukan di repo")
        // where the last machine stopped
        val names = out.fetch(Cloud.out(id)); fun was(n: String) = out.get(Cloud.out(id), n)?.let(locker::open)
        val last = names?.let { was("laporan.bin")?.let { JSON.decodeFromString<Report>(String(it)) } }
        last?.heard?.let(heard::addAll)
        names?.filter { it.startsWith("f-") }?.groupBy { it.drop(2).substringBefore('.') }?.forEach { (n, l) -> whole(File(home, "lampiran/$n"), l) { out.get(Cloud.out(id), it) } }
        was("ingatan.bin")?.takeIf { names != null }?.let { File(home, "ingatan.json").writeBytes(it) }
        if (names != null && p.chatgpt.isEmpty().not()) was("chatgpt.bin")?.let { val k = JSON.decodeFromString<Pass>(String(it)); if (k.host == JSON.decodeFromString<Pass>(p.chatgpt).host) pass.writeBytes(JSON.encodeToString(k).toByteArray()) }
        val site = CloudSite(hub, p, ai, token, pass, inn)
        site.plugins.off(p.off); p.skills.forEach { (n, t) -> runCatching { site.plugins.write(n, t) } }; p.plugins.filter { it.on }.forEach { x -> runCatching { site.plugins.again(x) }.onFailure { note("Satu plugin tidak bisa dipasang") } }

        val start = (last?.project ?: p.project).copy(folder = folder.path)
        val branch = start.branch; val head = hub.head(repo, branch) ?: throw Trouble("Cabang $branch tidak ada")
        val at = start.base.ifEmpty { head }
        folder.parentFile.mkdirs(); inn.run("clone", "-q", "--depth", "60", "--branch", branch, remote, folder.path, at = folder.parentFile)
        if (at != head) { inn.run("-c", "safe.directory=*", "fetch", "-q", "--depth", "60", remote, at, at = folder, must = false); inn.run("-c", "safe.directory=*", "checkout", "-q", at, "--", ".", at = folder, must = false) }
        inn.run("-c", "safe.directory=*", "remote", "add", "o", remote, at = folder, must = false)
        val crew = Crew(site, start, home, this, File(PLACE, "kerjaan/tugas"))
        val tree = hub.tree(repo, at); crew.begin(tree.files, tree.runs, at)
        val space = crew.space!!
        // what wasn't sent yet
        if (last != null) { names!!.filter { it.startsWith("i-") }.groupBy { it.drop(2).substringBefore('.') }.forEach { (h, l) -> whole(space.kept(h), l) { out.get(Cloud.out(id), it) } }; space.back(last.files) { sha -> hub.blob(repo, sha) } }
        note("Proyek siap, ${space.files().size} file"); wait(now() + 25 * 60_000)

        var shown: Project? = null; var sentAt = 0L; val kept = HashMap<String, String>(); val pieces = HashMap<String, List<String>>()
        fun send() {
            val now = crew.now; crew.keep(); val base = space.base.values.toHashSet(); val d = File(HOME, "keluar"); val alive = HashSet<String>()
            fun put(n: String, b: ByteArray) { alive += n; val h = Space.gitSha(b); if (kept[n] != h) { File(d, n).writeBytes(locker.close(b)); kept[n] = h } }
            // its name says what's in it, so it's written once; GitHub takes no piece over 100 MB
            fun once(n: String, f: File) { if (!f.isFile || f.length() > 1_800_000_000) return
                alive += pieces.getOrPut(n) { val l = ArrayList<String>(); f.inputStream().use { i -> do { val b = i.readUpTo(40_000_000); val x = if (f.length() < 40_000_000) n else "$n.%04d".format(java.util.Locale.ROOT, l.size); File(d, x).writeBytes(locker.close(b)); l += x } while (b.size == 40_000_000) }; l } }
            val here = space.snap(); put("laporan.bin", JSON.encodeToString(Report(now.copy(folder = ""), heard.toList().takeLast(400), now(), here)).toByteArray())
            File(home, "ingatan.json").takeIf { it.isFile }?.let { put("ingatan.bin", it.readBytes()) }; if (pass.isFile) put("chatgpt.bin", pass.readBytes())
            // contents that GitHub doesn't have: of now, and of the points to go back to
            (here.values + now.points.flatMap { it.files.values }).toSet().filter { it !in base }.forEach { h -> once("i-$h", space.kept(h)) }
            now.msgs.flatMap { it.files }.plus(now.shots).filter { it.id !in given }.forEach { a -> once("f-${a.id}", File(home, "lampiran/${a.id}")) }
            d.listFiles()?.filter { it.isFile && it.name !in alive }?.forEach { f -> f.delete(); kept.remove(f.name); }; pieces.values.removeAll { l -> l.none { it in alive } }
            out.run("add", "-A"); out.run("commit", "-q", "--allow-empty", "--amend", "-m", "LumiAssistant", must = false).also { if (out.run("rev-parse", "-q", "--verify", "HEAD", must = false).isEmpty()) out.run("commit", "-q", "--allow-empty", "-m", "LumiAssistant") }
            out.run("push", "-q", "-f", "o", "HEAD:refs/heads/${Cloud.out(id)}"); shown = now; sentAt = now()
        }
        p.words.filter { heard.add(it.id) }.forEach(crew::hear)
        if (last != null && crew.now.state in listOf("jalan", "tunggu", "kering")) crew.resume()
        else if (last == null && !crew.active && crew.now.msgs.isEmpty()) note("Belum ada pesan")
        var quiet = now(); var look = 0L; var beat = now(); val linger = if (alone) 6_000L else 150_000L
        val poor = site.lacks(start.team)
        while (true) {
            delay(400)
            if (now() - look > (if (alone) 700 else 5000)) { look = now(); runCatching { withContext(Dispatchers.IO) { parcel() } }.onFailure { note("Pesan baru belum terbaca: ${whyNot(it)}") }.getOrNull()?.also { site.parcel = it }?.words?.filter { heard.add(it.id) }?.forEach(crew::hear) }
            val n = crew.now; val calm = !crew.active; if (!calm) quiet = now()
            if (now() - beat > 15 * 60_000) { beat = now(); wait(now() + 25 * 60_000) }
            // an answer that's being written isn't worth sending for each word
            val urgent = shown == null || n.state != shown!!.state || n.asks != shown!!.asks || n.wishes != shown!!.wishes || n.msgs.size != shown!!.msgs.size
            if (n !== shown && now() - sentAt > (if (alone) 300 else if (urgent) 4000 else 9000)) runCatching { withContext(Dispatchers.IO) { send() } }.onFailure { note("Kemajuan belum terkirim: ${whyNot(it)}") }
            val dry = n.dry.mapNotNull { it.until.takeIf { t -> t > now() } }.minOrNull()
            val nap = when { n.state == "kering" && now() - began > 60_000 && (dry == null || dry - now() > 12 * 60_000) -> dry ?: (now() + 55 * 60_000)
                n.state == "tunggu" && n.asks.lastOrNull { it.answer == 0 } != null && now() - (n.msgs.lastOrNull()?.at ?: 0) > 25 * 60_000 -> Long.MAX_VALUE / 4
                else -> null }
            val over = now() - began > SHIFT || !poor && site.lacks(n.team)
            if (nap != null || over || calm && now() - quiet > linger) {
                if (!calm) crew.stop(quiet = true); delay(300); withContext(Dispatchers.IO) { send() }
                if (over && !calm) { wait(now()); hub.dispatch(repo, Cloud.FILE, hub.repo(repo).branch, obj("proyek" to id)); note("Disambung di mesin berikutnya") } else { wait(nap?.takeIf { it < Long.MAX_VALUE / 8 }); note(if (nap != null) "Menunggu di luar mesin" else "Selesai") }
                break
            }
        }
        coroutineContext.cancelChildren(); 0
    }
}
