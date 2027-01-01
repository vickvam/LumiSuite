package lumi.assistant.inti

/** Nothing secret goes to GitHub, whoever wrote it. */
object Guard {
    class Leak(val path: String, val line: Int, val what: String)
    private val SIGNS = listOf(
        "token GitHub" to Regex("\\b(?:gh[pousr]_[A-Za-z0-9]{36,}|github_pat_[A-Za-z0-9_]{50,})"),
        "kunci Claude" to Regex("\\bsk-ant-[A-Za-z0-9_-]{20,}"),
        "kunci API" to Regex("\\bsk-(?!ant-)(?:proj-|or-v1-|svcacct-)?[A-Za-z0-9_-]{24,}"),
        "kunci Google" to Regex("\\bAIza[0-9A-Za-z_-]{35}\\b"), "kunci AWS" to Regex("\\b(?:AKIA|ASIA)[0-9A-Z]{16}\\b"), "token Slack" to Regex("\\bxox[baprs]-[A-Za-z0-9-]{12,}"), "kunci Groq" to Regex("\\bgsk_[A-Za-z0-9]{40,}"), "kunci xAI" to Regex("\\bxai-[A-Za-z0-9]{40,}"), "token npm" to Regex("\\bnpm_[A-Za-z0-9]{36}\\b"),
        "kunci pribadi" to Regex("-----BEGIN (?:[A-Z]+ )*PRIVATE KEY-----"),
        "kata sandi" to Regex("(?i)\\b(?:storePassword|keyPassword|store_password|key_password|password|passwd|kata_sandi|secret_key|api_key|apikey|client_secret)\\b[\"']?\\s*[=:]\\s*[\"'](?!\\$|<|\\{|%)[^\"'\\s]{8,}[\"']"),
    )
    private val FILES = Regex("(?i)(?:^|/)(?:[^/]*\\.(?:jks|keystore|p12|pfx|pem|ppk|mobileprovision)|\\.env(?:\\.(?!example|sample|template)[^/]*)?|id_(?:rsa|ed25519|ecdsa)|\\.npmrc|\\.netrc|credentials\\.json|service-account[^/]*\\.json|keystore\\.properties)$")
    private val FAKE = Regex("(?i)example|contoh|placeholder|your[-_ ]|xxxx|changeme|dummy|\\*\\*\\*|test[-_]?(?:key|password|token)|1234567")

    fun secret(path: String) = FILES.containsMatchIn(path)
    /** `own`: the keys this app keeps, looked for as they are */
    fun look(path: String, b: ByteArray, own: Collection<String>): List<Leak> {
        if (FILES.containsMatchIn(path)) return listOf(Leak(path, 0, "file rahasia"))
        val t = String(b.let { if (it.size > 3_000_000) it.copyOf(3_000_000) else it }, Charsets.ISO_8859_1)
        val out = ArrayList<Leak>()
        own.filter { it.length >= 12 }.forEach { k -> val i = t.indexOf(k); if (i >= 0) out += Leak(path, t.substring(0, i).count { it == '\n' } + 1, "kunci yang Anda simpan di aplikasi") }
        if (Space.binary(b)) return out
        t.split('\n').forEachIndexed { n, l -> if (l.length < 4000) SIGNS.forEach { (what, r) -> r.find(l)?.let { if (what == "kunci pribadi" || !FAKE.containsMatchIn(it.value)) out += Leak(path, n + 1, what) } } }
        return out.distinctBy { it.line }
    }
    /** For whatever is shown or sent on: the kept keys are blacked out */
    fun hide(s: String, own: Collection<String>): String { var t = s; own.forEach { if (it.length >= 8) t = t.replace(it, "•••") }; return t }

    private val HARD = listOf(
        Regex("(?i)\\bgit\\s+push\\b[^|;&]*(?:--force|-f\\b|--mirror|--delete|\\s\\+)") to "menimpa riwayat Git di GitHub",
        Regex("(?i)\\bgh\\s+(?:repo\\s+(?:delete|edit|archive|rename)|release\\s+delete|secret|auth|api\\b[^|;&]*(?:-X|--method)\\s*(?:DELETE|PUT|PATCH))") to "mengubah atau menghapus di GitHub",
        Regex("(?i)\\bgit\\s+(?:reset\\s+--hard|clean\\s+-\\w*[fdx]|filter-branch)") to "membuang perubahan yang belum disimpan",
        Regex("(?i)(?:^|[\\s;&|])(?:shutdown|reboot|format(?:\\.com)?\\s+[a-z]:|mkfs|diskpart|bcdedit|reg(?:\\.exe)?\\s+(?:delete|add)|Set-ItemProperty|Remove-ItemProperty|sc(?:\\.exe)?\\s+(?:delete|config)|schtasks|Set-ExecutionPolicy|takeown|icacls|cipher\\s+/w|vssadmin)\\b") to "mengubah sistem",
        Regex("(?i)\\b(?:curl|wget|iwr|irm|Invoke-WebRequest|Invoke-RestMethod)\\b[^;&]*\\|\\s*(?:sudo\\s+)?(?:ba|z|da)?(?:sh|iex|Invoke-Expression|python3?|node)\\b|\\b(?:iex|Invoke-Expression)\\b") to "menjalankan sesuatu langsung dari internet",
        Regex("(?i)\\b(?:sudo|runas)\\b|-Verb\\s+RunAs") to "berjalan sebagai administrator",
        Regex("(?i)-EncodedCommand|-enc\\b|\\bFromBase64String\\b") to "menjalankan perintah yang disamarkan",
        Regex("(?i)\\b(?:npm|pnpm|yarn)\\s+publish\\b|\\btwine\\s+upload\\b|\\bcargo\\s+publish\\b") to "menerbitkan ke publik",
        Regex("(?i)(?:\\.ssh|\\.aws|\\.gnupg|Login Data|\\.claude[/\\\\]\\.credentials|Credentials[/\\\\])") to "membuka tempat kunci dan kata sandi",
    )
    private val WIPE = Regex("(?i)(?:^|[\\s;&|(])(?:rm|del|erase|rd|rmdir|Remove-Item|ri|unlink|mv|move|Move-Item)\\s+([^;&|\\n]*)")
    private val WORD = Regex("\"([^\"]*)\"|'([^']*)'|(\\S+)")
    /** Why this command shouldn't run without you, or null. It's a help, not a wall: a command can hide what it does. */
    fun risk(cmd: String, dir: java.io.File): String? {
        HARD.firstOrNull { it.first.containsMatchIn(cmd) }?.let { return it.second }
        val root = dir.canonicalPath
        for (m in WIPE.findAll(cmd)) for (w in WORD.findAll(m.groupValues[1])) {
            val p = w.groupValues.drop(1).first { it.isNotEmpty() || w.value.length == 2 }
            if (p.startsWith("-") || Regex("/[a-zA-Z]").matches(p) && Space.isWindows) continue
            if (p.contains('$') || p.contains('%') || p.startsWith("~")) return "menghapus atau memindahkan $p"
            if (!Space.isWindows && Regex("[A-Za-z]:[/\\\\].*").matches(p)) return "menghapus atau memindahkan di luar folder proyek: $p"
            val f = java.io.File(p.trimEnd('*')).let { if (it.isAbsolute) it else java.io.File(dir, p.trimEnd('*')) }.canonicalPath
            if (f == root || !f.startsWith(root + java.io.File.separator)) return "menghapus atau memindahkan di luar folder proyek: $p"
        }
        return null
    }
}

/** Commands, on a computer. `wrap`: how one is started there */
class Shell(val about: String, private val env: Map<String, String?> = emptyMap(), private val wrap: (String) -> List<String>) {
    private class Going(val p: Process, val out: StringBuffer, val cmd: String)
    private val going = java.util.concurrent.ConcurrentHashMap<String, Going>()
    private fun start(cmd: String, dir: java.io.File): Going {
        val b = ProcessBuilder(wrap(cmd)).directory(dir).redirectErrorStream(true)
        // what the app itself was started with is nobody's business
        b.environment().keys.removeAll { k -> Regex("(?i)token|secret|password|api_?key|credential").containsMatchIn(k) }
        env.forEach { (k, v) -> if (v == null) b.environment().remove(k) else b.environment()[k] = v }
        val p = b.start(); runCatching { p.outputStream.close() }
        val o = StringBuffer(); val g = Going(p, o, cmd)
        kotlin.concurrent.thread(isDaemon = true, name = "keluaran") { runCatching { p.inputStream.reader(charset()).use { r -> val c = CharArray(4096); while (true) { val n = r.read(c); if (n < 0) break; synchronized(o) { o.append(c, 0, n); if (o.length > 400_000) o.delete(20_000, o.length - 300_000) } } } } }
        return g
    }
    private fun charset() = Charsets.UTF_8
    class Done(val code: Int?, val out: String)
    /** `code` null: it took too long and was ended */
    suspend fun run(cmd: String, dir: java.io.File, seconds: Int, onText: (String) -> Unit = {}): Done {
        val g = start(cmd, dir)
        try {
            val end = now() + seconds * 1000L; var last = 0
            while (g.p.isAlive && now() < end) { kotlinx.coroutines.delay(if (now() - end + seconds * 1000L < 2000) 40 else 250); if (g.out.length != last) { last = g.out.length; onText(clean(g.out.toString().takeLast(1500))) } }
            val late = g.p.isAlive
            if (!late) kotlinx.coroutines.delay(60)
            return Done(if (late) null else g.p.exitValue(), clean(g.out.toString()))
        } finally { if (g.p.isAlive) kill(g.p) }
    }
    fun behind(cmd: String, dir: java.io.File): String { val id = newId(4); going[id] = start(cmd, dir); return id }
    fun look(id: String): Done? = going[id]?.let { g -> Done(if (g.p.isAlive) null else g.p.exitValue(), clean(g.out.toString())) }
    fun end(id: String) = going.remove(id)?.let { kill(it.p) } != null
    fun endAll() = going.keys.toList().forEach(::end)
    private fun kill(p: Process) { if (Space.isWindows) runCatching { ProcessBuilder("taskkill", "/T", "/F", "/PID", pid(p).toString()).start().waitFor() } else runCatching { ProcessBuilder("sh", "-c", "pkill -KILL -P ${pid(p)}").start().waitFor() }; p.destroy() }
    private fun pid(p: Process): Long = runCatching { Process::class.java.getMethod("pid").invoke(p) as Long }.getOrDefault(-1)
    private fun clean(s: String) = s.replace(Regex("\u001B\\[[0-9;?]*[A-Za-z]|\u001B\\][^\u0007]*\u0007"), "").replace("\r\n", "\n").split('\n').joinToString("\n") { it.substringAfterLast('\r') }
}
