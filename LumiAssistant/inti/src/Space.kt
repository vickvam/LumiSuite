package lumi.assistant.inti

import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream

/** A project's files. Each content is named as Git names it, so what GitHub already has needs no sending, and any earlier state can be brought back.
 *  `keep`: where contents are kept for going back. */
class Space(val dir: File, private val keep: File) {
    init { dir.mkdirs(); keep.mkdirs() }
    /** What GitHub had when this began or was last sent: path to content, and which of them can be run */
    @Volatile var base: Map<String, String> = emptyMap()
    @Volatile var runs: Set<String> = emptySet()
    private class Seen(val size: Long, val time: Long, val sha: String)
    private val seen = ConcurrentHashMap<String, Seen>()
    private val root = dir.canonicalFile

    /** Within the folder, or not at all; `.git` is nobody's business. */
    fun file(path: String): File {
        val p = path.replace('\\', '/').trim().removePrefix("./").trimStart('/').let { if (File(path).isAbsolute && path.replace('\\', '/').startsWith(root.path.replace('\\', '/') + "/", isWindows)) path.replace('\\', '/').substring(root.path.length + 1) else it }
        val f = File(root, p).canonicalFile
        if (f != root && !f.path.startsWith(root.path + File.separator)) throw Trouble("Di luar folder proyek: $path")
        if (f.path.removePrefix(root.path).split(File.separatorChar).any { it.equals(".git", true) }) throw Trouble("Folder .git tidak boleh diubah")
        return f
    }
    fun pathOf(f: File) = f.path.removePrefix(root.path).replace(File.separatorChar, '/').trimStart('/')

    private fun ignores(): List<Pair<String, Ignore>> = File(root, ".gitignore").takeIf { it.isFile }?.let { listOf("" to Ignore(it.readLines())) }.orEmpty()
    /** Every file that belongs to the project: not what `.gitignore` leaves out, unless GitHub has it. */
    fun files(): List<File> {
        val out = ArrayList<File>(); val top = ignores()
        fun walk(d: File, path: String, rules: List<Pair<String, Ignore>>) {
            val all = d.listFiles()?.sortedBy { it.name } ?: return
            val mine = if (path.isEmpty()) rules else all.firstOrNull { it.name == ".gitignore" && it.isFile }?.let { rules + (("$path/") to Ignore(it.readLines())) } ?: rules
            for (f in all) {
                val p = if (path.isEmpty()) f.name else "$path/${f.name}"; val folder = f.isDirectory
                if (f.name == ".git" || folder && f.name in NEVER || java.nio.file.Files.isSymbolicLink(f.toPath())) continue
                var off = false
                for ((from, r) in mine) r.says(p.removePrefix(from), folder)?.let { off = it }
                if (off && !(if (folder) base.keys.any { it.startsWith("$p/") } else p in base)) continue
                if (folder) walk(f, p, mine) else if (out.size < 60_000) out += f
            }
        }
        walk(root, "", top)
        return out
    }
    fun sha(f: File): String {
        val s = seen[f.path]
        if (s != null && s.size == f.length() && s.time == f.lastModified() && now() - s.time > 2500) return s.sha
        val p = pathOf(f); val old = base[p]
        var h = gitSha(f)
        // Windows may write lines differently; that's no change
        if (old != null && h != old && f.length() < 4_000_000) { val b = f.readBytes(); if (b.contains(13) && !binary(b) && gitSha(unix(b)) == old) h = old }
        seen[f.path] = Seen(f.length(), f.lastModified(), h)
        return h
    }
    fun state(): Map<String, String> = files().associate { pathOf(it) to sha(it) }
    /** Added, changed and gone since `from`; the value is the new content, null when it's gone */
    fun changes(from: Map<String, String> = base): Map<String, String?> { val s = state(); return LinkedHashMap<String, String?>().apply { s.forEach { (p, h) -> if (from[p] != h) put(p, h) }; from.keys.forEach { if (it !in s) put(it, null) } } }

    /** Keeps the contents of now, so they can be brought back */
    fun snap(): Map<String, String> { val s = state(); val known = base.values.toHashSet(); s.forEach { (p, h) -> hold(h, File(root, p), h in known) }; return s }
    private fun hold(sha: String, f: File, known: Boolean) { val to = File(keep, sha); if (!to.exists() && (!known || f.length() < 2_000_000)) { val t = File(keep, "$sha.${newId(4)}"); f.copyTo(t, true); if (!t.renameTo(to)) t.delete() } }
    fun hold(b: ByteArray): String { val h = gitSha(b); val to = File(keep, h); if (!to.exists()) to.writeBytes(b); return h }
    fun held(sha: String): ByteArray? = File(keep, sha).takeIf { it.exists() }?.readBytes()
    /** `fetch` brings a content that only GitHub has */
    fun back(to: Map<String, String>, fetch: (String) -> ByteArray) {
        val s = state()
        // everything first, so it's never half
        val need = to.filter { (p, h) -> s[p] != h }.mapValues { (_, h) -> kept(h).also { if (!it.exists()) hold(fetch(h)) } }
        need.forEach { (p, b) -> b.inputStream().use { put(p, it) } }
        s.keys.filter { it !in to }.forEach { drop(it) }
    }
    /** Where a content is kept, whether it's there yet or not */
    fun kept(sha: String) = File(keep, sha)
    fun put(path: String, b: ByteArray) = put(path, b.inputStream())
    fun put(path: String, i: InputStream) { val f = file(path); if (f.isDirectory) throw Trouble("$path adalah folder"); f.parentFile.mkdirs(); f.outputStream().use { i.copyTo(it, 65536) }
        // never sent along, whoever sends it
        if (pathOf(f).startsWith("$ASIDE/")) File(root, "$ASIDE/.gitignore").let { if (!it.exists()) it.writeText("*\n") }; seen.remove(f.path); if (path in runs || runnable(path)) f.setExecutable(true, false) }
    fun drop(path: String) { val f = file(path); seen.remove(f.path); f.delete(); var d = f.parentFile; while (d != null && d != root && d.list()?.isEmpty() == true) { d.delete(); d = d.parentFile } }
    fun runnable(path: String) = path in runs || path.endsWith(".sh") || path.substringAfterLast('/') == "gradlew" || !isWindows && base[path] == null && File(root, path).canExecute() && onUnix

    /** A copy to work in without being in each other's way */
    fun fork(to: File): Space { to.wipe(); val n = Space(to, keep); n.runs = runs; files().forEach { f -> val t = File(to, pathOf(f)); t.parentFile.mkdirs(); f.copyTo(t, true); if (f.canExecute()) t.setExecutable(true, false) }; n.base = snap(); return n }

    /** Takes over what was done in a copy. What both changed is put together line by line; the paths where that didn't work come back, marked in the copy. */
    @Synchronized fun take(from: Space): List<String> {
        val mine = state(); val theirs = from.changes(); val start = from.base; val clash = ArrayList<String>(); val put = LinkedHashMap<String, ByteArray?>(); val next = HashMap(start)
        for ((p, h) in theirs) {
            val m = mine[p]
            if (m == h) continue
            if (m == start[p]) { put[p] = h?.let { from.file(p).readBytes() }; continue }
            val a = start[p]?.let(::held); val b = m?.let { file(p).readBytes() }; val c = h?.let { from.file(p).readBytes() }
            if (b == null || c == null || binary(b) || binary(c) || a != null && binary(a)) { clash += p; if (c == null && b != null) from.put(p, b); m?.let { next[p] = it } ?: next.remove(p); continue }
            val (t, ok) = Lines.merge(a?.let { String(unix(it)) }.orEmpty(), String(unix(b)), String(unix(c)))
            if (ok) put[p] = t.toByteArray() else { clash += p; from.put(p, t.toByteArray()); next[p] = m!! }
        }
        if (clash.isNotEmpty()) {
            // the copy goes on from what is here now
            val gone = theirs.keys
            mine.forEach { (p, h) -> if (p !in gone && start[p] != h) { from.put(p, file(p).readBytes()); next[p] = h } }
            snap(); from.base = next
            return clash
        }
        put.forEach { (p, b) -> if (b == null) drop(p) else put(p, b) }
        return emptyList()
    }

    /** A project from GitHub's zip: everything stands within one folder there */
    fun unzip(i: InputStream) = ZipInputStream(i.buffered()).use { z ->
        while (true) { val e = z.nextEntry ?: break; val p = e.name.substringAfter('/', ""); if (p.isEmpty() || e.isDirectory) continue; if (p.split('/').any { it == ".." || it == ".git" }) continue; val f = file(p); f.parentFile.mkdirs(); f.outputStream().use { z.copyTo(it) }; if (runnable(p)) f.setExecutable(true, false) }
    }

    companion object {
        val isWindows = System.getProperty("os.name").orEmpty().startsWith("Windows")
        private val onUnix = !isWindows && System.getProperty("java.vm.name").orEmpty() != "Dalvik"
        /** Never part of a project, whatever its rules say */
        internal val NEVER = setOf("node_modules", ".gradle", "__pycache__", ".venv", ".idea", ".kotlin", ".lumi")
        /** For files only to be looked at: no part of the project, so they are neither sent nor kept for going back */
        const val ASIDE = ".lumi"
        fun gitSha(b: ByteArray) = MessageDigest.getInstance("SHA-1").run { update("blob ${b.size}\u0000".toByteArray()); digest(b) }.hex()
        fun gitSha(f: File): String { val m = MessageDigest.getInstance("SHA-1"); m.update("blob ${f.length()}\u0000".toByteArray()); f.inputStream().use { i -> val b = ByteArray(64 * 1024); while (true) { val n = i.read(b); if (n < 0) break; m.update(b, 0, n) } }; return m.digest().hex() }
        fun binary(b: ByteArray): Boolean { for (i in 0 until minOf(b.size, 8000)) if (b[i] == 0.toByte()) return true; return false }
        fun unix(b: ByteArray): ByteArray = if (!b.contains(13)) b else String(b, Charsets.ISO_8859_1).replace("\r\n", "\n").toByteArray(Charsets.ISO_8859_1)
    }
}

/** Takes a folder away with all that's in it. A link is only cut, never followed: what it leads to may be anywhere. */
fun File.wipe(): Boolean {
    val p = toPath(); val link = java.nio.file.Files.isSymbolicLink(p)
    // a junction on Windows is no "symbolic link" but leads away just the same
    if (!link && isDirectory && java.nio.file.Files.readAttributes(p, java.nio.file.attribute.BasicFileAttributes::class.java, java.nio.file.LinkOption.NOFOLLOW_LINKS).let { it.isDirectory && !it.isOther }) listFiles()?.forEach { it.wipe() }
    return runCatching { java.nio.file.Files.deleteIfExists(p) }.getOrDefault(false)
}

/** `.gitignore`, as far as projects use it */
class Ignore(lines: List<String>) {
    private class Rule(val r: Regex, val not: Boolean, val folder: Boolean)
    private val rules = lines.map { it.trimEnd() }.filter { it.isNotEmpty() && !it.startsWith("#") }.map { l ->
        val not = l.startsWith("!"); var p = l.removePrefix("!").removePrefix("\\"); val folder = p.endsWith("/"); p = p.trimEnd('/')
        val here = p.contains('/'); p = p.trimStart('/')
        val b = StringBuilder(if (here) "^" else "^(?:.*/)?"); var i = 0
        while (i < p.length) { val c = p[i]; when {
            p.startsWith("**/", i) -> { b.append("(?:.*/)?"); i += 2 }; p.startsWith("**", i) -> { b.append(".*"); i++ }; c == '*' -> b.append("[^/]*"); c == '?' -> b.append("[^/]")
            c == '[' && p.indexOf(']', i + 1) > 0 -> { val e = p.indexOf(']', i + 1); b.append('[').append(p.substring(i + 1, e).replace("\\", "\\\\").replaceFirst("!", "^")).append(']'); i = e }
            else -> b.append(Regex.escape(c.toString())) }; i++ }
        Rule(Regex(b.append("$").toString()), not, folder)
    }
    /** true: left out, false: in after all, null: says nothing */
    fun says(path: String, folder: Boolean): Boolean? = rules.lastOrNull { (!it.folder || folder) && it.r.matches(path) }?.let { !it.not }
}

/** Texts compared line by line */
object Lines {
    /** Pairs of lines that are the same, in order */
    private fun same(a: List<String>, b: List<String>): List<Pair<Int, Int>> {
        val out = ArrayList<Pair<Int, Int>>(); var s = 0; while (s < a.size && s < b.size && a[s] == b[s]) { out += s to s; s++ }
        var x = a.size; var y = b.size; val end = ArrayList<Pair<Int, Int>>(); while (x > s && y > s && a[x - 1] == b[y - 1]) { x--; y--; end += x to y }
        val n = x - s; val m = y - s
        if (n > 0 && m > 0) {
            if (n.toLong() * m <= 9_000_000) {
                val t = Array(n + 1) { IntArray(m + 1) }
                for (i in n - 1 downTo 0) for (j in m - 1 downTo 0) t[i][j] = if (a[s + i] == b[s + j]) t[i + 1][j + 1] + 1 else maxOf(t[i + 1][j], t[i][j + 1])
                var i = 0; var j = 0; while (i < n && j < m) if (a[s + i] == b[s + j]) { out += s + i to s + j; i++; j++ } else if (t[i + 1][j] >= t[i][j + 1]) i++ else j++
            } else {
                // very long: only by lines that there's one of
                val at = HashMap<String, Int>(); val twice = HashSet<String>(); for (j in s until y) if (at.put(b[j], j) != null) twice += b[j]
                var last = s - 1; for (i in s until x) { val j = at[a[i]] ?: continue; if (a[i] !in twice && j > last) { out += i to j; last = j } }
            }
        }
        return out + end.asReversed()
    }
    class Row(val sign: Char, val text: String, val a: Int, val b: Int)
    /** What changed, with a few lines around it; null between two places */
    fun diff(a: String, b: String, around: Int = 3): List<Row?> {
        val x = if (a.isEmpty()) emptyList() else a.removeSuffix("\n").split('\n'); val y = if (b.isEmpty()) emptyList() else b.removeSuffix("\n").split('\n')
        val all = ArrayList<Row>(); var i = 0; var j = 0
        for ((p, q) in same(x, y) + (x.size to y.size)) { while (i < p) all += Row('-', x[i], ++i, 0); while (j < q) all += Row('+', y[j], 0, ++j); if (p < x.size && q < y.size) { all += Row(' ', x[p], p + 1, q + 1); i = p + 1; j = q + 1 } }
        val near = BooleanArray(all.size); all.forEachIndexed { n, r -> if (r.sign != ' ') for (k in maxOf(0, n - around)..minOf(all.lastIndex, n + around)) near[k] = true }
        val out = ArrayList<Row?>(); var gap = false
        all.forEachIndexed { n, r -> if (near[n]) { if (gap && out.isNotEmpty()) out += null; out += r; gap = false } else gap = true }
        return out
    }
    fun text(a: String, b: String) = diff(a, b).joinToString("\n") { if (it == null) "…" else "${it.sign}${it.text}" }
    /** Two versions of one text. False when both changed the same place; it's marked there as Git does. */
    fun merge(base: String, mine: String, theirs: String): Pair<String, Boolean> {
        val o = base.split('\n'); val a = mine.split('\n'); val b = theirs.split('\n')
        val ma = same(o, a).toMap(); val mb = same(o, b).toMap(); val out = ArrayList<String>(); var ok = true; var i = 0; var x = 0; var y = 0
        fun piece(oe: Int, ae: Int, be: Int) {
            val p = o.subList(i, oe); val q = a.subList(x, ae); val r = b.subList(y, be)
            when { q == r || r == p -> out += q; q == p -> out += r; else -> { ok = false; out += "<<<<<<< proyek"; out += q; out += "======="; out += r; out += ">>>>>>> tugas" } }
        }
        for (k in o.indices) { val p = ma[k]; val q = mb[k]; if (p != null && q != null && p >= x && q >= y) { if (k > i || p > x || q > y) piece(k, p, q); out += o[k]; i = k + 1; x = p + 1; y = q + 1 } }
        if (i < o.size || x < a.size || y < b.size) piece(o.size, a.size, b.size)
        return out.joinToString("\n") to ok
    }
}
