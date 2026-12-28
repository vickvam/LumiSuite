// YouTube Music's own pages: home, explore, search, albums, artists, playlists, and the songs that follow a song.
// Every call here blocks: keep it off the main thread.
package com.vickvam.lumimusic.yt

import kotlinx.serialization.Serializable
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/** Somebody or something with a page of its own; `id` is empty when it has none. */
@Serializable data class Link(val name: String, val id: String = "")

/** One song, or a music video. `id` starts with "file:" for one from the phone itself. */
@Serializable
data class Song(
    val id: String, val title: String = "", val artists: List<Link> = emptyList(), val album: Link? = null, val cover: String? = null,
    /** In seconds */
    val length: Double = 0.0,
    /** As YouTube words it: "283 jt pemutaran" */
    val plays: String = "",
    /** A video rather than a recording: its picture is wide */
    val video: Boolean = false, val explicit: Boolean = false,
    /** When you heard it last, in milliseconds */
    val at: Long = 0,
) {
    val by get() = artists.joinToString(", ") { it.name }
    val local get() = id.startsWith("file:")
}

enum class Kind { Album, Playlist, Artist, Page }

/** An album, playlist or artist as it stands in a list. `play`: what to ask for to hear it at once. */
@Serializable
data class Card(val kind: Kind, val id: String, val title: String, val sub: String = "", val cover: String? = null, val play: String? = null, val params: String? = null)

/** A mood or genre: a button with a color. */
data class Mood(val name: String, val id: String, val params: String?, val color: Long)

/** One line of a page: songs or cards or moods, seldom more than one of them. `more`: where the rest of it is. */
class Shelf(val title: String = "", val over: String = "", val songs: List<Song> = emptyList(), val cards: List<Card> = emptyList(), val moods: List<Mood> = emptyList(), val more: Card? = null, val wide: Boolean = false, val text: String = "") {
    val empty get() = songs.isEmpty() && cards.isEmpty() && moods.isEmpty()
}

class Page(val shelves: List<Shelf>, val more: String? = null, val chips: List<Mood> = emptyList())

/** An album or playlist with its songs. */
class Tracks(val card: Card, val by: List<Link>, val about: String, val counts: String, val songs: List<Song>, val more: String?, val others: List<Shelf> = emptyList())

class Artist(val id: String, val name: String, val picture: String?, val fans: String, val about: String, val shuffle: String?, val radio: String?, val shelves: List<Shelf>)

/** What a search found. `top`: the best of all, with some of its songs. */
class Found(val top: Card?, val topSong: Song?, val shelves: List<Shelf>, val more: String?)

class Ideas(val words: List<String>, val songs: List<Song>, val cards: List<Card>)

/** What follows a song. `lyrics` and `related` are pages to ask for. */
class Follow(val songs: List<Song>, val more: String?, val lyrics: String?, val related: String?)

enum class Search(val label: String, val params: String?) {
    All("Semua", null), Songs("Lagu", "EgWKAQIIAWoKEAkQBRAKEAMQBA=="), Videos("Video", "EgWKAQIQAWoKEAkQChAFEAMQBA=="), Albums("Album", "EgWKAQIYAWoKEAkQChAFEAMQBA=="),
    Artists("Artis", "EgWKAQIgAWoKEAkQChAFEAMQBA=="), Lists("Playlist", "EgeKAQQoAEABagoQAxAEEAoQCRAF"), Picked("Playlist unggulan", "EgeKAQQoADgBagwQDhAKEAMQBBAJEAU="),
}

object Music {
    @Volatile var region = "ID"
    private const val AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

    /** Asked again by itself when it's refused: that mostly passes the second time. */
    fun ask(endpoint: String, body: JSONObject, signedIn: Boolean = false): JSONObject {
        val text = body.toString()
        var n = 0
        while (true) try {
            val client = JSONObject().put("clientName", "WEB_REMIX").put("clientVersion", "1.20261214.01.00").put("hl", "id").put("gl", region)
            if (!signedIn) YouTube.visitorOrNull()?.let { client.put("visitorData", it) }
            return YouTube.innertube(endpoint, client, JSONObject(text), site = "music.youtube.com", signedIn = signedIn, agent = AGENT)
        } catch (e: IOException) {
            if (e is Refused && e.code == 404 || e is java.net.UnknownHostException || e !is Refused && e !is java.net.SocketException && e !is java.net.SocketTimeoutException && e !is javax.net.ssl.SSLException || ++n > 2) throw e
            if (e is Refused && !signedIn) YouTube.anotherVisitor()
            Thread.sleep(400L * n * n)
        }
    }
    private fun browse(id: String, params: String? = null, signedIn: Boolean = false) = ask("browse", JSONObject().put("browseId", id).apply { if (params != null) put("params", params) }, signedIn)
    private fun further(token: String, signedIn: Boolean = false) = ask("browse", JSONObject().put("continuation", token), signedIn)

    /** The home page, yours when you're signed in; `chip`: that of one mood. */
    fun home(chip: String? = null, more: String? = null): Page {
        val own = Account.signedIn
        val read = { mine: Boolean -> if (more != null) further(more, mine) else browse("FEmusic_home", chip, mine) }
        return parsePage(if (own) runCatching { read(true) }.getOrElse { read(false) } else read(false))
    }
    fun page(id: String, params: String? = null) = parsePage(if (id == "FEmusic_charts") ask("browse", JSONObject().put("browseId", id).put("formData", JSONObject().put("selectedValues", JSONArray().put(region)))) else browse(id, params))
    fun pageMore(token: String) = parsePage(further(token))

    fun search(words: String, kind: Search) = parseSearch(ask("search", JSONObject().put("query", words).apply { kind.params?.let { put("params", it) } }))
    fun searchMore(token: String) = parseSearch(ask("search", JSONObject().put("continuation", token)))
    fun ideas(typed: String): Ideas {
        val a = ask("music/get_search_suggestions", JSONObject().put("input", typed)).opt("contents")
        val rows = under(a, "musicResponsiveListItemRenderer")
        return Ideas(under(a, "searchSuggestionRenderer").map { words(it["suggestion"]) }.filter { it.isNotEmpty() }, rows.mapNotNull(::song), rows.mapNotNull(::cardRow))
    }

    fun set(id: String, params: String? = null, signedIn: Boolean = false): Tracks = parseSet(browse(if (id.startsWith("MPRE") || id.startsWith("VL")) id else "VL$id", params, signedIn), id) ?: throw IOException("Daftar ini tidak tersedia")
    /** All of a long playlist. */
    fun whole(id: String, signedIn: Boolean = false, most: Int = 2000): Tracks {
        val first = set(id, signedIn = signedIn)
        var all = first.songs
        var more = first.more
        while (more != null && all.size < most) { val (s, m) = songsMore(more, signedIn); if (s.isEmpty()) break; all = all + s; more = m }
        return Tracks(first.card, first.by, first.about, first.counts, all.distinctBy { it.id }, null, first.others)
    }
    fun songsMore(token: String, signedIn: Boolean = false): Pair<List<Song>, String?> = further(token, signedIn).let { a -> under(a, "musicResponsiveListItemRenderer").mapNotNull(::song) to next(a) }

    fun artist(id: String): Artist = parseArtist(browse(id), id) ?: throw IOException("Artis ini tidak tersedia")

    /** What to hear after a song or from a list. `list`: "RDAMVM" and the song's id for its radio. */
    fun follow(song: String?, list: String?, params: String? = "wAEB"): Follow = parseFollow(ask("next", JSONObject().put("isAudioOnly", true).put("enablePersistentPlaylistPanel", true).put("tunerSettingValue", "AUTOMIX_SETTING_NORMAL").apply {
        if (song != null) put("videoId", song)
        if (list != null) { put("playlistId", list); if (params != null) put("params", params) }
    }))
    fun followMore(token: String, list: String?): Follow = parseFollow(ask("next", JSONObject().put("continuation", token).put("isAudioOnly", true).put("enablePersistentPlaylistPanel", true).apply { if (list != null) put("playlistId", list) }))
    fun radio(song: String) = follow(song, "RDAMVM$song")

    /** The words of a song as YouTube Music has them: without times. */
    fun lyrics(id: String): Pair<String, String>? = browse(id).let { a -> val d = under(a, "musicDescriptionShelfRenderer").firstOrNull(); words(d["description"]).takeIf { it.isNotEmpty() }?.let { it to words(d["footer"]) } }

    /** The official video of a song that's only a recording. */
    fun clipOf(s: Song): Song? {
        val found = search("${s.title} ${s.by}", Search.Videos).shelves.flatMap { it.songs }
        val who = s.artists.map { it.id }.filter { it.isNotEmpty() }.toSet()
        fun plain(t: String) = t.lowercase().filter { it.isLetterOrDigit() }
        val name = plain(s.title.substringBefore('('))
        val maker = plain(s.artists.firstOrNull()?.name.orEmpty())
        fun theirs(v: Song) = v.artists.any { it.id in who || maker.isNotEmpty() && plain(it.name) == maker }
        // their own upload; else one that says it's the official one
        val fits = found.take(12).filter { name in plain(it.title) }
        return fits.firstOrNull(::theirs) ?: fits.firstOrNull { v -> maker.isNotEmpty() && maker in plain(v.title) && "official" in v.title.lowercase() && "cover" !in v.title.lowercase() }
    }

    // ---------- your own library, read only ----------

    fun me(): Pair<String, String?> = ask("account/account_menu", JSONObject(), true).let { a -> under(a, "activeAccountHeaderRenderer").firstOrNull().let { words(it["accountName"]) to largest(it["accountPhoto"]["thumbnails"]) } }
    fun ownCards(page: String): List<Card> {
        var a = browse(page, signedIn = true)
        val all = mutableListOf<Card>()
        for (n in 0..9) { all += cards(a); a = further(next(a) ?: break, true) }
        return all.distinctBy { it.id }
    }
    fun ownHistory(): List<Song> = under(browse("FEmusic_history", signedIn = true), "musicResponsiveListItemRenderer").mapNotNull(::song).distinctBy { it.id }

    private fun cards(a: Any?) = under(a, "musicTwoRowItemRenderer").mapNotNull(::card) + under(a, "musicResponsiveListItemRenderer").mapNotNull(::cardRow)
}

// ---------- reading the answers ----------

private operator fun Any?.get(key: String): Any? = (this as? JSONObject)?.opt(key)
private fun items(v: Any?): List<Any?> = (v as? JSONArray)?.let { a -> List(a.length()) { a.opt(it) } }.orEmpty()

/** Every value under `key`, however deep: YouTube moves its lists around more often than it renames what's in them. */
private fun under(v: Any?, key: String, out: MutableList<Any?> = mutableListOf()): List<Any?> {
    when (v) {
        is JSONObject -> v.keys().forEach { k -> if (k == key) out += v.opt(k); under(v.opt(k), key, out) }
        is JSONArray -> items(v).forEach { under(it, key, out) }
    }
    return out
}

private fun words(v: Any?): String = plainText((v["simpleText"] ?: v["content"]) as? String ?: items(v["runs"]).joinToString("") { it["text"] as? String ?: "" }).trim()

private fun largest(sources: Any?): String? =
    (items(sources).maxByOrNull { (it["width"] as? Number)?.toInt() ?: 0 }["url"] as? String)?.let { if (it.startsWith("//")) "https:$it" else it }?.takeIf { it.startsWith("https://") }

private fun picture(v: Any?): String? = under(v, "thumbnails").firstNotNullOfOrNull(::largest)

/** Google's pictures come in any size that's asked for. */
fun sized(url: String?, px: Int): String? = when {
    url == null -> null
    "googleusercontent.com" in url || "ggpht.com" in url -> url.substringBeforeLast("=w").substringBeforeLast("=s") + "=w$px-h$px-l90-rj"
    else -> url
}

/** The sharpest there is, for a cover that fills the screen: videos have one that isn't offered in lists, and not all of them. */
fun sharp(url: String, px: Int): String = Regex("^https://i\\d?\\.ytimg\\.com/vi(?:_webp)?/([\\w-]{11})/").find(url)?.let { "https://i.ytimg.com/vi/${it.groupValues[1]}/maxresdefault.jpg" } ?: sized(url, px)!!

private fun next(v: Any?): String? = under(v, "nextContinuationData").firstNotNullOfOrNull { it["continuation"] as? String }
    ?: under(v, "continuationItemRenderer").firstNotNullOfOrNull { it["continuationEndpoint"]["continuationCommand"]["token"] as? String }

/** "3.33" or "1:02:03" in seconds; null for anything else. */
fun seconds(s: String): Double? = s.trim().takeIf { Regex("\\d{1,3}([.:]\\d{2}){1,2}").matches(it) }?.split('.', ':')?.fold(0.0) { sum, p -> sum * 60 + p.toInt() }

private fun browseId(v: Any?): String = v["navigationEndpoint"]["browseEndpoint"]["browseId"] as? String ?: ""

/** What the runs under a title say: who made it, on which album, how long it is and how often it's played. */
private class Said(runs: List<Any?>) {
    val artists: List<Link>
    val album: Link?
    val length: Double
    val plays: String
    init {
        val all = runs.map { (it["text"] as? String).orEmpty() to browseId(it) }
        album = all.firstOrNull { it.second.startsWith("MPRE") }?.let { Link(plainText(it.first), it.second) }
        length = all.firstNotNullOfOrNull { seconds(it.first) } ?: 0.0
        plays = all.map { it.first }.firstOrNull { t -> COUNT.any { it in t } && t.any(Char::isDigit) }.orEmpty()
        val linked = all.filter { it.second.startsWith("UC") || it.second.startsWith("MPLA") }.map { Link(plainText(it.first), it.second.removePrefix("MPLA")) }
        // makers without a page of their own stand there as plain text, before the first dot
        artists = linked.ifEmpty { all.joinToString("") { it.first }.split('•').map { it.trim() }.firstOrNull { t -> t.isNotEmpty() && t !in KINDS && seconds(t) == null && COUNT.none { it in t } && t.toIntOrNull() == null }?.let { listOf(Link(plainText(it))) }.orEmpty() }
    }
    companion object {
        val COUNT = listOf("pemutaran", "ditonton", "audiens", "subscriber", "plays", "views")
        val KINDS = setOf("Lagu", "Video", "Album", "Single", "EP", "Artis", "Playlist", "Episode", "Podcast", "Profil", "Song", "Artist")
    }
}

private fun runs(v: Any?): List<Any?> = items(v["runs"])
private fun explicit(v: Any?) = under(v["badges"] ?: v["subtitleBadges"], "iconType").any { it == "MUSIC_EXPLICIT_BADGE" }
private fun isVideo(v: Any?) = under(v, "musicVideoType").firstOrNull().let { it != null && it != "MUSIC_VIDEO_TYPE_ATV" && it != "MUSIC_VIDEO_TYPE_PRIVATELY_OWNED_TRACK" }

/** A row that is a song. */
fun song(r: Any?): Song? {
    val columns = (items(r["flexColumns"]) + items(r["fixedColumns"])).map { runs((it["musicResponsiveListItemFlexColumnRenderer"] ?: it["musicResponsiveListItemFixedColumnRenderer"])["text"]) }
    val id = (r["playlistItemData"]["videoId"] ?: columns.firstOrNull()?.firstOrNull()["navigationEndpoint"]["watchEndpoint"]["videoId"]) as? String ?: return null
    // greyed out: YouTube doesn't have it any more
    if (r["musicItemRendererDisplayPolicy"] == "MUSIC_ITEM_RENDERER_DISPLAY_POLICY_GREY_OUT") return null
    val rest = columns.drop(1).filter { it.isNotEmpty() }
    val said = Said(rest.flatMapIndexed { i, c -> if (i == 0) c else listOf(DOT) + c })
    val title = columns.firstOrNull().orEmpty().joinToString("") { (it["text"] as? String).orEmpty() }
    return Song(id, plainText(title), said.artists, said.album, picture(r["thumbnail"]), said.length, said.plays, isVideo(columns.firstOrNull()?.firstOrNull()) || isVideo(r["overlay"]), explicit(r))
}
private val DOT: Any = JSONObject().put("text", " • ")

private fun kindOf(id: String): Kind? = when { id.startsWith("MPRE") || id.startsWith("OLAK") -> Kind.Album; id.startsWith("VL") -> Kind.Playlist; id.startsWith("UC") || id.startsWith("MPLAUC") -> Kind.Artist; else -> null }

/** A row that is an album, playlist or artist. */
fun cardRow(r: Any?): Card? {
    val id = browseId(r)
    val columns = items(r["flexColumns"]).map { it["musicResponsiveListItemFlexColumnRenderer"]["text"] }
    return Card(kindOf(id) ?: return null, id.removePrefix("MPLA"), words(columns.firstOrNull()).ifEmpty { return null }, words(columns.getOrNull(1)), picture(r["thumbnail"]), playlist(r["overlay"]), r["navigationEndpoint"]["browseEndpoint"]["params"] as? String)
}

private fun playlist(v: Any?): String? = under(v, "playNavigationEndpoint").firstNotNullOfOrNull { (it["watchPlaylistEndpoint"]["playlistId"] ?: it["watchEndpoint"]["playlistId"]) as? String }

/** A tile that is an album, playlist or artist. */
fun card(t: Any?): Card? {
    val id = browseId(t)
    return Card(kindOf(id) ?: return null, id.removePrefix("MPLA"), words(t["title"]), words(t["subtitle"]), picture(t["thumbnailRenderer"]), playlist(t["thumbnailOverlay"]), t["navigationEndpoint"]["browseEndpoint"]["params"] as? String)
}

/** A tile that is a song or video. */
fun songTile(t: Any?): Song? {
    val to = t["navigationEndpoint"]["watchEndpoint"]
    val said = Said(runs(t["subtitle"]))
    return Song(to["videoId"] as? String ?: return null, words(t["title"]), said.artists, said.album, picture(t["thumbnailRenderer"]), said.length, said.plays, isVideo(to), explicit(t))
}

/** An episode of a podcast. */
private fun episode(m: Any?): Song? {
    val id = (m["onTap"]["watchEndpoint"]["videoId"] ?: m["overlay"].let { under(it, "videoId").firstOrNull() }) as? String ?: return null
    val show = under(m["secondTitle"], "runs").flatMap(::items).firstOrNull()
    return Song(id, words(m["title"]), listOf(Link(words(m["secondTitle"]).ifEmpty { words(m["subtitle"]) }, browseId(show).takeIf { it.startsWith("UC") }.orEmpty())), cover = picture(m["thumbnail"]))
}

private fun mood(b: Any?): Mood? {
    val to = b["clickCommand"]["browseEndpoint"]
    return Mood(words(b["buttonText"]), to["browseId"] as? String ?: return null, to["params"] as? String, (b["solid"]["leftStripeColor"] as? Number)?.toLong() ?: 0)
}

private fun shelf(kind: String, r: Any?): Shelf? {
    val header = r["header"].let { h -> h["musicCarouselShelfBasicHeaderRenderer"] ?: h["musicResponsiveHeaderRenderer"] ?: h["gridHeaderRenderer"] ?: h["musicImmersiveCarouselShelfBasicHeaderRenderer"] }
    val list = items(r["contents"] ?: r["items"])
    val rows = list.map { it["musicResponsiveListItemRenderer"] }
    val tiles = list.map { it["musicTwoRowItemRenderer"] }
    val songs = rows.mapNotNull(::song) + tiles.mapNotNull(::songTile) + list.mapNotNull { episode(it["musicMultiRowListItemRenderer"]) }
    val cards = rows.filter { it["playlistItemData"] == null }.mapNotNull(::cardRow) + tiles.mapNotNull(::card)
    val moods = list.mapNotNull { mood(it["musicNavigationButtonRenderer"]) }
    val to = (header["moreContentButton"]["buttonRenderer"]["navigationEndpoint"] ?: runs(header["title"] ?: r["title"]).firstOrNull()["navigationEndpoint"] ?: r["bottomEndpoint"])["browseEndpoint"]
    val title = words(header["title"] ?: r["title"]).ifEmpty { if (kind == "musicPlaylistShelfRenderer") "" else words(header["title"]) }
    val s = Shelf(title, words(header["strapline"]), songs.distinctBy { it.id }, cards.distinctBy { it.id }, moods, (to["browseId"] as? String)?.let { Card(kindOf(it) ?: Kind.Page, it, title, params = to["params"] as? String) },
        wide = tiles.any { it["aspectRatio"] == "MUSIC_TWO_ROW_ITEM_THUMBNAIL_ASPECT_RATIO_RECTANGLE_16_9" })
    return s.takeIf { !it.empty }
}

private val SHELVES = listOf("musicCarouselShelfRenderer", "musicImmersiveCarouselShelfRenderer", "gridRenderer", "musicShelfRenderer", "musicPlaylistShelfRenderer")

/** The lines of a page, in its order. */
private fun shelves(v: Any?): List<Shelf> {
    val out = mutableListOf<Shelf>()
    fun walk(x: Any?) { when (x) {
        is JSONObject -> { val k = SHELVES.firstOrNull { x.has(it) }; if (k != null) shelf(k, x.opt(k))?.let { out += it } else x.keys().forEach { if (it != "header" && it != "background") walk(x.opt(it)) } }
        is JSONArray -> items(x).forEach(::walk)
    } }
    walk(v)
    return out
}

fun parsePage(a: JSONObject): Page {
    val body = a.opt("continuationContents") ?: a.opt("contents") ?: a
    val list = under(body, "sectionListRenderer").firstOrNull() ?: body["sectionListContinuation"]
    val chips = under(list["header"], "chipCloudChipRenderer").mapNotNull { c -> val to = c["navigationEndpoint"]["browseEndpoint"]; Mood(words(c["text"]), to["browseId"] as? String ?: return@mapNotNull null, to["params"] as? String, 0) }
    // a grid that goes on comes back bare
    val bare = body["gridContinuation"]?.let { shelf("gridRenderer", it) } ?: body["musicPlaylistShelfContinuation"]?.let { shelf("musicPlaylistShelfRenderer", it) } ?: body["musicShelfContinuation"]?.let { shelf("musicShelfRenderer", it) }
    return Page(listOfNotNull(bare) + shelves(list ?: body), items(list["continuations"]).firstNotNullOfOrNull { it["nextContinuationData"]["continuation"] as? String } ?: next(body), chips)
}

fun parseSearch(a: JSONObject): Found {
    val body = a.opt("continuationContents") ?: a.opt("contents") ?: a
    val top = under(body, "musicCardShelfRenderer").firstOrNull()
    val to = top["onTap"] ?: runs(top["title"]).firstOrNull()["navigationEndpoint"]
    val said = Said(runs(top["subtitle"]))
    val list = to["browseEndpoint"]["browseId"] as? String
    val topCard = list?.let { id -> kindOf(id)?.let { Card(it, id, words(top["title"]), words(top["subtitle"]), picture(top["thumbnail"]), under(top["buttons"], "playlistId").firstOrNull() as? String) } }
    val topSong = (to["watchEndpoint"]["videoId"] as? String)?.let { Song(it, words(top["title"]), said.artists, said.album, picture(top["thumbnail"]), said.length, said.plays, isVideo(to)) }
    val with = items(top["contents"]).map { it["musicResponsiveListItemRenderer"] }
    val lines = mutableListOf<Shelf>()
    if (with.any { it != null }) lines += Shelf("", songs = with.mapNotNull(::song), cards = with.filter { it["playlistItemData"] == null }.mapNotNull(::cardRow))
    lines += shelves(body)
    // the mixed answer has each find in a section of its own
    val loose = under(body, "itemSectionRenderer").flatMap { items(it["contents"]) }.map { it["musicResponsiveListItemRenderer"] }
    if (loose.any { it != null }) lines += Shelf("", songs = loose.mapNotNull(::song), cards = loose.filter { it["playlistItemData"] == null }.mapNotNull(::cardRow))
    // under an artist their songs don't say whose they are
    val whose = topCard?.takeIf { it.kind == Kind.Artist }?.let { listOf(Link(it.title, it.id)) }
    return Found(topCard, topSong, lines.filter { !it.empty }.map { l -> if (whose == null || l.songs.none { it.artists.isEmpty() }) l else Shelf(l.title, l.over, l.songs.map { if (it.artists.isEmpty()) it.copy(artists = whose) else it }, l.cards, l.moods, l.more, l.wide) }, next(body))
}

fun parseSet(a: JSONObject, id: String): Tracks? {
    val h = under(a, "musicResponsiveHeaderRenderer").firstOrNull() ?: under(a, "musicDetailHeaderRenderer").firstOrNull() ?: return null
    val cover = picture(h["thumbnail"])
    val by = runs(h["straplineTextOne"]).map { Link(words(JSONObject().put("runs", JSONArray().put(it))), browseId(it)) }.filter { it.name.isNotEmpty() && it.name != "," && it.name != "&" && it.name != "•" }
        .ifEmpty { listOfNotNull((h["facepile"]["avatarStackViewModel"]["text"]["content"] as? String)?.let { Link(it) }) }
    val album = id.startsWith("MPRE")
    val card = Card(if (album) Kind.Album else Kind.Playlist, id, words(h["title"]), listOf(words(h["subtitle"]), by.joinToString(", ") { it.name }).filter { it.isNotEmpty() }.joinToString(" • "), cover, playlist(h["buttons"]) ?: under(h["buttons"], "playlistId").firstOrNull() as? String)
    val list = under(a, if (album) "musicShelfRenderer" else "musicPlaylistShelfRenderer").firstOrNull() ?: under(a, "musicShelfRenderer").firstOrNull()
    // an album doesn't repeat its cover and makers beside each song
    val songs = items(list["contents"]).mapNotNull { song(it["musicResponsiveListItemRenderer"]) }.map { s -> if (!album) s else s.copy(video = false, cover = s.cover ?: cover, artists = s.artists.filter { it.id.isNotEmpty() }.ifEmpty { by }, album = Link(card.title, id)) }
    return Tracks(card, by, under(h["description"], "description").firstOrNull().let(::words), words(h["secondSubtitle"]), songs, next(list), shelves(a.opt("contents")).filter { it.cards.isNotEmpty() })
}

fun parseArtist(a: JSONObject, id: String): Artist? {
    val h = a.opt("header")["musicImmersiveHeaderRenderer"] ?: a.opt("header")["musicVisualHeaderRenderer"] ?: return null
    fun list(v: Any?) = (v["buttonRenderer"]["navigationEndpoint"].let { it["watchEndpoint"] ?: it["watchPlaylistEndpoint"] })["playlistId"] as? String
    val fans = words(h["monthlyListenerCount"]).ifEmpty { words(under(h["subscriptionButton"], "longSubscriberCountText").firstOrNull()) }
    return Artist(id, words(h["title"]), picture(h["thumbnail"] ?: h["foregroundThumbnail"]), fans, words(h["description"]).ifEmpty { words(under(a.opt("contents"), "musicDescriptionShelfRenderer").firstOrNull()["description"]) }, list(h["playButton"]), list(h["startRadioButton"]), shelves(a.opt("contents")))
}

fun parseFollow(a: JSONObject): Follow {
    val panel = under(a, "playlistPanelRenderer").firstOrNull() ?: under(a, "playlistPanelContinuation").firstOrNull()
    val songs = items(panel["contents"]).mapNotNull { c ->
        val v = c["playlistPanelVideoRenderer"] ?: c["playlistPanelVideoWrapperRenderer"]["primaryRenderer"]["playlistPanelVideoRenderer"] ?: return@mapNotNull null
        val said = Said(runs(v["longBylineText"]))
        Song(v["videoId"] as? String ?: return@mapNotNull null, words(v["title"]), said.artists, said.album, picture(v["thumbnail"]), seconds(words(v["lengthText"])) ?: 0.0, said.plays, isVideo(v["navigationEndpoint"]), explicit(v))
    }
    val tabs = under(a, "tabRenderer").mapNotNull { it["endpoint"]["browseEndpoint"]["browseId"] as? String }
    return Follow(songs, (under(panel["continuations"], "continuation").firstOrNull() as? String), tabs.firstOrNull { it.startsWith("MPLY") }, tabs.firstOrNull { it.startsWith("MPTR") })
}
