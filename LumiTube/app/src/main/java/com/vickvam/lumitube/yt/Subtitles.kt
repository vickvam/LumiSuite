// Adapted from Sonavelt (https://github.com/Agapenordev/sonavelt), MIT License, Copyright (c) 2026 Agapenordev.
// See THIRD_PARTY.md for the full notice.
// Subtitles of a video: reading YouTube's file of them, and which belong to a moment. Port of subtitles.rs.
package com.vickvam.lumitube.yt

data class Cue(val from: Double, val to: Double, val text: String)

/** One language a video has subtitles in. `name`: "English", "English (auto-generated)". */
data class Caption(val lang: String, val name: String = "", val auto: Boolean = false, val url: String = "") {
    /** What's remembered of it: the language, and whether it's the one YouTube heard. */
    val key get() = if (auto) "$lang:auto" else lang
}

/** The one to show for what you chose on another video: the same kind if there is one, in the nearest dialect. */
fun pickCaption(all: List<Caption>, key: String): Caption? {
    val lang = key.removeSuffix(":auto")
    val auto = lang != key
    return all.filter { key.isNotEmpty() && it.lang.substringBefore('-') == lang.substringBefore('-') }.minWithOrNull(compareBy({ it.auto != auto }, { it.lang != lang }))
}

/** What can be shown: what the video has, and Indonesian translated by YouTube when it has none. */
fun withTranslation(all: List<Caption>): List<Caption> {
    if (all.isEmpty() || all.any { it.lang.startsWith("id") && !it.auto }) return all
    val from = all.firstOrNull { !it.auto && it.lang.startsWith("en") } ?: all.firstOrNull { !it.auto } ?: all.first()
    if (from.lang.startsWith("id")) return all
    return listOf(Caption("id", "Indonesia (terjemahan otomatis)", true, from.url.replace(Regex("&tlang=[^&]*"), "") + "&tlang=id")) + all
}

fun loadSubtitles(c: Caption): List<Cue> = parseSubtitles(fetchBytes(c.url)?.decodeToString() ?: throw java.io.IOException("Subtitle gagal dimuat"))

fun parseSubtitles(xml: String): List<Cue> = xml.split("<text ").drop(1).mapNotNull { part ->
    val tag = part.substringBefore('>')
    fun attr(name: String) = tag.substringAfter("$name=\"", "").substringBefore('"').toDoubleOrNull()
    val from = attr("start") ?: return@mapNotNull null
    // escaped twice: once as text, once as XML
    val text = entities(entities(part.substringAfter('>', "").substringBefore("</text>"))).lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
    if (text.isEmpty()) null else Cue(from, from + (attr("dur") ?: 3.0), text)
}

/** What to show at `at`: the last one said, under the one before while that still lasts. Those YouTube heard overlap. */
fun cuesAt(cues: List<Cue>, at: Double): List<Cue> {
    val end = cues.binarySearch { if (it.from <= at) -1 else 1 }.let { -it - 1 }
    if (end == 0 || cues[end - 1].to <= at) return emptyList()
    return cues.subList(if (end > 1 && cues[end - 2].to > at) end - 2 else end - 1, end)
}
