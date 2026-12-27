package com.vickvam.lumitube.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vickvam.lumitube.News
import com.vickvam.lumitube.Playlist
import com.vickvam.lumitube.Store
import com.vickvam.lumitube.Sync
import com.vickvam.lumitube.yt.Channel
import com.vickvam.lumitube.yt.ChannelShelf
import com.vickvam.lumitube.yt.ChannelTab
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.Filter
import com.vickvam.lumitube.yt.Found
import com.vickvam.lumitube.yt.Videos
import com.vickvam.lumitube.yt.YouTube
import com.vickvam.lumitube.yt.whyNot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val FOR_YOU = "Untuk Anda"

/** The home feeds, kept while the app runs. */
object Feeds {
    private val all = mutableStateMapOf<String, Pager>()
    fun of(topic: String): Pager = all.getOrPut(topic) {
        if (topic == FOR_YOU) Pager(true, ::forYou) else Pager(true) { more, _ -> if (more != null) Videos.searchMore(more) else Videos.topic(topic).let { f -> Found(f.clips, f.more, shorts = someShorts(topic)) } }
    }

    /** The first page has something to show, or can't. */
    val ready get() = all[FOR_YOU]?.let { it.clips.isNotEmpty() || it.problem != null } == true
    fun start() = of(FOR_YOU).first()
    /** The topic on screen */
    var shown = FOR_YOU
    fun top() = all.values.forEach { it.scroll.requestScrollToItem(0) }

    private val MOODS = listOf("", "terbaru", "viral", "keren", "hari ini", "2026")
    private val WORDS = listOf("viral indonesia", "lucu", "musik", "fakta unik", "masak", "teknologi", "olahraga", "alam")
    private fun someShorts(topic: String) = runCatching { Videos.shorts("#shorts $topic ${MOODS.random()}".trim()).clips.shuffled() }.getOrDefault(emptyList())

    private fun forYou(more: String?, there: List<Clip>): Found {
        if (Sync.signedIn && (more == null || more != "feed")) runCatching { Videos.ownFeed(more) }.getOrNull()?.takeIf { it.clips.isNotEmpty() }?.let { f ->
            return if (more == null && f.shorts.size < 4) Found(f.clips, f.more, shorts = f.shorts + someShorts(WORDS.random())) else f
        }
        val seen = Store.lib.history.take(60).map { it.id }.toSet()
        val seeds = if (more != null) there.shuffled().take(4).map { it.id } else (Store.lib.history.take(12) + Store.lib.liked.take(20)).filter { !it.isShort }.shuffled().take(4).map { it.id }
        val f = Videos.feed(seeds, if (more == null) News.clips.take(12) else emptyList(), emptyMap())
        return Found(f.clips.filter { it.id !in seen }.ifEmpty { f.clips }, f.more, shorts = someShorts(WORDS.random()))
    }
}

/** What a search can be narrowed to, and what YouTube calls it: `params` as it takes the filter, or the name of its chip. */
enum class Kind(val label: String, val params: String? = null, val chip: String? = null) {
    All("Semua"), Shorts("Shorts", "EgIQCQ=="), Unwatched("Belum ditonton", chip = "Unwatched"), Video("Video", "EgIQAQ=="), Recent("Baru diupload", chip = "Recently uploaded"), Live("Live", "EgJAAQ=="), Channel("Channel", "EgIQAg=="), Set("Playlist", "EgIQAw==")
}

data class Asked(val words: String, val kind: Kind, val filter: Filter)
val searches = LinkedHashMap<Asked, Pager>()

fun searchOf(a: Asked): Pager = searches.getOrPut(a) {
    if (searches.size > 14) searches.remove(searches.keys.first())
    Pager { more, _ ->
        val f = when {
            more != null -> if (a.filter != Filter()) Videos.searchMore(more, a.filter) else Videos.searchOn(more)
            a.filter != Filter() -> Videos.search(a.words, a.filter)
            a.kind.params != null -> Videos.searchFor(a.words, a.kind.params)
            a.kind.chip != null -> Videos.searchAll(a.words).chips[a.kind.chip]?.let(Videos::searchOn) ?: if (a.kind == Kind.Recent) Videos.search(a.words, Filter(date = 3)) else Videos.searchAll(a.words)
            else -> Videos.searchAll(a.words)
        }
        if (a.kind != Kind.Unwatched) f else Found(f.clips.filter { Store.seen(it.id) == null && it.stopped == 0.0 }, f.more, f.channels, shorts = f.shorts)
    }
}

/** One part of a channel's page and how far down it you are. */
class Part(val load: () -> ChannelShelf, val next: (String) -> ChannelShelf) {
    var shelf by mutableStateOf<ChannelShelf?>(null)
    var problem by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    fun ask(further: Boolean) {
        val m = shelf?.more
        if (busy || further && m == null || !further && shelf != null) return
        busy = true; problem = null
        val was = shelf
        Store.scope.launch {
            runCatching { withContext(Dispatchers.IO) { if (further) next(m!!) else load() } }.onSuccess { n ->
                shelf = if (was == null) n else ChannelShelf("", (was.clips + n.clips).distinctBy { it.id }, (was.sets + n.sets).distinctBy { it.id }, (was.posts + n.posts).distinctBy { it.id }, n.more?.takeIf { n.clips.isNotEmpty() || n.sets.isNotEmpty() || n.posts.isNotEmpty() || n.shorts.isNotEmpty() }, (was.shorts + n.shorts).distinctBy { it.id })
            }.onFailure { problem = whyNot(it) }
            busy = false
        }
    }
}

fun words(t: ChannelTab) = when (t) { ChannelTab.Home -> "Beranda"; ChannelTab.Videos -> "Video"; ChannelTab.Shorts -> "Shorts"; ChannelTab.Live -> "Live"; ChannelTab.Playlists -> "Playlist"; ChannelTab.Posts -> "Postingan" }
fun shelfWords(s: String) = when (s) { "For You" -> "Untuk Anda"; "Videos" -> "Video"; "Popular videos" -> "Video populer"; "Past live streams" -> "Live sebelumnya"; "Live now" -> "Sedang live"; "Playlists", "Created playlists" -> "Playlist"; "Posts" -> "Postingan"; else -> s }

