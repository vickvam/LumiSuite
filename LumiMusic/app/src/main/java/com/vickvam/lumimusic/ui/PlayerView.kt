package com.vickvam.lumimusic.ui

import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.util.lerp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.media3.common.Player
import com.vickvam.lumimusic.*
import com.vickvam.lumimusic.yt.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

val MINI = 64.dp

/** The player: small above the tabs, or over the whole screen. One surface that grows as it's drawn up. */
@Composable
fun PlayerLayer(below: Dp, nav: Nav) {
    val song = Now.song ?: return
    val open = remember { Animatable(if (Now.expanded) 1f else 0f) }
    /** How far the songs are drawn aside */
    val side = remember { Animatable(0f) }
    /** The small one drawn down, to close it */
    val sink = remember { Animatable(0f) }
    /** What's drawn up over it: the queue, the words or what's like it */
    var tab by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(Now.expanded) { if (!Now.expanded) tab = null }
    // nobody sees the water under it, so it needn't be drawn
    var covered by remember { mutableStateOf(false) }
    LaunchedEffect(tab != null) { if (tab != null) { kotlinx.coroutines.delay(500); covered = true } else covered = false }
    val scope = rememberCoroutineScope()
    val d = LocalDensity.current
    val status = with(d) { WindowInsets.statusBars.getTop(d).toDp() }
    LaunchedEffect(Now.expanded) { val to = if (Now.expanded) 1f else 0f; if (open.value != to) { if (Store.fast) open.animateTo(to, tween(160)) else open.animateTo(to, spring(0.9f, 380f)) } }
    BackHandler(Now.expanded && tab == null) { Now.expanded = false }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth; val h = maxHeight
        val wp = with(d) { w.toPx() }; val hp = with(d) { h.toPx() }
        val run = with(d) { (h - below - MINI).toPx() }
        fun settle(v: Float) { scope.launch { val to = if (v < -900) 1f else if (v > 900) 0f else if (open.value > 0.5f) 1f else 0f; if (Now.expanded == (to == 1f)) open.animateTo(to, spring(0.9f, 380f)) else Now.expanded = to == 1f } }
        fun aside(v: Float) = scope.launch {
            val go = when { (side.value < -wp * 0.24f || v < -1200) && Now.upNext != null -> -1; (side.value > wp * 0.24f || v > 1200) && Now.index > 0 -> 1; else -> 0 }
            side.animateTo(go * wp, tween(if (go == 0) 180 else 160))
            if (go == -1) Now.forward() else if (go == 1) Now.backOne()
            // the next one stands where this one went, so nothing jumps
            side.snapTo(0f)
        }
        val up by remember { derivedStateOf { open.value > 0.02f } }
        val full by remember { derivedStateOf { open.value > 0.98f } }
        val wat = water
        Box(Modifier.layout { m, c ->
            val o = open.value.coerceIn(0f, 1f)
            val pad = lerp(8.dp.toPx(), 0f, o)
            val wide = (wp - 2 * pad).toInt(); val tall = lerp(MINI.toPx(), hp, o).toInt()
            val p = m.measure(Constraints.fixed(wide, tall))
            layout(c.maxWidth, c.maxHeight) { p.place(pad.toInt(), (run * (1 - o) + sink.value).toInt()) }
        }.graphicsLayer { clip = true; shape = RoundedCornerShape(lerp(20f, 0f, open.value.coerceIn(0f, 1f)).dp); alpha = 1 - (sink.value / 200.dp.toPx()).coerceIn(0f, 1f) }
            .drawBehind { drawRect(wat.panel); drawRect(wat.backdrop, alpha = open.value.coerceIn(0f, 1f)) }
            .pull(Orientation.Vertical, onPull = { by -> scope.launch { if (open.value <= 0f && by.y > 0 || sink.value > 0) sink.snapTo((sink.value + by.y).coerceAtLeast(0f)) else open.snapTo((open.value - by.y / run).coerceIn(0f, 1f)) } }, onStop = { v -> scope.launch {
                if (sink.value > 0) { if (sink.value > with(d) { 46.dp.toPx() } || v.y > 1400) { sink.animateTo(with(d) { 200.dp.toPx() }, tween(140)); Now.close(); sink.snapTo(0f) } else sink.animateTo(0f) } else settle(v.y)
            } })
            .pull(Orientation.Horizontal, onPull = { by -> scope.launch { side.snapTo(side.value + by.x * if (side.value + by.x < 0 && Now.upNext == null || side.value + by.x > 0 && Now.index == 0) 0.3f else 1f) } }, onStop = { v -> aside(v.x) })
            .clickable(remember { MutableInteractionSource() }, null, enabled = !Now.expanded, onClickLabel = "Buka pemutar") { Now.expanded = true }) {
            if (up) { if (!covered) Tide(Modifier.matchParentSize().graphicsLayer { alpha = ((open.value - 0.3f) / 0.7f).coerceIn(0f, 1f) }); Full(nav, w, h, status, open, side, full) { tab = it } }
            if (!full) Mini(song, side, Modifier.graphicsLayer { alpha = (1 - open.value * 4).coerceIn(0f, 1f) })
            // the cover goes from the small player's place to the large one's
            val large = coverSize(w, h)
            if ((!Now.watching && (Now.official == null || Now.problem != null)) || !full) Box(Modifier.layout { m, c ->
                val o = open.value.coerceIn(0f, 1f)
                val s = lerp(48.dp.toPx(), large.toPx(), o)
                val p = m.measure(Constraints.fixed(s.toInt(), s.toInt()))
                val x = lerp(8.dp.toPx(), (wp - s) / 2, o); val y = lerp(8.dp.toPx(), (status + 62.dp).toPx() + ((coverRoom(h) - large).toPx() / 2).coerceAtLeast(0f), o)
                layout(c.maxWidth, c.maxHeight) { p.place(x.toInt(), y.toInt()) }
            }) {
                fun Modifier.at(n: Int) = graphicsLayer { translationX = if (open.value < 0.02f) 0f else side.value + n * wp }
                val shape = RoundedCornerShape(if (up) 24.dp else 12.dp)
                if (up) { Now.queue.getOrNull(Now.index - 1)?.let { Cover(it.song.cover, Modifier.matchParentSize().at(-1), shape, 1080) }; Now.upNext?.let { Cover(it.cover, Modifier.matchParentSize().at(1), shape, 1080) } }
                Cover(song.cover, Modifier.matchParentSize().at(0), shape, 1080)
            }
            // over the cover too
            if (up) Box(Modifier.requiredSize(w, h).graphicsLayer { alpha = ((open.value - 0.35f) / 0.65f).coerceIn(0f, 1f) }) { Below(tab, nav, song) { tab = it } }
        }
        // YouTube's own player: in the cover's place, and above the small player while you look around. It has to be seen, large enough and with nothing over it
        Now.official?.takeIf { Now.problem == null }?.let { o ->
            val foot = with(d) { WindowInsets.navigationBars.getBottom(d).toDp() }
            Box(Modifier.layout { m, c ->
                val f = if (tab == null) open.value.coerceIn(0f, 1f) else 0f
                val wide = minOf(wp - 16.dp.toPx(), 480.dp.toPx())
                val tall = maxOf(wide * 9 / 16, 200.dp.toPx())
                val p = m.measure(Constraints.fixed(wide.toInt(), tall.toInt()))
                val low = (if (tab == null) run else hp - foot.toPx()) - tall - 8.dp.toPx()
                layout(c.maxWidth, c.maxHeight) { p.place(((wp - wide) / 2).toInt(), lerp(low, (status + 62.dp).toPx() + ((coverRoom(h).toPx() - tall) / 2).coerceAtLeast(0f), f).toInt()) }
            }.clip(RoundedCornerShape(14.dp))) { OfficialView(o, Modifier.fillMaxSize()) }
        }
    }
}

private fun coverRoom(h: Dp) = h * 0.44f
private fun coverSize(w: Dp, h: Dp) = minOf(w - 48.dp, coverRoom(h)).coerceAtLeast(1.dp)
private const val SLOW = "Mencari sumber lagu yang bisa diputar…"

@Composable
private fun Mini(s: Song, side: Animatable<Float, AnimationVector1D>, modifier: Modifier) = Box(modifier.fillMaxWidth().height(MINI)) {
    Row(Modifier.fillMaxSize().padding(start = 66.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).graphicsLayer { translationX = side.value * 0.5f; alpha = 1 - (abs(side.value) / (size.width * 0.8f)).coerceIn(0f, 1f) }) {
            Text(s.title, color = water.text, style = Type.action, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(Now.problem ?: if (Now.slow) SLOW else s.by, color = if (Now.problem != null) alarm else water.soft, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val on = Store.isLiked(s.id)
        Tap(if (on) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (on) "Batal suka" else "Suka", if (on) water.accent else water.text, 21.dp, Modifier.size(40.dp)) { Store.toggleLike(s) }
        if (Now.loading) Box(Modifier.size(40.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(22.dp), water.accent, 2.5.dp) }
        else Tap(if (Now.problem != null) Icons.Rounded.Refresh else if (Now.going) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (Now.going) "Jeda" else "Putar", size = 29.dp, modifier = Modifier.size(40.dp)) { Now.toggle() }
        Tap(Icons.Rounded.SkipNext, "Berikutnya", if (Now.upNext != null) water.text else water.line, 25.dp, Modifier.size(40.dp)) { Now.forward() }
        Tap(Icons.Rounded.Close, "Tutup pemutar", water.soft, 21.dp, Modifier.size(40.dp)) { Now.close() }
    }
    val w = water
    Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp)) { drawRect(w.line); if (Now.length > 0) drawRect(w.flow, size = size.copy(width = size.width * (Now.at / Now.length).toFloat().coerceIn(0f, 1f))) }
}

private val Tides = Current(5200)
/** The song as water: it rises in the player while the song goes on. */
@Composable
private fun Tide(modifier: Modifier) {
    val w = water
    val moving = !Store.fast && Now.playing
    Tides.force(moving)
    val part by animateFloatAsState(if (Now.length > 0) (Now.at / Now.length).toFloat().coerceIn(0f, 1f) else 0f, tween(if (Store.fast) 0 else 600, easing = LinearEasing), label = "level")
    val path = remember { Path() }
    val tint = if (w.dark) Color(0xFF3FB6FF) else Color(0xFF2F8BFF)
    Canvas(modifier) {
        val y0 = size.height * (0.93f - 0.72f * part)
        for (i in 0..1) {
            path.rewind(); path.moveTo(0f, size.height)
            for (k in 0..24) path.lineTo(k * size.width / 24, y0 + i * 16.dp.toPx() + sin(k / 24f * 2 * PI.toFloat() * (1f + i * 0.4f) + Tides.turn * (if (i == 0) 1 else -1) + i) * 9.dp.toPx())
            path.lineTo(size.width, size.height); path.close()
            drawPath(path, Brush.verticalGradient(listOf(tint.copy(alpha = if (w.dark) 0.17f else 0.2f), tint.copy(alpha = 0.03f)), y0, size.height))
        }
    }
}

@Composable
private fun Full(nav: Nav, w: Dp, h: Dp, status: Dp, open: Animatable<Float, AnimationVector1D>, side: Animatable<Float, AnimationVector1D>, full: Boolean, pick: (Int) -> Unit) {
    val s = Now.song ?: return
    val ctx = LocalContext.current
    var sheet by remember { mutableStateOf<String?>(null) }
    val room = coverRoom(h)
    val wp = with(LocalDensity.current) { w.toPx() }
    LaunchedEffect(Now.expanded) { if (!Now.expanded) sheet = null }
    Box(Modifier.requiredSize(w, h).graphicsLayer { alpha = ((open.value - 0.35f) / 0.65f).coerceIn(0f, 1f) }) {
        Column(Modifier.fillMaxSize().padding(top = status).navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Tap(Icons.Rounded.KeyboardArrowDown, "Kecilkan pemutar", size = 30.dp) { Now.expanded = false }
                Box(Modifier.weight(1f), Alignment.Center) {
                    if (s.local) Text(Now.from, color = water.soft, style = Type.small, maxLines = 1)
                    else Row(Modifier.clip(RoundedCornerShape(18.dp)).background(water.glass).padding(3.dp)) { listOf("Lagu", "Video").forEachIndexed { i, n -> val on = (i == 1) == Now.watching; Box(Modifier.clip(RoundedCornerShape(15.dp)).then(if (on) Modifier.background(water.flow) else Modifier).clickable { Now.watch(i == 1) }.height(30.dp).widthIn(min = 76.dp), Alignment.Center) { if (i == 1 && Now.lookingForVideo) CircularProgressIndicator(Modifier.size(14.dp), water.accent, 2.dp) else Text(n, color = if (on) Color.White else water.soft, style = Type.action) } } }
                }
                Tap(Icons.Rounded.MoreVert, "Menu lagu") { sheet = "menu" }
            }
            // room for the cover, which lies above all this; a tap twice at its side jumps
            Box(Modifier.fillMaxWidth().height(room + 12.dp).pointerInput(Unit) { detectTapGestures(onDoubleTap = { o -> if (o.x < size.width / 2) Now.seek((Now.at - 10).coerceAtLeast(0.0)) else Now.seek((Now.at + 10).coerceAtMost(Now.length)); Now.say(if (o.x < size.width / 2) "−10 detik" else "+10 detik") }, onTap = { if (Now.watching) Now.toggle() }) }, Alignment.Center) {
                if (Now.watching && full) Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).heightIn(max = room).aspectRatio(Now.ratio.coerceIn(0.5f, 2.4f)).clip(RoundedCornerShape(18.dp)).background(Color.Black)) { AndroidView({ TextureView(it).also(Now.exo::setVideoTextureView) }, Modifier.fillMaxSize(), onRelease = { Now.exo.clearVideoTextureView(it) }) }
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).graphicsLayer { translationX = side.value * 0.6f; alpha = 1 - (abs(side.value) / (wp * 0.5f)).coerceIn(0f, 1f) }) {
                    Text(s.title, Modifier.basicMarquee(), water.text, style = Type.big, maxLines = 1)
                    Text(s.by, Modifier.padding(top = 2.dp).clip(RoundedCornerShape(6.dp)).clickable(enabled = s.artists.any { it.id.isNotEmpty() }) { s.artists.first { it.id.isNotEmpty() }.let { nav.go(Place.Who(it.id, it.name)) } }, water.soft, style = Type.head, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val on = Store.isLiked(s.id)
                Tap(if (on) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (on) "Batal suka" else "Suka", if (on) water.accent else water.text, 28.dp) { Store.toggleLike(s) }
            }
            LazyRow(Modifier.padding(top = 10.dp), contentPadding = PaddingValues(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (Now.official != null) item { Pill("Coba pemutar LumiMusic", Icons.Rounded.Refresh, tall = 34.dp) { Now.retry() } }
                if (Now.official != null || Now.problem != null && !s.local && Store.online) item { Pill("Buka di YouTube", tall = 34.dp) { Now.exo.pause(); openYouTube(ctx, s.id) } }
                if (!s.local) {
                    item { Pill("Simpan", Icons.AutoMirrored.Rounded.PlaylistAdd, tall = 34.dp) { nav.save(listOf(s)) } }
                    item { val x = Downloads.find(s.id); Pill(if (x?.done == true) "Terunduh" else if (x != null && x.problem == null) "${((Downloads.progress[s.id] ?: 0f) * 100).toInt()}%" else "Unduh", if (x?.done == true) Icons.Rounded.DownloadDone else Icons.Rounded.Download, tall = 34.dp) { if (x != null && x.problem == null) sheet = "menu" else nav.download(listOf(s)) } }
                    item { Pill("Bagikan", Icons.Rounded.Share, tall = 34.dp) { share(ctx, "${s.title} – ${s.by}\nhttps://music.youtube.com/watch?v=${s.id}") } }
                }
                item { Pill(if (Party.code != null) "Bersama ${Party.members.size + 1} orang" else "Dengar bersama", Icons.Rounded.Groups, Party.code != null, tall = 34.dp) { nav.go(Place.Party) } }
                item { Pill(if (Now.sleepAt != 0L) "Timer aktif" else "Timer", Icons.Rounded.Bedtime, tall = 34.dp) { sheet = "sleep" } }
                item { Pill("Equalizer", Icons.Rounded.GraphicEq, tall = 34.dp) { nav.go(Place.Tone) } }
            }
            Spacer(Modifier.weight(0.7f))
            Now.problem?.let { Text(it, Modifier.fillMaxWidth().padding(horizontal = 24.dp), alarm, style = Type.small, textAlign = TextAlign.Center, maxLines = 2) }
            if (Now.problem == null && Now.official != null) Text(com.vickvam.lumimusic.Official.NOTE, Modifier.fillMaxWidth().padding(horizontal = 24.dp), water.soft, style = Type.small, textAlign = TextAlign.Center, maxLines = 2)
            if (Now.problem == null && Now.slow) Text(SLOW, Modifier.fillMaxWidth().padding(horizontal = 24.dp), water.soft, style = Type.small, textAlign = TextAlign.Center, maxLines = 1)
            Stream(Modifier.padding(horizontal = 24.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Tap(Icons.Rounded.Shuffle, if (Now.shuffled) "Acak aktif" else "Acak", if (Now.shuffled) water.accent else water.text) { Now.shuffle() }
                IconButton({ Now.back() }, Modifier.size(56.dp)) { Sym(Icons.Rounded.SkipPrevious, "Sebelumnya", 38.dp) }
                Box(Modifier.size(74.dp).clip(CircleShape).background(water.flow).clickable { Now.toggle() }, Alignment.Center) { if (Now.loading) CircularProgressIndicator(Modifier.size(34.dp), Color.White, 3.dp) else Sym(if (Now.problem != null) Icons.Rounded.Refresh else if (Now.going) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (Now.going) "Jeda" else "Putar", 40.dp, Color.White) }
                IconButton({ Now.forward() }, Modifier.size(56.dp)) { Sym(Icons.Rounded.SkipNext, "Berikutnya", 38.dp, if (Now.upNext != null) water.text else water.line) }
                Tap(if (Now.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, when (Now.repeat) { Player.REPEAT_MODE_ONE -> "Ulangi satu lagu"; Player.REPEAT_MODE_ALL -> "Ulangi semua"; else -> "Ulangi" }, if (Now.repeat != Player.REPEAT_MODE_OFF) water.accent else water.text) { Now.turnRepeat() }
            }
            Spacer(Modifier.weight(0.6f))
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) { TABS.forEachIndexed { i, n -> Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(14.dp)).clickable { pick(i) }, Alignment.Center) { Text(n, color = water.text, style = Type.action) } } }
        }
    }
    when (sheet) {
        "menu" -> SongMenu(s, null, nav, true, { sheet = null }) { if (it == "tone") { sheet = null; nav.go(Place.Tone) } else sheet = it }
        "sleep" -> SleepSheet { sheet = null }
        "speed" -> SpeedSheet { sheet = null }
    }
}

private val TABS = listOf("Berikutnya", "Lirik", "Terkait")

/** The time line: what's heard is a wave, in the balanced mode. */
@Composable
private fun Stream(modifier: Modifier) {
    val w = water
    var pick by remember { mutableStateOf<Float?>(null) }
    val moving = Now.playing && !Store.fast
    val force = Sea.force(moving)
    val path = remember { Path() }
    val long = Now.length.toFloat()
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(30.dp).semantics { contentDescription = "Garis waktu" }.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                if (Now.length <= 0) return@awaitEachGesture
                down.consume()
                fun time(x: Float) = (x / size.width).coerceIn(0f, 1f) * Now.length.toFloat()
                pick = time(down.position.x)
                while (true) { val e = awaitPointerEvent().changes.first(); if (!e.pressed) break; pick = time(e.position.x); e.consume() }
                pick?.let { Now.seek(it.toDouble()) }
                pick = null
            }
        }) {
            val y = size.height / 2
            val t = pick ?: Now.at.toFloat()
            val x = if (long > 0) (t / long).coerceIn(0f, 1f) * size.width else 0f
            drawLine(w.line, Offset(x, y), Offset(size.width, y), 4.dp.toPx(), StrokeCap.Round)
            val high = force.value
            if (high > 0.01f && x > 8) { wave(path, 0f, x, y, 4.dp.toPx() * high, 30.dp.toPx(), Sea.turn); drawPath(path, w.flow, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round)) } else drawLine(w.flow, Offset(0f, y), Offset(x, y), 4.dp.toPx(), StrokeCap.Round)
            drawCircle(Color(0xFFE9FBFF), (if (pick != null) 10 else 7).dp.toPx(), Offset(x, y)); drawCircle(Color(0xFF1F9BFF), (if (pick != null) 5 else 3).dp.toPx(), Offset(x, y))
        }
        Row(Modifier.fillMaxWidth()) { Text(clock((pick ?: Now.at.toFloat()).toDouble()), Modifier.weight(1f), water.soft, style = Type.small); Text(clock(Now.length), color = water.soft, style = Type.small) }
    }
}

/** What comes next, the words, and what's like it: drawn up over the player, and down again. */
@Composable
private fun Below(tab: Int?, nav: Nav, s: Song, pick: (Int?) -> Unit) {
    val up = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val shown = tab != null
    LaunchedEffect(shown) { if (Store.fast) up.snapTo(if (shown) 1f else 0f) else up.animateTo(if (shown) 1f else 0f, tween(280, easing = FastOutSlowInEasing)) }
    val there by remember { derivedStateOf { up.value > 0f } }
    if (!shown && !there) return
    BackHandler(shown) { pick(null) }
    var last by remember { mutableIntStateOf(tab ?: 0) }
    if (tab != null) last = tab
    val pager = rememberPagerState(last) { 3 }
    LaunchedEffect(last) { if (pager.currentPage != last) pager.animateScrollToPage(last) }
    LaunchedEffect(pager.settledPage) { if (shown && pager.settledPage != last) pick(pager.settledPage) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val tall = constraints.maxHeight.toFloat()
        fun drag(by: Float) { scope.launch { up.snapTo((up.value - by / tall).coerceIn(0f, 1f)) } }
        fun drop(v: Float) { scope.launch { if (v > 1400 || v > -300 && up.value < 0.78f) pick(null) else up.animateTo(1f, tween(160)) } }
        val pull = remember { object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset { if (available.y >= 0 || up.value >= 1f || source != NestedScrollSource.UserInput) return Offset.Zero; drag(available.y); return Offset(0f, available.y) }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset { if (available.y <= 0 || source != NestedScrollSource.UserInput) return Offset.Zero; drag(available.y); return Offset(0f, available.y) }
            override suspend fun onPreFling(available: Velocity): Velocity { if (up.value >= 1f) return Velocity.Zero; drop(available.y); return available }
        } }
        val w = water
        Column(Modifier.fillMaxSize().graphicsLayer { translationY = (1 - up.value) * tall }.drawBehind { drawRect(w.backdrop) }.clickable(remember { MutableInteractionSource() }, null) {}
            .pull(null) {}.statusBarsPadding().navigationBarsPadding()) {
            Column(Modifier.pull(Orientation.Vertical, onPull = { drag(it.y) }, onStop = { drop(it.y) })) {
                Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp).size(38.dp, 4.dp).clip(CircleShape).background(w.soft.copy(alpha = 0.5f)))
                Row(Modifier.fillMaxWidth().clickable { pick(null) }.padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Cover(s.cover, Modifier.size(46.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text(s.title, color = w.text, style = Type.head, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(s.by, color = w.soft, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    Tap(if (Now.going) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (Now.going) "Jeda" else "Putar", size = 30.dp) { Now.toggle() }
                    Tap(Icons.Rounded.SkipNext, "Berikutnya", size = 26.dp) { Now.forward() }
                }
                Canvas(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(3.dp).clip(CircleShape)) { drawRect(w.line); if (Now.length > 0) drawRect(w.flow, size = size.copy(width = size.width * (Now.at / Now.length).toFloat().coerceIn(0f, 1f))) }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp)) { TABS.forEachIndexed { i, n -> val on = i == last; Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable { pick(i) }.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) { Text(n, color = if (on) w.text else w.soft, style = Type.action); Box(Modifier.padding(top = 6.dp).size(if (on) 26.dp else 0.dp, 3.dp).clip(CircleShape).background(w.flow)) } } }
            }
            HorizontalPager(pager, Modifier.weight(1f).nestedScroll(pull), beyondViewportPageCount = 0) { i -> when (i) { 0 -> Upcoming(nav); 1 -> Sung(); else -> Kin(nav) } }
        }
    }
}

/** The queue: drag to reorder, push aside to take out. */
@Composable
private fun Upcoming(nav: Nav) {
    val list = rememberLazyListState((Now.index - 1).coerceAtLeast(0))
    val held = remember { mutableStateOf<Long?>(null) }
    var pulled by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val tick = LocalHapticFeedback.current
    Column {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("Diputar dari", color = water.soft, style = Type.small); Text(Now.from.ifEmpty { "Antrean Anda" }, color = water.text, style = Type.action, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Tap(Icons.AutoMirrored.Rounded.PlaylistAdd, "Simpan antrean", water.soft) { nav.save(Now.queue.map { it.song }.distinctBy { it.id }) }
            Tap(Icons.Rounded.ClearAll, "Kosongkan yang berikutnya", water.soft) { Now.clearUpcoming() }
        }
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = 30.dp)) {
            itemsIndexed(Now.queue, key = { _, q -> q.key }) { i, q ->
                val mine = held.value == q.key
                val aside = remember { Animatable(0f) }
                Row(Modifier.then(if (mine) Modifier.zIndex(1f).graphicsLayer { translationY = pulled; shadowElevation = 14f }.background(water.panel) else Modifier.animateItem()).graphicsLayer { translationX = aside.value; alpha = (if (i < Now.index) 0.5f else 1f) * (1 - (abs(aside.value) / size.width).coerceIn(0f, 1f)) }
                    .pull(Orientation.Horizontal, q.key, enabled = i != Now.index, onPull = { by -> scope.launch { aside.snapTo(aside.value + by.x) } }, onStop = { v -> scope.launch { if (abs(aside.value) > 300 || abs(v.x) > 1600) { aside.animateTo(if (aside.value + v.x * 0.1f > 0) 1400f else -1400f, tween(140)); Now.remove(q.key) } else aside.animateTo(0f) } })
                    .combinedClickable(onLongClick = { nav.menu(q.song, null) }) { if (i == Now.index) Now.toggle() else Now.jump(i) }.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box { Cover(q.song.cover, Modifier.size(48.dp)); if (i == Now.index) Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x99041A45)), Alignment.Center) { Dancing() } }
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text(q.song.title, color = if (i == Now.index) water.accent else water.text, style = Type.head, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(about(q.song), color = water.soft, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    Box(Modifier.size(44.dp).pull(Orientation.Vertical, q.key, onStart = { held.value = q.key; pulled = 0f; tick.performHapticFeedback(HapticFeedbackType.LongPress) }, onStop = { held.value = null }) { by ->
                            pulled += by.y
                            val tall = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == q.key }?.size ?: return@pull
                            val at = Now.queue.indexOfFirst { it.key == q.key }
                            val to = at + if (pulled > tall * 0.6f) 1 else if (pulled < -tall * 0.6f) -1 else 0
                            if (to != at && to in Now.queue.indices) { list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset); Now.move(at, to); pulled -= (to - at) * tall }
                    }, Alignment.Center) { Sym(Icons.Rounded.DragHandle, "Geser untuk mengubah urutan", 22.dp, water.soft) }
                }
            }
            if (Now.repeat != androidx.media3.common.Player.REPEAT_MODE_ONE) item { Text((if (Now.repeat == androidx.media3.common.Player.REPEAT_MODE_ALL) "Setelah lagu terakhir, kembali ke lagu pertama" else if (Now.followed) "Lagu serupa menyusul saat antrean hampir habis" else "Musik berhenti setelah lagu terakhir"), Modifier.fillMaxWidth().padding(18.dp), water.soft, style = Type.small, textAlign = TextAlign.Center) }
        }
    }
}

/** The words, with the line that's sung in the light. A line pressed goes there. */
@Composable
private fun Sung() {
    val s = Now.song ?: return
    LaunchedEffect(s.id) { Now.loadLyrics() }
    val r = Now.lyrics
    val l = r?.getOrNull()
    when {
        r == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { Wait() }
        r.isFailure -> Column(Modifier.verticalScroll(rememberScrollState())) { Empty("Lirik belum bisa diambil", whyNot(r.exceptionOrNull()), "Coba lagi") { Now.loadLyrics(true) } }
        l == null -> Column(Modifier.verticalScroll(rememberScrollState())) { Empty("Lirik belum ada", "Belum ada yang menulis lirik lagu ini di LRCLIB maupun YouTube Music.") }
        else -> {
            val list = rememberLazyListState()
            var touched by remember { mutableLongStateOf(0L) }
            val timed = l.timed
            val all = l.sung
            val at = if (timed) lineNow(all) else -1
            LaunchedEffect(list) { list.interactionSource.interactions.collect { touched = System.currentTimeMillis() } }
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val mid = constraints.maxHeight * 0.32f
                LaunchedEffect(at) { if (timed && at >= 0 && System.currentTimeMillis() - touched > 3500) {
                    val there = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == at + 1 }
                    // the lines glide up together
                    if (Store.fast) list.scrollToItem(at + 1, -mid.toInt()) else if (there == null) list.animateScrollToItem(at + 1, -mid.toInt()) else list.animateScrollBy(there.offset - mid, tween(620, easing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)))
                } }
                LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 20.dp)) {
                    item { if (timed && all[0].at > 4 && at < 0) Drops(0.0, all[0].at, Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) else Spacer(Modifier.height(1.dp)) }
                    itemsIndexed(all) { i, v ->
                        val on = i == at
                        val a by animateFloatAsState(if (!timed || on) 1f else if (i < at) 0.3f else (0.62f - 0.09f * (i - at - 1)).coerceAtLeast(0.32f), tween(if (Store.fast) 0 else 420, easing = FastOutSlowInEasing), label = "light")
                        val style = if (timed) Type.big.copy(fontSize = 24.sp, lineHeight = 33.sp) else Type.title.copy(lineHeight = 28.sp)
                        val m = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).then(if (timed) Modifier.clickable { touched = 0; Now.seek(v.at) } else Modifier).graphicsLayer { alpha = a }.padding(horizontal = 12.dp, vertical = if (timed) 9.dp else 3.dp)
                        if (on && v.text.isEmpty()) Box(m) { Drops(v.at, all.getOrNull(i + 1)?.at ?: Now.length) }
                        else if (timed && v.text.isNotEmpty()) SungLine(v, style, m, on)
                        else Text(v.text.ifEmpty { if (timed) "♪" else " " }, m, water.text, style = style)
                    }
                    item { Text("Sumber: ${l.from}" + if (!timed) "  ·  tanpa waktu" else if (!l.exact) "  ·  waktu tiap kata diperkirakan" else "", Modifier.padding(start = 12.dp, top = 24.dp, bottom = 40.dp), water.soft, style = Type.small) }
                }
            }
        }
    }
}

@Composable
private fun Kin(nav: Nav) {
    val s = Now.song ?: return
    LaunchedEffect(s.id) { Now.loadRelated() }
    val r = Now.related
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 30.dp)) {
        when {
            s.local -> item { Empty("Tidak ada yang terkait", "Ini lagu dari HP Anda.") }
            r == null -> item { Wait() }
            r.isFailure -> item { Trouble(whyNot(r.exceptionOrNull())) { Now.loadRelated() } }
            r.getOrThrow().isEmpty() -> item { Empty("Tidak ada yang terkait", "YouTube Music belum punya lagu serupa.") }
            else -> items(r.getOrThrow()) { ShelfView(it, nav) }
        }
    }
}

@Composable
private fun SleepSheet(onClose: () -> Unit) = Sheet(onClose, "Timer tidur") {
    if (Now.sleepAt != 0L) Line(Icons.Rounded.TimerOff, "Matikan timer", if (Now.sleepAt > 0) "${(Now.sleepAt - System.currentTimeMillis()) / 60_000 + 1} menit lagi" else "Berhenti setelah lagu ini") { Now.sleepAt = 0; onClose() }
    listOf(5, 10, 15, 30, 45, 60, 90).chunked(4).forEach { four -> Row(Modifier.padding(horizontal = 20.dp, vertical = 5.dp), Arrangement.spacedBy(8.dp)) { four.forEach { m -> Pill("$m menit", modifier = Modifier.weight(1f)) { Now.sleepAt = System.currentTimeMillis() + m * 60_000L; Now.say("Musik berhenti $m menit lagi"); onClose() } }; repeat(4 - four.size) { Spacer(Modifier.weight(1f)) } } }
    Line(Icons.Rounded.MusicNote, "Setelah lagu ini selesai", on = Now.sleepAt == -1L) { Now.sleepAt = -1; onClose() }
}

@Composable
private fun SpeedSheet(onClose: () -> Unit) = Sheet(onClose, "Tempo dan nada") {
    @Composable fun one(name: String, value: Float, set: (Float) -> Unit) = Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
        Row { Text(name, Modifier.weight(1f), water.text, style = Type.head); Text("%.2f×".format(value), color = water.accent, style = Type.head) }
        Slider(value, { set((it * 20).toInt() / 20f) }, valueRange = 0.5f..2f)
    }
    one("Tempo", Now.speed) { Now.go(it, Now.pitch) }
    one("Nada", Now.pitch) { Now.go(Now.speed, it) }
    Pill("Kembalikan ke asli", Icons.Rounded.RestartAlt, modifier = Modifier.padding(horizontal = 20.dp)) { Now.go(1f, 1f) }
}
