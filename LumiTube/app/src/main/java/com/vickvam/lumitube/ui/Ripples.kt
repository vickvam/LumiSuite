package com.vickvam.lumitube.ui

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import android.view.HapticFeedbackConstants
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Feedback
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotInterested
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.vickvam.lumitube.Deck
import com.vickvam.lumitube.Now
import com.vickvam.lumitube.ReelSide
import com.vickvam.lumitube.Reels
import com.vickvam.lumitube.Store
import com.vickvam.lumitube.Updater
import com.vickvam.lumitube.clock
import com.vickvam.lumitube.countWords
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.cuesAt
import com.vickvam.lumitube.yt.tags
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
/** Shorts, one above the other. `bar`: how much the tabs cover below. */
@Composable
fun Ripples(deck: Deck, active: Boolean, nav: Nav, bar: Boolean, back: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val reels = remember { Reels(ctx) }
    val pager = rememberPagerState(deck.first) { deck.clips.size }
    val scope = rememberCoroutineScope()
    var fast by remember { mutableStateOf(false) }
    var clear by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<String?>(null) }
    val index = pager.currentPage
    val base = deck.clips.getOrNull(index)
    val side = remember(base?.id) { base?.let { ReelSide.of(it.id) } }
    /** What the list says of it, with what the player and its page know. */
    fun full(c: Clip): Clip {
        val k = reels.known[c.id]?.about
        val more = ReelSide.of(c.id)
        val p = more.page
        return c.copy(title = c.title.ifEmpty { k?.title.orEmpty() }.ifEmpty { p?.title.orEmpty() }, channel = c.channel.ifEmpty { k?.channel.orEmpty() }.ifEmpty { p?.channel.orEmpty() }, channelId = c.channelId.ifEmpty { k?.channelId.orEmpty() }.ifEmpty { p?.channelId.orEmpty() },
            views = c.views.ifEmpty { k?.views.orEmpty() }.ifEmpty { p?.views.orEmpty() }, length = k?.length ?: c.length, avatar = c.avatar ?: p?.avatar ?: more.avatar, short = true)
    }
    DisposableEffect(Unit) { onDispose { reels.release() } }
    // another app in front: silent, and on again when you're back
    val shown by rememberUpdatedState(index to active)
    LifecycleResumeEffect(Unit) {
        if (reels.halted && shown.second) reels.slot(shown.first).exo.playWhenReady = true
        reels.halted = false
        onPauseOrDispose { reels.halted = reels.slot(shown.first).exo.playWhenReady; reels.pause() }
    }
    LaunchedEffect(index, deck.clips.size) { if (index >= deck.clips.size - 5) deck.further(); if (back == null) deck.keep(index + 1) }
    LaunchedEffect(deck.turn) { if (deck.turn > 0) pager.scrollToPage(0) }
    /** The Short on screen, pinched larger */
    var zoom by remember { mutableFloatStateOf(1f) }
    var shift by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(base?.id) { zoom = 1f; shift = Offset.Zero }
    val large = zoom > 1.02f
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(deck.busy) { if (!deck.busy) pulled = false }
    LaunchedEffect(base?.id, active) {
        if (base == null) return@LaunchedEffect
        if (active) Now.exo.pause()
        reels.settle(deck.clips, index, active)
        if (!active) return@LaunchedEffect
        delay(150); side?.load()
        delay(850); deck.clips.getOrNull(index + 1)?.let { ReelSide.of(it.id).load() }
        delay(2000); Store.watched(full(base), 0.0)
    }
    BackHandler(clear) { clear = false }
    val low = if (bar) 62.dp else 0.dp

    Box(Modifier.fillMaxSize().background(Color(0xFF020A1E))) {
        if (deck.clips.isEmpty()) Box(Modifier.fillMaxSize(), Alignment.Center) { if (deck.problem != null) LumiTheme(true) { Empty("Shorts belum muncul", deck.problem.orEmpty(), "Coba lagi") { deck.further() } } else CircularProgressIndicator(color = Color(0xFF6BD6FF)) }
        PullToRefreshBox(pulled, { pulled = true; deck.refresh() }, Modifier.fillMaxSize()) {
        VerticalPager(pager, Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = low), userScrollEnabled = !large, beyondViewportPageCount = 1, key = { deck.clips.getOrNull(it)?.id ?: it }) { i ->
            val raw = deck.clips.getOrNull(i) ?: return@VerticalPager
            val c = full(raw)
            val slot = reels.slot(i)
            val mine = slot.id == raw.id
            val view = LocalView.current
            val here = i == index
            val on by rememberUpdatedState(here)
            Box(Modifier.fillMaxSize().pointerInput(raw.id) {
                detectTapGestures(onTap = { if (on) { if (slot.why != null) reels.retry(i) else slot.exo.playWhenReady = !slot.exo.playWhenReady } }, onDoubleTap = { if (!Store.isLiked(raw.id)) Store.toggleLike(full(raw)); view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) },
                    onLongPress = { if (on) { fast = true; slot.exo.setPlaybackSpeed(2f); view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) } }, onPress = { tryAwaitRelease(); if (fast) { fast = false; slot.exo.setPlaybackSpeed(1f) } })
            }.pointerInput(raw.id) {
                // two fingers make it larger, one moves it then
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var pinched = false
                    while (true) {
                        val e = awaitPointerEvent()
                        val down = e.changes.filter { it.pressed }
                        if (down.isEmpty() || !on) break
                        if (down.size > 1) {
                            pinched = true
                            val old = zoom
                            zoom = (zoom * e.calculateZoom()).coerceIn(1f, 6f)
                            val mid = e.calculateCentroid() - Offset(size.width / 2f, size.height / 2f)
                            shift = held((shift - mid) * (zoom / old) + mid + e.calculatePan(), zoom, size.width, size.height)
                        } else if (zoom > 1.02f) shift = held(shift + down[0].positionChange(), zoom, size.width, size.height)
                        if (pinched || zoom > 1.02f && down[0].positionChange() != Offset.Zero) e.changes.forEach { it.consume() }
                    }
                    if (zoom < 1.06f) { zoom = 1f; shift = Offset.Zero }
                }
            }, Alignment.Center) {
                val near = here && large
                // always in its own shape, never pulled to that of the screen
                if (mine) Box(Modifier.fillMaxSize().clipToBounds().graphicsLayer { if (here) { scaleX = zoom; scaleY = zoom; translationX = shift.x; translationY = shift.y } }) { AndroidView({ TextureView(it).also(slot.exo::setVideoTextureView) }, Modifier.shaped { slot.ratio }, onRelease = { slot.exo.clearVideoTextureView(it) }) }
                if (!mine || !slot.begun) FirstPicture(raw.id, Modifier.fillMaxSize())
                if (here && mine && slot.why == null && !slot.playing && slot.exo.playWhenReady) Late { CircularProgressIndicator(Modifier.size(44.dp), Color(0xFF6BD6FF), 3.dp) }
                if (mine && slot.why != null) Text(slot.why.orEmpty(), Modifier.padding(30.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xCC041A45)).padding(horizontal = 16.dp, vertical = 10.dp), Color.White, style = Type.action, textAlign = TextAlign.Center)
                else if (here && mine && slot.begun && !slot.playing && !slot.exo.playWhenReady) Box(Modifier.clip(CircleShape).background(Color(0x66041A45)).padding(16.dp)) { Sym(Icons.Rounded.PlayArrow, "Dijeda", 44.dp, Color.White) }
                if (here && mine) Spoken(side) { slot.exo.currentPosition / 1000.0 }
                if (!clear && !near) Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xD9020A1E)))).padding(start = 16.dp, end = 6.dp, top = 80.dp, bottom = 26.dp), verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        if (c.channel.isNotEmpty()) Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.weight(1f, false).clip(CircleShape).clickable(enabled = c.channelId.isNotEmpty()) { nav.go(Place.Of(c.channelId)) }, verticalAlignment = Alignment.CenterVertically) { Avatar(c.avatar, 34.dp, c.channel); Text(c.channel, Modifier.padding(horizontal = 9.dp), Color.White, style = Type.head, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            if (c.channelId.isNotEmpty()) LumiTheme(true) { Pill(if (Store.follows(c.channelId)) "Diikuti" else "Ikuti", strong = !Store.follows(c.channelId)) { Store.toggleFollow(com.vickvam.lumitube.yt.Channel(c.channelId, c.channel, c.avatar)) } }
                        }
                        Box(Modifier.clickable(remember { MutableInteractionSource() }, null) { sheet = "about" }) { Linked(c.title, remember(c.title) { tags(c.title) }, nav, Color.White, Type.body, 3, Color(0xFF7FDCFF)) }
                        if (c.views.isNotEmpty()) Text(countWords(c.views) + " ditonton", Modifier.padding(top = 2.dp), Color(0xFFB9D9F5), style = Type.small)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        val page = ReelSide.of(raw.id).page
                        Side(Icons.Rounded.Favorite, page?.likes?.takeIf { it.isNotEmpty() }?.let(::countWords) ?: "Suka", if (Store.isLiked(c.id)) Color(0xFF52CDFF) else Color.White) { Store.toggleLike(c) }
                        Side(Icons.AutoMirrored.Rounded.Comment, "Komentar", Color.White) { if (page?.comments != null) sheet = "comments" }
                        Side(Icons.AutoMirrored.Rounded.PlaylistAdd, "Simpan", if (Store.kept(c.id)) Color(0xFF52CDFF) else Color.White) { nav.save(c) }
                        Side(Icons.Rounded.Share, "Bagikan", Color.White) { share(ctx, c) }
                        Side(Icons.Rounded.MoreVert, "Lainnya", Color.White) { sheet = "menu" }
                    }
                }
                if (near) Text("%.1f×".format(zoom) + "  ·  Ukuran asli", Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 14.dp).clip(CircleShape).clickable { zoom = 1f; shift = Offset.Zero }.background(Color(0xB3041A45)).padding(horizontal = 14.dp, vertical = 8.dp), Color.White, style = Type.action)
                if (clear && !near) Box(Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 34.dp).clip(CircleShape).clickable { clear = false }.background(Color(0x59041A45)).padding(12.dp)) { Sym(Icons.Rounded.CloseFullscreen, "Tampilkan lagi tombolnya", 26.dp, Color.White) }
                if (here && mine) ReelLine(slot, reels.known[raw.id]?.board, Modifier.align(Alignment.BottomCenter))
            }
        }
        }
        if (!clear && !large) Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0x80020A1E), Color.Transparent))).statusBarsPadding().height(56.dp).padding(start = if (back == null) 16.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) { if (back != null) Tap(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", Color.White, onClick = back); Text("Shorts", color = Color.White, style = Type.big) }
        if (fast) Text("2×", Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 14.dp).clip(CircleShape).background(Color(0xB3041A45)).padding(horizontal = 14.dp, vertical = 6.dp), Color.White, style = Type.action)
    }
    if (base != null) ReelSheet(sheet, full(base), reels, side, nav, { sheet = it }, { clear = true }, { h -> reels.choose(h, deck.clips, index) }) {
        // hidden: on to the next one
        scope.launch { if (index + 1 < deck.clips.size) pager.animateScrollToPage(index + 1) }
    }
}

/** Keeps an enlarged picture from being pushed off the screen. */
private fun held(s: Offset, zoom: Float, w: Int, h: Int): Offset { val x = w * (zoom - 1) / 2; val y = h * (zoom - 1) / 2; return Offset(s.x.coerceIn(-x, x), s.y.coerceIn(-y, y)) }

@Composable
private fun androidx.compose.foundation.layout.BoxScope.Spoken(side: ReelSide?, at: () -> Double) {
    if (side?.caption == null) return
    var text by remember { mutableStateOf("") }
    LaunchedEffect(side) { while (isActive) { text = cuesAt(side.cues, at()).joinToString("\n") { it.text }; delay(150) } }
    if (text.isNotEmpty()) Text(text, Modifier.align(Alignment.Center).padding(top = 260.dp, start = 24.dp, end = 80.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xB3000A20)).padding(horizontal = 10.dp, vertical = 5.dp), Color.White, style = Type.head, textAlign = TextAlign.Center)
}

/** The time line of a Short, to drag like that of a video; what's played is a wave in the balanced mode. */
@Composable
private fun ReelLine(slot: Reels.Slot, board: com.vickvam.lumitube.yt.Board?, modifier: Modifier) {
    val w = water
    var at by remember { mutableFloatStateOf(0f) }
    var long by remember { mutableFloatStateOf(0f) }
    var pick by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(slot) { while (isActive) { long = slot.exo.duration.takeIf { it > 0 }?.div(1000f) ?: 0f; at = slot.exo.currentPosition / 1000f; delay(if (Store.fast) 250 else 60) } }
    val moving = slot.playing && !Store.fast
    val turn = if (moving) rememberInfiniteTransition(label = "sea").animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "turn") else null
    val path = remember { Path() }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        pick?.let { t ->
            board?.let { b -> Frame(b, t.toDouble(), Modifier.width(if (b.w < b.h) 90.dp else 160.dp).aspectRatio(b.w.toFloat() / b.h).clip(RoundedCornerShape(12.dp)).background(Color(0xFF0A2354))) }
            Text("${clock(t.toDouble())} / ${clock(long.toDouble())}", Modifier.padding(vertical = 8.dp).clip(CircleShape).background(Color(0xB3041A45)).padding(horizontal = 14.dp, vertical = 5.dp), Color.White, style = Type.title)
        }
        Canvas(Modifier.fillMaxWidth().height(24.dp).semantics { contentDescription = "Garis waktu" }.pointerInput(slot) {
            awaitEachGesture {
                val down = awaitFirstDown()
                if (long <= 0) return@awaitEachGesture
                down.consume()
                fun time(x: Float) = (x / size.width).coerceIn(0f, 1f) * long
                pick = time(down.position.x)
                while (true) { val e = awaitPointerEvent().changes.first(); if (!e.pressed) break; pick = time(e.position.x); e.consume() }
                pick?.let { slot.exo.seekTo((it * 1000).toLong()); at = it }
                pick = null
            }
        }) {
            val y = size.height - 7.dp.toPx()
            val t = pick ?: at
            val x = if (long > 0) (t / long).coerceIn(0f, 1f) * size.width else 0f
            val s = (if (pick != null) 4 else 3).dp.toPx()
            drawLine(Color(0x59FFFFFF), Offset(x, y), Offset(size.width, y), s)
            if (turn != null && x > 8) { wave(path, 0f, x, y, 2.6.dp.toPx(), 30.dp.toPx(), turn.value); drawPath(path, w.flow, style = Stroke(s, cap = StrokeCap.Round)) } else drawLine(Color(0xFF1FA8FF), Offset(0f, y), Offset(x, y), s)
            drawCircle(Color(0xFFE9FBFF), (if (pick != null) 9 else 5).dp.toPx(), Offset(x, y))
            drawCircle(Color(0xFF1F9BFF), (if (pick != null) 5 else 2).dp.toPx(), Offset(x, y))
        }
    }
}

/** Everything behind the three dots of a Short, and its comments. */
@Composable
private fun ReelSheet(which: String?, c: Clip, reels: Reels, side: ReelSide?, nav: Nav, go: (String?) -> Unit, clear: () -> Unit, choose: (Int) -> Unit, gone: () -> Unit) {
    val uri = LocalUriHandler.current
    val a = reels.known[c.id]
    val close = { go(null) }
    when (which) {
        "menu" -> Sheet(close) {
            Line(Icons.AutoMirrored.Rounded.Notes, "Deskripsi") { go("about") }
            Line(Icons.Rounded.OpenInFull, "Hapus layar", "Sembunyikan semua tulisan dan tombol. Ketuk layar untuk mengembalikannya") { clear(); close() }
            Line(Icons.Rounded.ClosedCaption, "Teks", if (a?.captions.isNullOrEmpty()) "Tidak tersedia" else side?.caption?.name ?: "Mati") { if (!a?.captions.isNullOrEmpty()) go("cc") }
            Line(Icons.Rounded.HighQuality, "Kualitas video", (if (reels.chosen == 0) "Otomatis" else "${reels.chosen}p")) { go("quality") }
            Line(Icons.AutoMirrored.Rounded.PlaylistAdd, "Simpan ke playlist") { close(); nav.save(c) }
            Line(Icons.Rounded.Download, "Unduh") { close(); nav.download(c) }
            Line(Icons.Rounded.NotInterested, "Tidak tertarik") { Store.hide(c.id); close(); gone() }
            Line(Icons.Rounded.RemoveCircleOutline, "Jangan rekomendasikan channel ini") { if (c.channelId.isNotEmpty()) Store.hide(c.channelId); close(); gone() }
            Line(Icons.Rounded.Feedback, "Kirim masukan", "Tulis masukan untuk LumiTube di GitHub") { close(); runCatching { uri.openUri("https://github.com/${Updater.REPO}/issues/new") } }
        }
        "about" -> Sheet(close, "Deskripsi", true) { AboutVideo(c, side?.page, nav, a?.captions.orEmpty(), 0.0) {} }
        "comments" -> Sheet(close, "Komentar", true) { side?.page?.comments?.let { CommentList(it, c.id, nav) } }
        "cc" -> Sheet(close, "Teks") { LazyColumn { item { Line(null, "Mati", on = side?.caption == null) { side?.show(null); close() } }; items(a?.captions.orEmpty()) { t -> Line(null, t.name, on = side?.caption == t) { side?.show(t); close() } } } }
        "quality" -> Sheet(close, "Kualitas video") { Line(null, "Otomatis", on = reels.chosen == 0) { choose(0); close() }; a?.heights.orEmpty().forEach { h -> Line(null, "${h}p", on = reels.chosen == h) { choose(h); close() } } }
    }
}

@Composable
private fun Side(icon: ImageVector, say: String, tint: Color, onClick: () -> Unit) = Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) { Sym(icon, say, 27.dp, tint); Text(say, Modifier.padding(top = 2.dp), Color.White, style = Type.tiny, maxLines = 1) }
