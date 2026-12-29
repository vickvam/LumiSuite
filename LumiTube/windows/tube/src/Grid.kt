package com.vickvam.lumitube.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vickvam.lumitube.News
import com.vickvam.lumitube.Now
import com.vickvam.lumitube.Previews
import com.vickvam.lumitube.Store
import com.vickvam.lumitube.Sync
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.Filter
import com.vickvam.lumitube.yt.TOPICS
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import lumi.desk.LazyRow

/** How many stand beside each other, after the width of the page */
object Grid {
    var videos by mutableIntStateOf(4); var shorts by mutableIntStateOf(6)
    fun fit(wide: Float) { videos = (wide / 290).toInt().coerceIn(1, 7); shorts = (wide / 190).toInt().coerceIn(3, 10) }
}
/** How wide the still in a row is */
val LocalThumb = compositionLocalOf { 168.dp }

/** A video plays in its card while the mouse rests on it, without sound, as on YouTube. */
fun Modifier.peeks(c: Clip): Modifier = composed {
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    onPointerEvent(PointerEventType.Enter) { job?.cancel(); job = scope.launch { delay(550); Previews.show(c) } }
        .onPointerEvent(PointerEventType.Exit) { job?.cancel(); if (Previews.id == c.id) Previews.show(null) }
}

/** Videos beside each other in rows, as cards. */
fun LazyListScope.cells(all: List<Clip>, nav: Nav, name: String = "", play: (Clip) -> Unit) {
    val n = Grid.videos
    items(all.distinctBy { it.id }.chunked(n), key = { name + it[0].id }, contentType = { "row$n" }) { row -> Cells(row, n, nav, play) }
}
@Composable
fun Cells(row: List<Clip>, n: Int, nav: Nav, play: (Clip) -> Unit) = Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) {
    row.forEach { c -> Box(Modifier.weight(1f)) { BigCard(c, nav.menu, { nav.go(Place.Of(it)) }) { play(c) } } }
    repeat(n - row.size) { Spacer(Modifier.weight(1f)) }
}

/** The shapes of cards while they're fetched. */
@Composable
fun CellGhosts(rows: Int = 3) = Column { repeat(rows) { Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) { repeat(Grid.videos) { Column(Modifier.weight(1f).padding(8.dp)) {
    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9).clip(RoundedCornerShape(18.dp)).background(water.glass))
    Row(Modifier.padding(top = 12.dp)) { Box(Modifier.size(38.dp).clip(CircleShape).background(water.glass)); Column(Modifier.padding(start = 11.dp)) { listOf(0.9f, 0.5f).forEach { Box(Modifier.padding(bottom = 7.dp).fillMaxWidth(it).height(13.dp).clip(RoundedCornerShape(7.dp)).background(water.glass)) } } }
} } } } }

/** The names above pages; the one on screen is always in sight. */
@Composable
internal fun Chips(names: List<String>, pager: PagerState, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    ChipRow(names, pager.currentPage, modifier) { i -> scope.launch { pager.scrollToPage(i) } }
}
@Composable
internal fun ChipRow(names: List<String>, on: Int, modifier: Modifier = Modifier, pick: (Int) -> Unit) {
    val row = rememberLazyListState()
    LaunchedEffect(on) { row.animateScrollToItem((on - 1).coerceAtLeast(0)) }
    LazyRow(modifier, row, PaddingValues(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(names.size) { i -> Choice(names[i], i == on) { pick(i) } } }
}

/** What F5 does on the page that's open */
object Fresh { var go: (() -> Unit)? = null }

@Composable
fun Home(nav: Nav) {
    val topics = remember { listOf(FOR_YOU) + TOPICS }
    var at by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    val feed = Feeds.of(topics[at])
    LaunchedEffect(at) { feed.first(); Fresh.go = { feed.refresh() } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            ChipRow(topics, at, Modifier.weight(1f)) { i -> if (i == at) feed.scroll.requestScrollToItem(0) else { at = i; Feeds.of(topics[i]).scroll.requestScrollToItem(0) } }
            Tap(Icons.Rounded.Refresh, "Muat ulang (F5)", if (feed.busy) water.accent else water.soft, 22.dp) { feed.refresh() }
        }
        LoadMore(feed.scroll) { feed.further() }
        androidx.compose.runtime.key(at) {
            LazyColumn(Modifier.fillMaxSize(), feed.scroll, BOTTOM) {
                if (feed.clips.isEmpty()) { if (feed.busy) item { CellGhosts() } else clipsOf(feed, true, nav.menu, {}) { _, _ -> } }
                else {
                    val n = Grid.videos
                    val rows = feed.clips.filter { !Store.isHidden(it) }.chunked(n)
                    val shorts = feed.shorts.filter { !Store.isHidden(it) }.chunked(14)
                    rows.forEachIndexed { i, row ->
                        // Shorts after the second row, then again after every five
                        if (i % 5 == 2) shorts.getOrNull(i / 5)?.takeIf { it.size > 2 }?.let { some -> item("shorts${i / 5}", "shorts") { Box(Modifier.padding(horizontal = 8.dp)) { ShortsRow(some, nav.reels) } } }
                        item("r" + row[0].id, "row$n") { Cells(row, n, nav) { c -> Now.play(c, from = if (Previews.id == c.id && Previews.at > 3 && !c.live) Previews.at else null) } }
                    }
                    if (feed.busy) item { Wait() }
                }
            }
        }
    }
}

@Composable
fun Following(nav: Nav) {
    val all = Store.lib.channels
    LaunchedEffect(all.size, Sync.signedIn) { News.load(); Fresh.go = { News.load(true) } }
    val scroll = rememberLazyListState()
    LoadMore(scroll) { News.further() }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(end = 14.dp)) { Box(Modifier.weight(1f).padding(start = 8.dp)) { Header("Langganan") { Tap(Icons.Rounded.Refresh, "Muat ulang (F5)", if (News.busy) water.accent else water.soft, 22.dp) { News.load(true) } } } }
        LazyColumn(Modifier.fillMaxSize(), scroll, BOTTOM) {
            if (all.isEmpty()) item { Empty("Belum ada langganan", if (Sync.signedIn) "Sinkronkan akun YouTube Anda, atau ikuti channel dari halaman video." else "Masuk ke YouTube supaya semua langganan muncul otomatis, atau ikuti channel langsung.", if (Sync.signedIn) "Sinkronkan" else "Masuk ke YouTube") { if (Sync.signedIn) Sync.run() else nav.go(Place.Setup) } }
            else item {
                LazyRow(contentPadding = PaddingValues(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                    items(all.take(80), key = { it.id }) { ch -> Column(Modifier.width(76.dp).clip(RoundedCornerShape(14.dp)).clickable { nav.go(Place.Of(ch.id)) }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) { ChannelFace(ch.avatar, 60.dp, ch.name, ch.id); Text(ch.name, Modifier.padding(top = 6.dp), water.soft, style = Type.tiny, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) } }
                    item { Box(Modifier.height(72.dp), Alignment.Center) { Pill("Semua") { nav.go(Place.List("channels")) } } }
                }
            }
            if (all.isNotEmpty() && News.clips.isEmpty()) item { if (News.busy) CellGhosts() else Empty("Belum ada video baru", News.problem ?: "Tekan F5 untuk memuat ulang.", "Muat ulang") { News.load(true) } }
            if (News.shorts.isNotEmpty()) item("shorts") { Box(Modifier.padding(horizontal = 8.dp)) { ShortsRow(News.shorts, nav.reels) } }
            cells(News.clips.filter { !Store.isHidden(it) }, nav) { c -> Now.play(c) }
        }
    }
}

/** What a search found. The words themselves are typed in the title bar. */
@Composable
fun FoundPage(words: String, nav: Nav) {
    val kinds = rememberPagerState { Kind.entries.size }
    var filter by remember(words) { mutableStateOf(Filter()) }
    val kind = Kind.entries[kinds.currentPage]
    LaunchedEffect(words) { Fresh.go = { searchOf(Asked(words, kind, filter)).refresh() } }
    Column(Modifier.fillMaxSize()) {
        Chips(remember { Kind.entries.map { it.label } }, kinds, Modifier.padding(top = 4.dp, bottom = 8.dp))
        // narrowing is for videos
        if (kind == Kind.All || kind == Kind.Video) Row(Modifier.padding(horizontal = 22.dp).padding(bottom = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Segments(listOf("Relevan", "Terpopuler"), if (filter.popular) 1 else 0) { filter = filter.copy(popular = it == 1) }
            More(listOf("Kapan saja", "Hari ini", "Minggu ini", "Bulan ini", "Tahun ini"), filter.date) { filter = filter.copy(date = it) }
            More(listOf("Semua durasi", "< 3 menit", "3–20 menit", "> 20 menit", "> 1 jam"), filter.length) { filter = filter.copy(length = it) }
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalThumb provides if (Grid.videos > 2) 300.dp else 200.dp) {
            Box(Modifier.fillMaxSize().padding(horizontal = 8.dp)) { androidx.compose.runtime.key(kind) { Results(words, kind, if (kind == Kind.All || kind == Kind.Video) filter else Filter(), true, nav) } }
        }
    }
}
/** One of several, chosen from a small menu. */
@Composable
private fun More(all: List<String>, on: Int, pick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Pill(all[on], Icons.Rounded.KeyboardArrowDown, on > 0) { open = true }
    if (open) Sheet({ open = false }) { all.forEachIndexed { i, n -> Line(null, n, on = i == on) { pick(i); open = false } } }
}
