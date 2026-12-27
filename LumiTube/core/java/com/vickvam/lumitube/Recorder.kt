package com.vickvam.lumitube

import com.vickvam.lumitube.yt.YouTube
import com.vickvam.lumitube.yt.open
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URI
import kotlin.coroutines.coroutineContext

/** A playlist of pieces, as broadcasts are sent. */
object M3u {
    class Variant(val url: String, val height: Int, val codecs: String, val audio: String?)
    class Piece(val number: Long, val url: String, val seconds: Double, val head: String?)
    class Pieces(val all: List<Piece>, val target: Double, val over: Boolean)

    private fun attr(line: String, name: String) = Regex("(?:^|[:,])$name=(?:\"([^\"]*)\"|([^,]*))").find(line)?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } }
    private fun abs(base: String, url: String) = URI(base).resolve(url).toString()

    fun variants(text: String, base: String): List<Variant> {
        val lines = text.lines().map { it.trim() }
        val sounds = lines.filter { it.startsWith("#EXT-X-MEDIA:") && attr(it, "TYPE") == "AUDIO" }.groupBy { attr(it, "GROUP-ID") }
        return lines.mapIndexedNotNull { i, l ->
            if (!l.startsWith("#EXT-X-STREAM-INF:")) return@mapIndexedNotNull null
            val url = lines.drop(i + 1).firstOrNull { it.isNotEmpty() && !it.startsWith("#") } ?: return@mapIndexedNotNull null
            val group = attr(l, "AUDIO")?.let { sounds[it] }.orEmpty()
            val sound = (group.firstOrNull { attr(it, "DEFAULT") == "YES" } ?: group.firstOrNull())?.let { attr(it, "URI") }
            Variant(abs(base, url), attr(l, "RESOLUTION")?.split('x')?.mapNotNull { it.toIntOrNull() }?.minOrNull() ?: 0, attr(l, "CODECS").orEmpty(), sound?.let { abs(base, it) })
        }
    }

    fun pieces(text: String, base: String): Pieces {
        var number = 0L
        var seconds = 0.0
        var target = 5.0
        var head: String? = null
        val all = mutableListOf<Piece>()
        for (raw in text.lines()) {
            val l = raw.trim()
            when {
                l.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> number = l.substringAfter(':').trim().toLongOrNull() ?: 0
                l.startsWith("#EXT-X-TARGETDURATION:") -> target = l.substringAfter(':').trim().toDoubleOrNull() ?: 5.0
                l.startsWith("#EXTINF:") -> seconds = l.substringAfter(':').substringBefore(',').toDoubleOrNull() ?: 0.0
                l.startsWith("#EXT-X-MAP:") -> head = attr(l, "URI")?.let { abs(base, it) }
                l.isNotEmpty() && !l.startsWith("#") -> { all += Piece(number++, abs(base, l), seconds, head); seconds = 0.0 }
            }
        }
        return Pieces(all, target, "#EXT-X-ENDLIST" in text)
    }

    /** The best that fits, one that carries its own sound if there is one. */
    fun choose(all: List<Variant>, height: Int): Variant {
        val plain = all.filter { it.codecs.isEmpty() || "avc1" in it.codecs }.ifEmpty { all }
        val fit = plain.filter { it.height in 1..height }.ifEmpty { listOf(plain.minBy { it.height }) }
        val top = fit.maxOf { it.height }
        return fit.filter { it.height == top }.let { l -> l.firstOrNull { it.audio == null } ?: l.first() }
    }
}

/** Writes a broadcast piece after piece into one file, or into two when its sound comes apart. */
class Recorder(private val id: String, private val height: Int, private val fromStart: Boolean, private val dir: File, private val find: (String) -> com.vickvam.lumitube.yt.Addresses = YouTube::video, private val tell: suspend (Double, String) -> Unit) {
    private class Track(var url: String, val file: File) { var next = -1L; var headed: String? = null; var seconds = 0.0; var over = false }

    private fun text(url: String) = open(url, 15_000, YouTube.headersFor(url)).let { c ->
        try { if (c.responseCode >= 400) throw IOException("Siaran ditolak (${c.responseCode})"); c.inputStream.bufferedReader().readText() } finally { c.disconnect() }
    }

    private fun choose(): M3u.Variant {
        val a = find(id)
        val hls = a.hls ?: throw IOException("Siaran ini sudah berakhir")
        val all = M3u.variants(text(hls), hls)
        if (all.isEmpty()) throw IOException("Siaran ini tidak bisa direkam")
        return M3u.choose(all, height)
    }

    suspend fun run(chosen: suspend (apart: Boolean, height: Int) -> Unit) {
        val v = choose()
        chosen(v.audio != null, v.height)
        val tracks = listOfNotNull(Track(v.url, File(dir, "$id.video")), v.audio?.let { Track(it, File(dir, "$id.audio")) })
        tracks.forEach { it.file.delete() }
        var bad = 0
        while (tracks.any { !it.over }) {
            coroutineContext.ensureActive()
            var wait = 2.0
            for (t in tracks) try {
                val list = M3u.pieces(text(t.url), t.url)
                if (t.next < 0 && list.all.isNotEmpty()) t.next = if (fromStart) list.all.first().number else list.all.last().number
                // a gap in the list: go on from what there is
                list.all.firstOrNull()?.let { if (t.next < it.number) t.next = it.number }
                for (p in list.all.filter { it.number >= t.next }) { coroutineContext.ensureActive(); append(t, p); t.next = p.number + 1; t.seconds += p.seconds; if (t === tracks[0]) tell(t.seconds, "") }
                if (list.over) t.over = true
                wait = list.target / 2
                bad = 0
            } catch (e: CancellationException) { throw e } catch (e: IOException) {
                if (++bad > 12) { if (t.seconds > 0) return else throw e }
                // addresses run out after some hours: the same pieces have the same numbers in the new ones
                if (bad % 3 == 0) { YouTube.forget(id); runCatching { choose() }.onSuccess { n -> tracks[0].url = n.url; if (tracks.size > 1 && n.audio != null) tracks[1].url = n.audio }.onFailure { if ("berakhir" in it.message.orEmpty()) return } }
                delay(1500L * minOf(bad, 5))
            }
            if (tracks.any { !it.over }) delay((wait.coerceIn(1.0, 6.0) * 1000).toLong())
        }
    }

    private fun append(t: Track, p: M3u.Piece) {
        if (dir.usableSpace < 80_000_000) throw IOException("Ruang penyimpanan tidak cukup")
        FileOutputStream(t.file, true).use { out ->
            if (p.head != null && p.head != t.headed) { out.write(bytes(p.head)); t.headed = p.head }
            out.write(bytes(p.url))
        }
    }

    private fun bytes(url: String): ByteArray {
        val c = open(url, 20_000, YouTube.headersFor(url))
        try { if (c.responseCode >= 400) throw IOException("Siaran ditolak (${c.responseCode})"); return c.inputStream.use { it.readBytes() } } finally { c.disconnect() }
    }
}
