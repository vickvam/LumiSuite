package com.vickvam.lumibox.ui

import android.view.TextureView
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.vickvam.lumibox.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the second player shows, filling its place; the picture stays until it moves. */
@Composable
fun Moving(name: String, picture: String?, modifier: Modifier) = Box(modifier.clipToBounds()) {
    if (Peek.key == name) BoxWithConstraints(Modifier.fillMaxSize().clipToBounds(), Alignment.Center) {
        val box = maxWidth / maxHeight; val r = Peek.ratio
        val (w, h) = if (r > box) maxHeight * r to maxHeight else maxWidth to maxWidth / r
        AndroidView({ TextureView(it).also(Peek.exo::setVideoTextureView) }, Modifier.requiredSize(w, h), onRelease = { runCatching { Peek.exo.clearVideoTextureView(it) } })
    }
    val cover by animateFloatAsState(if (Peek.key == name && Peek.drawn == name) 0f else 1f, tween(if (Store.fast) 0 else 400), label = "cover")
    if (cover > 0f) Cover(picture, Modifier.fillMaxSize().graphicsLayer { alpha = cover }, RoundedCornerShape(0.dp))
}

/** The page of a film: it comes from below, and is drawn down to close it. */
@Composable
fun DetailPage(first: Film, nav: Nav) {
    val page = remember(first.id) { Load.of("film ${first.id}") { Catalog.source.details(first.id) } }.wake()
    val f = page.value?.film ?: first
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    val tall = LocalDensity.current.run { 700.dp.toPx() }
    // it comes up once, not again when a film was watched in between
    var came by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val fall = remember { Animatable(if (Store.fast || came) 0f else tall) }
    LaunchedEffect(Unit) { came = true; fall.animateTo(0f, spring(1f, 500f)) }
    val pulling = remember { object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset { if (fall.value <= 0f || available.y >= 0) return Offset.Zero; val by = maxOf(available.y, -fall.value); scope.launch { fall.snapTo(fall.value + by) }; return Offset(0f, by) }
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset { if (available.y <= 0 || source != NestedScrollSource.UserInput) return Offset.Zero; scope.launch { fall.snapTo(fall.value + available.y * 0.75f) }; return Offset(0f, available.y) }
        override suspend fun onPreFling(available: Velocity): Velocity { if (fall.value <= 0f) return Velocity.Zero; if (fall.value > tall * 0.2f || available.y > 2200) { fall.animateTo(tall * 1.4f, tween(160)); nav.back() } else fall.animateTo(0f, spring(0.9f, 600f)); return available }
    } }
    val name = "detail ${first.id}"
    LaunchedEffect(first.id, Now.open, Store.settings.previews) { if (Store.settings.previews && !Store.fast && !Now.open && Store.online) { delay(1100); Peek.show(name, f.id, null, f.scene, 40, false) } }
    DisposableEffect(first.id) { onDispose { Peek.stop(name) } }
    // far down the page nobody sees it
    LaunchedEffect(Unit) { snapshotFlow { list.firstVisibleItemIndex > 1 }.collect { Peek.hold(it) } }

    val going = Store.seen(f.id)?.takeIf { it.at > 5 }
    val key = if (f.series) null else f.id
    var season by remember(first.id) { mutableStateOf<String?>(going?.season?.ifEmpty { null }) }
    var tab by remember(first.id) { mutableIntStateOf(0) }
    var choosing by remember { mutableStateOf(false) }
    val seasons = page.value?.seasons.orEmpty()
    val here = seasons.firstOrNull { it.name == season } ?: seasons.firstOrNull()
    val similar = page.value?.similar.orEmpty().seen().tasteFilter().noDisliked()
    val tabs = listOfNotNull(if (f.series) "Episode" else null, "Serupa", "Info")
    val w = water
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f * (1 - (fall.value / tall).coerceIn(0f, 1f))))) {
        Box(Modifier.fillMaxSize().graphicsLayer { translationY = fall.value; val s = 1 - (fall.value / tall).coerceIn(0f, 1f) * 0.06f; scaleX = s; scaleY = s }.then(if (fall.value > 0f) Modifier.clip(RoundedCornerShape(24.dp)) else Modifier).background(w.deep).nestedScroll(pulling)) {
            LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = BELOW)) {
                item("picture") {
                    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9 * if (top > 40.dp) 0.88f else 0.92f)) {
                        Moving(name, f.wide ?: f.poster, Modifier.fillMaxSize())
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x8C030F2C), 0.35f to Color.Transparent, 0.7f to Color.Transparent, 1f to w.deep)))
                        if (Peek.key == name && Peek.drawn == name) Box(Modifier.align(Alignment.BottomEnd).padding(12.dp).size(38.dp).clip(CircleShape).background(Color(0x99041A45)).clickable { Peek.sound(!Peek.loud) }, Alignment.Center) { Sym(if (Peek.loud) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff, if (Peek.loud) "Matikan suara cuplikan" else "Nyalakan suara cuplikan", 20.dp, Color.White) }
                    }
                }
                item("head") {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        if (f.series) Text("SERIAL", color = w.accent, style = Type.tiny.copy(letterSpacing = androidx.compose.ui.unit.TextUnit(2f, androidx.compose.ui.unit.TextUnitType.Sp)))
                        Text(f.title, Modifier.padding(top = 2.dp), w.text, style = Type.big)
                        Facts(f, Modifier.padding(top = 8.dp))
                        val now = going?.takeIf { !it.done || f.series }
                        val follows = if (f.series && going?.done == true) seasons.flatMap { s -> s.episodes.map { s.name to it } }.let { all -> all.getOrNull(all.indexOfFirst { it.second.id == going.episode?.id } + 1) } else null
                        Pill(when { follows != null -> "Putar ${mark(follows.first, follows.second)}"; now?.episode != null -> (if (now.done) "Putar " else "Lanjutkan ") + mark(now.season, now.episode); now != null -> "Lanjutkan"; else -> "Putar" }, Icons.Rounded.PlayArrow, true, Modifier.padding(top = 16.dp).fillMaxWidth(), 46.dp) { nav.play(f, follows?.second ?: now?.episode, follows?.first ?: now?.season.orEmpty()) }
                        if (now != null && follows == null && now.part > 0.01f) Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) { Fill(now.part, Modifier.weight(1f)); Text(left(now), Modifier.padding(start = 10.dp), w.soft, style = Type.small) }
                        if (key != null) DownloadPill(key, Modifier.padding(top = 10.dp).fillMaxWidth()) { nav.download(f, null, "") }
                        else here?.let { s -> val rest = s.episodes.count { Downloads.find(it.id) == null }; if (rest > 0) Pill("Download ${s.name}", Icons.Rounded.Download, false, Modifier.padding(top = 10.dp).fillMaxWidth(), 46.dp) { s.episodes.forEach { nav.download(f, it, s.name) } } else Pill("${s.name} ada di Unduhan", Icons.Rounded.DownloadDone, false, Modifier.padding(top = 10.dp).fillMaxWidth(), 46.dp) { nav.go(Place.Own("downloads")) } }
                        var whole by remember { mutableStateOf(false) }
                        if (f.about.isNotEmpty()) Text(f.about, Modifier.padding(top = 14.dp).animateContentSize().clickable { whole = !whole }, w.text, style = Type.body, maxLines = if (whole) 40 else 4, overflow = TextOverflow.Ellipsis)
                        listOf("Pemeran" to f.cast, "Pembuat" to f.makers).forEach { (n, l) -> if (l.isNotEmpty()) Text("$n: ${l.joinToString()}", Modifier.padding(top = 6.dp), w.soft, style = Type.small, maxLines = if (whole) 9 else 1, overflow = TextOverflow.Ellipsis) }
                        Row(Modifier.padding(top = 10.dp).offset(x = (-10).dp), Arrangement.spacedBy(14.dp)) {
                            val on = Store.inList(f.id); val rate = Store.mine.rates[f.id]
                            Deed(if (on) Icons.Rounded.Check else Icons.Rounded.Add, "Daftar Saya", on) { Store.toggleList(f) }
                            Deed(rateIcon(rate), rate?.label ?: "Nilai", rate != null) { nav.rate(f) }
                            Deed(Icons.Rounded.Share, "Bagikan") { share(ctx, f.title + (f.link?.let { "\n$it" } ?: "")) }
                        }
                    }
                }
                item("tabs") {
                    Row(Modifier.padding(top = 10.dp).fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(22.dp)) { tabs.forEachIndexed { i, t -> Column(Modifier.width(IntrinsicSize.Max).clickable { tab = i }, horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).then(if (tab == i) Modifier.background(w.flow) else Modifier.background(Color.Transparent))); Text(t, Modifier.padding(vertical = 10.dp), if (tab == i) w.text else w.soft, style = Type.head) } } }
                }
                when (tabs[tab.coerceAtMost(tabs.lastIndex)]) {
                    "Episode" -> {
                        if (page.value == null) item { if (page.problem != null) Trouble(page.problem!!) { page.go(true) } else Wait() }
                        if (seasons.size > 1) item("season") { Pill(here?.name ?: "", Icons.Rounded.ExpandMore, false, Modifier.padding(start = 16.dp, bottom = 8.dp)) { choosing = true } }
                        items(here?.episodes.orEmpty(), { it.id }) { e -> EpisodeRow(e, f, here!!.name, Now.episode?.id == e.id, nav) }
                    }
                    "Serupa" -> {
                        if (page.value == null) item { if (page.problem != null) Trouble(page.problem!!) { page.go(true) } else Wait() }
                        else if (similar.isEmpty()) item { Text("Belum ada yang serupa.", Modifier.padding(24.dp), w.soft, style = Type.body) }
                        items(similar.chunked(3)) { three -> Row(Modifier.padding(horizontal = 16.dp, vertical = 5.dp), Arrangement.spacedBy(10.dp)) { three.forEach { Poster(it, nav, Modifier.weight(1f)) }; repeat(3 - three.size) { Spacer(Modifier.weight(1f)) } } }
                    }
                    else -> item("info") { Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), Arrangement.spacedBy(12.dp)) {
                        listOf("Judul" to f.title, "Genre" to f.genres.joinToString(), "Suasana" to f.mood.joinToString(), "Pemeran" to f.cast.joinToString(), "Pembuat" to f.makers.joinToString(), "Batas usia" to (f.age?.let { if (it <= 0) "Semua umur" else "$it tahun ke atas" } ?: ""), "Sumber" to f.credit).forEach { (n, t) -> if (t.isNotEmpty()) Column { Text(n, color = w.soft, style = Type.small); Text(t, color = w.text, style = Type.body) } }
                    } }
                }
            }
            // further down a bar with the title takes the place of the picture
            val down by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > (list.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 9999) * 0.55f } }
            val bar by animateFloatAsState(if (down) 1f else 0f, tween(if (Store.fast) 0 else 180), label = "bar")
            Row(Modifier.fillMaxWidth().background(w.deep.copy(alpha = bar)).padding(top = top).padding(6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Box(Modifier.padding(4.dp).size(38.dp).clip(CircleShape).background(Color(0x99041A45)).clickable { nav.back() }, Alignment.Center) { Sym(Icons.Rounded.KeyboardArrowDown, "Kembali", 26.dp, Color.White) }
                Text(f.title, Modifier.weight(1f).padding(horizontal = 10.dp).graphicsLayer { alpha = bar }, w.text, style = Type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.padding(4.dp).size(38.dp).clip(CircleShape).background(Color(0x99041A45)).clickable { nav.go(Place.Find) }, Alignment.Center) { Sym(Icons.Rounded.Search, "Cari", 21.dp, Color.White) }
            }
        }
    }
    if (choosing) Sheet({ choosing = false }, "Pilih musim") { Column(Modifier.verticalScroll(rememberScrollState())) { seasons.forEach { s -> Line(null, s.name, "${s.episodes.size} episode", s.name == here?.name) { season = s.name; choosing = false } } } }
}

/** "Download", how far it is, or that it's there. Always how it really stands. */
@Composable
fun DownloadPill(key: String, modifier: Modifier, start: () -> Unit) {
    val s = Downloads.find(key)
    val now = Downloads.busy == key
    Pill(when { s == null -> "Download"; s.done -> "Terunduh"; s.paused -> "Dijeda, lanjutkan"; s.problem != null -> "Gagal, coba lagi"; now -> "Mengunduh ${(Downloads.progress * 100).toInt()}%"; Downloads.waiting -> "Menunggu Wi-Fi"; else -> "Menunggu giliran" },
        when { s == null -> Icons.Rounded.Download; s.done -> Icons.Rounded.DownloadDone; s.paused || s.problem != null -> Icons.Rounded.Refresh; else -> Icons.Rounded.Pause }, false, modifier, 46.dp) { act(key, start) }
}
private fun act(key: String, start: () -> Unit) { val s = Downloads.find(key); when { s == null -> start(); s.done -> Now.say("Sudah ada di Unduhan"); s.paused || s.problem != null -> Downloads.resume(key); else -> Downloads.pause(key) } }
/** The same as a small round mark */
@Composable
fun DownloadMark(key: String, start: () -> Unit) {
    val s = Downloads.find(key)
    IconButton({ act(key, start) }) {
        when {
            s == null -> Sym(Icons.Rounded.Download, "Download", 22.dp, water.soft)
            s.done -> Sym(Icons.Rounded.DownloadDone, "Terunduh", 22.dp, water.accent)
            s.paused || s.problem != null -> Sym(Icons.Rounded.Refresh, "Lanjutkan unduhan", 22.dp, if (s.problem != null) alarm else water.soft)
            else -> { val p = if (Downloads.busy == key) Downloads.progress else 0f; Box(contentAlignment = Alignment.Center) { CircularProgressIndicator({ p }, Modifier.size(24.dp), water.accent, 2.5.dp, water.line); Sym(Icons.Rounded.Pause, "Jeda unduhan", 13.dp, water.accent) } }
        }
    }
}

@Composable
fun EpisodeRow(e: Episode, f: Film, season: String, here: Boolean, nav: Nav, onPlay: () -> Unit = { nav.play(f, e, season) }) = Column(Modifier.fillMaxWidth().clickable(onClick = onPlay).padding(start = 16.dp, end = 4.dp, top = 9.dp, bottom = 9.dp)) {
    val seen = Store.mine.episodes[e.id]
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(128.dp).aspectRatio(16f / 9).clip(RoundedCornerShape(10.dp)), Alignment.Center) {
            Cover(e.picture ?: f.wide, Modifier.fillMaxSize(), RoundedCornerShape(0.dp))
            Box(Modifier.size(32.dp).clip(CircleShape).background(Color(0x99041A45)).border(1.dp, Color.White, CircleShape), Alignment.Center) { Sym(Icons.Rounded.PlayArrow, null, 20.dp, Color.White) }
            if (seen != null) Fill(if (seen.done) 1f else seen.part, Modifier.align(Alignment.BottomCenter))
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text("${e.number}. ${e.title}", color = if (here) water.accent else water.text, style = Type.head, maxLines = 2, overflow = TextOverflow.Ellipsis); Text(if (here) "Sedang diputar" else e.minutes?.let(::long) ?: "", color = water.soft, style = Type.small) }
        DownloadMark(e.id) { nav.download(f, e, season) }
    }
    if (e.about.isNotEmpty()) Text(e.about, Modifier.padding(top = 7.dp, end = 12.dp), water.soft, style = Type.small, maxLines = 3, overflow = TextOverflow.Ellipsis)
}

/** Held down: the film in short. */
@Composable
fun FilmMenu(f: Film, going: Boolean, nav: Nav, close: () -> Unit) = Sheet(close) {
    val ctx = LocalContext.current
    Row(Modifier.padding(horizontal = 20.dp)) {
        Cover(f.poster ?: f.wide, Modifier.width(92.dp).aspectRatio(2f / 3))
        Column(Modifier.padding(start = 14.dp)) { Text(f.title, color = water.text, style = Type.title, maxLines = 2, overflow = TextOverflow.Ellipsis); Facts(f, Modifier.padding(top = 4.dp)); Text(f.about, Modifier.padding(top = 7.dp), water.text, style = Type.small, maxLines = 5, overflow = TextOverflow.Ellipsis) }
    }
    val on = Store.inList(f.id); val rate = Store.mine.rates[f.id]
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.SpaceEvenly) {
        Deed(Icons.Rounded.PlayArrow, "Putar") { close(); nav.play(f, null, "") }
        if (!f.series) { val s = Downloads.find(f.id); Deed(if (s?.done == true) Icons.Rounded.DownloadDone else Icons.Rounded.Download, if (s == null) "Download" else if (s.done) "Terunduh" else "Mengunduh", s != null) { if (s == null) nav.download(f, null, "") else { close(); nav.go(Place.Own("downloads")) } } }
        Deed(if (on) Icons.Rounded.Check else Icons.Rounded.Add, "Daftar Saya", on) { Store.toggleList(f) }
        Deed(rateIcon(rate), rate?.label ?: "Nilai", rate != null) { close(); nav.rate(f) }
    }
    Line(Icons.Outlined.Info, if (f.series) "Episode & info" else "Info lengkap") { close(); nav.open(f) }
    Line(Icons.Rounded.Share, "Bagikan") { close(); share(ctx, f.title + (f.link?.let { "\n$it" } ?: "")) }
    if (going) Line(Icons.Rounded.Close, "Hapus dari Lanjutkan Menonton") { close(); Store.putAway(f.id) }
}

@Composable
fun RateSheet(f: Film, close: () -> Unit) = Sheet(close, "Bagaimana ${f.title}?") {
    val now = Store.mine.rates[f.id]
    val scope = rememberCoroutineScope()
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.SpaceEvenly) { Rate.entries.forEach { r -> Deed(rateIcon(r), r.label, now == r) { Store.rate(f, if (now == r) null else r); scope.launch { delay(350); close() } } } }
    Text("Beranda menyesuaikan dengan yang Anda sukai. Penilaian hanya tersimpan di HP ini.", Modifier.padding(horizontal = 20.dp, vertical = 8.dp), water.soft, style = Type.small)
}
