package com.vickvam.lumibox

import com.vickvam.lumibox.free.FreeFilms
import kotlinx.serialization.Serializable

/*
 * What the app shows and where it comes from. The pages and the player know only the types in this file.
 *
 * Your own catalogue goes into the folder `api`: a class `Api` there, without anything to fill in when it's made, that is a `Source`.
 * It's found by its name, so nothing else has to be changed. As long as the folder is empty, the free films of `free/` stand there.
 * `api/README.md` explains it step by step.
 */

/** A film, or a series when `series`. Only `id` and `title` are needed; what is null or empty simply isn't shown. */
@Serializable
data class Film(
    val id: String,
    val title: String,
    /** An upright picture, about 2:3, and a lying one, 16:9. An https address, or "file:///android_asset/…" */
    val poster: String? = null,
    val wide: String? = null,
    /** True when the title already stands in the poster; otherwise it's written over it */
    val titled: Boolean = false,
    val series: Boolean = false,
    val about: String = "",
    val year: Int? = null,
    /** From which age: 0 for everyone. Profiles for children see up to 7 */
    val age: Int? = null,
    /** Length of a film, in minutes */
    val minutes: Int? = null,
    /** For a series: how much there is, as "2 Musim" */
    val amount: String = "",
    val genres: List<String> = emptyList(),
    /** Two or three words on how it feels: "Lucu", "Menegangkan" */
    val mood: List<String> = emptyList(),
    val cast: List<String> = emptyList(),
    val makers: List<String> = emptyList(),
    /** Where it comes from and on what terms, shown at the bottom of its page */
    val credit: String = "",
    /** The page that is shared */
    val link: String? = null,
    /** The second at which a nice scene begins, for the preview and for Klip */
    val scene: Int = 0,
)

/** How a row looks: posters, the ten most watched with their number, or lying pictures. */
enum class RowStyle { Posters, Ranked, Wide }
@Serializable data class Shelf(val title: String, val films: List<Film>, val shape: RowStyle = RowStyle.Posters)

/** The first page. `heroes`: the large ones at the top, one to six. */
@Serializable data class Home(val heroes: List<Film>, val shelves: List<Shelf>)

@Serializable data class Episode(val id: String, val number: Int, val title: String, val about: String = "", val minutes: Int? = null, val picture: String? = null, val scene: Int = 0)
@Serializable data class Season(val name: String, val episodes: List<Episode>)

/** What the page of one film shows beside the film itself. */
@Serializable data class Details(val film: Film, val seasons: List<Season> = emptyList(), val similar: List<Film> = emptyList())

/** One file or address of the video. `height`: 1080, 720, …; 0 for one that holds several (HLS, DASH), which then follow the network. */
@Serializable data class Video(val url: String, val height: Int = 0)
/** `language`: as "id" or "en". SRT, WebVTT, TTML and SSA. */
@Serializable data class Subtitle(val url: String, val language: String, val name: String)
/** From second to second */
@Serializable data class Part(val from: Double, val to: Double)

/** What is needed to play it. The parts and `credits` are for "Lewati Intro", "Lewati Ringkasan" and the next episode; without them those don't come. */
@Serializable
data class Stream(
    val videos: List<Video>,
    val subtitles: List<Subtitle> = emptyList(),
    /** Sent with every request for the video, as "Authorization" */
    val headers: Map<String, String> = emptyMap(),
    val intro: Part? = null,
    val recap: Part? = null,
    /** The second at which the credits begin */
    val credits: Double? = null,
    /** False: "Download" isn't offered */
    val download: Boolean = true,
)

/** A catalogue. Every function may take its time and may throw: an `IOException` with a sentence is shown as it is, with "Coba lagi". */
interface Source {
    /** Said in the settings: where the films come from */
    val name: String
    suspend fun home(): Home
    /** The genres behind "Kategori" */
    suspend fun genres(): List<String>
    suspend fun genre(name: String): List<Film>
    /** The page "Baru & Populer" */
    suspend fun fresh(): List<Shelf>
    /** Before anything is typed on the search page */
    suspend fun popular(): List<Film>
    suspend fun search(words: String): List<Film>
    suspend fun details(id: String): Details
    /** Suggested from a film the user liked. Empty when the source has no such thing. */
    suspend fun related(film: Film): List<Film> = emptyList()
    /** Asked for right before it plays, so an address may be valid for a short time only. `episode` is null for a film. */
    suspend fun stream(id: String, episode: String?): Stream
}

object Catalog {
    val source: Source by lazy { runCatching { Class.forName("com.vickvam.lumibox.api.Api").getDeclaredConstructor().newInstance() as Source }.getOrElse { FreeFilms } }
    /** Only the free films: then it's said where they come from */
    val free get() = source === FreeFilms
}

/** Suits a profile for children */
val Film.forKids get() = (age ?: 18) <= 7
fun List<Film>.seen(): List<Film> = if (Store.me.kids) filter { it.forKids } else this
fun Home.seen(): Home = if (!Store.me.kids) this else Home(heroes.seen(), shelves.map { it.copy(films = it.films.seen()) }.filter { it.films.isNotEmpty() })
