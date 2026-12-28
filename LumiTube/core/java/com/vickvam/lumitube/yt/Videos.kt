// Adapted from Sonavelt (https://github.com/Agapenordev/sonavelt), MIT License, Copyright (c) 2026 Agapenordev.
// See THIRD_PARTY.md for the full notice.
// YouTube the way its website shows it, signed out: searching for videos, and what a video's page says.
// Port of youtube.rs. The calls block: run them off the main thread.
package com.vickvam.lumitube.yt

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.util.concurrent.FutureTask
import kotlin.concurrent.thread
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** What the home page offers to look into, in the words YouTube is searched with. */
val TOPICS = listOf("Musik", "Berita", "Gaming", "Podcast", "Kuliner", "Teknologi", "Komedi", "Olahraga", "Dokumenter", "Alam", "Otomotif", "Travel")

/** A video in a list. */
@Serializable
data class Clip(
    val id: String,
    val title: String = "",
    val channel: String = "",
    val channelId: String = "",
    val avatar: String? = null,
    /** As YouTube words them: "6.3M views", "7 years ago" */
    val views: String = "",
    val age: String = "",
    val length: Double = 0.0,
    /** When it came out, in seconds since 1970; 0 when only `age` says */
    val published: Long = 0,
    /** Where you stopped watching, in seconds */
    val stopped: Double = 0.0,
    /** When you watched it, in seconds since 1970; 0 when that isn't known */
    val seen: Long = 0,
    /** YouTube showed it as a Short */
    val short: Boolean = false,
    /** Only for paying members of the channel */
    val members: Boolean = false,
    /** Being broadcast right now */
    val live: Boolean = false,
    /** Its chapters, when a search shows them */
    @Transient val segments: List<Chapter> = emptyList(),
) {
    val isShort get() = short || length > 0 && length <= 60 || title.contains("#short", ignoreCase = true)

    /** How old it is at `now`, in words. */
    fun aged(now: Long) = if (published == 0L) age else ago(maxOf(now - published, 0))
}

/** About how many seconds "3 hours ago" is. */
fun since(age: String): Long? {
    val words = age.split(' ').dropWhile { it.toLongOrNull() == null }
    val unit = mapOf("second" to 1L, "minute" to 60L, "hour" to 3600L, "day" to 86400L, "week" to 604_800L, "month" to 2_592_000L, "year" to 31_536_000L)[words.getOrNull(1)?.removeSuffix("s")]
    return unit?.let { it * words[0].toLong() }
}

/** Seconds as YouTube says them: "3 hours ago". */
private fun ago(secs: Long): String {
    val (n, unit) = when {
        secs < 60 -> return "just now"
        secs < 3600 -> secs / 60 to "minute"
        secs < 86400 -> secs / 3600 to "hour"
        secs < 604_800 -> secs / 86400 to "day"
        secs < 2_592_000 -> secs / 604_800 to "week"
        secs < 31_536_000 -> secs / 2_592_000 to "month"
        else -> secs / 31_536_000 to "year"
    }
    return "$n $unit${if (n == 1L) "" else "s"} ago"
}

@Serializable
data class Channel(
    val id: String,
    val name: String = "",
    val avatar: String? = null,
    /** As YouTube words them: "@name", "4.86M subscribers" */
    @Transient val handle: String = "",
    @Transient val subscribers: String = "",
)

/** Videos found, what to ask for the ones after them, and the channels a search found. `orders`: the ones a channel's
 *  videos come in, and what to ask for each. */
class Found(val clips: List<Clip> = emptyList(), val more: String? = null, val channels: List<Channel> = emptyList(), val orders: List<Pair<String, String>> = emptyList(),
    /** Short videos shown apart from the others, playlists, and what to ask for each narrower view of a search. */
    val shorts: List<Clip> = emptyList(), val sets: List<ClipSet> = emptyList(), val chips: Map<String, String> = emptyMap())

enum class ChannelTab { Home, Videos, Shorts, Live, Playlists, Posts }

/** The top of a channel's page, and its Home. */
class ChannelPage(
    val channel: Channel,
    val verified: Boolean,
    val banner: String?,
    val about: String,
    /** "257 videos" */
    val count: String,
    /** The first of its links, and "and 3 more links" */
    val link: Pair<String, String>?,
    val links: String,
    /** What to ask for all it says about itself */
    val more: String?,
    /** The parts it has besides Home, and what to ask for each */
    val tabs: List<Pair<ChannelTab, String>>,
    val shelves: List<ChannelShelf>,
)

/** A line on a channel's Home, or everything on one of its other parts. */
class ChannelShelf(val title: String = "", val clips: List<Clip> = emptyList(), val sets: List<ClipSet> = emptyList(), val posts: List<Post> = emptyList(), val more: String? = null, val shorts: List<Clip> = emptyList(),
    /** The orders it comes in, and what to ask for each */
    val orders: List<Pair<String, String>> = emptyList())

/** A playlist as a channel shows it. `count` is "11 videos". */
data class ClipSet(val id: String, val name: String, val count: String, val cover: String?)

/** Something a channel wrote. */
data class Post(
    val id: String,
    val text: String,
    val links: List<Pair<IntRange, Link>>,
    val age: String,
    val likes: String,
    /** Its pictures, and how wide each is for its height */
    val pictures: List<Pair<String, Float>>,
    val clip: Clip?,
    /** What a poll lets you choose from */
    val choices: List<String>,
)

/** All a channel says about itself. `links`: what each is called, how it reads and where it leads. */
class About(val text: String, val links: List<Triple<String, String, String>>, val address: String, val joined: String, val views: String, val country: String)

data class Comment(
    val id: String,
    val author: String = "",
    val channelId: String = "",
    val avatar: String? = null,
    val text: String = "",
    /** Links in the text, by the characters they cover */
    val links: List<Pair<IntRange, Link>> = emptyList(),
    val age: String = "",
    val likes: String = "",
    /** "3 replies", and what to ask for them */
    val replies: Pair<String, String>? = null,
    val pinned: Boolean = false,
    /** By the video's own channel */
    val creator: Boolean = false,
    /** The channel gave it a heart */
    val heart: Boolean = false,
)

/** `count` is empty when YouTube doesn't say; `orders`: Top and Newest, and what to ask for each. */
class Comments(val count: String = "", val list: List<Comment> = emptyList(), val more: String? = null, val orders: List<Pair<String, String>> = emptyList())

data class Chapter(val title: String, val start: Double, val picture: String? = null)

sealed interface Link {
    /** Seconds into this video */
    data class Time(val at: Double) : Link
    data class Video(val id: String) : Link
    data class Channel(val id: String) : Link
    /** "#kucing", to search for */
    data class Tag(val words: String) : Link
    data class Web(val url: String) : Link
}

/** What a video's page says about it. */
class VideoPage(
    val title: String,
    val views: String,
    val date: String,
    val likes: String,
    val channel: String,
    val channelId: String,
    val avatar: String?,
    val subscribers: String,
    val description: String,
    /** Links in the description, by the characters they cover */
    val links: List<Pair<IntRange, Link>>,
    val related: List<Clip>,
    val chapters: List<Chapter> = emptyList(),
    /** What to ask for the comments; null when they're turned off */
    val comments: String? = null,
    val live: Boolean = false,
    /** What to ask for the live chat */
    val chat: String? = null,
)

/** One message of a live chat. `parts`: text, or the picture of an emoji with its name. */
class Said(val id: String, val name: String, val avatar: String?, val parts: List<Pair<String, String?>>, val role: String, val paid: String, val color: Long)
/** `orders`: how to ask for the top messages and for all, in the first answer. */
class Talk(val list: List<Said>, val more: String?, val waitMs: Long, val orders: List<String> = emptyList())

/** What a video can have, and its place in YouTube's filter. */
val FEATURES = listOf("4K" to 14, "HD" to 4, "HDR" to 25, "Subtitles" to 5, "Creative Commons" to 6, "360°" to 15)
val DATES = listOf("Any time", "Today", "This week", "This month", "This year")
val LENGTHS = listOf("Any length", "Under 3 min", "3 to 20 min", "Over 20 min", "Over an hour")

/** Which videos a search is for. `date` and `length`: the place in `DATES` and `LENGTHS`; `popular`: the most viewed first;
 *  `features`: a bit for each of `FEATURES`; `unwatched`: without what you watched. */
data class Filter(val date: Int = 0, val length: Int = 0, val popular: Boolean = false, val features: Int = 0, val unwatched: Boolean = false) {
    /** As YouTube takes it: a small protobuf in base64. */
    fun params(): String {
        val own = mutableListOf<Int>()
        if (date > 0) own += listOf(0x08, date + 1)
        own += listOf(0x10, 1)
        if (length > 0) own += listOf(0x18, listOf(4, 5, 2, 2)[length - 1])
        for ((_, field) in FEATURES.filterIndexed { i, _ -> features shr i and 1 == 1 }) {
            val key = field shl 3
            // a number over 127 takes two bytes
            own += if (key < 128) listOf(key, 1) else listOf(key and 127 or 128, key shr 7, 1)
        }
        val all = (if (popular) listOf(0x08, 3) else emptyList()) + listOf(0x12, own.size) + own
        return java.util.Base64.getEncoder().encodeToString(ByteArray(all.size) { all[it].toByte() })
    }

    /** The part YouTube doesn't do itself. */
    fun fits(c: Clip) = length != 4 || c.length >= 3600
}

object Videos {
    /** Two-letter country the results are for. */
    @Volatile var region = "ID"

    /** Search for channels only. */
    private const val CHANNELS_ONLY = "EgIQAg=="
    /** A channel's playlists. */
    private const val PLAYLISTS_TAB = "EglwbGF5bGlzdHPyBgQKAkIA"
    /** Search for videos only, from the last month. */
    private const val NEW_VIDEOS = "EgQIBBAB"
    /** A channel's videos, newest first. */
    private const val VIDEOS_TAB = "EgZ2aWRlb3PyBgQKAjoA"
    /** The search on a channel's page. */
    private const val SEARCH_TAB = "EgZzZWFyY2jyBgQKAloA"


    /** Asked again by itself when it's refused: that mostly passes at the second or third time, with another visitor id. */
    private fun ask(endpoint: String, body: JSONObject, signedIn: Boolean = false, only: String? = null): JSONObject {
        val text = body.toString()
        var n = 0
        while (true) try {
            val client = JSONObject().put("clientName", "WEB").put("clientVersion", "2.20261201.00.00").put("hl", "en").put("gl", region)
            if (!signedIn) YouTube.visitorOrNull()?.let { client.put("visitorData", it) }
            return YouTube.innertube(endpoint, client, JSONObject(text), site = if (n == 2 && !signedIn) "youtubei.googleapis.com" else "www", signedIn = signedIn, agent = BROWSER, only = only)
        } catch (e: java.io.IOException) {
            // what is asked for doesn't exist, or there's no network at all
            if (e is Refused && e.code == 404 || e is java.net.UnknownHostException || e !is Refused && e !is java.net.SocketException && e !is java.net.SocketTimeoutException && e !is javax.net.ssl.SSLException || ++n > 3) throw e
            if (e is Refused && !signedIn) YouTube.anotherVisitor()
            Thread.sleep(400L * n * n)
        }
    }
    private const val BROWSER = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/146.0.0.0 Safari/537.36"

    fun search(query: String, filter: Filter = Filter()): Found {
        fun of(body: JSONObject) = runCatching { found(ask("search", body)).channels }.getOrDefault(emptyList())
        val channels = FutureTask {
            // a search for everything says whether a channel is meant; then there are more like it
            val meant = if (filter == Filter()) of(JSONObject().put("query", query)) else emptyList()
            val more = if (meant.isEmpty()) emptyList() else of(JSONObject().put("query", query).put("params", CHANNELS_ONLY))
            // the ones after it only when somebody watches them
            (meant + more.filter { c -> c.subscribers.any { it in "KMB" } }).distinctBy { it.id }.take(12)
        }
        thread(block = channels::run)
        val f = fitting(found(ask("search", JSONObject().put("query", query).put("params", filter.params()))), filter)
        return Found(f.clips, f.more, channels.get())
    }

    /** Everything a search finds: videos, channels, playlists and Shorts, with the chips that narrow it. */
    fun searchAll(query: String): Found = everything(ask("search", JSONObject().put("query", query)))

    /** One kind of result: the filter as YouTube takes it. */
    fun searchFor(query: String, params: String): Found = everything(ask("search", JSONObject().put("query", query).put("params", params)))

    /** On from a token: the next page, or what a chip leads to. */
    fun searchOn(token: String): Found = everything(ask("search", JSONObject().put("continuation", token)))

    private fun everything(a: JSONObject): Found {
        val f = found(a)
        return Found(
            f.clips.filter { !it.short }, f.more, f.channels, shorts = shortsIn(a), sets = under(a, "lockupViewModel").mapNotNull(::fromSet).distinctBy { it.id },
            chips = under(a, "chipCloudChipRenderer").mapNotNull { c -> (c["navigationEndpoint"]["continuationCommand"]["token"] as? String)?.let { words(c["text"]) to it } }.toMap(),
        )
    }

    /** The results after the ones that came with `more`. */
    fun searchMore(more: String, filter: Filter = Filter()) = fitting(found(ask("search", JSONObject().put("continuation", more))), filter)

    /** Only what the filter lets through, from a few pages further on when that's next to nothing. */
    private fun fitting(first: Found, filter: Filter): Found {
        var clips = first.clips.filter(filter::fits)
        var more = first.more
        for (page in 1..4) {
            if (clips.size >= minOf(first.clips.size, 6)) break
            val next = more?.let { runCatching { found(ask("search", JSONObject().put("continuation", it))) }.getOrNull() } ?: break
            clips = (clips + next.clips.filter(filter::fits)).distinctBy { it.id }
            more = next.more
        }
        return Found(clips, more, first.channels)
    }

    /** New videos on a topic. */
    fun topic(name: String) = found(ask("search", JSONObject().put("query", if (region == "ID" || region == "MY") WORDS[name] ?: name else ENGLISH[name] ?: name).put("params", NEW_VIDEOS)))

    /** What a topic is searched with: its bare name finds songs and channels called that. */
    private val WORDS = mapOf("Musik" to "lagu indonesia terbaru", "Berita" to "berita terkini hari ini", "Gaming" to "gameplay indonesia", "Podcast" to "podcast indonesia", "Kuliner" to "kuliner nusantara", "Teknologi" to "review gadget indonesia",
        "Komedi" to "komedi lucu indonesia", "Olahraga" to "highlight sepak bola", "Dokumenter" to "dokumenter indonesia", "Alam" to "alam indonesia", "Otomotif" to "review mobil motor", "Travel" to "jalan jalan vlog")
    private val ENGLISH = mapOf("Musik" to "music", "Berita" to "news today", "Kuliner" to "cooking", "Teknologi" to "technology", "Komedi" to "comedy", "Olahraga" to "sports highlights", "Dokumenter" to "documentary", "Alam" to "nature", "Otomotif" to "cars")

    /** The home page: `own` (new ones from your channels) among videos related to the `seeds`, those of channels `close`
     *  to you first, or a little of several topics when there are none. YouTube makes no home page for someone signed out. */
    fun feed(seeds: List<String>, own: List<Clip>, close: Map<String, Double>): Found {
        val asks: List<() -> List<Clip>> = if (seeds.isEmpty()) TOPICS.take(5).map { { topic(it).clips } } else seeds.map { { page(it).related } }
        val lists = asks.map { ask -> FutureTask { runCatching(ask) }.also { thread(block = it::run) } }.map { it.get() }
        if (own.isEmpty() && lists.all { it.isFailure }) lists.first().getOrThrow()
        // it goes on from more of yours: see `Tube.find`
        return Found(blend(own, lists.mapNotNull { it.getOrNull() }, close), "feed")
    }

    /** How many disliked a video, by the estimate of Return YouTube Dislike: YouTube itself no longer says. */
    fun dislikes(id: String): String? =
        fetchBytes("https://returnyoutubedislikeapi.com/votes?videoId=$id")?.let { JSONObject(String(it)).optLong("dislikes", -1) }?.takeIf { it >= 0 }?.let(::short)

    fun page(id: String) = parsePage(ask("next", JSONObject().put("videoId", id)), id) ?: throw java.io.IOException("Video ini tidak tersedia")

    fun channel(id: String) = parseChannel(ask("browse", JSONObject().put("browseId", id)), id) ?: throw java.io.IOException("Channel ini tidak tersedia")

    /** A channel's videos, newest first. */
    fun videosOf(id: String): Found {
        val answer = ask("browse", JSONObject().put("browseId", id).put("params", VIDEOS_TAB))
        val page = parseChannel(answer, id) ?: throw java.io.IOException("Channel ini tidak tersedia")
        val tab = under(answer, "richGridRenderer").firstOrNull()
        val found = uploads(tab, page.channel)
        return Found(found.clips, found.more, orders = under(tab["header"], "chipViewModel").mapNotNull { c -> (under(c, "token").firstOrNull() as? String)?.let { ((c["text"] as? String).orEmpty()) to it } })
    }

    /** What a channel has about some words, or more of it: `more` is what the last answer said to ask for. */
    fun searchIn(of: Channel, words: String, more: String? = null): Found {
        val answer = ask("browse", if (more != null) JSONObject().put("continuation", more) else JSONObject().put("browseId", of.id).put("params", SEARCH_TAB).put("query", words))
        val v = answer.opt("contents") ?: answer
        val f = found(v)
        fun own(c: Clip) = if (c.channelId.isEmpty()) c.copy(channel = of.name, channelId = of.id, avatar = of.avatar) else c
        val (short, long) = f.clips.map(::own).partition { it.isShort }
        return Found(long, f.more, shorts = (shortsIn(v).map(::own) + short).distinctBy { it.id }, sets = under(v, "lockupViewModel").mapNotNull(::fromSet).distinctBy { it.id })
    }

    /** One of the other parts of a channel's page, or more of it: `of` is what the page or the part said to ask for. */
    fun partOf(channel: Channel, of: String, further: Boolean): ChannelShelf {
        val answer = ask("browse", if (further) JSONObject().put("continuation", of) else JSONObject().put("browseId", channel.id).put("params", of))
        // the head of the page has more to ask for too
        return shelf(answer.opt("contents") ?: answer, channel)
    }

    /** The broadcast a channel has on the air right now. */
    fun onAir(channel: String): String? = broadcastIn(ask("browse", JSONObject().put("browseId", channel), only = "header.pageHeaderRenderer.content.pageHeaderViewModel.image").opt("header"))

    fun about(more: String) = parseAbout(ask("browse", JSONObject().put("continuation", more))) ?: throw java.io.IOException("Jawaban YouTube tidak terbaca")

    /** A channel's videos in another order, or the ones after those already there. */
    fun channelMore(token: String, of: Channel) = uploads(ask("browse", JSONObject().put("continuation", token)), of)

    /** What was written in a live chat since the last time. */
    fun talk(token: String): Talk = parseTalk(ask("live_chat/get_live_chat", JSONObject().put("continuation", token)))

    fun comments(token: String, id: String) = parseComments(ask("next", JSONObject().put("continuation", token)), id)

    /** A channel's newest long videos with the times they came out, from the feed YouTube keeps for readers. Without lengths. */
    fun newest(channelId: String): List<Clip> {
        val c = open("https://www.youtube.com/feeds/videos.xml?playlist_id=UULF${channelId.removePrefix("UC")}", 12_000)
        try {
            return when (c.responseCode) {
                200 -> parseFeed(c.inputStream.bufferedReader().readText())
                404 -> emptyList() // no long videos at all
                else -> throw java.io.IOException("Tidak bisa terhubung ke YouTube")
            }
        } finally { c.disconnect() }
    }

    /** `newest` from the channel's own page, for when the feeds are down. When they came out is only about right. */
    fun latest(channelId: String, now: Long): List<Clip> = videosOf(channelId).clips.take(15).map { c -> c.copy(published = since(c.age)?.let { now - it } ?: 0) }

    /** What up to 50 videos are called, whose they are and how long: YouTube makes a playlist of any videos you name, and
     *  a playlist says that of each. Those that are gone are left out. */
    fun named(ids: List<String>): List<Clip> {
        val c = open("https://www.youtube.com/watch_videos?video_ids=${ids.joinToString(",")}", 12_000).apply { instanceFollowRedirects = false }
        val to = (try { c.getHeaderField("Location") } finally { c.disconnect() })?.takeIf { "/watch?v=" in it } ?: throw java.io.IOException("Tidak bisa terhubung ke YouTube")
        val list = to.split('?', '&').firstOrNull { it.startsWith("list=") }?.removePrefix("list=")
            // one id that never was a video spoils the whole list
            ?: return if (ids.size < 2) emptyList() else named(ids.take(ids.size / 2)) + named(ids.drop(ids.size / 2))
        return listed(ask("browse", JSONObject().put("browseId", "VL$list")), "")
    }

    /** A public playlist's name and all its videos, a hundred at a time. */
    fun playlist(id: String, signedIn: Boolean = false, most: Int = 5000): Pair<String, List<Clip>> {
        val gone = java.io.IOException("Playlist ini privat atau sudah dihapus")
        var answer = runCatching { ask("browse", JSONObject().put("browseId", "VL$id"), signedIn) }.getOrElse { throw gone }
        val name = answer.opt("metadata")["playlistMetadataRenderer"]["title"] as? String ?: throw gone
        var clips = listed(answer, id)
        // YouTube says how many there are; what stands after them is only proposed
        val said = said(answer)
        if (said != null && next(answer) == null) clips = clips.take(said)
        while (clips.size < most) {
            answer = ask("browse", JSONObject().put("continuation", next(answer) ?: break), signedIn)
            val all = (clips + listed(answer, id)).distinctBy { it.id }
            if (all.size == clips.size) break
            clips = if (said != null) all.take(said) else all
        }
        return plainText(name) to clips
    }

    /** Short videos from a search. */
    fun shorts(words: String): Found { val a = ask("search", JSONObject().put("query", words)); return Found((shortsIn(a) + found(a).clips.filter { it.isShort }).distinctBy { it.id }) }

    /** YouTube's own endless stream of Shorts; yours when you're signed in. Its entries carry no titles: `about` finds them. */
    fun reels(token: String?, signedIn: Boolean): Found {
        val a = ask("reel/reel_watch_sequence", JSONObject().put("sequenceParams", token ?: "CA8%3D"), signedIn)
        val clips = items(a.opt("entries")).mapNotNull { e ->
            val r = e["command"]["reelWatchEndpoint"]
            if (r["videoType"] == "REEL_VIDEO_TYPE_AD" || r["adClientParams"]["isAd"] == true) null else (r["videoId"] as? String)?.takeIf(::isId)?.let { Clip(it, short = true) }
        }
        val more = a.opt("continuation") as? String ?: a.opt("continuationEndpoint").let { it["continuationCommand"]["token"] as? String ?: it["reelWatchSequenceEndpoint"]["sequenceParams"] as? String }
        return Found(clips.distinctBy { it.id }, more?.takeIf { it.isNotBlank() })
    }

    // ---------- signed in: reading your own library ----------

    /** Your home page as YouTube makes it for you. */
    fun ownFeed(more: String? = null): Found {
        val a = ask("browse", if (more != null) JSONObject().put("continuation", more) else JSONObject().put("browseId", "FEwhat_to_watch"), true)
        return Found(found(a).clips.filter { !it.isShort }, next(a), shorts = shortsIn(a))
    }

    /** The new videos of the channels you subscribe to, as YouTube lists them for you. */
    fun ownNews(more: String? = null): Found {
        val a = ask("browse", if (more != null) JSONObject().put("continuation", more) else JSONObject().put("browseId", "FEsubscriptions"), true)
        val f = found(a)
        return Found(f.clips.filter { !it.isShort }, f.more, shorts = (shortsIn(a) + f.clips.filter { it.isShort }).distinctBy { it.id })
    }

    /** All pages of one of your lists, until `most`. */
    private fun <T> pages(id: String, most: Int, key: (T) -> String, read: (JSONObject) -> List<T>): List<T> {
        var a = ask("browse", JSONObject().put("browseId", id), true)
        var all = read(a)
        while (all.size < most) {
            a = ask("browse", JSONObject().put("continuation", next(a) ?: break), true)
            val grown = (all + read(a)).distinctBy(key)
            if (grown.size == all.size) break
            all = grown
        }
        return all.take(most)
    }

    fun ownChannels(): List<Channel> = pages("FEchannels", 3000, { it.id }) { a -> under(a, "channelRenderer").mapNotNull(::fromChannel).distinctBy { it.id } }

    fun ownHistory(most: Int): List<Clip> = pages("FEhistory", most, { it.id }) { a -> dated(a, System.currentTimeMillis() / 1000) }

    /** Your playlists: id and name. */
    fun ownPlaylists(): List<Pair<String, String>> = pages("FEplaylist_aggregation", 200, { it.first }) { a ->
        under(a, "lockupViewModel").filter { it["contentType"] == "LOCKUP_CONTENT_TYPE_PLAYLIST" }.mapNotNull { l -> (l["contentId"] as? String)?.takeIf { it.startsWith("PL") }?.let { it to words(l["metadata"]["lockupMetadataViewModel"]["title"]) } }
    }

    /** Your name and picture. */
    fun me(): Pair<String, String?> {
        val h = under(ask("account/account_menu", JSONObject(), true), "activeAccountHeaderRenderer").firstOrNull()
        return words(h["accountName"]) to largest(h["accountPhoto"]["thumbnails"])
    }

    /** The id of the channel at an address like youtube.com/@name. */
    fun channelAt(address: String): String = Regex("/channel/(UC[\\w-]{22})").find(address)?.groupValues?.get(1)
        ?: under(ask("navigation/resolve_url", JSONObject().put("url", address)), "browseId").firstNotNullOfOrNull { (it as? String)?.takeIf(::isChannel) } ?: throw java.io.IOException("Channel ini tidak tersedia")

    /** All public playlists of a channel by its address, with their videos. */
    fun playlistsOf(channel: String): List<Pair<String, List<Clip>>> {
        val gone = java.io.IOException("Channel ini tidak tersedia")
        val page = runCatching { ask("navigation/resolve_url", JSONObject().put("url", channel)) }.getOrElse { throw gone }
        val id = under(page, "browseId").firstNotNullOfOrNull { (it as? String)?.takeIf(::isChannel) } ?: throw gone
        var answer = ask("browse", JSONObject().put("browseId", id).put("params", PLAYLISTS_TAB))
        val ids = LinkedHashSet<String>()
        while (true) {
            // the head of the page has more to ask for too, but of the channel's description
            val list = answer.opt("contents") ?: answer
            val before = ids.size
            under(list, "lockupViewModel").filter { it["contentType"] == "LOCKUP_CONTENT_TYPE_PLAYLIST" }.mapNotNullTo(ids) { l -> (l["contentId"] as? String)?.takeIf { it.startsWith("PL") } }
            val more = next(list)?.takeIf { ids.size in before + 1..199 } ?: break
            answer = ask("browse", JSONObject().put("continuation", more))
        }
        if (ids.isEmpty()) throw java.io.IOException("Channel ini tidak punya playlist publik")
        return ids.chunked(4).flatMap { some ->
            some.map { FutureTask { runCatching { playlist(it) }.getOrNull() }.also { t -> thread(block = t::run) } }.mapNotNull { it.get() }
        }.filter { it.second.isNotEmpty() }.ifEmpty { throw java.io.IOException("Tidak bisa terhubung ke YouTube") }
    }

    /** "3 videos" at the head of a playlist. */
    private fun said(answer: JSONObject): Int? = under(answer.opt("header"), "metadataParts").flatMap(::items).firstNotNullOfOrNull { p -> Regex("^([\\d,.]+) videos?$").find(words(p["text"]).trim())?.groupValues?.get(1)?.filter { it.isDigit() }?.toIntOrNull() }

    /** The videos of this playlist. Under your own YouTube proposes others in the same shape: those don't lead into the playlist. */
    fun listed(answer: JSONObject, id: String): List<Clip> {
        val raw = under(answer, "lockupViewModel").map { it to fromLockup(it) } + under(answer, "playlistVideoRenderer").map { it to fromSearch(it) }
        fun inside(v: Any?) = under(v, "playlistId").any { it == id } || v["setVideoId"] is String
        val own = if (raw.any { inside(it.first) }) raw.filter { inside(it.first) } else raw
        return own.mapNotNull { it.second }.distinctBy { it.id }
    }

    /** Videos that would fit among these, other ones each time. */
    fun fitting(clips: List<Clip>, most: Int = 6): List<Clip> {
        val there = clips.mapTo(HashSet()) { it.id }
        val lists = clips.filter { !it.isShort }.shuffled().take(3).map { c -> FutureTask { runCatching { page(c.id).related }.getOrDefault(emptyList()) }.also { thread(block = it::run) } }.map { it.get() }
        val good = lists.map { l -> l.filter { !it.isShort && !it.live && !it.members && it.id !in there && it.length in 1.0..5400.0 }.take(12).shuffled() }
        return (0 until 12).flatMap { i -> good.mapNotNull { it.getOrNull(i) } }.distinctBy { it.id }.take(most)
    }
    fun setsLike(name: String, id: String): List<ClipSet> = searchFor(name, "EgIQAw==").sets.filter { it.id != id }.take(10)

}

/** How far down the videos beside one of yours are still about the same: after that YouTube fills up with what's popular. */
private const val NEAR = 12

/** One list of several: first what YouTube puts high beside your videos, beside more than one of them, or by channels you
 *  watch, with one of your channels' new videos in every two. Every video once, no channel twice in nine, and no Shorts. */
fun blend(own: List<Clip>, beside: List<List<Clip>>, close: Map<String, Double>): List<Clip> {
    val related = beside.map { l -> l.filterIndexed { i, c -> !c.isShort && (i < NEAR || c.channelId in close) } }
    val score = HashMap<String, Double>()
    for (l in related) l.forEachIndexed { i, c -> score[c.id] = (score[c.id] ?: (0.15 * (close[c.channelId] ?: 0.0))) + 1.0 / (4 + i) }
    val news = own.distinctBy { it.id }.toMutableList()
    val picks = related.flatten().distinctBy { it.id }.filter { c -> news.none { it.id == c.id } }.sortedByDescending { score[it.id] }.toMutableList()
    val out = mutableListOf<Clip>()
    fun next(from: MutableList<Clip>) = from.firstOrNull { c -> c.channelId.isEmpty() || out.takeLast(8).none { it.channelId == c.channelId } }?.also { from.remove(it) }
    while (true) out += (if (out.size % 2 == 0) next(news) ?: next(picks) else next(picks) ?: next(news)) ?: break
    // all that's left is by the same few: only to fill the page
    return out + (picks + news).take(maxOf(24 - out.size, 0))
}

/** The address of the channel a pasted link or "@name" is of. */
fun channelLink(pasted: String): String? {
    val link = pasted.trim()
    val path = if (link.startsWith("@")) link else link.takeIf { it.startsWith("http") }?.substringAfter("youtube.com/", "") ?: return null
    val parts = path.split('/', '?', '#').filter { it.isNotEmpty() }
    val kind = parts.firstOrNull() ?: return null
    val own = if (kind in listOf("channel", "c", "user") && parts.size > 1) "$kind/${parts[1]}" else kind.takeIf { it.length > 1 && it.startsWith("@") } ?: return null
    return "https://www.youtube.com/$own".takeIf { own.none(Char::isWhitespace) }
}

/** The playlist a pasted link leads to, unless it leads to a video in one. */
fun playlistId(link: String): String? = link.trim().takeIf { it.startsWith("http") }?.substringAfter("youtube.com/playlist?", "")?.split('&', '#')
    ?.firstOrNull { it.startsWith("list=") }?.removePrefix("list=")?.takeIf { id -> id.length > 10 && id.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' || it == '_' } }

/** The video a pasted YouTube link leads to. */
fun videoId(link: String): String? {
    val rest = link.trim().let { l -> listOf("https://", "http://").firstOrNull(l::startsWith)?.let(l::removePrefix) } ?: return null
    val path = rest.substringAfter('/', "")
    val id = when (rest.substringBefore('/').removePrefix("www.").removePrefix("m.")) {
        "youtu.be" -> path
        "youtube.com", "music.youtube.com" -> listOf("shorts/", "embed/", "live/").firstOrNull(path::startsWith)?.let(path::removePrefix)
            ?: path.takeIf { it.startsWith("watch?") }?.removePrefix("watch?")?.split('&')?.firstOrNull { it.startsWith("v=") }?.removePrefix("v=")
        else -> null
    }
    return id?.split('?', '&', '#', '/')?.first()?.takeIf(::isId)
}

fun isId(id: String) = id.length == 11 && id.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' || it == '_' }

/** Null where JSONObject's own would throw: call it on an `Any?`. */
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

/** Text in any of the three ways YouTube writes it. */
private fun words(v: Any?): String =
    plainText((v["simpleText"] ?: v["content"]) as? String ?: items(v["runs"]).joinToString("") { it["text"] as? String ?: "" }).trim()

/** "1:02:03" in seconds. Anything else, like "LIVE", isn't a length. */
fun seconds(s: String): Double? =
    s.split(':').fold(0.0 as Double?) { sum, part -> part.trim().toUIntOrNull()?.let { n -> sum?.let { it * 60 + n.toDouble() } } }?.takeIf { it > 0 }

private fun largest(sources: Any?): String? =
    (items(sources).maxByOrNull { (it["width"] as? Number)?.toInt() ?: 0 }["url"] as? String)?.let { if (it.startsWith("//")) "https:$it" else it }?.takeIf { it.startsWith("https://") }

/** Whose a video is; the first of them when several channels made it together. */
fun maker(v: Any?): Channel {
    val first = under(v, "listItemViewModel").firstOrNull() ?: return Channel(channelId(v), words(v["title"]), largest(v["thumbnail"]["thumbnails"]), subscribers = words(v["subscriberCountText"]))
    // "@name • 12M subscribers", with marks for the direction of the text around each
    val subtitle = words(first["subtitle"]).filter { it !in "\u200E\u200F\u2066\u2067\u2068\u2069" }
    return Channel(channelId(v), words(first["title"]), largest(first["leadingAccessory"]["avatarViewModel"]["image"]["sources"]), subscribers = subtitle.split('•').map { it.trim() }.firstOrNull { " subscriber" in it }.orEmpty())
}

private fun channelId(v: Any?) = under(v, "browseId").firstNotNullOfOrNull { (it as? String)?.takeIf { id -> id.startsWith("UC") } }.orEmpty()

fun found(answer: Any?) = Found(
    (under(answer, "videoRenderer").mapNotNull(::fromSearch) + under(answer, "lockupViewModel").mapNotNull(::fromLockup)).distinctBy { it.id },
    next(answer),
    under(answer, "channelRenderer").mapNotNull(::fromChannel),
)

/** The Shorts on a page. */
fun shortsIn(v: Any?): List<Clip> = under(v, "shortsLockupViewModel").mapNotNull { l ->
    val id = (l["entityId"] as? String)?.takeLast(11)?.takeIf(::isId) ?: under(l["onTap"], "videoId").firstNotNullOfOrNull { (it as? String)?.takeIf(::isId) } ?: return@mapNotNull null
    Clip(id, words(l["overlayMetadata"]["primaryText"]), views = words(l["overlayMetadata"]["secondaryText"] ?: items(l["overlayMetadata"]["secondRow"]["metadataParts"]).firstOrNull()["text"]).substringBefore(" · "), short = true)
}.distinctBy { it.id }

private fun fromSet(l: Any?): ClipSet? {
    if (l["contentType"] != "LOCKUP_CONTENT_TYPE_PLAYLIST") return null
    return ClipSet(
        (l["contentId"] as? String)?.takeIf { it.startsWith("PL") } ?: return null, words(l["metadata"]["lockupMetadataViewModel"]["title"]),
        under(l["contentImage"], "thumbnailBadgeViewModel").firstNotNullOfOrNull { (it["text"] as? String)?.takeIf { t -> t.isNotEmpty() } }.orEmpty(), largest(under(l["contentImage"], "sources").firstOrNull()),
    )
}

/** A history page: each video with about when it was watched, from the day it stands under. */
fun dated(answer: Any?, now: Long): List<Clip> = under(answer, "itemSectionRenderer").flatMap { s ->
    val day = dayOf(words(under(s["header"], "title").firstOrNull()), now)
    (found(s).clips + shortsIn(s)).mapIndexed { i, c -> if (day == 0L) c else c.copy(seen = day - i) }
}.distinctBy { it.id }

/** The end of the day a heading of the history names ("Today", "Monday", "Dec 20", "Dec 20, 2025"), in seconds; 0 when it names none. */
fun dayOf(head: String, now: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): Long {
    val today = java.time.Instant.ofEpochSecond(now).atZone(zone).toLocalDate()
    val day = when (head) {
        "Today" -> today
        "Yesterday" -> today.minusDays(1)
        else -> java.time.DayOfWeek.entries.firstOrNull { it.name.equals(head, true) }?.let { d -> (2L..7L).map(today::minusDays).firstOrNull { it.dayOfWeek == d } }
            ?: Regex("([A-Z][a-z]{2})[a-z]* (\\d{1,2})(?:, (\\d{4}))?").matchEntire(head)?.let { m ->
                val month = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec").indexOf(m.groupValues[1]) + 1
                runCatching { java.time.LocalDate.of(m.groupValues[3].toIntOrNull() ?: today.year, month, m.groupValues[2].toInt()) }.getOrNull()?.let { if (it > today) it.minusYears(1) else it }
            } ?: return 0
    }
    return if (day == today) now - 60 else day.atTime(23, 59).atZone(zone).toEpochSecond()
}

/** What to ask for the rest of a list. */
private fun next(v: Any?): String? = under(v, "continuationItemRenderer").firstNotNullOfOrNull { it["continuationEndpoint"]["continuationCommand"]["token"] as? String }

fun isChannel(id: String) = id.length == 24 && id.startsWith("UC") && id.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' || it == '_' }

private fun fromChannel(v: Any?): Channel? {
    val a = words(v["subscriberCountText"])
    val b = words(v["videoCountText"])
    // YouTube puts the handle where the subscribers belong, and those where the videos do
    val (handle, subscribers) = if (a.startsWith("@")) a to b else "" to a
    return Channel((v["channelId"] as? String)?.takeIf(::isChannel) ?: return null, words(v["title"]), largest(v["thumbnail"]["thumbnails"]), handle, subscribers)
}

/** A list on a channel's own page, which doesn't say whose the videos are. */
private fun uploads(answer: Any?, of: Channel) = Found(
    under(answer, "lockupViewModel").mapNotNull(::fromLockup).distinctBy { it.id }.map { it.copy(channel = of.name, channelId = of.id, avatar = of.avatar) }, next(answer),
)

/** YouTube marks the picture of a channel that is on the air, and it leads to the broadcast. */
fun broadcastIn(v: Any?): String? = under(v, "decoratedAvatarViewModel").firstOrNull { it["liveData"] != null }?.let { a -> under(a, "videoId").firstNotNullOfOrNull { (it as? String)?.takeIf(::isId) } }

fun parseChannel(answer: JSONObject, id: String): ChannelPage? {
    com.vickvam.lumitube.OnAir.say(id, broadcastIn(answer.opt("header")))
    val meta = answer.opt("metadata")["channelMetadataRenderer"]
    val header = answer.opt("header")["pageHeaderRenderer"]["content"]["pageHeaderViewModel"]
    val name = meta["title"] as? String ?: return null
    val parts = under(header, "metadataParts").flatMap(::items).map { words(it["text"]) }
    val channel = Channel(id, plainText(name), largest(meta["avatar"]["thumbnails"]), parts.firstOrNull { it.startsWith("@") }.orEmpty(), parts.firstOrNull { " subscriber" in it }.orEmpty())
    val first = header["attribution"]["attributionViewModel"]
    return ChannelPage(
        channel,
        verified = under(header["title"], "imageName").any { it.toString().startsWith("CHECK_CIRCLE") },
        banner = largest(under(header, "imageBannerViewModel").firstOrNull()["image"]["sources"]),
        about = (meta["description"] as? String).orEmpty().trim(),
        count = parts.firstOrNull { " video" in it && !it.startsWith("@") }.orEmpty(),
        link = described(first["text"], "").second.firstNotNullOfOrNull { it.second as? Link.Web }?.let { words(first["text"]) to it.url },
        links = words(first["suffix"]),
        more = under(header, "continuationCommand").firstNotNullOfOrNull { it["token"] as? String },
        tabs = under(answer, "tabRenderer").mapNotNull { t ->
            val tab = ChannelTab.entries.drop(1).firstOrNull { it.name == t["title"] } ?: return@mapNotNull null
            (t["endpoint"]["browseEndpoint"]["params"] as? String)?.let { tab to it }
        },
        // those of Shorts, members and other channels come out empty
        shelves = under((answer as Any?)["contents"], "shelfRenderer").map { shelf(it, channel, words(it["title"])) }.filter { it.clips.isNotEmpty() || it.sets.isNotEmpty() || it.posts.isNotEmpty() || it.shorts.isNotEmpty() },
    )
}

/** What YouTube calls the orders of a list */
val ORDERS = listOf("Latest", "Popular", "Oldest")

/** The videos, playlists and posts in a part of a channel's page. */
private fun shelf(v: Any?, of: Channel, title: String = ""): ChannelShelf {
    val lockups = under(v, "lockupViewModel")
    return ChannelShelf(
        title,
        // videos made with others say whose they are
        lockups.mapNotNull(::fromLockup).filter { !it.isShort }.distinctBy { it.id }.map { if (it.channel.isEmpty()) it.copy(channel = of.name, channelId = of.id) else it },
        lockups.mapNotNull { l ->
            if (l["contentType"] != "LOCKUP_CONTENT_TYPE_PLAYLIST") return@mapNotNull null
            ClipSet(
                (l["contentId"] as? String)?.takeIf { it.startsWith("PL") } ?: return@mapNotNull null, words(l["metadata"]["lockupMetadataViewModel"]["title"]),
                under(l["contentImage"], "thumbnailBadgeViewModel").firstNotNullOfOrNull { b -> (b["text"] as? String)?.takeIf { " video" in it } }.orEmpty(),
                under(l["contentImage"], "sources").firstNotNullOfOrNull(::largest),
            )
        }.distinctBy { it.id },
        (under(v, "backstagePostRenderer") + under(v, "postRenderer")).mapNotNull(::fromPost).distinctBy { it.id },
        next(v),
        shortsIn(v).map { it.copy(channel = of.name, channelId = of.id, avatar = of.avatar) },
        under(v, "chipViewModel").mapNotNull { c -> (under(c, "token").firstOrNull() as? String)?.let { ((c["text"] as? String).orEmpty()) to it } }.filter { it.first in ORDERS }.distinctBy { it.first },
    )
}

private fun fromPost(v: Any?): Post? {
    val text = StringBuilder()
    val links = mutableListOf<Pair<IntRange, Link>>()
    for (run in items(v["contentText"]["runs"])) {
        val to = run["navigationEndpoint"]
        val video = to["watchEndpoint"]["videoId"] as? String
        val channel = (to["browseEndpoint"]["browseId"] as? String)?.takeIf(::isChannel)
        val link = if (video != null) Link.Video(video) else if (channel != null) Link.Channel(channel) else (to["urlEndpoint"]["url"] as? String)?.let(::outside)?.let(Link::Web)
        val from = text.length
        text.append(run["text"] as? String ?: "")
        if (link != null && text.length > from) links += (from until text.length) to link
    }
    val with = v["backstageAttachment"]
    return Post(
        v["postId"] as? String ?: return null, text.toString(), links, words(v["publishedTimeText"]), words(v["voteCount"]),
        under(with, "backstageImageRenderer").mapNotNull { i ->
            val all = i["image"]["thumbnails"]
            val best = items(all).maxByOrNull { (it["width"] as? Number)?.toInt() ?: 0 }
            val (w, h) = listOf("width", "height").map { (best[it] as? Number)?.toFloat() ?: 0f }
            if (w > 0 && h > 0) largest(all)?.let { it to w / h } else null
        },
        fromSearch(with["videoRenderer"]),
        under(with, "choices").flatMap(::items).map { words(it["text"]) },
    )
}

fun parseAbout(answer: JSONObject): About? {
    val a = under(answer, "aboutChannelViewModel").firstOrNull() ?: return null
    fun said(key: String) = (a[key] as? String).orEmpty()
    val links = items(a["links"]).mapNotNull { l ->
        val link = l["channelExternalLinkViewModel"]
        val reads = words(link["link"])
        val to = under(link["link"], "urlEndpoint").firstNotNullOfOrNull { (it["url"] as? String)?.let(::outside) } ?: "https://$reads".takeIf { reads.isNotEmpty() }
        to?.let { Triple(words(link["title"]), reads, it) }
    }
    return About(said("description").trim(), links, said("displayCanonicalChannelUrl"), words(a["joinedDateText"]), said("viewCountText"), said("country"))
}

fun parseTalk(answer: JSONObject): Talk {
    val all = answer.opt("continuationContents")["liveChatContinuation"]
    val list = items(all["actions"]).mapNotNull { a ->
        val item = a["addChatItemAction"]["item"]
        val r = item["liveChatTextMessageRenderer"] ?: item["liveChatPaidMessageRenderer"] ?: item["liveChatMembershipItemRenderer"] ?: return@mapNotNull null
        val parts = items((r["message"] ?: r["headerSubtext"])["runs"]).mapNotNull { p ->
            (p["text"] as? String)?.let { it to null } ?: p["emoji"]?.let { e -> val name = items(e["shortcuts"]).firstOrNull() as? String ?: ""; if (e["isCustomEmoji"] == true) name.ifEmpty { "□" } to largest(e["image"]["thumbnails"]) else ((e["emojiId"] as? String) ?: name) to null }
        }
        val marks = under(r["authorBadges"], "iconType").mapNotNull { it as? String }
        Said(r["id"] as? String ?: return@mapNotNull null, words(r["authorName"]), largest(r["authorPhoto"]["thumbnails"]), parts,
            when { "OWNER" in marks -> "owner"; "MODERATOR" in marks -> "mod"; items(r["authorBadges"]).any { it["liveChatAuthorBadgeRenderer"]["customThumbnail"] != null } -> "member"; else -> "" },
            words(r["purchaseAmountText"]), (r["bodyBackgroundColor"] as? Number)?.toLong() ?: 0)
    }
    val next = items(all["continuations"]).firstOrNull().let { c -> c["invalidationContinuationData"] ?: c["timedContinuationData"] ?: c["reloadContinuationData"] }
    return Talk(list, next["continuation"] as? String, (next["timeoutMs"] as? Number)?.toLong() ?: 5000,
        under(all["header"], "subMenuItems").flatMap(::items).mapNotNull { o -> under(o["continuation"], "continuation").firstOrNull { it is String } as? String }.filter { it.length > 60 })
}

/** The "#words" in a title. */
fun tags(text: String): List<Pair<IntRange, Link>> = Regex("(?<![\\p{L}\\p{N}_&/])#[\\p{L}\\p{N}_]{2,}").findAll(text).map { it.range to Link.Tag(it.value) }.toList()

fun parseComments(answer: JSONObject, id: String): Comments {
    val header = under(answer, "commentsHeaderRenderer").firstOrNull()
    val bodies = under(answer, "commentEntityPayload").associateBy { it["properties"]["commentId"] as? String }
    val hearts = under(answer, "engagementToolbarStateEntityPayload").filter { it["heartState"] == "TOOLBAR_HEART_STATE_HEARTED" }.mapNotNull { it["key"] as? String }.toSet()
    // the replies to a comment come without the thread around them
    val threads = under(answer, "commentThreadRenderer").ifEmpty { under(answer, "commentViewModel") }
    val list = threads.mapNotNull { t ->
        val view = under(t, "commentViewModel").firstOrNull { it["commentId"] is String } ?: t
        val body = bodies[view["commentId"] as? String ?: return@mapNotNull null] ?: return@mapNotNull null
        val author = body["author"]
        val replies = t["replies"]["commentRepliesRenderer"]
        val (text, links) = described(body["properties"]["content"], id)
        Comment(
            id = body["properties"]["commentId"] as String,
            author = (author["displayName"] as? String).orEmpty(),
            channelId = (author["channelId"] as? String).orEmpty(),
            avatar = (author["avatarThumbnailUrl"] as? String)?.takeIf { it.startsWith("https://") },
            text = text,
            links = links,
            age = (body["properties"]["publishedTime"] as? String).orEmpty(),
            likes = (body["toolbar"]["likeCountNotliked"] as? String).orEmpty().trim(),
            replies = next(replies)?.let { words(replies["viewReplies"]["buttonRenderer"]["text"]) to it },
            pinned = view["pinnedText"] is String,
            creator = author["isCreator"] == true,
            heart = view["toolbarStateKey"] as? String in hearts,
        )
    }
    // the threads carry the way to their replies: only what stands after them leads on
    val more = under(answer, "continuationItems").mapNotNull { items(it).lastOrNull()["continuationItemRenderer"] }.firstNotNullOfOrNull {
        (it["continuationEndpoint"] ?: it["button"]["buttonRenderer"]["command"])["continuationCommand"]["token"] as? String
    }
    return Comments(
        words(header["countText"]).takeWhile { it in '0'..'9' || it in ",.KM" }, list, more,
        under(header, "subMenuItems").flatMap(::items).mapNotNull { o -> (o["serviceEndpoint"]["continuationCommand"]["token"] as? String)?.let { (o["title"] as? String).orEmpty() to it } },
    )
}

/** Undo the escapes of XML. */
fun entities(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'").replace("&amp;", "&")

/** The videos in a channel's feed. */
fun parseFeed(xml: String): List<Clip> = xml.split("<entry>").drop(1).mapNotNull { entry ->
    fun tag(name: String) = entry.substringAfter("<$name>", "").substringBefore("</").trim()
    val views = entry.substringAfter("<media:statistics views=\"", "").substringBefore('"').toLongOrNull()
    Clip(
        id = tag("yt:videoId").takeIf(::isId) ?: return@mapNotNull null,
        title = plainText(entities(tag("title"))),
        channel = plainText(entities(tag("name"))),
        channelId = tag("yt:channelId").takeIf(::isChannel) ?: return@mapNotNull null,
        views = views?.let { "${short(it)} view${if (it == 1L) "" else "s"}" }.orEmpty(),
        published = runCatching { java.time.OffsetDateTime.parse(tag("published")).toEpochSecond() }.getOrNull() ?: return@mapNotNull null,
    )
}

/** 1234567 as "1.2M". */
fun short(n: Long): String {
    fun tenth(unit: Long) = "${n / unit}" + (n / (unit / 10) % 10).let { if (it == 0L) "" else ".$it" }
    return when {
        n < 1000 -> "$n"
        n < 10_000 -> tenth(1000) + "K"
        n < 1_000_000 -> "${n / 1000}K"
        n < 10_000_000 -> tenth(1_000_000) + "M"
        n < 1_000_000_000 -> "${n / 1_000_000}M"
        else -> tenth(1_000_000_000) + "B"
    }
}

/** "1,848,951,425 views" as lists word it: "1.8B views". */
fun brief(views: String): String = views.substringBefore(' ').replace(",", "").toLongOrNull()?.let { "${short(it)} ${views.substringAfter(' ')}" } ?: views

/** A search result. Premieres have no length and are left out: they can't be played yet. */
private fun fromSearch(v: Any?): Clip? = Clip(
    id = (v["videoId"] as? String)?.takeIf(::isId) ?: return null,
    title = words(v["title"]),
    channel = words(v["ownerText"] ?: v["shortBylineText"]),
    channelId = channelId(v["ownerText"] ?: v["shortBylineText"]),
    avatar = largest(v["channelThumbnailSupportedRenderers"]["channelThumbnailWithLinkRenderer"]["thumbnail"]["thumbnails"]),
    views = words(v["shortViewCountText"]),
    age = words(v["publishedTimeText"]),
    live = badge(v, "BADGE_STYLE_TYPE_LIVE_NOW"),
    length = seconds(words(v["lengthText"])) ?: if (badge(v, "BADGE_STYLE_TYPE_LIVE_NOW")) 0.0 else return null,
    members = badge(v, "BADGE_STYLE_TYPE_MEMBERS_ONLY"),
    stopped = watched(v, seconds(words(v["lengthText"]))),
    segments = under(v["expandableMetadata"], "macroMarkersListItemRenderer").mapNotNull { m ->
        val at = m["onTap"]["watchEndpoint"]["startTimeSeconds"] as? Number ?: 0
        words(m["title"]).takeIf { it.isNotEmpty() && m["timeDescription"] != null }?.let { Chapter(it, at.toDouble(), largest(m["thumbnail"]["thumbnails"])) }
    }.distinctBy { it.start },
)

private fun badge(v: Any?, style: String) = items(v["badges"]).any { it["metadataBadgeRenderer"]["style"] == style }

/** Where a signed-in list says you stopped, in seconds. */
private fun watched(v: Any?, length: Double?): Double =
    ((under(v, "percentDurationWatched") + under(v["contentImage"], "startPercent")).firstNotNullOfOrNull { it as? Number }?.toDouble() ?: 0.0) / 100 * (length ?: 0.0)

/** A related video, or one in any of YouTube's newer lists. */
fun fromLockup(v: Any?): Clip? {
    if (v["contentType"] != "LOCKUP_CONTENT_TYPE_VIDEO") return null
    val id = (v["contentId"] as? String)?.takeIf(::isId) ?: return null
    val marks = under(v["contentImage"], "thumbnailBadgeViewModel")
    val live = marks.any { it["badgeStyle"] == "THUMBNAIL_OVERLAY_BADGE_STYLE_LIVE" }
    val length = marks.firstNotNullOfOrNull { (it["text"] as? String)?.let(::seconds) } ?: if (live) 0.0 else return null
    val meta = v["metadata"]["lockupMetadataViewModel"]
    var (channel, views, age) = listOf("", "", "")
    for (part in under(meta["metadata"], "metadataParts").flatMap(::items)) {
        val text = words(part["text"])
        val label = part["accessibilityLabel"] as? String ?: text
        when {
            label.endsWith(" ago") -> age = label
            " watching" in text -> views = text
            " view" in label || " view" in text -> views = if (" view" in text) text else "$text views"
            channel.isEmpty() -> channel = text
        }
    }
    // the still of a Short is cut in a way of its own
    val short = under(v["contentImage"], "url").any { "sqp=-oaymwF" in it.toString() }
    broadcastIn(meta["image"])?.let { com.vickvam.lumitube.OnAir.say(channelId(meta), it) }
    return Clip(id, words(meta["title"]), channel, channelId(meta), largest(under(meta["image"], "sources").firstOrNull()), views, age, length, stopped = watched(v, length), short = short, live = live,
        members = under(v["metadata"], "badgeStyle").any { it == "BADGE_MEMBERS_ONLY" })
}

fun parsePage(answer: JSONObject, id: String): VideoPage? {
    val main = under(answer, "videoPrimaryInfoRenderer").firstOrNull() ?: return null
    val side = under(answer, "videoSecondaryInfoRenderer").firstOrNull() ?: return null
    val owner = maker(side["owner"]["videoOwnerRenderer"])
    val likes = under(main, "likeButtonViewModel").flatMap { under(it, "title") }.firstNotNullOfOrNull { it as? String }.orEmpty()
    val (description, links) = described(side["attributedDescription"], id)
    // the ones the channel wrote before those YouTube made up
    val chapters = under(answer, "markersMap").flatMap(::items).sortedBy { it["key"] != "DESCRIPTION_CHAPTERS" }.map { l ->
        items(l["value"]["chapters"]).mapNotNull { c -> c["chapterRenderer"].let { r -> (r["timeRangeStartMillis"] as? Number)?.let { Chapter(words(r["title"]), it.toDouble() / 1000, largest(r["thumbnail"]["thumbnails"])) } } }
    }.firstOrNull { it.size > 1 }.orEmpty().let { all ->
        // the list beside the video has a picture of each moment
        val seen = under(answer, "macroMarkersListItemRenderer").mapNotNull { m -> largest(m["thumbnail"]["thumbnails"])?.let { ((m["onTap"]["watchEndpoint"]["startTimeSeconds"] as? Number)?.toDouble() ?: 0.0) to it } }.toMap()
        all.map { c -> seen[c.start]?.let { c.copy(picture = it) } ?: c }
    }
    return VideoPage(
        title = words(main["title"]),
        views = words(main["viewCount"]["videoViewCountRenderer"]["viewCount"]),
        date = words(main["dateText"]),
        // "Like" stands there when the count is hidden
        likes = likes.takeIf { it.isNotEmpty() && it[0] in '0'..'9' }.orEmpty(),
        channel = owner.name,
        channelId = owner.id,
        avatar = owner.avatar,
        subscribers = owner.subscribers,
        description = description,
        links = links,
        related = under((answer as Any?)["contents"]["twoColumnWatchNextResults"]["secondaryResults"], "lockupViewModel").mapNotNull(::fromLockup).filter { it.id != id }.distinctBy { it.id },
        chapters = chapters,
        live = main["viewCount"]["videoViewCountRenderer"]["isLive"] == true,
        // the menu for "top" and "all" has tokens too, but they don't say of which video; the first answer has whole ones
        chat = under(answer, "liveChatRenderer").firstOrNull { it["isReplay"] != true }?.let { r -> under(r["continuations"], "continuation").firstOrNull { it is String } as? String },
        comments = next(under(answer, "itemSectionRenderer").firstOrNull { it["sectionIdentifier"] == "comment-item-section" }),
    )
}

/** A description or a comment, and its links, which YouTube places the way Kotlin counts characters. */
fun described(v: Any?, id: String): Pair<String, List<Pair<IntRange, Link>>> {
    val text = v["content"] as? String ?: ""
    val links = items(v["commandRuns"]).mapNotNull { run ->
        val from = (run["startIndex"] as? Number)?.toInt() ?: return@mapNotNull null
        val to = from + ((run["length"] as? Number)?.toInt() ?: return@mapNotNull null)
        val command = run["onTap"]["innertubeCommand"]
        val video = command["watchEndpoint"]["videoId"] as? String
        val browse = command["browseEndpoint"]["browseId"] as? String
        val link = when {
            video == id -> Link.Time((command["watchEndpoint"]["startTimeSeconds"] as? Number)?.toDouble() ?: 0.0)
            video != null && isId(video) -> Link.Video(video)
            browse == "FEhashtag" -> Link.Tag(text.substring(from.coerceIn(0, text.length), to.coerceIn(from.coerceIn(0, text.length), text.length)).trim())
            browse != null && browse.startsWith("UC") -> Link.Channel(browse)
            else -> Link.Web((command["urlEndpoint"]["url"] as? String)?.let(::outside) ?: return@mapNotNull null)
        }
        if (from < 0 || to > text.length || from >= to) null else (from until to) to link
    }
    return text to links
}

/** Where a link leads, without passing through YouTube's redirect page. */
fun outside(url: String): String? {
    val target = if ("/redirect?" !in url) url else
        url.substringAfter("/redirect?").split('&').firstOrNull { it.startsWith("q=") }?.let { runCatching { URLDecoder.decode(it.removePrefix("q="), "UTF-8") }.getOrNull() }
    return target?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
}

/** The chapter a moment is in. */
fun chapterNow(all: List<Chapter>, at: Double) = all.lastOrNull { it.start <= at }


/** What a YouTube address leads to. */
sealed interface Target { data class Video(val id: String, val at: Double) : Target; data class Set(val id: String) : Target; data class Page(val address: String) : Target }

/** Reads a YouTube link of any kind; null when it's something else. */
fun target(link: String): Target? {
    val l = link.trim().replace("//youtube.com", "//www.youtube.com").replace("//m.youtube.com", "//www.youtube.com")
    videoId(l)?.let { id ->
        val t = Regex("[?&#](?:t|start)=(?:(\\d+)h)?(?:(\\d+)m)?(\\d+)?").find(l)
        return Target.Video(id, t?.groupValues?.let { g -> (g[1].toIntOrNull() ?: 0) * 3600.0 + (g[2].toIntOrNull() ?: 0) * 60 + (g[3].toIntOrNull() ?: 0) } ?: 0.0)
    }
    playlistId(l)?.let { return Target.Set(it) }
    return channelLink(l)?.let(Target::Page)
}
