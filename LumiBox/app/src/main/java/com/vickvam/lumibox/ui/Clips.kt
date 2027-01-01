package com.vickvam.lumibox.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vickvam.lumibox.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The scenes of today: another order each day, the same one within it. */
private var reel by mutableStateOf<Pair<String, List<Film>>?>(null)
private var place = PagerState(0) { reel?.second?.size ?: 0 }
private var heard by mutableStateOf(true)
fun clipsTop() { place.requestScrollToPage(0) }

/** One scene after another, upright: swiped up comes the next. */
@Composable
fun ClipsPage(nav: Nav, shown: Boolean) {
    val home = homePage().wake(); val fresh = remember { Load.of("fresh") { Catalog.source.fresh() } }.wake()
    val who = Store.me.id
    LaunchedEffect(home.value, fresh.value, who) { if (reel?.first != who && home.value != null) { val all = known().filter { it.scene > 0 }; if (all.isNotEmpty()) { reel = who to all.shuffled(kotlin.random.Random(System.currentTimeMillis() / 86_400_000)); place = PagerState(0) { reel?.second?.size ?: 0 } } } }
    val films = reel?.takeIf { it.first == who }?.second.orEmpty()
    if (films.isEmpty()) { Box(Modifier.fillMaxSize().statusBarsPadding(), Alignment.Center) { if (home.problem != null) Trouble(home.problem!!) { home.go(true) } else if (home.value == null) Wait() else Empty("Belum ada klip", "Cuplikan adegan muncul di sini kalau katalognya menyediakan.") }; return }
    val ctx = LocalContext.current
    LaunchedEffect(place, shown, Now.open, Store.online) { snapshotFlow { place.settledPage }.collect { i -> val f = films.getOrNull(i); if (f != null && shown && !Now.open && Store.online) Peek.show("clip ${f.id}", f.id, null, f.scene, 45, heard) } }
    DisposableEffect(Unit) { onDispose { Peek.key?.takeIf { it.startsWith("clip ") }?.let(Peek::stop) } }
    VerticalPager(place, Modifier.fillMaxSize(), key = { films.getOrNull(it)?.id ?: it }, beyondViewportPageCount = 1, flingBehavior = androidx.compose.foundation.pager.PagerDefaults.flingBehavior(place, snapPositionalThreshold = 0.15f)) { i ->
        val f = films[i]
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 92.dp).navigationBarsPadding()) {
            Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(24.dp)).border(1.dp, water.line, RoundedCornerShape(24.dp)).combinedClickable(onClickLabel = "Jeda atau putar klip", onLongClick = { nav.menu(f, false) }) { if (Peek.key == "clip ${f.id}" && !Peek.trouble) Peek.hold(Peek.running) else Peek.show("clip ${f.id}", f.id, null, f.scene, 45, heard) }) {
                Moving("clip ${f.id}", f.poster ?: f.wide, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color(0xF2030F2C))))
                val mine = Peek.key == "clip ${f.id}" && Peek.drawn == Peek.key
                if ((mine && !Peek.running) || (Peek.key == "clip ${f.id}" && Peek.trouble)) Box(Modifier.align(Alignment.Center).size(66.dp).clip(CircleShape).background(Color(0x99041A45)), Alignment.Center) { Sym(Icons.Rounded.PlayArrow, null, 38.dp, Color.White) }
                if (Peek.key == "clip ${f.id}" && Peek.trouble) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 120.dp, start = 24.dp, end = 24.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xCC041A45)).padding(horizontal = 14.dp, vertical = 8.dp)) { Text("Klip belum bisa dimuat. Ketuk untuk mencoba lagi.", color = Color.White, style = Type.small, textAlign = TextAlign.Center) }
                Box(Modifier.align(Alignment.TopEnd).padding(12.dp).size(40.dp).clip(CircleShape).background(Color(0x99041A45)).clickable { heard = !heard; Peek.sound(heard) }, Alignment.Center) { Sym(if (heard) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff, if (heard) "Matikan suara klip" else "Nyalakan suara klip", 20.dp, Color.White) }
                Column(Modifier.align(Alignment.BottomStart).padding(start = 18.dp, end = 84.dp, bottom = 18.dp)) { Text(f.title, color = Color.White, style = Type.big, maxLines = 2); Facts(f, Modifier.padding(top = 5.dp), Color(0xFFCBE6FF)); Feels(f.mood, Modifier.padding(top = 6.dp), Color(0xFFCBE6FF), TextAlign.Start) }
                val on = Store.inList(f.id); val love = Store.mine.rates[f.id] == Rate.Love
                Column(Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 14.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                    Round(if (love) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Suka", love) { Store.rate(f, if (love) null else Rate.Love) }
                    Round(if (on) Icons.Rounded.Check else Icons.Rounded.Add, "Daftar", on) { Store.toggleList(f) }
                    Round(Icons.Rounded.Share, "Bagikan", false) { share(ctx, f.title + (f.link?.let { "\n$it" } ?: "")) }
                }
            }
            Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp)) { Pill("Tonton dari awal", Icons.Rounded.PlayArrow, true, Modifier.weight(1f), 46.dp) { nav.play(f, null, "") }; Pill("Info", Icons.Outlined.Info, false, Modifier, 46.dp) { nav.open(f) } }
        }
    }
}
@Composable
private fun Round(icon: androidx.compose.ui.graphics.vector.ImageVector, name: String, on: Boolean, onClick: () -> Unit) = Column(Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) { Sym(icon, null, 28.dp, if (on) Color(0xFF52CDFF) else Color.White); Text(name, color = Color.White, style = Type.tiny) }

// ---------- Baru & Populer ----------

private val news = LazyListState()
fun freshTop() = news.requestScrollToItem(0)

@Composable
fun FreshPage(nav: Nav) {
    val page = remember { Load.of("fresh") { Catalog.source.fresh() } }.wake()
    val scope = rememberCoroutineScope()
    val shelves = page.value?.map { it.copy(films = it.films.seen()) }?.filter { it.films.isNotEmpty() }
    Column(Modifier.fillMaxSize()) {
        Header("Baru & Populer") { Tap(Icons.Rounded.Search, "Cari") { nav.go(Place.Find) } }
        if (shelves == null) { if (page.problem != null) Trouble(page.problem!!) { page.go(true) } else Wait(); return@Column }
        // where each part begins in the list
        val starts = remember(shelves) { var n = 0; shelves.map { s -> n.also { n += 1 + s.films.size } } }
        val here by remember(shelves) { derivedStateOf { starts.indexOfLast { it <= news.firstVisibleItemIndex + if (news.firstVisibleItemScrollOffset > 0) 0 else 0 }.coerceAtLeast(0) } }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), Arrangement.spacedBy(8.dp)) { shelves.forEachIndexed { i, s -> Choice(s.title, i == here) { scope.launch { news.animateScrollToItem(starts[i]) } } } }
        LazyColumn(Modifier.fillMaxSize(), news, PaddingValues(bottom = BELOW)) {
            shelves.forEach { s ->
                item("t ${s.title}") { Title(s.title) }
                itemsIndexed(s.films, { _, f -> s.title + f.id }) { i, f ->
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 22.dp).clip(RoundedCornerShape(20.dp)).background(water.glass).combinedClickable(onLongClick = { nav.menu(f, false) }) { nav.open(f) }) {
                        Box { Cover(f.wide ?: f.poster, Modifier.fillMaxWidth().aspectRatio(16f / 9), RoundedCornerShape(0.dp), f.title); if (s.shape == RowStyle.Ranked) Box(Modifier.padding(10.dp).clip(RoundedCornerShape(12.dp)).background(water.flow).padding(horizontal = 12.dp, vertical = 4.dp)) { Text("${i + 1}", color = Color.White, style = Type.big) } }
                        Column(Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 8.dp)) {
                            Text(f.title, color = water.text, style = Type.title); Facts(f, Modifier.padding(top = 4.dp)); Text(f.about, Modifier.padding(top = 8.dp, end = 8.dp), water.soft, style = Type.body, maxLines = 4, overflow = TextOverflow.Ellipsis); Feels(f.mood, Modifier.padding(top = 8.dp), water.accent, TextAlign.Start)
                            Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Pill("Putar", Icons.Rounded.PlayArrow, true) { nav.play(f, null, "") }; val on = Store.inList(f.id); Pill("Daftar Saya", if (on) Icons.Rounded.Check else Icons.Rounded.Add) { Store.toggleList(f) } }
                        }
                    }
                }
            }
        }
    }
}
