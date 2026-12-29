package lumi.desk

import org.mp4parser.muxer.FileDataSourceImpl
import org.mp4parser.muxer.Movie
import org.mp4parser.muxer.builder.DefaultMp4Builder
import org.mp4parser.muxer.container.mp4.MovieCreator
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile

/** A name a file can have on Windows. */
fun fileName(s: String, none: String): String = s.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim(' ', '.').take(110).trim(' ', '.').let { if (it.isEmpty() || Regex("(?i)(con|prn|aux|nul|com\\d|lpt\\d)(\\..*)?").matches(it)) none else it }
/** One that isn't there yet */
fun freeFile(dir: File, name: String): File { dir.mkdirs(); val base = name.substringBeforeLast('.'); val end = name.substringAfterLast('.'); return generateSequence(0) { it + 1 }.map { File(dir, if (it == 0) name else "$base ($it).$end") }.first { !it.exists() } }

/** The folder Windows has for videos, music and so on, wherever you moved it. */
fun knownFolder(music: Boolean): File = runCatching {
    com.sun.jna.platform.win32.Shell32Util.getKnownFolderPath(if (music) com.sun.jna.platform.win32.KnownFolders.FOLDERID_Music else com.sun.jna.platform.win32.KnownFolders.FOLDERID_Videos).let(::File)
}.getOrElse { File(System.getProperty("user.home"), if (music) "Music" else "Videos") }

object Mp4 {
    fun isOne(f: File) = f.length() > 12 && RandomAccessFile(f, "r").use { it.seek(4); ByteArray(4).also(it::readFully).toString(Charsets.ISO_8859_1) == "ftyp" }
    /** Picture and sound into one ordinary MP4, unchanged. */
    fun join(parts: List<File>, to: File) {
        val open = parts.map { FileDataSourceImpl(it) }
        try {
            val m = Movie()
            parts.forEach { p -> MovieCreator.build(p.path).tracks.forEach { t -> if (t.handler == "vide" || t.handler == "soun") m.addTrack(t) } }
            if (m.tracks.isEmpty()) throw IOException("Tidak ada isi")
            FileOutputStream(to).channel.use { DefaultMp4Builder().build(m).writeContainer(it) }
        } finally { open.forEach { runCatching { it.close() } } }
    }
}

/** Reads the packets of the sound in a WebM file, one after another. */
class WebM(f: File) : AutoCloseable {
    private val r = RandomAccessFile(f, "r")
    private val b = java.io.DataInputStream(java.io.BufferedInputStream(java.nio.channels.Channels.newInputStream(r.channel), 1 shl 18))
    private var at = 0L
    /** What the codec has to know first: for Opus its head */
    var head: ByteArray? = null; private set
    var codec = ""; private set

    private fun byte(): Int { val n = b.read(); if (n >= 0) at++; return n }
    private fun id(): Long { val a = byte(); if (a < 0) return -1; val n = Integer.numberOfLeadingZeros(a) - 24; var v = a.toLong(); repeat(n) { v = v shl 8 or byte().toLong() }; return v }
    private fun size(): Long { val a = byte(); if (a < 0) return -1; val n = Integer.numberOfLeadingZeros(a) - 24; var v = (a and (0xFF shr (n + 1))).toLong(); var all = v == (0xFF shr (n + 1)).toLong(); repeat(n) { val x = byte(); if (x != 255) all = false; v = v shl 8 or x.toLong() }; return if (all) Long.MAX_VALUE else v }
    private fun bytes(n: Long) = ByteArray(n.toInt()).also { b.readFully(it); at += n }
    private fun skip(n: Long) { var left = n; while (left > 0) { val m = b.skip(left); if (m <= 0) { if (byte() < 0) return; left--; } else { left -= m; at += m } } }

    /** Each packet; the elements that only hold others are walked into. */
    fun packets(each: (ByteArray) -> Unit) {
        while (true) {
            val i = id(); if (i < 0) return
            val n = size(); if (n < 0) return
            when (i) {
                0x18538067L, 0x1F43B675L, 0x1654AE6BL, 0xAEL, 0xA0L -> {} // segment, cluster, tracks, track, group
                0x63A2L -> head = bytes(n)
                0x86L -> codec = String(bytes(n)).trim('\u0000')
                0xA3L, 0xA1L -> { val p = bytes(n); val t = Integer.numberOfLeadingZeros(p[0].toInt() and 255) - 24 + 1; each(p.copyOfRange(t + 3, p.size)) }
                else -> skip(n)
            }
        }
    }
    override fun close() = r.close()
    companion object { fun isOne(f: File) = f.length() > 4 && RandomAccessFile(f, "r").use { it.readInt() == 0x1A45DFA3 } }
}
