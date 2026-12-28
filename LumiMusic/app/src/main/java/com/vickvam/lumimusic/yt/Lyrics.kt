package com.vickvam.lumimusic.yt

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import kotlin.math.abs

/** One line of a song's words; `at` in seconds, or below 0 when nobody timed them. */
data class Verse(val at: Double, val text: String, val words: List<Word> = emptyList())

/** One word of a line: its letters `from` until `to`, and when it's sung. */
data class Word(val at: Double, val end: Double, val from: Int, val to: Int)

class Lyrics(val verses: List<Verse>, val from: String) {
    val timed = verses.any { it.at >= 0 }
    /** Somebody timed each word, not only the lines */
    val exact = verses.any { it.words.isNotEmpty() }
    /** The lines with their words, whose times are reckoned where nobody wrote them */
    val sung: List<Verse> by lazy { if (!timed) verses else verses.mapIndexed { i, v -> if (v.words.isNotEmpty() || v.text.isEmpty()) v else v.copy(words = Words.paced(v, verses.getOrNull(i + 1)?.at ?: (v.at + 6))) } }
}

object Words {
    private const val HOME = "https://lrclib.net/api"

    /** Words timed one by one from BetterLyrics, else lines timed at LRCLIB, else YouTube Music's own. Null: there are none. */
    fun of(s: Song, page: () -> String?): Lyrics? {
        val lines = java.util.concurrent.FutureTask { runCatching { lrclib(s) } }.also { kotlin.concurrent.thread(block = it::run) }
        val each = runCatching { better(s) }.getOrNull()
        if (each?.exact == true) return each
        val open = lines.get()
        open.getOrNull()?.takeIf { it.timed }?.let { return it }
        each?.takeIf { it.timed }?.let { return it }
        val plain = runCatching { page()?.let(Music::lyrics) }
        plain.getOrNull()?.let { (text, from) -> return Lyrics(text.lines().map { Verse(-1.0, it) }, from.removePrefix("Sumber:").trim().ifEmpty { "YouTube Music" }) }
        open.getOrNull()?.let { return it }
        // no answer from either isn't the same as no words
        if (open.isFailure && plain.isFailure) throw open.exceptionOrNull()!!
        return null
    }

    private fun better(s: Song): Lyrics? {
        fun q(v: String) = URLEncoder.encode(v, "UTF-8")
        val title = cleaned(s.title)
        val who = s.artists.firstOrNull()?.name.orEmpty()
        if (title.isEmpty() || who.isEmpty()) return null
        val c = open("https://lyrics-api.boidu.dev/getLyrics?s=${q(title)}&a=${q(who)}" + (if (s.length > 0) "&d=${s.length.toInt()}" else "") + s.album?.name?.let { "&al=${q(it)}" }.orEmpty(), 7_000, mapOf("Accept" to "application/json"))
        val text = try { if (c.responseCode >= 400) return null; c.inputStream.use { it.bufferedReader().readText() } } finally { c.disconnect() }
        val (v, long) = marked(JSONObject(text).optString("ttml").ifEmpty { return null })
        // the words of another cut would run beside the song
        return if (v.isEmpty() || long > 0 && s.length > 0 && abs(long - s.length) > 5) null else Lyrics(v, "BetterLyrics")
    }

    /** Words in TTML, the way subtitles are written: lines `p` with a `span` for each word or part of one. And how long the song is. */
    fun marked(ttml: String): Pair<List<Verse>, Double> {
        val f = javax.xml.parsers.DocumentBuilderFactory.newInstance()
        if ("<!DOCTYPE" in ttml) return emptyList<Verse>() to 0.0
        val root = f.newDocumentBuilder().parse(ttml.byteInputStream()).documentElement
        fun time(t: String): Double = if (t.isEmpty()) -1.0 else t.removeSuffix("s").split(':').fold(0.0) { a, x -> a * 60 + (x.toDoubleOrNull() ?: 0.0) }
        val lines = root.getElementsByTagName("p")
        val out = mutableListOf<Verse>()
        for (i in 0 until lines.length) {
            val p = lines.item(i) as org.w3c.dom.Element
            val text = StringBuilder(); val words = mutableListOf<Word>()
            val kids = p.childNodes
            for (k in 0 until kids.length) {
                val n = kids.item(k)
                if (n is org.w3c.dom.Element) {
                    // second voices, translations and spellings stand inside too
                    if (n.getAttribute("ttm:role").isNotEmpty()) continue
                    val a = time(n.getAttribute("begin")); val from = text.length
                    text.append(n.textContent.replace(Regex("\\s+"), " "))
                    if (a >= 0) words += Word(a, time(n.getAttribute("end")).coerceAtLeast(a + 0.05), from, text.length)
                } else if (n.nodeType == org.w3c.dom.Node.TEXT_NODE && '\n' !in n.nodeValue) text.append(n.nodeValue)
            }
            val at = time(p.getAttribute("begin")).takeIf { it >= 0 } ?: words.firstOrNull()?.at ?: continue
            if (text.isNotBlank()) out += trimmed(at, text.toString(), words)
        }
        return out.sortedBy { it.at } to time((root.getElementsByTagName("body").item(0) as? org.w3c.dom.Element)?.getAttribute("dur").orEmpty()).coerceAtLeast(0.0)
    }

    private fun ms(t: Double) = Math.round(t * 1000) / 1000.0
    private fun trimmed(at: Double, text: String, words: List<Word>): Verse {
        val cut = text.length - text.trimStart().length
        val t = text.trim()
        return Verse(ms(at), t, words.mapNotNull { w ->
            var a = (w.from - cut).coerceIn(0, t.length); var b = (w.to - cut).coerceIn(a, t.length)
            while (a < b && t[a] == ' ') a++
            while (b > a && t[b - 1] == ' ') b--
            if (a < b) Word(ms(w.at), ms(w.end), a, b) else null
        })
    }

    /** When each word of a line is probably sung: longer ones take longer, and the line is done a little before the next. */
    fun paced(v: Verse, next: Double): List<Word> {
        val parts = Regex("[\\u3040-\\u30ff\\u3400-\\u9fff]|[^\\s\\u3040-\\u30ff\\u3400-\\u9fff]+").findAll(v.text).map { it.range }.toList()
        if (parts.isEmpty()) return emptyList()
        fun weight(r: IntRange) = 2.0 + (r.last - r.first + 1) + if (v.text[r.last] in ",.?!;") 1.5 else 0.0
        val all = parts.sumOf(::weight)
        val long = minOf((next - v.at) * 0.92, all * 0.13).coerceAtLeast(0.2)
        var t = v.at
        return parts.map { r -> val end = t + long * weight(r) / all; Word(t, end, r.first, r.last + 1).also { t = end } }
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
        val bare = l.replace(STAMP, "")
        val each = EACH.findAll(bare).toList()
        fun of(m: MatchResult) = m.groupValues[1].toInt() * 60 + m.groupValues[2].toDouble()
        val text = StringBuilder(); val words = mutableListOf<Word>()
        text.append(if (each.isEmpty()) bare else bare.substring(0, each[0].range.first).trimStart())
        each.forEachIndexed { i, m ->
            val next = each.getOrNull(i + 1)
            val part = bare.substring(m.range.last + 1, next?.range?.first ?: bare.length)
            if (part.isNotBlank()) words += Word(of(m), next?.let(::of) ?: (of(m) + 0.6), text.length, text.length + part.length)
            text.append(part)
        }
        // times of words are those of one place in the song, so a line that comes again has none
        marks.map { m -> trimmed(of(m), text.toString(), if (marks.size == 1) words else emptyList()) }
    }.sortedBy { it.at }

    fun written(l: Lyrics): String = l.verses.joinToString("\n") { v -> if (v.at < 0) v.text else "[" + stamp(v.at) + "]" + if (v.words.isEmpty()) v.text else v.words.withIndex().joinToString("") { (i, w) ->
        val next = v.words.getOrNull(i + 1)
        "<" + stamp(w.at) + ">" + v.text.substring(w.from, w.to) + (if (next != null && next.at > w.end) "<" + stamp(w.end) + ">" else "") + v.text.substring(w.to, next?.from ?: v.text.length)
    } + "<" + stamp(v.words.last().end) + ">" }
    /** The same for other players: times of lines only. */
    fun plain(l: Lyrics): String = l.verses.joinToString("\n") { v -> (if (v.at < 0) "" else "[%02d:%05.2f]".format(java.util.Locale.ROOT, (v.at / 60).toInt(), v.at % 60)) + v.text }
    private fun stamp(t: Double) = "%02d:%06.3f".format(java.util.Locale.ROOT, (t / 60).toInt(), t % 60)
    fun read(text: String): Lyrics = timed(text).let { t -> if (t.isNotEmpty()) Lyrics(t, "Tersimpan") else Lyrics(text.lines().map { Verse(-1.0, it) }, "Tersimpan") }

    /** The line sung at a moment; -1 before the first. */
    fun lineAt(v: List<Verse>, at: Double): Int { var i = -1; for ((n, x) in v.withIndex()) if (x.at in 0.0..at + 0.25) i = n; return i }

    /** A title without what's only on YouTube: "(Official Music Video)", "[Lyrics]". */
    fun cleaned(t: String) = t.replace(Regex("[(\\[][^)\\]]*(?i:official|video|lyric|lirik|audio|visualizer|mv|hd|4k)[^)\\]]*[)\\]]"), "").replace(Regex("(?i)\\b(official (music )?video|official audio|lyric video|video lirik)\\b"), "").trim(' ', '-', '|')

    private val EACH = Regex("<(\\d{1,3}):(\\d{1,2}(?:\\.\\d{1,3})?)>")
    private val STAMP = Regex("\\[(\\d{1,3}):(\\d{1,2}(?:\\.\\d{1,3})?)]")
}
