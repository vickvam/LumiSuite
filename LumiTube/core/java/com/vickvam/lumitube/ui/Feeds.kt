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
    /** The orders it can be had in: YouTube's own, or by hand where YouTube has none */
    var orders by mutableStateOf<List<String>>(emptyList())
    var at by mutableStateOf(0)
    private var tokens = emptyMap<String, String>()
    private var turn = 0

    fun ask(further: Boolean) {
        val m = shelf?.more
        if (busy || further && m == null || !further && shelf != null) return
        val was = shelf
        fetch { if (further) was!!.and(next(m!!)) else inOrder() }
    }

    fun pick(i: Int) { if (i == at) return; at = i; shelf = null; fetch(::inOrder) }

    private fun inOrder(): ChannelShelf {
        val name = orders.getOrNull(at)
        tokens[name]?.let { return next(it) }
        var all = load()
        if (name != "Oldest") return all
        // to the very end, and then from there
        for (n in 0 until 40) { val m = all.more ?: break; all = all.and(next(m)) }
        return ChannelShelf("", all.clips.reversed(), all.sets.reversed(), all.posts.reversed(), null, all.shorts.reversed())
    }

    private fun fetch(what: () -> ChannelShelf) {
        busy = true; problem = null
        val mine = ++turn
        Store.scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching(what) }
            // another order was picked meanwhile
            if (mine != turn) return@launch
            r.onSuccess { n ->
                shelf = n
                if (orders.isEmpty()) { tokens = n.orders.toMap(); orders = if (n.orders.size > 1) n.orders.map { it.first } else if (n.clips.size + n.sets.size + n.posts.size + n.shorts.size > 1) listOf("Latest", "Oldest") else emptyList() }
            }.onFailure { problem = whyNot(it) }
            busy = false
        }
    }

    private fun ChannelShelf.and(n: ChannelShelf) = ChannelShelf("", (clips + n.clips).distinctBy { it.id }, (sets + n.sets).distinctBy { it.id }, (posts + n.posts).distinctBy { it.id },
        n.more?.takeIf { n.clips.isNotEmpty() || n.sets.isNotEmpty() || n.posts.isNotEmpty() || n.shorts.isNotEmpty() }, (shorts + n.shorts).distinctBy { it.id })
}

fun orderWords(s: String) = when (s) { "Latest" -> "Terbaru"; "Popular" -> "Terpopuler"; "Oldest" -> "Terlama"; else -> s }

/** A search within one channel. */
class Inside(val channel: com.vickvam.lumitube.yt.Channel) {
    var typed by mutableStateOf("")
    var asked by mutableStateOf("")
    var kind by mutableStateOf(0)
    var clips by mutableStateOf<List<Clip>>(emptyList()); private set
    var shorts by mutableStateOf<List<Clip>>(emptyList()); private set
    var sets by mutableStateOf<List<com.vickvam.lumitube.yt.ClipSet>>(emptyList()); private set
    var busy by mutableStateOf(false); private set
    var problem by mutableStateOf<String?>(null); private set
    var more by mutableStateOf<String?>(null); private set
    private var pages = 0
    private var turn = 0

    private fun lived(c: Clip) = c.live || c.age.startsWith("Streamed")
    /** Videos, Shorts and playlists of the kind that's wanted */
    val shown get() = when (kind) { 0 -> Triple(clips, shorts, sets); 1 -> Triple(clips.filter { !lived(it) }, emptyList(), emptyList()); 2 -> Triple(emptyList(), shorts, emptyList()); 3 -> Triple(clips.filter(::lived), emptyList(), emptyList()); else -> Triple(emptyList<Clip>(), emptyList<Clip>(), sets) }
    private val few get() = shown.let { it.first.size + it.second.size + it.third.size } < 8

    fun ask(words: String) { val w = words.trim(); if (w.isEmpty()) return; typed = w; asked = w; clips = emptyList(); shorts = emptyList(); sets = emptyList(); more = null; pages = 0; fetch(null) }
    fun further() { if (!busy && more != null) fetch(more) }
    /** YouTube mixes the kinds, so those of one kind may only come further on. */
    fun pick(i: Int) { kind = i; if (few && pages < 12) further() }

    private fun fetch(token: String?) {
        busy = true; problem = null
        val mine = ++turn
        Store.scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Videos.searchIn(channel, asked, token) } }
            if (mine != turn) return@launch
            busy = false
            r.onSuccess { f ->
                clips = (clips + f.clips).distinctBy { it.id }; shorts = (shorts + f.shorts).distinctBy { it.id }; sets = (sets + f.sets).distinctBy { it.id }
                more = f.more?.takeIf { f.clips.isNotEmpty() || f.shorts.isNotEmpty() || f.sets.isNotEmpty() }; pages++
                if (few && pages < 12) further()
            }.onFailure { problem = whyNot(it) }
        }
    }

    companion object {
        val KINDS = listOf("Semua", "Video", "Shorts", "Live", "Playlist")
        /** The searches that are open, by channel */
        val open = androidx.compose.runtime.mutableStateMapOf<String, Inside>()
    }
}

fun words(t: ChannelTab) = when (t) { ChannelTab.Home -> "Beranda"; ChannelTab.Videos -> "Video"; ChannelTab.Shorts -> "Shorts"; ChannelTab.Live -> "Live"; ChannelTab.Playlists -> "Playlist"; ChannelTab.Posts -> "Postingan" }
fun shelfWords(s: String) = when (s) { "For You" -> "Untuk Anda"; "Videos" -> "Video"; "Popular videos" -> "Video populer"; "Past live streams" -> "Live sebelumnya"; "Live now" -> "Sedang live"; "Playlists", "Created playlists" -> "Playlist"; "Posts" -> "Postingan"; else -> s }

