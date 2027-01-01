package lumi.assistant.inti

import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.util.zip.*

/** Opens what Java can't (RAR, 7z, tar and the like) and hands over its files one by one */
typealias Unpack = (File, (String, InputStream) -> Unit) -> Unit

/** What's in an archive, to be read. Nothing is written beside it. */
class Pack private constructor(private val zip: ZipFile) : Closeable {
    class Entry(val path: String, val size: Long)
    private val all: Map<String, ZipEntry> = LinkedHashMap<String, ZipEntry>().also { m -> zip.entries().asSequence().filter { !it.isDirectory }.take(MANY).forEach { m[clean(it.name)] = it } }
    val entries get() = all.map { (n, e) -> Entry(n, e.size) }
    fun read(path: String, most: Int = 20_000_000): ByteArray {
        val p = clean(path); val e = all[p] ?: all.entries.firstOrNull { it.key.equals(p, true) }?.value ?: all.entries.filter { it.key.endsWith("/$p", true) }.singleOrNull()?.value ?: throw Trouble("File $path tidak ada di arsip ini")
        // what it says about its size may be a lie, so what really comes is counted
        return try { zip.getInputStream(e).use { it.readUpTo(most + 1) } } catch (x: Trouble) { throw x } catch (x: Exception) { throw Trouble("File itu rusak atau dikunci kata sandi") }.also { if (it.size > most) throw Trouble("File itu terlalu besar untuk dibaca") }
    }
    /** A file of any size goes past, not through the memory */
    fun <T> stream(path: String, use: (InputStream) -> T): T { val e = all[clean(path)] ?: throw Trouble("File $path tidak ada di arsip ini"); return try { zip.getInputStream(e).use(use) } catch (x: Trouble) { throw x } catch (x: java.util.zip.ZipException) { throw Trouble("File itu rusak atau dikunci kata sandi") } }
    fun list(at: String = "", find: String = "", most: Int = 400): String {
        val a = clean(at).trimEnd('/'); val l = entries.filter { (a.isEmpty() || it.path.startsWith("$a/")) && (find.isEmpty() || it.path.contains(find, true)) }
        return if (l.isEmpty()) "(tidak ada file${if (find.isEmpty() && a.isEmpty()) "" else " yang cocok"})" else l.take(most).joinToString("\n") { "${it.path}  ${bytes(it.size)}" } + if (l.size > most) "\n…dan ${l.size - most} lagi; persempit dengan folder atau kata" else ""
    }
    override fun close() = zip.close()

    companion object {
        private const val MANY = 500_000
        /** What has to stay free on the device; nothing else limits how large a file may be */
        const val SPARE = 300_000_000L
        private val NAMES = Regex("(?i).+\\.(?:zip|rar|7z|tar|gz|tgz|xz|txz|bz2|tbz2?|zst|cab|iso|jar|apk|aab|cbz|cbr)$")
        fun looks(name: String) = NAMES.matches(name)
        private fun clean(n: String) = n.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." && it != ".." }.joinToString("/")
        fun bytes(n: Long) = when { n < 0 -> ""; n < 1024 -> "$n B"; n < 1_048_576 -> "${n / 1024} KB"; n >= 1_073_741_824 -> "%.2f GB".format(java.util.Locale.ROOT, n / 1_073_741_824.0); else -> "%.1f MB".format(java.util.Locale.ROOT, n / 1_048_576.0) }
        private fun starts(f: File, vararg b: Int): Boolean { val h = f.inputStream().use { it.readUpTo(b.size) }; return h.size == b.size && b.indices.all { h[it] == b[it].toByte() } }
        private fun direct(f: File): Pack? { if (!starts(f, 0x50, 0x4B)) return null
            for (c in listOf(Charsets.UTF_8, runCatching { charset("IBM437") }.getOrDefault(Charsets.ISO_8859_1))) try { return Pack(ZipFile(f, c)) } catch (e: Exception) {}
            return null }

        /** `kept`: where a ZIP of it is put when it isn't one itself, and found the next time */
        fun open(f: File, kept: File, unpack: Unpack?): Pack {
            direct(f)?.let { return it }
            if (!kept.isFile) {
                kept.parentFile?.mkdirs(); val n = File(kept.path + ".baru"); var sum = 0L; var count = 0
                try { ZipOutputStream(n.outputStream().buffered()).use { z -> z.setLevel(1); val had = HashSet<String>()
                    fun put(name: String, s: InputStream) { val p = clean(name); if (p.isEmpty() || !had.add(p)) return; if (++count > MANY) throw Trouble("Isi arsip ini terlalu banyak"); z.putNextEntry(ZipEntry(p)); val b = ByteArray(65536); while (true) { val r = s.read(b); if (r < 0) break; sum += r; if (sum shr 24 != (sum - r) shr 24 && n.parentFile.usableSpace.let { it in 1 until SPARE }) throw Trouble("Ruang penyimpanan tidak cukup untuk membuka arsip ini"); z.write(b, 0, r) }; z.closeEntry() }
                    // one file squeezed by itself, unless a tar is in there
                    val tar = starts(f, 0x1F, 0x8B) && runCatching { GZIPInputStream(f.inputStream().buffered()).use { it.readUpTo(262) } }.getOrDefault(ByteArray(0)).let { it.size == 262 && String(it, 257, 5, Charsets.ISO_8859_1) == "ustar" }
                    if (starts(f, 0x1F, 0x8B) && !tar) GZIPInputStream(f.inputStream().buffered()).use { put(f.name.removeSuffix(".gz").ifEmpty { "isi" }, it) }
                    else (unpack ?: throw Trouble("Jenis arsip ini tidak bisa dibuka di sini"))(f, ::put) }
                    if (count == 0) throw Trouble("Arsip ini kosong atau tidak bisa dibaca")
                    if (!n.renameTo(kept)) { n.copyTo(kept, true); n.delete() }
                } catch (e: Trouble) { n.delete(); throw e } catch (e: InterruptedException) { n.delete(); throw e } catch (e: Exception) { n.delete(); throw Trouble("Arsip ini rusak atau dikunci kata sandi") }
            }
            return direct(kept) ?: run { kept.delete(); throw Trouble("Arsip ini tidak bisa dibuka") }
        }
    }
}

/** The words of an office file; how it looks is left out */
object Papers {
    private val KINDS = setOf("docx", "xlsx", "pptx", "odt", "ods", "odp")
    fun knows(name: String) = name.substringAfterLast('.').lowercase() in KINDS
    fun text(name: String, b: ByteArray): String = try {
        val parts = HashMap<String, String>(); var sum = 0
        ZipInputStream(b.inputStream()).use { z -> while (true) { val e = z.nextEntry ?: break; val n = e.name; if (n.endsWith(".xml") && (n == "word/document.xml" || n == "content.xml" || n == "xl/sharedStrings.xml" || n == "xl/workbook.xml" || n.startsWith("xl/worksheets/") || n.startsWith("ppt/slides/slide"))) { val x = z.readUpTo(40_000_000); sum += x.size; if (sum > 80_000_000) break; parts[n] = String(x) } } }
        fun plain(x: String) = Page.plain(x.replace(Regex("<w:tab/>|</w:tc>|</table:table-cell>"), "\t").replace(Regex("</(?:w:p|a:p|text:p|text:h|w:tr|table:table-row)>|<w:br/>|<a:br/>|<text:line-break/>"), "\n").replace(Regex("<[^>]+>"), "")).replace(Regex("\n{3,}"), "\n\n").trim()
        fun no(n: String) = Regex("(\\d+)\\.xml$").find(n)?.groupValues?.get(1)?.toInt() ?: 0
        when (name.substringAfterLast('.').lowercase()) {
            "docx" -> plain(parts["word/document.xml"].orEmpty())
            "pptx" -> parts.keys.filter { it.startsWith("ppt/slides/slide") }.sortedBy(::no).joinToString("\n\n") { "Halaman ${no(it)}\n" + plain(parts[it]!!) }
            "xlsx" -> { val words = Regex("(?s)<si\\b[^>]*?(?:/>|>(.*?)</si>)").findAll(parts["xl/sharedStrings.xml"].orEmpty()).map { m -> Regex("(?s)<t\\b[^>]*>(.*?)</t>").findAll(m.groupValues[1]).joinToString("") { Page.plain(it.groupValues[1]) } }.toList()
                val names = Regex("<sheet\\b[^>]*\\bname=\"([^\"]*)\"").findAll(parts["xl/workbook.xml"].orEmpty()).map { Page.plain(it.groupValues[1]) }.toList()
                parts.keys.filter { it.startsWith("xl/worksheets/") }.sortedBy(::no).mapIndexed { i, k -> "Lembar ${names.getOrNull(i) ?: no(k)}\n" + Regex("(?s)<row\\b[^>]*>(.*?)</row>").findAll(parts[k]!!).joinToString("\n") { r -> Regex("(?s)<c\\b([^>]*?)(?:/>|>(.*?)</c>)").findAll(r.groupValues[1]).joinToString("\t") { c -> val v = Regex("(?s)<v>(.*?)</v>").find(c.groupValues[2])?.groupValues?.get(1); if ("t=\"s\"" in c.groupValues[1]) words.getOrNull(v?.toIntOrNull() ?: -1).orEmpty() else if (v != null) Page.plain(v) else Regex("(?s)<t\\b[^>]*>(.*?)</t>").find(c.groupValues[2])?.groupValues?.get(1)?.let(Page::plain).orEmpty() } } }.joinToString("\n\n") }
            else -> plain(parts["content.xml"].orEmpty())
        }.ifEmpty { "(tidak ada teks)" }
    } catch (e: Exception) { throw Trouble("Dokumen ini rusak atau dikunci kata sandi") }
}

/** A part of a text of any length. Whole lines are gathered first, so nothing is judged by half of it. */
object Piece {
    const val MOST = 24_000
    fun of(s: InputStream, from: Long, hide: (String) -> String = { it }): String = s.reader().buffered(65536).use { r ->
        val got = StringBuilder(); val line = StringBuilder(); var at = 0L; var start = -1L; var more = false
        while (true) {
            val c = r.read(); if (c >= 0) line.append(c.toChar())
            if (c < 0 || c == 10 || line.length >= 200_000) {
                if (line.isNotEmpty() && at + line.length > from) { if (start < 0) start = at; got.append(line) }
                at += line.length; line.setLength(0)
                if (start >= 0 && got.length > from - start + MOST) { more = true; break }
                if (c < 0) break
            }
        }
        if (start < 0) return if (from == 0L) "(kosong)" else "(sudah di akhir file)"
        val raw = got.toString(); val off = (from - start).toInt(); val shown = hide(raw)
        (if (shown == raw) raw.drop(off).take(MOST) else shown.take(MOST * 3)) + if (more) "\n…(masih ada; lanjut dengan dari=${from + MOST})" else ""
    }
}

/** Folders of this device that you opened to the AI: to look into, never to change. There's no way to write in here on purpose. */
class Peek(folders: List<File>, shut: List<File>, private val own: () -> Collection<String>) {
    private fun real(f: File): File = runCatching { f.toPath().toRealPath().toFile() }.getOrElse { f.canonicalFile }
    val roots = folders.map(::real).distinct(); private val shut = shut.map(::real)
    private fun inside(f: File, r: File): Boolean { val a = f.path; val b = r.path.trimEnd(File.separatorChar); return a.equals(r.path, Space.isWindows) || a.startsWith(b + File.separator, Space.isWindows) }
    private fun closed(f: File) = shut.any { inside(f, it) } || f.path.split('/', '\\').any { it.lowercase() in SHUT } || Guard.secret(f.path.replace('\\', '/'))
    private fun where() = roots.joinToString { it.path }
    fun at(path: String): File {
        val p = path.trim().trim('"'); val f = File(p).let { x -> if (x.isAbsolute) x else roots.firstOrNull { it.name.equals(p.replace('\\', '/').substringBefore('/'), true) }?.let { File(it, p.replace('\\', '/').substringAfter('/', "")) } ?: roots.map { File(it, p) }.firstOrNull { it.exists() } ?: throw Trouble("Tulis path lengkapnya. Folder yang boleh dibaca: ${where()}") }
        val r = real(f); if (roots.none { inside(r, it) }) throw Trouble("Di luar folder yang diizinkan. Yang boleh dibaca: ${where()}")
        if (closed(r)) throw Trouble("Tempat kunci, kata sandi, dan data aplikasi tidak dibuka untuk AI")
        if (!r.exists()) throw Trouble("Tidak ada: $path"); return r
    }
    /** What a machine elsewhere asked for: words, or a file to be sent there */
    class Got(val text: String, val file: File? = null)
    fun give(w: Wish): Got = when (w.op) {
        "lihat" -> Got(list(w.path)); "cari" -> Got(find(w.word, w.path, w.inside))
        "ambil" -> at(w.path).let { if (!it.isFile) throw Trouble("Itu bukan file"); Got("", it) }
        else -> { val f = at(w.path); if (f.isDirectory) Got(list(f.path)) else if (whole(f.name)) Got("", f) else Got(part(f, w.from)) }
    }
    fun part(f: File, from: Long): String { if (f.inputStream().use { Space.binary(it.readUpTo(8000)) }) return "${f.name} bukan teks (${Pack.bytes(f.length())}). Kalau perlu diperiksa dengan perintah, salin dulu dengan salin_perangkat."
        return Piece.of(f.inputStream(), from) { words(f, it.toByteArray()) } }
    private fun line(f: File) = if (f.isDirectory) "${f.name}/" else "${f.name}  ${Pack.bytes(f.length())}  ${java.text.SimpleDateFormat("yyyy-MM-dd").format(java.util.Date(f.lastModified()))}"
    fun list(path: String): String {
        if (path.isBlank()) return "Folder yang boleh dibaca:\n" + roots.joinToString("\n") { it.path }
        val d = at(path); if (!d.isDirectory) return line(d)
        val l = (d.listFiles() ?: throw Trouble("Folder itu tidak bisa dibuka. Mungkin izinnya dicabut")).filter { !closed(it) }.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
        return d.path + "\n" + l.take(500).joinToString("\n", transform = ::line).ifEmpty { "(kosong)" } + if (l.size > 500) "\n…dan ${l.size - 500} lagi; pakai cari_perangkat" else ""
    }
    /** By name, or by what's written inside. Stops when it takes long, and says so */
    fun find(word: String, path: String, inside: Boolean): String {
        val end = now() + 20_000; val hits = ArrayList<String>(); val todo = ArrayDeque(if (path.isBlank()) roots else listOf(at(path))); var late = false
        while (todo.isNotEmpty() && hits.size < 200) {
            if (Thread.interrupted()) throw InterruptedException(); if (now() > end) { late = true; break }
            for (f in todo.removeFirst().listFiles().orEmpty()) {
                if (closed(f) || java.nio.file.Files.isSymbolicLink(f.toPath())) continue
                if (f.isDirectory) { if (!inside && f.name.contains(word, true)) hits += f.path + File.separator; if (f.name !in Space.NEVER && f.name != ".git") todo += f }
                else if (!inside) { if (f.name.contains(word, true)) hits += "${f.path}  ${Pack.bytes(f.length())}" }
                else if (f.length() < 2_000_000 && now() < end) { val b = runCatching { f.readBytes() }.getOrNull() ?: continue; if (!Space.binary(b)) words(f, b).lineSequence().forEachIndexed { n, l -> if (hits.size < 200 && l.contains(word, true)) hits += "${f.path}:${n + 1}: ${l.trim().take(200)}" } }
            }
        }
        return hits.take(200).joinToString("\n").ifEmpty { "Tidak ketemu" } + if (late) "\n(Berhenti setelah 20 detik, belum semua folder dilihat. Persempit foldernya.)" else if (hits.size >= 200) "\n(Hanya 200 yang pertama)" else ""
    }
    /** Its text, with lines that hold a key or a password left out */
    fun words(f: File, b: ByteArray): String { val t = String(b); val bad = Guard.look(f.path.replace('\\', '/'), b, own()).associateBy { it.line }; return if (bad.isEmpty()) t else t.lineSequence().mapIndexed { n, l -> bad[n + 1]?.let { "(baris ini disembunyikan: ${it.what})" } ?: l }.joinToString("\n") }
    fun covers(f: File) = real(f).let { r -> roots.any { inside(r, it) } }
    companion object {
        /** Kinds that only make sense as a whole */
        fun whole(name: String) = Pack.looks(name) || Papers.knows(name) || name.substringAfterLast('.').lowercase() in setOf("png", "jpg", "jpeg", "webp", "gif", "heic", "heif", "bmp", "pdf")
        /** A folder of this computer that's called by its path in what you wrote, or the one around a file */
        fun named(text: String): File? {
            for (m in Regex(if (Space.isWindows) "(?i)(?<![a-z])[a-z]:[\\\\/]" else "(?<![\\w/:.])/(?=\\w)").findAll(text)) {
                var t = text.substring(m.range.first).takeWhile { it !in "\"<>|*?\n\r`" }.take(400)
                while (t.length > 3) { val c = t.trimEnd(' ', '.', ',', ';', ')', '!', '\''); val f = File(c); if (c.length > 3 && f.exists()) { val d = if (f.isDirectory) f else f.parentFile; if (d?.parentFile != null) return d; break }; t = t.substringBeforeLast(' ', "") }
            }
            return null
        }
        private val SHUT = setOf(".ssh", ".aws", ".gnupg", ".kube", ".docker", ".azure", ".claude", ".codex", ".password-store", "appdata", "application data", "system volume information", "\$recycle.bin")
    }
}
