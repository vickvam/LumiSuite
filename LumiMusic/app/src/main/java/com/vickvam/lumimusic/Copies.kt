package com.vickvam.lumimusic

import android.content.ContentValues
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.vickvam.lumimusic.yt.Song
import com.vickvam.lumimusic.yt.Words
import com.vickvam.lumimusic.yt.fetchBytes
import com.vickvam.lumimusic.yt.sized
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Downloads once more as ordinary files in the phone's Music folder, with their names and covers inside, for file managers and other players. */
object Copies {
    const val FOLDER = "Music/LumiMusic"
    /** Marks a download that couldn't be copied */
    const val FAILED = "-"
    private var job: Job? = null

    /** Before Android 10 the folder needs a permission. */
    val needsLeave get() = Build.VERSION.SDK_INT < 29 && Store.ctx.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED

    fun go() {
        if (job?.isActive == true || !Store.settings.copyToMusic || needsLeave) return
        job = Store.scope.launch {
            while (Store.settings.copyToMusic) {
                val d = Downloads.all.lastOrNull { it.done && it.copy == null } ?: break
                val at = withContext(Dispatchers.IO) { runCatching { make(d) }.onFailure { android.util.Log.w("LumiMusic", "copy ${d.song.id}", it) }.getOrDefault(FAILED) }
                // taken off meanwhile
                if (Downloads.find(d.song.id) == null) withContext(Dispatchers.IO) { remove(at) } else Downloads.copied(d.song.id, at)
            }
        }
    }

    fun remove(at: String?) {
        if (at == null || at == FAILED) return
        runCatching { if (at.startsWith("content:")) Store.ctx.contentResolver.delete(Uri.parse(at), null, null) else { File(at).delete(); MediaScannerConnection.scanFile(Store.ctx, arrayOf(at), null, null) } }
    }

    fun named(s: Song) = listOf(s.artists.firstOrNull()?.name.orEmpty(), s.title).filter { it.isNotBlank() }.joinToString(" - ").replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim(' ', '.').take(110).ifEmpty { s.id }

    private fun make(d: Download): String {
        if (d.audio().length() + 30_000_000 > d.audio().parentFile!!.usableSpace) throw IOException("Ruang penyimpanan tidak cukup")
        val s = d.song
        val art = (if (d.art().exists()) d.art().readBytes() else s.cover?.let { runCatching { fetchBytes(sized(it, 544)!!) }.getOrNull() })?.takeIf { it.size > 3 && it[0] == 0xFF.toByte() && it[1] == 0xD8.toByte() }
        val words = runCatching { if (d.words().exists()) Words.plain(Words.read(d.words().readText())) else null }.getOrNull()
        val about = About(s.title, s.artists.map { it.name }, s.album?.name.orEmpty(), words.orEmpty(), art)
        val temp = File(Store.ctx.cacheDir, "salinan.tmp")
        val x = MediaExtractor()
        try {
            x.setDataSource(d.audio().path)
            val track = (0 until x.trackCount).firstOrNull { x.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/") } ?: throw IOException("no sound")
            x.selectTrack(track)
            val f = x.getTrackFormat(track)
            val opus = f.getString(MediaFormat.KEY_MIME) == "audio/opus"
            if (opus) temp.outputStream().buffered().use { ogg(x, f, about, it) } else { m4a(x, f, temp); Mp4Tags.write(temp, about) }
            return put(temp, named(s) + if (opus) ".ogg" else ".m4a", if (opus) "audio/ogg" else "audio/mp4", about)
        } finally { x.release(); temp.delete() }
    }

    private fun ogg(x: MediaExtractor, f: MediaFormat, about: About, to: OutputStream) {
        val head = f.getByteBuffer("csd-0")?.let { b -> ByteArray(b.remaining()).also { b.duplicate().get(it) } }
        val o = Ogg(to, head, about)
        val b = ByteBuffer.allocate(256 * 1024)
        while (true) { b.clear(); val n = x.readSampleData(b, 0); if (n < 0) break; o.packet(ByteArray(n).also { b.position(0); b.get(it) }); x.advance() }
        o.end()
    }

    private fun m4a(x: MediaExtractor, f: MediaFormat, to: File) {
        val m = MediaMuxer(to.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            val t = m.addTrack(f); m.start()
            val b = ByteBuffer.allocate(256 * 1024); val i = MediaCodec.BufferInfo()
            while (true) { b.clear(); val n = x.readSampleData(b, 0); if (n < 0) break; i.set(0, n, x.sampleTime.coerceAtLeast(0), MediaCodec.BUFFER_FLAG_KEY_FRAME); m.writeSampleData(t, b, i); x.advance() }
            m.stop()
        } finally { m.release() }
    }

    private fun put(from: File, name: String, mime: String, about: About): String {
        val r = Store.ctx.contentResolver
        if (Build.VERSION.SDK_INT >= 29) {
            val uri = r.insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name); put(MediaStore.MediaColumns.MIME_TYPE, mime); put(MediaStore.MediaColumns.RELATIVE_PATH, FOLDER)
                put(MediaStore.MediaColumns.TITLE, about.title); put(MediaStore.Audio.AudioColumns.IS_MUSIC, 1); put(MediaStore.MediaColumns.IS_PENDING, 1)
            }) ?: throw IOException("no place")
            try {
                (r.openOutputStream(uri) ?: throw IOException("no place")).use { o -> from.inputStream().use { it.copyTo(o) } }
                r.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            } catch (e: Throwable) { r.delete(uri, null, null); throw e }
            return uri.toString()
        }
        @Suppress("DEPRECATION") val dir = File(Environment.getExternalStorageDirectory(), FOLDER).apply { mkdirs() }
        val base = name.substringBeforeLast('.'); val end = name.substringAfterLast('.')
        val f = generateSequence(0) { it + 1 }.map { File(dir, if (it == 0) name else "$base ($it).$end") }.first { !it.exists() }
        from.copyTo(f)
        MediaScannerConnection.scanFile(Store.ctx, arrayOf(f.path), arrayOf(mime), null)
        return f.path
    }
}

/** What a song's file says about itself. */
class About(val title: String, val artists: List<String>, val album: String, val words: String, val art: ByteArray?)

/** Writes Opus sound into an Ogg file (RFC 3533 and 7845), which any player opens. */
class Ogg(private val to: OutputStream, head: ByteArray?, about: About) {
    private val serial = 0x4C554D49
    private var number = 0
    private var samples = 0L
    private val lace = ByteArrayOutputStream(); private val body = ByteArrayOutputStream()

    init {
        val h = head?.takeIf { it.size >= 19 && String(it, 0, 8, Charsets.ISO_8859_1) == "OpusHead" }
            ?: ByteBuffer.allocate(19).order(ByteOrder.LITTLE_ENDIAN).put("OpusHead".toByteArray()).put(1).put(2).putShort(312).putInt(48000).putShort(0).put(0).array()
        whole(h, 2)
        whole(tags(about), 0)
    }

    /** A header packet on pages of its own; a big cover takes several. */
    private fun whole(p: ByteArray, flag: Int) {
        var at = 0; var first = true
        while (true) {
            val n = minOf(255 * 255, p.size - at)
            val done = at + n == p.size && n < 255 * 255
            val l = ByteArray(if (done) n / 255 + 1 else 255) { i -> if (done && i == n / 255) (n % 255).toByte() else 255.toByte() }
            page(l, p.copyOfRange(at, at + n), (if (first) flag else 0) or (if (first) 0 else 1), if (done) 0 else -1)
            at += n; first = false
            if (done) return
        }
    }

    fun packet(p: ByteArray) {
        if (p.isEmpty()) return
        val need = p.size / 255 + 1
        if (lace.size() + need > 255 || body.size() > 12_000) flush(0)
        repeat(need - 1) { lace.write(255) }; lace.write(p.size % 255)
        body.write(p); samples += length(p)
    }
    fun end() { flush(4); to.flush() }
    private fun flush(flag: Int) { page(lace.toByteArray(), body.toByteArray(), flag, samples); lace.reset(); body.reset() }

    private fun page(lace: ByteArray, data: ByteArray, flag: Int, at: Long) {
        val b = ByteBuffer.allocate(27 + lace.size + data.size).order(ByteOrder.LITTLE_ENDIAN)
        b.put("OggS".toByteArray()).put(0).put(flag.toByte()).putLong(at).putInt(serial).putInt(number++).putInt(0).put(lace.size.toByte()).put(lace).put(data)
        val a = b.array()
        var crc = 0
        for (x in a) crc = (crc shl 8) xor TABLE[(crc ushr 24) xor (x.toInt() and 255)]
        b.putInt(22, crc)
        to.write(a)
    }

    companion object {
        private val TABLE = IntArray(256) { i -> var r = i shl 24; repeat(8) { r = if (r < 0) (r shl 1) xor 0x04C11DB7 else r shl 1 }; r }

        /** Samples in an Opus packet at 48 kHz, told by its first bytes. */
        fun length(p: ByteArray): Int {
            val c = (p[0].toInt() and 255) shr 3
            val frame = when { c < 12 -> intArrayOf(480, 960, 1920, 2880)[c and 3]; c < 16 -> intArrayOf(480, 960)[c and 1]; else -> intArrayOf(120, 240, 480, 960)[c and 3] }
            return frame * when (p[0].toInt() and 3) { 0 -> 1; 3 -> if (p.size > 1) p[1].toInt() and 63 else 0; else -> 2 }
        }

        private fun tags(a: About): ByteArray {
            val all = mutableListOf("TITLE=" + a.title)
            a.artists.forEach { all += "ARTIST=$it" }
            if (a.album.isNotEmpty()) all += "ALBUM=" + a.album
            if (a.words.isNotEmpty()) all += "LYRICS=" + a.words
            a.art?.let { art ->
                val mime = "image/jpeg".toByteArray()
                all += "METADATA_BLOCK_PICTURE=" + java.util.Base64.getEncoder().encodeToString(ByteBuffer.allocate(32 + mime.size + art.size).putInt(3).putInt(mime.size).put(mime).putInt(0).putInt(0).putInt(0).putInt(0).putInt(0).putInt(art.size).put(art).array())
            }
            val o = ByteArrayOutputStream()
            fun int(n: Int) = o.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(n).array())
            fun text(t: String) { val b = t.toByteArray(); int(b.size); o.write(b) }
            o.write("OpusTags".toByteArray()); text("LumiMusic"); int(all.size); all.forEach(::text)
            return o.toByteArray()
        }
    }
}

/** Puts a song's name and cover into an M4A file: its index is written anew at the end and the old one left as empty space, so nothing else moves. */
object Mp4Tags {
    fun write(f: File, a: About) = RandomAccessFile(f, "rw").use { r ->
        var at = 0L
        while (at + 8 <= r.length()) {
            r.seek(at)
            val short = r.readInt().toLong() and 0xFFFFFFFFL
            val kind = ByteArray(4).also(r::readFully).toString(Charsets.ISO_8859_1)
            val size = when (short) { 0L -> r.length() - at; 1L -> r.readLong(); else -> short }
            if (size < 8) return@use
            if (kind == "moov" && short > 1) {
                val old = ByteArray((size - 8).toInt()); r.seek(at + 8); r.readFully(old)
                r.seek(r.length()); r.write(box("moov", old + tags(a)))
                r.seek(at + 4); r.write("free".toByteArray())
                return@use
            }
            at += size
        }
    }
    private fun box(kind: String, data: ByteArray): ByteArray = ByteBuffer.allocate(8 + data.size).putInt(8 + data.size).put(kind.toByteArray(Charsets.ISO_8859_1)).put(data).array()
    private fun tags(a: About): ByteArray {
        fun item(kind: String, type: Int, data: ByteArray) = box(kind, box("data", ByteBuffer.allocate(8 + data.size).putInt(type).putInt(0).put(data).array()))
        var all = item("\u00a9nam", 1, a.title.toByteArray()) + item("\u00a9ART", 1, a.artists.joinToString(", ").toByteArray())
        if (a.album.isNotEmpty()) all += item("\u00a9alb", 1, a.album.toByteArray())
        if (a.words.isNotEmpty()) all += item("\u00a9lyr", 1, a.words.toByteArray())
        a.art?.let { all += item("covr", 13, it) }
        val kind = ByteBuffer.allocate(25).putInt(0).putInt(0).put("mdirappl".toByteArray()).array()
        return box("udta", box("meta", ByteArray(4) + box("hdlr", kind) + box("ilst", all)))
    }
}
