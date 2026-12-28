package com.vickvam.lumimusic.yt

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import kotlin.math.abs

/** One line of a song's words; `at` in seconds, or below 0 when nobody timed them. */
data class Verse(val at: Double, val text: String)

class Lyrics(val verses: List<Verse>, val from: String) { val timed get() = verses.any { it.at >= 0 } }

object Words {
    private const val HOME = "https://lrclib.net/api"

    /** Timed words from LRCLIB when it has them, else YouTube Music's own. Null: there are none. */
    fun of(s: Song, page: () -> String?): Lyrics? {
        val open = runCatching { lrclib(s) }
        open.getOrNull()?.takeIf { it.timed }?.let { return it }
        val plain = runCatching { page()?.let(Music::lyrics) }
        plain.getOrNull()?.let { (text, from) -> return Lyrics(text.lines().map { Verse(-1.0, it) }, from.removePrefix("Sumber:").trim().ifEmpty { "YouTube Music" }) }
        open.getOrNull()?.let { return it }
        // no answer from either isn't the same as no words
        if (open.isFailure && plain.isFailure) throw open.exceptionOrNull()!!
        return null
    }

    private fun lrclib(s: Song): Lyrics? {
        fun q(v: String) = URLEncoder.encode(v, "UTF-8")
        val title = cleaned(s.title)
        val who = s.artists.firstOrNull()?.name.orEmpty()
        if (title.isEmpty()) return null
        val c = open("$HOME/search?track_name=${q(title)}" + if (who.isNotEmpty()) "&artist_name=${q(who)}" else "", 9_000)
        val text = try { if (c.responseCode >= 400) throw java.io.IOException("Lirik belum bisa diambil (${c.responseCode})"); c.inputStream.use { it.bufferedReader().readText() } } finally { c.disconnect() }
        return best(JSONArray(text).objects(), s.length)
    }

    /** The one nearest in length, timed ones first: the same song comes in cuts of different lengths. */
    fun best(all: List<JSONObject>, length: Double): Lyrics? {
        fun off(o: JSONObject) = if (length <= 0) 0.0 else abs(o.optDouble("duration", 0.0) - length)
        fun text(o: JSONObject, k: String) = if (o.isNull(k)) "" else o.optString(k)
        all.filter { text(it, "syncedLyrics").isNotBlank() && off(it) < 4 }.minByOrNull(::off)?.let { return Lyrics(timed(text(it, "syncedLyrics")), "LRCLIB") }
        all.filter { text(it, "plainLyrics").isNotBlank() && off(it) < 12 }.minByOrNull(::off)?.let { return Lyrics(text(it, "plainLyrics").lines().map { l -> Verse(-1.0, l) }, "LRCLIB") }
        return null
    }

    /** "[01:02.34] words"; a line may have several times. */
    fun timed(lrc: String): List<Verse> = lrc.lines().flatMap { l ->
        val marks = STAMP.findAll(l).toList()
        val text = l.replace(STAMP, "").replace(Regex("<\\d+:\\d+(?:\\.\\d+)?>"), "").trim()
        marks.map { m -> Verse(m.groupValues[1].toInt() * 60 + m.groupValues[2].toDouble(), text) }
    }.sortedBy { it.at }

    fun written(l: Lyrics): String = l.verses.joinToString("\n") { v -> if (v.at < 0) v.text else "[%02d:%05.2f]".format(java.util.Locale.ROOT, (v.at / 60).toInt(), v.at % 60) + v.text }
    fun read(text: String): Lyrics = timed(text).let { t -> if (t.isNotEmpty()) Lyrics(t, "Tersimpan") else Lyrics(text.lines().map { Verse(-1.0, it) }, "Tersimpan") }

    /** The line sung at a moment; -1 before the first. */
    fun lineAt(v: List<Verse>, at: Double): Int { var i = -1; for ((n, x) in v.withIndex()) if (x.at in 0.0..at + 0.25) i = n; return i }

    /** A title without what's only on YouTube: "(Official Music Video)", "[Lyrics]". */
    fun cleaned(t: String) = t.replace(Regex("[(\\[][^)\\]]*(?i:official|video|lyric|lirik|audio|visualizer|mv|hd|4k)[^)\\]]*[)\\]]"), "").replace(Regex("(?i)\\b(official (music )?video|official audio|lyric video|video lirik)\\b"), "").trim(' ', '-', '|')

    private val STAMP = Regex("\\[(\\d{1,3}):(\\d{1,2}(?:\\.\\d{1,3})?)]")
}
