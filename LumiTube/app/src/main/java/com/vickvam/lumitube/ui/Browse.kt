package com.vickvam.lumitube.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.vickvam.lumitube.Ahead
import com.vickvam.lumitube.Downloads
import com.vickvam.lumitube.News
import com.vickvam.lumitube.Now
import com.vickvam.lumitube.OnAir
import com.vickvam.lumitube.Party
import com.vickvam.lumitube.Playlist
import com.vickvam.lumitube.Previews
import com.vickvam.lumitube.Store
import com.vickvam.lumitube.Sync
import com.vickvam.lumitube.ageWords
import com.vickvam.lumitube.countWords
import com.vickvam.lumitube.yt.About
import com.vickvam.lumitube.yt.Channel
import com.vickvam.lumitube.yt.ChannelPage
import com.vickvam.lumitube.yt.ChannelShelf
import com.vickvam.lumitube.yt.ChannelTab
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.ClipSet
import com.vickvam.lumitube.yt.Filter
import com.vickvam.lumitube.yt.Found
import com.vickvam.lumitube.yt.Post
import com.vickvam.lumitube.yt.TOPICS
import com.vickvam.lumitube.yt.Videos
import com.vickvam.lumitube.yt.YouTube
import com.vickvam.lumitube.yt.target
import com.vickvam.lumitube.yt.whyNot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

private const val FOR_YOU = "Untuk Anda"

/** The home feeds, kept while the app runs. */
object Feeds {
    private val all = mutableStateMapOf<String, Pager>()
    fun of(topic: String): Pager = all.getOrPut(topic) {
        if (topic == FOR_YOU) Pager(::forYou) else Pager { more, _ -> if (more != null) Videos.searchMore(more) else Videos.topic(topic).let { f -> Found(f.clips, f.more, shorts = someShorts(topic)) } }
    }

    /** The first page has something to show, or can't. */
    val ready get() = all[FOR_YOU]?.let { it.clips.isNotEmpty() || it.problem != null } == true
    fun start() = of(FOR_YOU).first()
    fun top() = all.values.forEach { it.scroll.requestScrollToItem(0) }

    private val WORDS = listOf("viral indonesia", "lucu", "musik", "fakta unik", "masak", "teknologi", "olahraga", "alam")
    private fun someShorts(topic: String) = runCatching { Videos.shorts("#shorts $topic").clips.shuffled() }.getOrDefault(emptyList())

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

/** Plays the uppermost video once the list stands still. `of` tells which video an item is. */
@Composable
fun PlayWhereItStops(state: LazyListState, active: Boolean = true, of: (Any) -> Clip?) {
    val now by rememberUpdatedState(of)
    LaunchedEffect(state, active, Now.expanded, Store.previews, Previews.front) {
        if (!active) return@LaunchedEffect
        if (Now.expanded || !Previews.front) { Previews.show(null); return@LaunchedEffect }
        snapshotFlow {
            val i = state.layoutInfo
            // the first one that stands there nearly whole
            val all = i.visibleItemsInfo.filter { v -> (v.key as? String)?.let { now(it) } != null }
            val best = all.firstOrNull { it.offset >= -it.size / 5 } ?: all.lastOrNull()
            Triple(state.isScrollInProgress, best?.key, all.map { it.key })
        }.collectLatest { (moving, key, seen) ->
            val c = key?.let(now)
            if (!moving) launch { delay(1200); OnAir.look(seen.mapNotNull { now(it) }) }
            if (!Store.previews) { if (!moving) { delay(600); Ahead.look(seen.take(2).mapNotNull { now(it)?.id }) }; return@collectLatest }
            if (c?.id != Previews.id) { if (Previews.id != null && !moving) Previews.show(null); if (!moving) { delay(600); Previews.show(c) } }
            // those beside it will start at once when tapped
            if (!moving) { delay(900); Ahead.look(seen.take(3).mapNotNull { now(it)?.takeIf { x -> x.id != c?.id }?.id }) }
        }
    }
    DisposableEffect(active) { onDispose { if (active) Previews.show(null) } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Home(nav: Nav) {
    val topics = remember { listOf(FOR_YOU) + TOPICS }
    val pager = rememberPagerState { topics.size }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().height(58.dp).padding(start = 14.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Logo(34.dp)
            Text("LumiTube", Modifier.weight(1f).padding(start = 8.dp), water.text, style = Type.big)
            Tap(Icons.Rounded.Groups, "Nonton bersama", if (Party.code != null) water.accent else water.text, 26.dp) { nav.go(Place.Party) }
            Tap(Icons.Rounded.Search, "Cari") { nav.go(Place.Search()) }
            val me = Store.lib.me
            if (Sync.signedIn && me != null) Box(Modifier.padding(horizontal = 8.dp).clip(CircleShape).clickable { nav.go(Place.Setup) }) { Avatar(me.picture, 32.dp, me.name) } else Tap(Icons.Rounded.Settings, "Pengaturan") { nav.go(Place.Setup) }
        }
        Chips(topics, pager, Modifier.padding(bottom = 8.dp))
        // swiped sideways, the next topic comes in
        HorizontalPager(pager, Modifier.fillMaxSize(), key = { topics[it] }) { i -> Topic(topics[i], pager.settledPage == i, nav) }
    }
}

/** The names above pages that can be swiped; the one on screen is always in sight. */
@Composable
private fun Chips(names: List<String>, pager: PagerState, modifier: Modifier = Modifier) {
    val row = rememberLazyListState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(pager.currentPage) { row.animateScrollToItem((pager.currentPage - 1).coerceAtLeast(0)) }
    LazyRow(modifier, row, PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(names.size) { i -> Choice(names[i], i == pager.currentPage) { scope.launch { if (abs(pager.currentPage - i) > 2 || Store.fast) pager.scrollToPage(i) else pager.animateScrollToPage(i) } } } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Topic(topic: String, active: Boolean, nav: Nav) {
    val feed = Feeds.of(topic)
    LaunchedEffect(topic) { feed.first() }
    LoadMore(feed.scroll) { feed.further() }
    val shorts = feed.shorts.chunked(4).filter { it.size >= 2 }
    PlayWhereItStops(feed.scroll, active) { key -> val k = key.toString(); if (k.startsWith("shorts")) shorts.getOrNull(k.drop(6).toIntOrNull() ?: -1)?.firstOrNull() else feed.clips.firstOrNull { it.id == k } }
        PullToRefreshBox(feed.busy && feed.clips.isNotEmpty() && !feed.scroll.canScrollBackward, { feed.refresh() }, Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), feed.scroll, BOTTOM) {
                if (feed.clips.isEmpty()) clipsOf(feed, true, nav.menu, {}) { _, _ -> }
                else {
                    val shown = feed.clips.filter { !Store.isHidden(it) }
                    shown.forEachIndexed { i, c ->
                        // the first Shorts after two videos, then again after every eight
                        if (i % 8 == 2) shorts.getOrNull(i / 8)?.let { four -> item("shorts${i / 8}", "shorts") { ShortsGrid(four.filter { !Store.isHidden(it) }, nav.menu, nav.reels) } }
                        item(c.id, "clip") { BigCard(c, nav.menu, { nav.go(Place.Of(it)) }) { Now.play(c, from = if (Previews.id == c.id && Previews.at > 3 && !c.live) Previews.at else null) } }
                    }
                    if (feed.busy) item { Wait() }
                }
            }
        }
}

// ---------- search ----------

/** What a search can be narrowed to, and what YouTube calls it: `params` as it takes the filter, or the name of its chip. */
private enum class Kind(val label: String, val params: String? = null, val chip: String? = null) {
    All("Semua"), Shorts("Shorts", "EgIQCQ=="), Unwatched("Belum ditonton", chip = "Unwatched"), Video("Video", "EgIQAQ=="), Recent("Baru diupload", chip = "Recently uploaded"), Live("Live", "EgJAAQ=="), Channel("Channel", "EgIQAg=="), Set("Playlist", "EgIQAw==")
}

private data class Asked(val words: String, val kind: Kind, val filter: Filter)
private val searches = LinkedHashMap<Asked, Pager>()

private fun searchOf(a: Asked): Pager = searches.getOrPut(a) {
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

@Composable
fun SearchPage(start: String, nav: Nav) {
    var typed by rememberSaveable { mutableStateOf(start) }
    var asked by rememberSaveable { mutableStateOf(start) }
    val kinds = rememberPagerState { Kind.entries.size }
    val kind = Kind.entries[kinds.currentPage]
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf(Filter()) }
    var narrowing by remember { mutableStateOf(false) }
    var ideas by remember { mutableStateOf<List<String>>(emptyList()) }
    val focus = remember { FocusRequester() }
    val keys = LocalFocusManager.current
    fun ask(q: String) {
        val t = q.trim()
        if (t.isEmpty()) return
        keys.clearFocus()
        if ("youtu" in t && target(t) != null) { openTarget(t, nav); return }
        if (t != asked) { scope.launch { kinds.scrollToPage(0) }; filter = Filter() }
        typed = t; asked = t; Store.searched(t)
        // asked anew it starts at the top, even when the answer is still known
        searches.filterKeys { it.words == t }.values.forEach { it.scroll.requestScrollToItem(0) }
    }
    LaunchedEffect(Unit) { if (asked.isEmpty()) runCatching { focus.requestFocus() } }
    LaunchedEffect(typed) { if (typed != asked && typed.isNotBlank()) { delay(180); ideas = withContext(Dispatchers.IO) { YouTube.suggestions(typed) } } else ideas = emptyList() }
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 2.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Tap(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", onClick = nav.back)
            Row(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(23.dp)).background(water.glass).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (typed.isEmpty()) Text("Cari video atau tempel tautan", color = water.soft, style = Type.body)
                    BasicTextField(typed, { typed = it }, Modifier.fillMaxWidth().focusRequester(focus), textStyle = Type.body.copy(color = water.text), cursorBrush = SolidColor(water.accent), singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions { ask(typed) })
                }
                if (typed.isNotEmpty()) Tap(Icons.Rounded.Close, "Hapus", water.soft, 20.dp) { typed = ""; asked = ""; focus.requestFocus() }
            }
            if (asked.isNotEmpty()) Tap(Icons.Rounded.Tune, "Saring", if (filter != Filter()) water.accent else water.text) { narrowing = true }
        }
        if (asked.isEmpty() || typed != asked) LazyColumn(contentPadding = BOTTOM) {
            items(if (typed.isBlank()) Store.lib.searches else ideas) { s ->
                Row(Modifier.fillMaxWidth().clickable { ask(s) }.padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Sym(if (typed.isBlank()) Icons.Rounded.History else Icons.Rounded.Search, null, 20.dp, water.soft)
                    Text(s, Modifier.weight(1f).padding(horizontal = 14.dp), water.text, style = Type.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Tap(Icons.Rounded.NorthWest, "Pakai", water.soft, 18.dp) { typed = s }
                }
            }
            if (typed.isBlank() && Store.lib.searches.isNotEmpty()) item { TextButton({ Store.update { it.copy(searches = emptyList()) } }, Modifier.padding(start = 8.dp)) { Text("Hapus riwayat pencarian", color = water.accent, style = Type.action) } }
        } else {
            Chips(remember { Kind.entries.map { it.label } }, kinds, Modifier.padding(top = 2.dp, bottom = 8.dp))
            HorizontalPager(kinds, Modifier.fillMaxSize()) { i -> val k = Kind.entries[i]; Results(asked, k, if (k == kind) filter else Filter(), kinds.settledPage == i, nav) }
        }
    }
    if (narrowing) Sheet({ narrowing = false }, "Saring hasil") {
        Column(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(10.dp)) {
            Options(listOf("Relevan", "Terpopuler"), if (filter.popular) 1 else 0) { filter = filter.copy(popular = it == 1) }
            Options(listOf("Kapan saja", "Hari ini", "Minggu ini", "Bulan ini", "Tahun ini"), filter.date) { filter = filter.copy(date = it) }
            Options(listOf("Semua durasi", "< 3 menit", "3–20 menit", "> 20 menit", "> 1 jam"), filter.length) { filter = filter.copy(length = it) }
        }
    }
}

@Composable
private fun Results(asked: String, kind: Kind, filter: Filter, active: Boolean, nav: Nav) {
            val p = searchOf(Asked(asked, kind, filter))
            LaunchedEffect(p) { p.first() }
            LoadMore(p.scroll) { p.further() }
            PlayWhereItStops(p.scroll, active) { key -> p.clips.firstOrNull { it.id == key } }
            val found = p.found
            LazyColumn(Modifier.fillMaxSize(), p.scroll, BOTTOM) {
                if (found != null) {
                    items(if (kind == Kind.Channel) found.channels else found.channels.take(1), key = { "c" + it.id }) { ch -> ChannelRow(ch) { nav.go(Place.Of(ch.id)) } }
                    if (kind == Kind.Shorts) shortsWall(p.shorts + p.clips.filter { it.isShort }, nav) else if (p.shorts.size >= 2 && kind == Kind.All) item("shorts") { ShortsRow(p.shorts, nav.reels) }
                    items(found.sets.let { if (kind == Kind.Set) it else it.take(2) }, key = { "p" + it.id }) { SetRow(it) { nav.go(Place.Set(it.id, it.name)) } }
                }
                val quiet = found != null && (found.channels.isNotEmpty() || found.sets.isNotEmpty() || p.shorts.isNotEmpty())
                if (kind != Kind.Shorts || p.clips.isEmpty()) clipsOf(p, true, nav.menu, { nav.go(Place.Of(it)) }, quiet) { c, l -> if (c.isShort && kind == Kind.Shorts) nav.reels(p.clips, p.clips.indexOf(c)) else Now.play(c, l) }
            }
}

@Composable
private fun Options(all: List<String>, on: Int, pick: (Int) -> Unit) = LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(all.size) { Choice(all[it], it == on) { pick(it) } } }

/** Shorts three beside each other, all the way down. */
fun LazyListScope.shortsWall(all: List<Clip>, nav: Nav) = items(all.distinctBy { it.id }.chunked(3), key = { "w" + it[0].id }) { three ->
    val flat = all.distinctBy { it.id }
    Row(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 6.dp), Arrangement.spacedBy(6.dp)) { three.forEach { c -> ShortCard(c, Modifier.weight(1f), 12.dp) { nav.reels(flat, flat.indexOf(c)) } }; repeat(3 - three.size) { Box(Modifier.weight(1f)) } }
}

/** Goes where a YouTube link leads. */
fun openTarget(link: String, nav: Nav) {
    when (val t = target(link)) {
        is com.vickvam.lumitube.yt.Target.Video -> if ("/shorts/" in link) nav.reels(listOf(Clip(t.id, short = true)), 0) else Now.play(Clip(t.id), from = t.at.takeIf { it > 0 })
        is com.vickvam.lumitube.yt.Target.Set -> nav.go(Place.Set(t.id, "Playlist"))
        is com.vickvam.lumitube.yt.Target.Page -> nav.go(Place.Of(t.address))
        null -> {}
    }
}

@Composable
fun ChannelRow(ch: Channel, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
    ChannelFace(ch.avatar, 52.dp, ch.name, ch.id)
    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
        Text(ch.name, color = water.text, style = Type.head, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (ch.subscribers.isNotEmpty()) Text(countWords(ch.subscribers) + " subscriber", color = water.soft, style = Type.small)
    }
    Pill(if (Store.follows(ch.id)) "Diikuti" else "Ikuti", strong = !Store.follows(ch.id)) { Store.toggleFollow(ch) }
}

@Composable
fun SetCover(s: ClipSet, modifier: Modifier) = Box(modifier.aspectRatio(16f / 9).clip(RoundedCornerShape(12.dp)).background(water.glass)) {
    AsyncImage(s.cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    Row(Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(RoundedCornerShape(6.dp)).background(androidx.compose.ui.graphics.Color(0xCC02102E)).padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) { Sym(Icons.AutoMirrored.Rounded.PlaylistPlay, null, 14.dp, androidx.compose.ui.graphics.Color.White); Text(s.count.replace("videos", "video"), Modifier.padding(start = 3.dp), androidx.compose.ui.graphics.Color.White, style = Type.tiny) }
}

@Composable
fun SetRow(s: ClipSet, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp)) {
    SetCover(s, Modifier.width(148.dp))
    Column(Modifier.padding(start = 12.dp)) { Text(s.name, color = water.text, style = Type.action, maxLines = 2, overflow = TextOverflow.Ellipsis); Text("Playlist", Modifier.padding(top = 3.dp), water.soft, style = Type.small) }
}

// ---------- a playlist from YouTube ----------

private val sets = HashMap<String, Pair<String, List<Clip>>>()

@Composable
fun SetPage(id: String, name: String, nav: Nav) {
    var got by remember(id) { mutableStateOf(sets[id]?.let { Result.success(it) }) }
    var tries by remember { mutableStateOf(0) }
    LaunchedEffect(id, tries) { if (got?.isSuccess != true) { got = null; got = withContext(Dispatchers.IO) { runCatching { Videos.playlist(id) }.recoverCatching { if (Sync.signedIn) Videos.playlist(id, true) else throw it } }.onSuccess { sets[id] = it } } }
    val l = got?.getOrNull()
    val pick = remember(id) { Picking() }
    var asking by remember { mutableStateOf<List<Clip>?>(null) }
    val beside = remember(id, l?.first) { l?.let { Beside.of(id, it.first) } }
    if (l != null && beside != null) LoadBeside(beside, l.second)
    asking?.let { a -> QualitySheet(a) { asking = null; pick.stop() } }
    Column(Modifier.fillMaxSize()) {
        Header(l?.first ?: name, nav.back)
        LazyColumn(contentPadding = BOTTOM) {
            if (l == null) item { if (got == null) Wait() else Empty("Playlist belum dimuat", whyNot(got?.exceptionOrNull()), "Coba lagi") { tries++ } }
            else {
                if (pick.on) item("tools") { PickBar(pick, l.second.map { it.id }) {
                    val some = l.second.filter { it.id in pick.ids }
                    if (some.any { Downloads.find(it.id) == null }) Pill("Unduh", Icons.Rounded.Download, true) { asking = some }
                    if (some.any { Downloads.find(it.id)?.done == false }) Pill("Batalkan unduhan", Icons.Rounded.Close) { Downloads.cancel(pick.ids) }
                    if (some.isEmpty()) Text("Centang video yang ingin diunduh", Modifier.padding(vertical = 9.dp), water.soft, style = Type.small)
                } } else item("tools") {
                    ListTools(l.second) { pick.start() }
                    val kept = Store.lib.playlists.any { it.id == id }
                    Pill(if (kept) "Tersimpan di Koleksi" else "Simpan ke Koleksi", strong = kept, modifier = Modifier.padding(start = 14.dp, bottom = 8.dp)) { Store.update { s -> s.copy(playlists = if (kept) s.playlists.filter { it.id != id } else listOf(Playlist(id, l.first, l.second)) + s.playlists) } }
                }
                items(l.second, key = { it.id }, contentType = { "clip" }) { c -> PickCard(c, pick, nav.menu) { Now.play(c, l.second.dropWhile { it.id != c.id }.drop(1)) } }
                if (beside != null && !pick.on) beside(beside, l.second, nav, null)
            }
        }
    }
}

// ---------- a channel ----------

private val pages = HashMap<String, Result<ChannelPage>>()

/** One part of a channel's page and how far down it you are. */
private class Part(val load: () -> ChannelShelf, val next: (String) -> ChannelShelf) {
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

private val parts = HashMap<Pair<String, ChannelTab>, Part>()
private val scrolls = HashMap<String, LazyListState>()
private val tabs = mutableStateMapOf<String, ChannelTab>()
private fun words(t: ChannelTab) = when (t) { ChannelTab.Home -> "Beranda"; ChannelTab.Videos -> "Video"; ChannelTab.Shorts -> "Shorts"; ChannelTab.Live -> "Live"; ChannelTab.Playlists -> "Playlist"; ChannelTab.Posts -> "Postingan" }
private fun shelfWords(s: String) = when (s) { "For You" -> "Untuk Anda"; "Videos" -> "Video"; "Popular videos" -> "Video populer"; "Past live streams" -> "Live sebelumnya"; "Live now" -> "Sedang live"; "Playlists", "Created playlists" -> "Playlist"; "Posts" -> "Postingan"; else -> s }

/** A channel opened anew starts at the top of its first part; going back to it doesn't. */
fun freshChannel(id: String) { scrolls.remove(id); tabs.remove(id) }

@Composable
fun ChannelView(given: String, nav: Nav) {
    var page by remember(given) { mutableStateOf(pages[given]) }
    var tries by remember { mutableStateOf(0) }
    var more by remember { mutableStateOf(false) }
    LaunchedEffect(given, tries) { if (page?.isSuccess != true) { page = null; page = withContext(Dispatchers.IO) { runCatching { Videos.channel(if (given.startsWith("http")) Videos.channelAt(given) else given) } }.also { pages[given] = it } } }
    val scroll = scrolls.getOrPut(given) { LazyListState() }
    val ch = page?.getOrNull()
    val id = ch?.channel?.id ?: given
    val all = listOf(ChannelTab.Home) + ch?.tabs.orEmpty().map { it.first }
    val tab = tabs[given] ?: ChannelTab.Home
    val part = if (ch == null || tab == ChannelTab.Home) null else parts.getOrPut(id to tab) { val of = ch.tabs.first { it.first == tab }.second; Part({ Videos.partOf(ch.channel, of, false) }) { Videos.partOf(ch.channel, it, true) } }
    LaunchedEffect(part) { part?.ask(false) }
    LoadMore(scroll) { part?.ask(true) }
    Column(Modifier.fillMaxSize()) {
        Header(ch?.channel?.name.orEmpty(), nav.back) { Tap(Icons.Rounded.Search, "Cari") { nav.go(Place.Search()) } }
        LazyColumn(Modifier.fillMaxSize().swiped { by -> all.getOrNull(all.indexOf(tab) + by)?.let { tabs[given] = it; if (scroll.firstVisibleItemIndex > 0) scroll.requestScrollToItem(1) } }, scroll, BOTTOM) {
            item("head") {
                Column(Modifier.padding(horizontal = 14.dp)) {
                    if (ch != null) {
                        ch.banner?.let { AsyncImage(it, null, Modifier.fillMaxWidth().aspectRatio(5.2f).clip(RoundedCornerShape(18.dp)), contentScale = ContentScale.Crop) }
                        Row(Modifier.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            val live = OnAir.of(ch.channel.id)
                            Box(Modifier.clickable(enabled = live != null) { live?.let { Now.play(Clip(it, channel = ch.channel.name, channelId = ch.channel.id, avatar = ch.channel.avatar, live = true)) } }) { ChannelFace(ch.channel.avatar, 72.dp, ch.channel.name, ch.channel.id) }
                            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) { Text(ch.channel.name, Modifier.weight(1f, false), water.text, style = Type.big, maxLines = 1, overflow = TextOverflow.Ellipsis); if (ch.verified) Sym(Icons.Rounded.Verified, "Terverifikasi", 24.dp, water.accent, Modifier.padding(start = 6.dp)) }
                                Text(ch.channel.handle, color = water.text, style = Type.action, maxLines = 1)
                                Text(listOf(if (ch.channel.subscribers.isEmpty()) "" else countWords(ch.channel.subscribers) + " subscriber", if (ch.count.isEmpty()) "" else countWords(ch.count) + " video").filter { it.isNotEmpty() }.joinToString("  ·  "), color = water.soft, style = Type.small)
                            }
                        }
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { more = true }.padding(bottom = 10.dp)) {
                            if (ch.about.isNotEmpty()) Text(ch.about, color = water.soft, style = Type.body, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            ch.link?.let { (name, _) -> Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) { Sym(Icons.Rounded.Link, null, 18.dp, water.accent); Text(name + ch.links.let { l -> Regex("\\d+").find(l)?.let { "  dan ${it.value} tautan lainnya" }.orEmpty() }, Modifier.padding(start = 6.dp), water.accent, style = Type.action, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
                            Text("Selengkapnya", Modifier.padding(top = 6.dp), water.text, style = Type.action)
                        }
                        Pill(if (Store.follows(id)) "Diikuti" else "Ikuti", strong = !Store.follows(id), modifier = Modifier.fillMaxWidth()) { Store.toggleFollow(ch.channel) }
                    } else if (page?.isFailure == true) Empty("Channel belum dimuat", whyNot(page?.exceptionOrNull()), "Coba lagi") { tries++ } else Ghosts(2)
                }
            }
            if (ch != null) stickyHeader("tabs") {
                LazyRow(Modifier.fillMaxWidth().backdropHere(), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(all) { t -> Choice(words(t), t == tab) { tabs[given] = t; if (scroll.firstVisibleItemIndex > 0) scroll.requestScrollToItem(1) } } }
            }
            if (ch != null && tab == ChannelTab.Home) {
                if (ch.shelves.isEmpty()) item { Empty("Beranda channel kosong", "Lihat bagian Video atau Shorts.") }
                ch.shelves.forEachIndexed { i, s -> item("s$i") { Shelf(s, nav) } }
            }
            if (part != null) {
                val s = part.shelf
                if (s == null) item { if (part.problem != null) Empty("Belum bisa dimuat", part.problem.orEmpty(), "Coba lagi") { part.ask(false) } else Ghosts() }
                else {
                    if (tab == ChannelTab.Shorts) shortsWall(s.shorts, nav)
                    items(s.clips, key = { it.id }, contentType = { "clip" }) { c -> SmallCard(c, nav.menu, com.vickvam.lumitube.about(c, false)) { Now.play(c, s.clips.dropWhile { it.id != c.id }.drop(1).take(40)) } }
                    items(s.sets, key = { it.id }) { SetRow(it) { nav.go(Place.Set(it.id, it.name)) } }
                    items(s.posts, key = { it.id }) { PostCard(it, nav) }
                    if (part.busy) item { Wait() } else if (s.clips.isEmpty() && s.sets.isEmpty() && s.posts.isEmpty() && s.shorts.isEmpty()) item { Empty("Masih kosong", "Channel ini belum punya isi di bagian ini.") }
                }
            }
        }
    }
    if (more && ch != null) AboutSheet(ch) { more = false }
}

@Composable
private fun Shelf(s: ChannelShelf, nav: Nav) = Column(Modifier.padding(top = 8.dp, bottom = 10.dp)) {
    if (s.title.isNotEmpty()) Text(shelfWords(s.title), Modifier.padding(start = 16.dp, bottom = 10.dp), water.text, style = Type.title)
    if (s.clips.isNotEmpty()) LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(s.clips, key = { it.id }) { c -> Column(Modifier.width(230.dp).clickable { Now.play(c, s.clips.dropWhile { it.id != c.id }.drop(1)) }) { Still(c, Modifier.fillMaxWidth()); Text(c.title, Modifier.padding(top = 7.dp), water.text, style = Type.action, maxLines = 2, overflow = TextOverflow.Ellipsis); Text(com.vickvam.lumitube.about(c, false), color = water.soft, style = Type.small, maxLines = 1) } }
    }
    if (s.shorts.isNotEmpty()) ShortsRow(s.shorts, nav.reels, head = false)
    s.sets.take(4).forEach { SetRow(it) { nav.go(Place.Set(it.id, it.name)) } }
    s.posts.take(2).forEach { PostCard(it, nav) }
}

@Composable
private fun PostCard(p: Post, nav: Nav) = Panel(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
    Column(Modifier.padding(14.dp)) {
        Text(ageWords(p.age.removeSuffix(" (edited)")), color = water.soft, style = Type.small)
        if (p.text.isNotEmpty()) Linked(p.text, p.links, nav)
        p.pictures.firstOrNull()?.let { (url, r) -> AsyncImage(url, null, Modifier.padding(top = 10.dp).fillMaxWidth().aspectRatio(r.coerceIn(0.6f, 2f)).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop) }
        p.choices.forEach { Text(it, Modifier.padding(top = 6.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(water.glass).padding(12.dp), water.text, style = Type.body) }
        p.clip?.let { c -> SmallCard(c, nav.menu) { Now.play(c) } }
        if (p.likes.isNotEmpty()) Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) { Sym(Icons.Rounded.ThumbUp, null, 15.dp, water.soft); Text(countWords(p.likes), Modifier.padding(start = 6.dp), water.soft, style = Type.small) }
    }
}

/** All a channel says about itself, with every link to press. */
@Composable
private fun AboutSheet(ch: ChannelPage, close: () -> Unit) {
    var got by remember { mutableStateOf<Result<About>?>(null) }
    val uri = LocalUriHandler.current
    LaunchedEffect(Unit) { got = withContext(Dispatchers.IO) { runCatching { Videos.about(ch.more ?: error("Tidak ada keterangan lain")) } } }
    Sheet(close, ch.channel.name, true) {
        val a = got?.getOrNull()
        LazyColumn {
            item { Text((a?.text ?: ch.about).ifEmpty { "Tidak ada deskripsi." }, Modifier.padding(horizontal = 20.dp), water.text, style = Type.body) }
            val links = a?.links ?: listOfNotNull(ch.link?.let { Triple(it.first, it.first, it.second) })
            if (links.isNotEmpty()) item { Text("Tautan", Modifier.padding(start = 20.dp, top = 18.dp, bottom = 2.dp), water.text, style = Type.head) }
            items(links) { (name, reads, to) -> Line(Icons.Rounded.Link, name.ifEmpty { reads }, reads) { runCatching { uri.openUri(to) } } }
            if (a != null) item {
                Column(Modifier.padding(20.dp), Arrangement.spacedBy(6.dp)) {
                    Text("Info lainnya", color = water.text, style = Type.head)
                    listOfNotNull(a.address.ifEmpty { null }, a.country.ifEmpty { null }, a.joined.ifEmpty { null }?.let { "Bergabung " + com.vickvam.lumitube.dateWords(it) }, a.views.ifEmpty { null }?.let { countWords(it) + " kali ditonton" }).forEach { Text(it, color = water.soft, style = Type.body) }
                }
            }
            if (got == null) item { Wait() }
        }
    }
}
