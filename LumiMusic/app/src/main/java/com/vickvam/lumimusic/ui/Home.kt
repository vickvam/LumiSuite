package com.vickvam.lumimusic.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vickvam.lumimusic.Now
import com.vickvam.lumimusic.Store
import com.vickvam.lumimusic.yt.*
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Room for the small player and the tabs below every list. */
val BELOW = 190.dp

fun home(mood: Mood? = null) = Pages.of("home:" + (mood?.params ?: "")) { more -> Music.home(mood?.params, more) }

/** What a shelf's song starts: the shelf is no album, so from one song on it's a radio. */
private fun start(s: Song, of: Shelf) { if (s.video) Now.play(of.songs, of.songs.indexOf(s), of.title) else Now.radio(s) }

/** One line of a page, its title above it. */
@Composable
fun ShelfView(s: Shelf, nav: Nav) = Column(Modifier.padding(top = 10.dp, bottom = 12.dp)) {
    if (s.title.isNotEmpty()) Row(Modifier.fillMaxWidth().then(if (s.more != null) Modifier.clickable { nav.open(s.more) } else Modifier).padding(start = 16.dp, end = 12.dp, top = 4.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { if (s.over.isNotEmpty()) Text(s.over, color = water.soft, style = Type.small, maxLines = 1); Text(s.title, color = water.text, style = Type.title, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        if (s.songs.size > 4 && !s.wide) Pill("Putar semua", Icons.Rounded.PlayArrow, tall = 34.dp) { Now.play(s.songs, 0, s.title) }
        else if (s.more != null) Sym(Icons.AutoMirrored.Rounded.ArrowForward, "Selengkapnya", 22.dp, water.accent)
    }
    if (s.songs.isNotEmpty() && s.wide) Shelved { items(s.songs, key = { it.id }) { v -> VideoTile(v, nav) { Now.play(s.songs, s.songs.indexOf(v), s.title) } } }
    else if (s.songs.isNotEmpty()) {
        // four under each other, the next ones to the side
        val rows = minOf(4, s.songs.size)
        val wide = (LocalConfiguration.current.screenWidthDp.dp - 44.dp).coerceAtMost(420.dp)
        // room behind the last ones, so they too can stand at the edge
        val all = s.songs.chunked(rows)
        val pager = rememberPagerState { all.size }
        HorizontalPager(pager, Modifier.own(), PaddingValues(end = (LocalConfiguration.current.screenWidthDp.dp - wide).coerceAtLeast(0.dp)), PageSize.Fixed(wide), 1, verticalAlignment = Alignment.Top,
            flingBehavior = PagerDefaults.flingBehavior(pager, PagerSnapDistance.atMost(2), snapPositionalThreshold = 0.2f)) { i ->
            Column { all.getOrNull(i)?.forEach { x -> SongRow(x, nav, sub = listOf(x.by, x.plays.ifEmpty { x.album?.name.orEmpty() }).filter { it.isNotEmpty() }.joinToString("  ·  "), swipe = false) { start(x, s) } } }
        }
    }
    if (s.cards.isNotEmpty()) Shelved(Modifier.padding(top = if (s.songs.isNotEmpty()) 12.dp else 0.dp)) { items(s.cards, key = { it.id }) { Tile(it, nav, if (it.kind == Kind.Artist) 124.dp else 150.dp) } }
    if (s.moods.isNotEmpty()) Shelved(space = 10.dp) { items(s.moods.chunked(3)) { few -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { few.forEach { MoodTile(it, nav, Modifier.width(168.dp)) } } } }
}

/** A mood in its own color, deepened like everything here. */
@Composable
fun MoodTile(m: Mood, nav: Nav, modifier: Modifier = Modifier) = Row(modifier.height(46.dp).clip(RoundedCornerShape(14.dp)).background(water.glass).clickable { nav.go(Place.Pages(m.id, m.params, m.name)) }, verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.width(6.dp).fillMaxHeight().background(if (m.color != 0L) Color(m.color.toInt()) else water.accent))
    Text(m.name, Modifier.padding(horizontal = 12.dp), water.text, style = Type.action, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
fun Home(nav: Nav) {
    val first = home()
    LaunchedEffect(first) { first.first() }
    val moods = listOf<Mood?>(null) + first.chips.distinctBy { it.name }
    val pager = rememberPagerState { moods.size }
    val row = rememberLazyListState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(pager.currentPage) { row.animateScrollToItem((pager.currentPage - 1).coerceAtLeast(0)) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Logo(30.dp); Text("LumiMusic", Modifier.weight(1f).padding(start = 8.dp), water.text, style = Type.big)
            Tap(Icons.Rounded.History, "Histori") { nav.go(Place.Own("history")) }
            Tap(Icons.Rounded.Groups, "Dengar bersama", if (com.vickvam.lumimusic.Party.code != null) water.accent else water.text, 26.dp) { nav.go(Place.Party) }
            Tap(Icons.Rounded.Search, "Cari") { nav.go(Place.Find()) }
            val me = Store.lib.me?.picture
            if (me != null) Cover(me, Modifier.padding(horizontal = 10.dp).size(28.dp).clickable { nav.go(Place.Setup) }, CircleShape) else Tap(Icons.Rounded.Settings, "Pengaturan") { nav.go(Place.Setup) }
        }
        LazyRow(Modifier.fillMaxWidth(), row, PaddingValues(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(moods) { i, m -> Choice(m?.name ?: "Untuk Anda", i == pager.currentPage) { scope.launch { if (abs(pager.currentPage - i) > 2 || Store.fast) pager.scrollToPage(i) else pager.animateScrollToPage(i) } } }
        }
        // swiped sideways where nothing else moves that way, the next one comes in
        HorizontalPager(pager, Modifier.fillMaxSize(), key = { moods.getOrNull(it)?.name ?: "" }) { i -> Feed(moods.getOrNull(i), nav) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Feed(mood: Mood?, nav: Nav) {
    val p = home(mood)
    LaunchedEffect(p) { p.first() }
    LaunchedEffect(Store.online) { if (Store.online && p.shelves == null) p.first() }
    LoadMore(p.scroll) { p.further() }
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(p.busy) { if (!p.busy) pulled = false }
    PullToRefreshBox(pulled, { pulled = true; p.refresh() }, Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), p.scroll, contentPadding = PaddingValues(bottom = BELOW)) {
            if (mood == null) item("dial") { SpeedDial(nav) }
            val all = p.shelves
            if (all == null) item { if (p.problem != null) Trouble(p.problem.orEmpty()) { p.refresh() } else Ghosts() }
            else itemsIndexed(all) { _, s -> ShelfView(s, nav) }
            if (all != null && p.busy && !pulled) item { Wait() }
        }
    }
}

/** What moves sideways itself keeps the finger, also at its end: the page around it stays. */
private object Keeps : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = Offset(available.x, 0f)
    override suspend fun onPostFling(consumed: Velocity, available: Velocity) = Velocity(available.x, 0f)
}
private fun Modifier.own() = nestedScroll(Keeps)

/** Lines that move sideways and always come to rest with one of them at the edge. */
@Composable
private fun Shelved(modifier: Modifier = Modifier, space: Dp = 12.dp, content: LazyListScope.() -> Unit) {
    val state = rememberLazyListState()
    LazyRow(modifier.own(), state, PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(space), verticalAlignment = Alignment.Top, flingBehavior = rememberSnapFlingBehavior(state, SnapPosition.Start), content = content)
}

/** What you hear most and last, nine at a time. */
@Composable
private fun SpeedDial(nav: Nav) {
    val lib = Store.lib
    val songs = remember(lib.history.firstOrNull()?.id, lib.liked.size) { (Store.most.take(12) + lib.history).distinctBy { it.id }.take(27) }
    if (songs.size < 3) return
    val pages = songs.chunked(9)
    val pager = rememberPagerState { pages.size }
    Column(Modifier.padding(top = 8.dp, bottom = 6.dp)) {
        Text("Sering Anda putar", Modifier.padding(start = 16.dp, bottom = 10.dp), water.text, style = Type.title)
        HorizontalPager(pager, Modifier.own(), contentPadding = PaddingValues(horizontal = 16.dp), pageSpacing = 16.dp, verticalAlignment = Alignment.Top) { i ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { pages[i].chunked(3).forEach { three -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                three.forEach { s -> Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(14.dp)).combinedClickable(onLongClick = { nav.menu(s, null) }) { Now.radio(s) }) {
                    Cover(s.cover, Modifier.fillMaxSize(), RoundedCornerShape(14.dp), 300)
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xD9020A1E))))
                    Text(s.title, Modifier.align(Alignment.BottomStart).padding(8.dp), Color.White, style = Type.tiny, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (Now.song?.id == s.id) Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) { Dancing() }
                } }
                repeat(3 - three.size) { Spacer(Modifier.weight(1f)) }
            } } }
        }
        if (pages.size > 1) Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.Center) { repeat(pages.size) { Box(Modifier.padding(horizontal = 3.dp).size(if (it == pager.currentPage) 16.dp else 6.dp, 6.dp).clip(CircleShape).background(if (it == pager.currentPage) water.accent else water.line)) } }
    }
}

@Composable
fun Explore(nav: Nav) {
    val p = Pages.of("explore") { more -> if (more == null) Music.page("FEmusic_explore") else Music.pageMore(more) }
    LaunchedEffect(p, Store.online) { p.first() }
    Column(Modifier.fillMaxSize()) {
        Header("Jelajah") { Tap(Icons.Rounded.Search, "Cari") { nav.go(Place.Find()) } }
        LazyColumn(Modifier.fillMaxSize(), p.scroll, contentPadding = PaddingValues(bottom = BELOW)) {
            item {
                val ways = listOf(Triple("Rilis baru", Icons.Rounded.NewReleases, Place.Pages("FEmusic_new_releases", null, "Rilis baru")), Triple("Tangga lagu", Icons.AutoMirrored.Rounded.TrendingUp, Place.Pages("FEmusic_charts", null, "Tangga lagu")),
                    Triple("Suasana & genre", Icons.Rounded.Mood, Place.Pages("FEmusic_moods_and_genres", null, "Suasana & genre")), Triple("Podcast", Icons.Rounded.Podcasts, Place.Pages("FEmusic_non_music_audio", null, "Podcast")))
                Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), Arrangement.spacedBy(10.dp)) { ways.chunked(2).forEach { two -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { two.forEach { (n, icon, to) -> Row(Modifier.weight(1f).height(60.dp).clip(RoundedCornerShape(18.dp)).background(water.glass).border(1.dp, water.line, RoundedCornerShape(18.dp)).clickable { nav.go(to) }.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) { Sym(icon, null, 24.dp, water.accent); Text(n, Modifier.padding(start = 10.dp), water.text, style = Type.action, maxLines = 2) } } } } }
            }
            val all = p.shelves
            if (all == null) item { if (p.problem != null) Trouble(p.problem.orEmpty()) { p.refresh() } else Ghosts() }
            // the first of it are the four ways above
            else items(all.filterIndexed { i, s -> i > 0 || s.moods.isEmpty() || s.title.isNotEmpty() }) { ShelfView(it, nav) }
        }
    }
}

/** Any other page of YouTube Music: moods, charts, all of an artist's albums. */
@Composable
fun AnyPage(at: Place.Pages, nav: Nav) {
    val p = Pages.of("page:${at.id}:${at.params}") { more -> if (more == null) Music.page(at.id, at.params) else Music.pageMore(more) }
    LaunchedEffect(p) { p.first() }
    LoadMore(p.scroll) { p.further() }
    Column(Modifier.fillMaxSize()) {
        Header(at.title, nav.back)
        LazyColumn(Modifier.fillMaxSize(), p.scroll, contentPadding = PaddingValues(bottom = BELOW)) {
            val all = p.shelves
            if (all == null) item { if (p.problem != null) Trouble(p.problem.orEmpty()) { p.refresh() } else Ghosts() }
            else if (all.isEmpty()) item { Empty("Masih kosong", "Belum ada isi di halaman ini.") }
            else all.forEach { s ->
                // alone on its page it's a list or a grid, else a line
                if (all.size > 1 && s.moods.isEmpty()) item { ShelfView(s, nav) }
                else {
                    if (s.title.isNotEmpty() && all.size > 1) item { Text(s.title, Modifier.padding(start = 16.dp, top = 14.dp, bottom = 8.dp), water.text, style = Type.title) }
                    items(s.moods.chunked(2)) { two -> Row(Modifier.padding(horizontal = 16.dp, vertical = 5.dp), Arrangement.spacedBy(10.dp)) { two.forEach { MoodTile(it, nav, Modifier.weight(1f)) }; if (two.size == 1) Spacer(Modifier.weight(1f)) } }
                    itemsIndexed(s.songs, key = { i, x -> "$i${x.id}" }) { i, x -> SongRow(x, nav) { Now.play(s.songs, i, at.title) } }
                    items(s.cards.chunked(2)) { two -> Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(14.dp)) { two.forEach { c -> BoxWithConstraints(Modifier.weight(1f)) { Tile(c, nav, maxWidth) } }; if (two.size == 1) Spacer(Modifier.weight(1f)) } }
                }
            }
            if (all != null && p.busy) item { Wait() }
        }
    }
}
