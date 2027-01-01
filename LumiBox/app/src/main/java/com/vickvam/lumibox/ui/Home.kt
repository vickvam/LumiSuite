package com.vickvam.lumibox.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.vickvam.lumibox.*
import kotlin.math.absoluteValue
import kotlin.math.sin

/** Room for the tabs and what may stand above them */
val BELOW = 130.dp

/** The first page. What was there last time stands in when the internet is gone. */
fun homePage(): Load<Home> = Load.of("home") { try { Catalog.source.home().also(Store::keepHome) } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; Store.lastHome() ?: throw e } }
private val scroll = LazyListState()
fun homeTop() = scroll.requestScrollToItem(0)
/** Every film the app knows of right now */
fun known(): List<Film> = (homePage().value?.let { h -> h.heroes + h.shelves.flatMap { it.films } }.orEmpty() + Load.of("fresh") { Catalog.source.fresh() }.value.orEmpty().flatMap { it.films }).distinctBy { it.id }.seen()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomePage(nav: Nav) {
    val page = homePage().wake()
    /** 0: everything, 1: series, 2: films */
    var only by rememberSaveableInt("only")
    var picking by remember { mutableStateOf(false) }
    var bottle by remember { mutableStateOf(false) }
    var pulled by remember { mutableStateOf(false) }
    BackHandler(only != 0) { only = 0 }
    // the chips leave when you go down, and are back as soon as you go up
    var chips by remember { mutableStateOf(true) }
    val watch = remember { object : NestedScrollConnection { override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset { if (available.y < -6) chips = false else if (available.y > 6) chips = true; return Offset.Zero } } }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val atTop by remember { derivedStateOf { scroll.firstVisibleItemIndex == 0 && scroll.firstVisibleItemScrollOffset < 40 } }
    Box(Modifier.fillMaxSize().nestedScroll(watch)) {
        val home = page.value?.seen()
        val keep: (Film) -> Boolean = { only == 0 || it.series == (only == 1) }
        PullToRefreshBox(pulled, { pulled = true; page.go(true) { pulled = false } }, Modifier.fillMaxSize()) {
            when {
                home != null -> LazyColumn(Modifier.fillMaxSize(), scroll, PaddingValues(top = top + 104.dp, bottom = BELOW)) {
                    val heroes = home.heroes.filter(keep).noDisliked().ifEmpty { home.shelves.flatMap { it.films }.filter(keep).noDisliked().distinctBy { it.id }.take(4) }
                    if (heroes.isNotEmpty()) item("heroes$only") { Heroes(heroes, nav) }
                    val going = Store.going.filter { keep(it.film) }
                    if (going.isNotEmpty()) item("going") { Title("Lanjutkan Menonton"); LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(going, { it.film.id }) { Going(it, nav, Modifier.animateItem()) } } }
                    // topics made out of what the user likes (and kept away from what they turned down)
                    val liked = Store.mine.liked.seen().filter(keep).take(2)
                    if (liked.isNotEmpty()) liked.forEach { f -> item("taste ${f.id}") { TasteShelf(f, home, nav, keep) } }
                    else Store.mine.seen.firstOrNull { it.at > 120 }?.film?.takeIf(keep)?.let { f -> item("taste seen") { TasteShelf(f, home, nav, keep, "Karena Anda menonton") } }
                    val shelves = home.shelves.map { it.copy(films = it.films.filter(keep).noDisliked()) }.filter { it.films.isNotEmpty() }
                    shelves.take(2).forEachIndexed { i, s -> item("a$i") { ShelfRow(s, nav) { nav.go(Place.Topic(s.title, s.films)) } } }
                    if (only == 0) item("bottle") { BottleCard { bottle = true } }
                    val list = Store.mine.list.filter(keep).seen().noDisliked()
                    if (list.isNotEmpty()) item("list") { ShelfRow(Shelf("Daftar Saya", list), nav) { nav.go(Place.Own("list")) } }
                    shelves.drop(2).forEachIndexed { i, s -> item("b$i") { ShelfRow(s, nav) { nav.go(Place.Topic(s.title, s.films)) } } }
                    if (Catalog.free) item("free") { Text("Film di sini bebas ditonton dan dibagikan: film terbuka Blender Studio dan film yang hak ciptanya sudah habis. Katalog Anda sendiri bisa dipasang lewat folder api.", Modifier.padding(horizontal = 24.dp, vertical = 26.dp).fillMaxWidth(), water.soft, style = Type.small, textAlign = TextAlign.Center) }
                }
                page.problem != null -> Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = top + 120.dp)) { Trouble(page.problem!!) { page.go(true) } }
                else -> Box(Modifier.padding(top = top + 104.dp)) { Ghosts() }
            }
        }
        // the bar: glass that turns solid once something is under it
        Column(Modifier.fillMaxWidth().then(if (atTop) Modifier else Modifier.backdropHere()).padding(top = top)) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Logo(30.dp); Text(if (Store.me.name == "Saya") "LumiBox" else "Untuk ${Store.me.name}", Modifier.weight(1f).padding(start = 8.dp), water.text, style = Type.big, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Tap(Icons.Rounded.Download, "Unduhan") { nav.go(Place.Own("downloads")) }
                Tap(Icons.Rounded.Search, "Cari") { nav.go(Place.Find) }
            }
            AnimatedVisibility(chips || atTop, enter = expandVertically(tween(if (Store.fast) 0 else 180)) + fadeIn(), exit = shrinkVertically(tween(if (Store.fast) 0 else 180)) + fadeOut()) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 10.dp).animateContentSize(tween(if (Store.fast) 0 else 180)), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    if (only != 0) Box(Modifier.size(36.dp).clip(CircleShape).background(water.glass).clickable(onClickLabel = "Semua") { only = 0 }, Alignment.Center) { Sym(Icons.Rounded.Close, "Tampilkan semua", 18.dp) }
                    if (only != 2) Choice("Serial", only == 1) { only = if (only == 1) 0 else 1; homeTop() }
                    if (only != 1) Choice("Film", only == 2) { only = if (only == 2) 0 else 2; homeTop() }
                    Pill("Kategori", Icons.Rounded.ExpandMore) { picking = true }
                }
            }
        }
        if (picking) Genres({ picking = false }) { picking = false; nav.go(Place.Genre(it)) }
        if (bottle) BottleSheet(nav) { bottle = false }
    }
}

@Composable fun rememberSaveableInt(key: String) = androidx.compose.runtime.saveable.rememberSaveable(key = null, inputs = arrayOf(key)) { mutableIntStateOf(0) }

/** A topic around one film: what the catalogue suggests for it, or what the home page has in its genres. */
@Composable
private fun TasteShelf(f: Film, home: Home, nav: Nav, keep: (Film) -> Boolean, prefix: String = "Karena Anda menyukai") {
    val rel = remember(f.id) { Load.of("rec ${f.id}") { Catalog.source.related(f) } }.wake()
    val pool = (rel.value.orEmpty() + home.heroes + home.shelves.flatMap { it.films }).distinctBy { it.id }
    val fg = f.genres.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
    val picks = pool.seen().filter { it.id != f.id && keep(it) && (fg.isEmpty() || it.genres.any { g -> g.trim().lowercase() in fg }) }.tasteFilter().take(12)
    if (picks.size < 3) return
    val title = "$prefix ${f.title}"
    ShelfRow(Shelf(title, picks, RowStyle.Wide), nav) { nav.go(Place.Topic(title, picks)) }
}

@Composable
fun TopicPage(topic: Place.Topic, nav: Nav) {
    Column(Modifier.fillMaxSize()) {
        Header(topic.title, nav.back)
        Grid(topic.films.seen().noDisliked(), nav) { Empty("Belum ada film", "Topik ini masih kosong.") }
    }
}

@Composable fun Title(text: String, more: (() -> Unit)? = null) = Row(Modifier.fillMaxWidth().then(if (more != null) Modifier.clickable(onClick = more) else Modifier).padding(start = 16.dp, end = 12.dp, top = 22.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) { Text(text, Modifier.weight(1f), water.text, style = Type.title, maxLines = 1, overflow = TextOverflow.Ellipsis); if (more != null) Sym(Icons.Rounded.ChevronRight, "Semua", 22.dp, water.soft) }

// ---------- the large ones, over the water ----------

@Composable
private fun Heroes(films: List<Film>, nav: Nav) {
    val pages = rememberPagerState { films.size }
    Column {
        HorizontalPager(pages, contentPadding = PaddingValues(horizontal = 30.dp), pageSpacing = 12.dp, key = { films.getOrNull(it)?.id ?: it }) { i ->
            val f = films[i]
            Column(Modifier.graphicsLayer { val far = ((pages.currentPage - i) + pages.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f); scaleY = 1 - far * 0.06f; scaleX = 1 - far * 0.03f; alpha = 1 - far * 0.25f }) {
                Box(Modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(24.dp)).border(1.dp, water.line, RoundedCornerShape(24.dp)).combinedClickable(onLongClick = { nav.menu(f, false) }) { nav.open(f) }) {
                    Cover(f.poster ?: f.wide, Modifier.fillMaxSize(), RoundedCornerShape(0.dp), f.title)
                    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3041A45), Color(0xF2041A45)))).padding(start = 16.dp, end = 16.dp, top = 70.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (!f.titled) Text(f.title, color = Color.White, style = Type.big.copy(fontSize = 30.sp, lineHeight = 34.sp), textAlign = TextAlign.Center, maxLines = 2)
                        Feels(f.mood.ifEmpty { f.genres }, Modifier.padding(top = 8.dp, bottom = 14.dp), Color(0xFFD5ECFF))
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                            Pill("Putar", Icons.Rounded.PlayArrow, true, Modifier.weight(1f), 44.dp) { nav.play(f, null, "") }
                            val on = Store.inList(f.id)
                            Row(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(22.dp)).background(Color(0x4D9CD0FF)).clickable { Store.toggleList(f) }, Arrangement.Center, Alignment.CenterVertically) { Sym(if (on) Icons.Rounded.Check else Icons.Rounded.Add, null, 20.dp, Color.White); Text("Daftar Saya", Modifier.padding(start = 6.dp), Color.White, style = Type.action) }
                        }
                    }
                }
                Mirror(f.poster ?: f.wide, Modifier.padding(top = 3.dp).fillMaxWidth().padding(horizontal = 4.dp).height(56.dp), pages.currentPage == i)
            }
        }
    }
}

private val Pond = Current(5200)
/** What lies on the water sees itself in it: the lower part of the poster upside down, moved by slow waves. Still in the light mode. */
@Composable
private fun Mirror(url: String?, modifier: Modifier, moving: Boolean) {
    val ctx = LocalContext.current
    var picture by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) { if (url != null) { val r = SingletonImageLoader.get(ctx).execute(ImageRequest.Builder(ctx).data(url).size(420).allowHardware(false).build()); if (r is SuccessResult) picture = r.image.toBitmap().asImageBitmap() } }
    if (moving && !Store.fast) Pond.force(true)
    Canvas(modifier.clipToBounds().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val p = picture ?: return@Canvas
        val strips = 54
        val tall = size.height / strips
        // as much of the picture as fits this height at this width; the poster itself is cropped in the middle
        val scale = maxOf(size.width / p.width, size.width / 0.72f / p.height)
        val wide = (size.width / scale).toInt().coerceAtMost(p.width); val left = (p.width - wide) / 2
        val bottom = p.height - ((p.height - size.width / 0.72f / scale) / 2).toInt().coerceAtLeast(0)
        val part = (tall / scale).coerceAtLeast(1f)
        for (i in 0 until strips) {
            val y = (bottom - (i + 1) * part * 1.5f).toInt().coerceIn(0, p.height - 2)
            val sway = if (Store.fast) 0f else sin(Pond.turn * 2 + i * 0.38f) * 5.dp.toPx() * (i + 2) / strips
            drawImage(p, IntOffset(left, y), IntSize(wide, part.toInt().coerceAtLeast(1) + 1), IntOffset(sway.toInt(), (i * tall).toInt()), IntSize(size.width.toInt(), tall.toInt() + 2))
        }
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.42f), Color.Transparent)), blendMode = BlendMode.DstIn)
        // no edge at the sides either: water has none
        val soft = 26.dp.toPx() / size.width
        drawRect(Brush.horizontalGradient(0f to Color.Transparent, soft to Color.Black, 1 - soft to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
    }
}

// ---------- rows ----------

@Composable
fun ShelfRow(s: Shelf, nav: Nav, more: (() -> Unit)? = null) = Column {
    Title(s.title, more)
    val state = rememberLazyListState()
    LazyRow(state = state, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(if (s.shape == RowStyle.Ranked) 2.dp else 10.dp)) {
        itemsIndexed(s.films, { _, f -> f.id }) { i, f -> when (s.shape) { RowStyle.Ranked -> Rank(i + 1, f, nav); RowStyle.Wide -> Wide(f, nav); else -> Poster(f, nav) } }
    }
}

/** One of the ten: its number is a glass with water in it, the fuller the higher it stands. */
@Composable
private fun Rank(n: Int, f: Film, nav: Nav) = Box(Modifier.width(if (n > 9) 186.dp else 158.dp).height(168.dp)) {
    val w = water
    val style = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.ExtraBold, fontSize = 128.sp, lineHeight = 128.sp, letterSpacing = (-12).sp)
    val level = 0.72f - (10 - n).coerceIn(0, 9) * 0.048f
    val fill = Brush.verticalGradient(0f to w.glass, level - 0.002f to w.glass, level to Color(0xFF16B8F3), 1f to Color(0xFF2A4FE6))
    Text("$n", Modifier.align(Alignment.BottomStart).offset(x = (-4).dp, y = 20.dp), style = style.copy(brush = fill))
    Text("$n", Modifier.align(Alignment.BottomStart).offset(x = (-4).dp, y = 20.dp), style = style.copy(color = if (w.dark) Color(0xFF8FD4FF) else Color(0xFF1F7BFF), drawStyle = Stroke(3f)))
    Poster(f, nav, Modifier.align(Alignment.CenterEnd).width(112.dp))
}

@Composable
fun Wide(f: Film, nav: Nav, modifier: Modifier = Modifier.width(216.dp)) = Column(modifier.clip(RoundedCornerShape(14.dp)).combinedClickable(onLongClick = { nav.menu(f, false) }) { nav.open(f) }) {
    Cover(f.wide ?: f.poster, Modifier.fillMaxWidth().aspectRatio(16f / 9), RoundedCornerShape(14.dp), f.title)
    Text(f.title, Modifier.padding(top = 7.dp, start = 2.dp), water.text, style = Type.action, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Facts(f, Modifier.padding(start = 2.dp, top = 2.dp, bottom = 4.dp))
}

/** Begun and not over: a tap goes on with it. */
@Composable
private fun Going(s: Seen, nav: Nav, modifier: Modifier = Modifier) = Column(modifier.width(124.dp).clip(RoundedCornerShape(12.dp)).background(water.glass)) {
    val f = s.film
    Box(Modifier.fillMaxWidth().aspectRatio(0.72f).combinedClickable(onLongClick = { nav.menu(f, true) }, onClickLabel = "Lanjutkan ${f.title}") { nav.play(f, if (s.done) null else s.episode, s.season) }, Alignment.Center) {
        Cover(f.poster ?: f.wide, Modifier.fillMaxSize(), RoundedCornerShape(0.dp), f.title)
        Box(Modifier.size(46.dp).clip(CircleShape).background(Color(0x99041A45)).border(1.5.dp, Color.White, CircleShape), Alignment.Center) { Sym(Icons.Rounded.PlayArrow, "Lanjutkan ${f.title}", 28.dp, Color.White) }
        Text(s.episode?.let { mark(s.season, it) } ?: left(s), Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xD9030F2C)))).padding(top = 18.dp, bottom = 6.dp), Color.White, style = Type.tiny, textAlign = TextAlign.Center)
    }
    Canvas(Modifier.fillMaxWidth().height(4.dp)) { drawRect(Color(0x4D9CD0FF)); drawRect(Brush.horizontalGradient(listOf(Color(0xFF16B8F3), Color(0xFF1F7BFF))), size = size.copy(width = size.width * s.part)) }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Tap(Icons.Outlined.Info, "Info ${f.title}", water.soft, 20.dp, Modifier.height(40.dp)) { nav.open(f) }; Tap(Icons.Rounded.MoreVert, "Menu ${f.title}", water.soft, 20.dp, Modifier.height(40.dp)) { nav.menu(f, true) } }
}

/** While the page loads: the shapes of what will stand there. */
@Composable
fun Ghosts() = Column {
    Box(Modifier.padding(horizontal = 30.dp).fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(24.dp)).background(water.glass))
    Box(Modifier.padding(start = 16.dp, top = 30.dp, bottom = 12.dp).width(170.dp).height(18.dp).clip(RoundedCornerShape(9.dp)).background(water.glass))
    Row(Modifier.padding(start = 16.dp), Arrangement.spacedBy(10.dp)) { repeat(4) { Box(Modifier.width(112.dp).aspectRatio(2f / 3).clip(RoundedCornerShape(12.dp)).background(water.glass)) } }
}

// ---------- genres ----------

@Composable
private fun Genres(close: () -> Unit, pick: (String) -> Unit) {
    val all = remember { Load.of("genres") { Catalog.source.genres() } }.wake()
    BackHandler { close() }
    Box(Modifier.fillMaxSize().background(if (water.dark) Color(0xF2030F2C) else Color(0xF2F5FBFF)).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, onClick = close)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 90.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (all.value == null) item { if (all.problem != null) Trouble(all.problem!!) { all.go(true) } else Wait() }
            items(all.value.orEmpty()) { Text(it, Modifier.clip(CircleShape).clickable { pick(it) }.padding(horizontal = 26.dp, vertical = 12.dp), water.text, style = Type.title) }
        }
        Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 80.dp).size(54.dp).clip(CircleShape).background(water.flow).clickable(onClick = close), Alignment.Center) { Sym(Icons.Rounded.Close, "Tutup", 26.dp, Color.White) }
    }
}

@Composable
fun GenrePage(name: String, nav: Nav) {
    val all = remember(name) { Load.of("genre $name") { Catalog.source.genre(name) } }.wake()
    Column(Modifier.fillMaxSize()) { Header(name, nav.back); Grid(all.value?.seen(), nav, all.problem, { all.go(true) }) { Empty("Belum ada film", "Kategori ini masih kosong.") } }
}
@Composable
fun Grid(films: List<Film>?, nav: Nav, problem: String? = null, again: () -> Unit = {}, none: @Composable () -> Unit) = when {
    films == null -> if (problem != null) Trouble(problem, again) else Wait()
    films.isEmpty() -> none()
    else -> LazyVerticalGrid(GridCells.Adaptive(104.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = BELOW), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { items(films, { it.id }) { Poster(it, nav, Modifier.fillMaxWidth().animateItem()) } }
}
