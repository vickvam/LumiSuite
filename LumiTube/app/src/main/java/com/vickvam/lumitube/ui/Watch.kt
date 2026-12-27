package com.vickvam.lumitube.ui

import android.view.HapticFeedbackConstants
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.viewinterop.AndroidView
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size as CoilSize
import com.vickvam.lumitube.Downloads
import com.vickvam.lumitube.Now
import com.vickvam.lumitube.Store
import com.vickvam.lumitube.ageWords
import com.vickvam.lumitube.clock
import com.vickvam.lumitube.countWords
import com.vickvam.lumitube.dateWords
import com.vickvam.lumitube.yt.Channel
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.Comments
import com.vickvam.lumitube.yt.Link
import com.vickvam.lumitube.yt.Videos
import com.vickvam.lumitube.yt.chapterNow
import com.vickvam.lumitube.yt.whyNot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs

val MINI = 62.dp

/** The watch page over everything else. It shrinks to a bar above the tabs and grows back, following the finger. */
@Composable
fun WatchLayer(full: Boolean, pip: Boolean, barBelow: androidx.compose.ui.unit.Dp, setFull: (Boolean) -> Unit, onMenu: (Clip) -> Unit, onDownload: (Clip) -> Unit, onChannel: (String) -> Unit) {
    val clip = Now.clip ?: return
    val scope = rememberCoroutineScope()
    val open = remember { Animatable(0f) }
    /** The bar pushed aside to close it. */
    val aside = remember { Animatable(0f) }
    LaunchedEffect(Now.expanded) { val to = if (Now.expanded) 1f else 0f; if (Store.fast) open.snapTo(to) else open.animateTo(to, tween(if (open.value == 0f) 335 else 410, easing = FastOutSlowInEasing)) }
    val large by remember { derivedStateOf { open.value > 0.6f } }
    val insetTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val w = water
    BackHandler(Now.expanded && !full) { Now.expanded = false }
    BackHandler(full) { setFull(false) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val d = LocalDensity.current
        val wide = constraints.maxWidth
        val tall = constraints.maxHeight
        val top = if (full || pip) 0 else with(d) { insetTop.roundToPx() }
        val mini = with(d) { MINI.roundToPx() }
        val below = with(d) { barBelow.roundToPx() }
        val side = with(d) { 8.dp.roundToPx() }
        val isWide = !full && maxWidth > 840.dp
        val videoWide = if (isWide) (wide * 0.62f).toInt() else wide
        val videoTall = if (full || pip) tall else (videoWide / Now.ratio.coerceAtLeast(0.8f)).toInt().coerceIn((videoWide * 9f / 16).toInt(), (tall * 0.6f).toInt().coerceAtLeast((videoWide * 9f / 16).toInt()))
        val o = { if (full || pip) 1f else open.value }

        /** Follows a finger pulling the player down or up. */
        fun pull(by: Float) { scope.launch { open.snapTo((open.value - by / (tall - mini - below)).coerceIn(0f, 1f)) } }
        fun settle(fling: Float) {
            val up = if (abs(fling) > 900) fling < 0 else open.value > if (Now.expanded) 0.8f else 0.2f
            if (Now.expanded != up) Now.expanded = up else scope.launch { open.animateTo(if (up) 1f else 0f, tween(220)) }
        }

        if (!full && !pip) Box(Modifier.layout { m, c -> val y = lerp(tall, 0, o()); val p = m.measure(c); layout(c.maxWidth, c.maxHeight) { if (o() > 0f) p.place(0, y) } }.fillMaxSize().backdrop())

        Box(Modifier.offset { IntOffset(aside.value.toInt(), lerp((tall - below - mini - side).toFloat(), 0f, o()).toInt()) }) {
            // the bar
            if ((!large || !Now.expanded) && !full && !pip) Row(
                Modifier.padding(horizontal = 8.dp).fillMaxWidth().height(MINI).graphicsLayer { alpha = (1 - o() * 3).coerceIn(0f, 1f); shape = RoundedCornerShape(16.dp); this.clip = true; shadowElevation = if (Store.fast) 0f else 12f }
                    .background(if (w.dark) Color(0xFF12397F) else Color(0xFFD0EBFF))
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            var sum = Offset.Zero
                            var mode = 0
                            while (true) {
                                val e = awaitPointerEvent().changes.first()
                                if (!e.pressed) { val all = e.position - down.position; if (mode == 0) { if (!e.isConsumed && (all.getDistance() < viewConfiguration.touchSlop * 2 || all.y < 0)) Now.expanded = true } else if (mode == 1) settle((e.position.y - down.position.y) * 6) else if (abs(sum.x) > size.width * 0.3f) { scope.launch { aside.animateTo(if (sum.x > 0) wide.toFloat() else -wide.toFloat(), tween(160)); Now.close(); aside.snapTo(0f) } } else scope.launch { aside.animateTo(0f) }; break }
                                val by = e.positionChange()
                                sum += by
                                if (mode == 0 && sum.getDistance() > viewConfiguration.touchSlop) mode = if (abs(sum.x) > abs(sum.y)) 2 else 1
                                if (mode != 0) e.consume()
                                if (mode == 1) pull(by.y)
                                if (mode == 2) { val x = sum.x; scope.launch { aside.snapTo(x) } }
                            }
                        }
                    }.padding(start = 112.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(clip.title.ifEmpty { "Memuat…" }, color = w.text, style = Type.action, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(clip.channel, color = w.soft, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Tap(if (Now.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Putar atau jeda", w.text) { Now.toggle() }
                Tap(Icons.Rounded.Close, "Tutup player", w.text) { Now.close() }
            }
            // the video
            Box(Modifier.layout { m, _ ->
                val p = o()
                val pw = lerp((mini * 16 / 9 * 0.9f), videoWide.toFloat(), p).toInt()
                val ph = lerp(mini * 0.9f, videoTall.toFloat(), p).toInt()
                val item = m.measure(Constraints.fixed(pw, ph))
                layout(pw, ph) { item.place(lerp(side + mini * 0.05f, 0f, p).toInt(), lerp(mini * 0.05f, top.toFloat(), p).toInt()) }
            }.graphicsLayer { shape = RoundedCornerShape(lerp(13f, 0f, o()).dp); this.clip = o() < 1f }.background(Color.Black)) {
                Screen(Now.expanded || full || pip, full, pip, setFull, ::pull, ::settle, onDownload)
            }
            if (!large && !full && !pip && Now.length > 0) Box(Modifier.padding(horizontal = 24.dp).offset(y = MINI - 3.dp).fillMaxWidth((Now.at / Now.length).toFloat().coerceIn(0f, 1f)).height(3.dp).clip(CircleShape).background(w.flow))
        }
        if (large && !full && !pip) Box(Modifier.graphicsLayer {
            val p = o()
            alpha = ((p - 0.6f) / 0.4f).coerceIn(0f, 1f)
            // stays right under the shrinking picture
            translationY = lerp((tall - below - mini - side).toFloat(), 0f, p) + lerp(mini * 0.05f, top.toFloat(), p) + lerp(mini * 0.9f, videoTall.toFloat(), p) - top - videoTall
        }) {
            val under = with(d) { (top + videoTall).toDp() }
            if (isWide) {
                Box(Modifier.padding(top = under).width(with(d) { videoWide.toDp() })) { Details(onMenu, onDownload, onChannel, false) }
                Box(Modifier.padding(start = with(d) { videoWide.toDp() }, top = insetTop).fillMaxSize()) { LazyColumn { items(Now.page?.related.orEmpty(), key = { it.id }) { c -> SmallCard(c, onMenu) { Now.play(c) } } } }
            } else Box(Modifier.padding(top = under).fillMaxSize()) { Details(onMenu, onDownload, onChannel, true) }
        }
    }
}

/** The picture itself with everything drawn over it, and every gesture on it. */
@Composable
private fun Screen(large: Boolean, full: Boolean, pip: Boolean, setFull: (Boolean) -> Unit, pull: (Float) -> Unit, settle: (Float) -> Unit, onDownload: (Clip) -> Unit) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    var shown by remember { mutableStateOf(true) }
    var touched by remember { mutableIntStateOf(0) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var shift by remember { mutableStateOf(Offset.Zero) }
    var note by remember { mutableStateOf<String?>(null) }
    /** Seconds skipped by tapping, and which side. */
    var skipped by remember { mutableIntStateOf(0) }
    var skippedAt by remember { mutableStateOf(0L) }
    var locked by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<String?>(null) }
    var scrubbing by remember { mutableStateOf(false) }
    val bloom = remember { Animatable(1f) }
    val isFull by rememberUpdatedState(full)
    val isShown by rememberUpdatedState(shown)
    LaunchedEffect(shown, touched, Now.playing, scrubbing, menu) { if (shown && Now.playing && !scrubbing && menu == null) { delay(3200); shown = false } }
    LaunchedEffect(Now.clip?.id) { zoom = 1f; shift = Offset.Zero; locked = false; shown = true }
    LaunchedEffect(full) { zoom = 1f; shift = Offset.Zero }
    LaunchedEffect(skippedAt) { delay(650); skipped = 0 }

    Box(Modifier.fillMaxSize().clipToBounds(), Alignment.Center) {
        // the picture keeps its shape; the scale is the pinch
        Box(Modifier.layout { m, c ->
            val r = Now.ratio
            val (w, h) = if (c.maxWidth / r <= c.maxHeight) c.maxWidth to (c.maxWidth / r).toInt() else (c.maxHeight * r).toInt() to c.maxHeight
            val p = m.measure(Constraints.fixed(w.coerceAtLeast(1), h.coerceAtLeast(1)))
            layout(c.maxWidth, c.maxHeight) { p.place((c.maxWidth - w) / 2, (c.maxHeight - h) / 2) }
        }.graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = shift.x; translationY = shift.y }) {
            AndroidView({ TextureView(it).also(Now.exo::setVideoTextureView) }, Modifier.fillMaxSize(), onRelease = { Now.exo.clearVideoTextureView(it) })
        }
        if (!Now.drawn) Now.clip?.let { AsyncImage(com.vickvam.lumitube.thumb(it.id, true), null, Modifier.fillMaxSize().background(Color.Black), alpha = if (Now.height == 0 && Now.offline) 1f else 0.6f, contentScale = androidx.compose.ui.layout.ContentScale.Crop) }

        if (large && !pip) Box(Modifier.fillMaxSize().semantics { contentDescription = "Player video" }.pointerInput(Unit) {
            var lastTap = 0L
            var wait: Job? = null
            awaitEachGesture {
                // the buttons lie inside: a pull may start on one, a tap on it is the button's own
                val down = awaitFirstDown(requireUnconsumed = false)
                val onButton = down.isConsumed
                val slop = viewConfiguration.touchSlop
                var sum = Offset.Zero
                var mode = 0 // 1 pulling, 2 seeking, 3 held for double speed, 4 zooming
                var from = 0.0
                var to = 0.0
                var speedY = 0f
                var pinch = 1f
                while (true) {
                    val left = viewConfiguration.longPressTimeoutMillis - (currentEvent.changes.first().uptimeMillis - down.uptimeMillis)
                    // counted from the first touch: a finger never lies quite still
                    val event = if (mode == 0 && !onButton) (if (left > 0) withTimeoutOrNull(left) { awaitPointerEvent() } else null) else awaitPointerEvent()
                    if (event == null) {
                        if (Now.playing) { mode = 3; view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); if (locked) { locked = false; Now.hurry(false); note = "1×" } else { Now.hurry(true); note = "2×  ·  tarik ke bawah untuk mengunci" } } else mode = 5
                        continue
                    }
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.isEmpty()) {
                        // on a slow phone a quick swipe can arrive as nothing but its end
                        val end = event.changes.first()
                        val all = end.position - down.position
                        if (mode == 0 && !end.isConsumed && all.getDistance() > slop * 2 && zoom <= 1.02f && abs(all.y) > abs(all.x)) { mode = 1; sum = all; speedY = all.y / (end.uptimeMillis - down.uptimeMillis).coerceAtLeast(1) * 1000 }
                        break
                    }
                    if (pressed.size > 1 && mode != 3) {
                        if (mode == 1) settle(0f)
                        mode = 4
                        val z = event.calculateZoom()
                        val old = zoom
                        zoom = (zoom * z).coerceIn(0.98f, 8f); pinch *= z
                        // the point between the fingers stays under them
                        val mid = event.calculateCentroid() - Offset(size.width / 2f, size.height / 2f)
                        val k = zoom / old
                        shift = clampShift((shift - mid) * k + mid + event.calculatePan(), zoom, size.width, size.height)
                        note = "%.1f×".format(zoom)
                        event.changes.forEach { it.consume() }
                        continue
                    }
                    val e = pressed.first()
                    val by = e.positionChange()
                    sum += by
                    if (mode == 0 && sum.getDistance() > slop && !e.isConsumed) {
                        if (zoom > 1.02f) mode = 6
                        else if (abs(sum.y) > abs(sum.x)) { mode = 1; shown = false }
                        else { mode = 2; from = Now.at; to = from; scrubbing = true }
                    }
                    when (mode) {
                        1 -> { speedY = speedY * 0.6f + by.y / ((e.uptimeMillis - e.previousUptimeMillis).coerceAtLeast(1)) * 1000 * 0.4f; if (!isFull) pull(by.y) }
                        2 -> { to = (from + sum.x / size.width * 90).coerceIn(0.0, Now.length); note = "${clock(to)}   ${if (to >= from) "+" else "−"}${clock(abs(to - from))}" }
                        3 -> if (Now.hurried) note = if (sum.y > 60.dp.toPx()) "Lepas untuk mengunci 2×" else "2×  ·  tarik ke bawah untuk mengunci"
                        6 -> shift = clampShift(shift + by, zoom, size.width, size.height)
                    }
                    if (mode != 0) e.consume()
                }
                when (mode) {
                    0 -> if (!onButton) {
                        val now = System.currentTimeMillis()
                        val x = down.position.x / size.width
                        val zone = if (x < 0.36f) -1 else if (x > 0.64f) 1 else 0
                        val burst = now - skippedAt < 650 && skipped != 0 && zone * skipped > 0
                        if (burst || now - lastTap < 280 && zone != 0) {
                            wait?.cancel()
                            val s = Store.settings.skip * zone
                            skipped = if (skipped * zone > 0) skipped + s else s
                            skippedAt = now
                            shown = false
                            Now.seek(Now.at + s)
                            scope.launch { bloom.snapTo(0f); bloom.animateTo(1f, tween(450)) }
                            lastTap = 0
                        } else { lastTap = now; wait = scope.launch { delay(if (zone == 0) 0 else 260); shown = !isShown; touched++ } }
                    }
                    1 -> if (isFull) { if (sum.y > 60.dp.toPx()) setFull(false) } else if (sum.y < -60.dp.toPx()) { settle(-5000f); setFull(true) } else settle(speedY)
                    2 -> { Now.seek(to); scrubbing = false; note = null }
                    3 -> { if (Now.hurried) { if (sum.y > 60.dp.toPx()) { locked = true; note = "2× terkunci  ·  tahan lagi untuk kembali" } else { Now.hurry(false); note = null } }; scope.launch { delay(1200); note = null } }
                    4 -> {
                        // near the edges of the screen it fills them exactly
                        val r = Now.ratio; val box = size.width.toFloat() / size.height
                        val fill = maxOf(r / box, box / r)
                        if (zoom < 1.05f) { zoom = 1f; shift = Offset.Zero; note = "Asli" } else if (fill > 1.02f && abs(zoom - fill) < 0.12f) { zoom = fill; shift = Offset.Zero; note = "Memenuhi layar" }
                        scope.launch { delay(700); note = null }
                    }
                }
            }
        }, Alignment.Center) {
            Captions(Modifier.align(Alignment.BottomCenter).padding(bottom = if (shown) 62.dp else 18.dp))
            if (skipped != 0) Skip(skipped, bloom.value, Modifier.align(if (skipped > 0) Alignment.CenterEnd else Alignment.CenterStart))
            AnimatedVisibility(shown && Now.problem == null && !Now.hurried, enter = fadeIn(tween(if (Store.fast) 0 else 160)), exit = fadeOut(tween(if (Store.fast) 0 else 220))) {
                Controls(full, setFull, scrubbing, { scrubbing = it; touched++ }, { menu = it }, { shown = false })
            }
            if (Now.loading && Now.problem == null) CircularProgressIndicator(Modifier.size(54.dp), Color(0xFF6BD6FF), 3.dp)
            note?.let { Text(it, Modifier.align(Alignment.TopCenter).padding(top = 14.dp).clip(CircleShape).background(Color(0xB3041A45)).padding(horizontal = 14.dp, vertical = 7.dp), Color.White, style = Type.action) }
            Now.problem?.let { why ->
                Column(Modifier.fillMaxSize().background(Color(0xD9020C24)).padding(16.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                    Text(why, color = Color.White, style = Type.head, textAlign = TextAlign.Center)
                    Pill("Coba lagi", Icons.Rounded.Replay, true, Modifier.padding(top = 12.dp)) { Now.retry() }
                }
                Box(Modifier.align(Alignment.TopStart)) { Tap(Icons.Rounded.KeyboardArrowDown, "Perkecil", Color.White, 30.dp) { if (full) setFull(false) else Now.expanded = false } }
            }
        } else if (Now.loading) CircularProgressIndicator(Modifier.size(24.dp), Color(0xFF6BD6FF), 2.dp)
    }
    menu?.let { PlayerMenu(it, { menu = null }, { menu = it }, onDownload) }
}

private fun clampShift(s: Offset, zoom: Float, w: Int, h: Int): Offset {
    val (x, y) = (w * (zoom - 1) / 2).coerceAtLeast(0f) to (h * (zoom - 1) / 2).coerceAtLeast(0f)
    return Offset(s.x.coerceIn(-x, x), s.y.coerceIn(-y, y))
}

@Composable
private fun Captions(modifier: Modifier) { val text = Now.saying; if (text.isNotEmpty()) Text(text, modifier.widthIn(max = 560.dp).padding(horizontal = 18.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xB3000A20)).padding(horizontal = 10.dp, vertical = 5.dp), Color.White, style = Type.head, textAlign = TextAlign.Center) }

/** The seconds skipped, with rings spreading like on water. */
@Composable
private fun Skip(seconds: Int, t: Float, modifier: Modifier) = Box(modifier.width(150.dp).height(150.dp), Alignment.Center) {
    Canvas(Modifier.fillMaxSize()) { for (i in 0..2) { val r = ((t * 1.25f - i * 0.18f).coerceIn(0f, 1f)); if (r > 0) drawCircle(Color(0xFF7FDCFF), size.minDimension / 2 * r, alpha = (1 - r) * 0.8f, style = Stroke(3.dp.toPx())) } }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Sym(Icons.Rounded.FastForward, null, 30.dp, Color.White, Modifier.graphicsLayer { scaleX = if (seconds < 0) -1f else 1f })
        Text("${abs(seconds)} detik", color = Color.White, style = Type.action)
    }
}

@Composable
private fun Controls(full: Boolean, setFull: (Boolean) -> Unit, scrubbing: Boolean, onScrub: (Boolean) -> Unit, menu: (String) -> Unit, hide: () -> Unit) {
    val white = Color.White
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x99020C24), Color(0x33020C24), Color(0xB3020C24)))).then(if (full) Modifier.windowInsetsPadding(WindowInsets.displayCutout) else Modifier)) {
        if (!scrubbing) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Tap(Icons.Rounded.KeyboardArrowDown, "Perkecil", white, 30.dp) { if (full) setFull(false) else Now.expanded = false }
                Text(if (full) Now.clip?.title.orEmpty() else "", Modifier.weight(1f), white, style = Type.head, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (Now.offline) Text("Offline", Modifier.clip(CircleShape).background(Color(0x5916B8F3)).padding(horizontal = 9.dp, vertical = 3.dp), white, style = Type.tiny)
                Tap(Icons.Rounded.ClosedCaption, "Subtitle", if (Now.caption != null) Color(0xFF6BD6FF) else white) { menu("cc") }
                Tap(Icons.Rounded.Settings, "Pengaturan player", white) { menu("main") }
            }
            Row(Modifier.align(Alignment.Center), Arrangement.spacedBy(if (full) 44.dp else 26.dp), Alignment.CenterVertically) {
                Tap(Icons.Rounded.SkipPrevious, "Sebelumnya", white, 32.dp) { Now.previous() }
                Box(Modifier.size(62.dp).clip(CircleShape).background(Color(0x4D16B8F3)).clickable { Now.toggle(); if (Now.exo.playWhenReady) hide() }, Alignment.Center) {
                    if (!Now.loading) Sym(if (Now.ended) Icons.Rounded.Replay else if (Now.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Putar atau jeda", 40.dp, white)
                }
                Tap(Icons.Rounded.SkipNext, "Berikutnya", white, 32.dp) { Now.next() }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = if (full) 14.dp else 0.dp)) {
            if (!scrubbing) Row(Modifier.padding(start = 14.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                val chapter = chapterNow(Now.page?.chapters.orEmpty(), Now.at)?.title
                Text("${clock(Now.at)} / ${clock(Now.length)}" + (chapter?.let { "  ·  $it" } ?: ""), Modifier.weight(1f), white, style = Type.tiny, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Tap(if (full) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, "Layar penuh", white) { setFull(!full) }
            }
            Seek(onScrub)
        }
    }
}

/** The time line: what's played moves like a wave. Drag to seek with a preview, pull up for precision, go back to the start to cancel. */
@Composable
private fun Seek(onScrub: (Boolean) -> Unit) {
    val w = water
    var pick by remember { mutableStateOf<Double?>(null) }
    var hint by remember { mutableStateOf("") }
    val moving = Now.playing && !Store.fast
    val turn = if (moving) rememberInfiniteTransition(label = "sea").animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "turn") else null
    val path = remember { Path() }
    val view = LocalView.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val total = maxWidth
        pick?.let { t ->
            val x = (total * (t / Now.length).toFloat() - 80.dp).coerceIn(8.dp, (total - 168.dp).coerceAtLeast(8.dp))
            Column(Modifier.offset(x = x, y = (-6).dp).width(160.dp).layout { m, c -> val p = m.measure(c.copy(minHeight = 0, maxHeight = Constraints.Infinity)); layout(p.width, 0) { p.place(0, -p.height) } }, horizontalAlignment = Alignment.CenterHorizontally) {
                Preview(t)
                chapterNow(Now.page?.chapters.orEmpty(), t)?.let { Text(it.title, color = Color.White, style = Type.tiny, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                Text(clock(t), color = Color.White, style = Type.title)
                Text(hint, color = Color(0xFFB9E8FF), style = Type.tiny, maxLines = 1)
            }
        }
        Canvas(Modifier.fillMaxWidth().height(26.dp).semantics { contentDescription = "Garis waktu" }.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                if (Now.length <= 0) return@awaitEachGesture
                down.consume()
                val home = Now.at
                var x = down.position.x
                var far = false
                var returnedAt = 0L
                fun time(px: Float) = (px / size.width).coerceIn(0f, 1f) * Now.length
                pick = time(x); onScrub(true)
                while (true) {
                    val e = awaitPointerEvent().changes.first()
                    if (!e.pressed) break
                    // the higher the finger, the finer the steps
                    val up = (-e.position.y).coerceAtLeast(0f) / 60.dp.toPx()
                    val fine = if (up < 1) 1f else if (up < 2.2f) 0.25f else 0.08f
                    x = (x + e.positionChange().x * fine).coerceIn(0f, size.width.toFloat())
                    val gap = abs(x - (home / Now.length * size.width).toFloat())
                    if (gap > 25.dp.toPx()) { far = true; returnedAt = 0 }
                    else if (far && gap < 12.dp.toPx() && fine == 1f && returnedAt == 0L) { returnedAt = System.currentTimeMillis(); view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
                    val undo = returnedAt > 0 && System.currentTimeMillis() - returnedAt < 2000
                    hint = if (undo) "Lepas untuk batal" else if (fine < 1f) "Presisi" else "Tarik ke atas untuk presisi"
                    pick = time(x)
                    e.consume()
                }
                val undo = returnedAt > 0 && System.currentTimeMillis() - returnedAt < 2000
                if (!undo) pick?.let(Now::seek)
                pick = null; hint = ""; onScrub(false)
            }
        }) {
            val y = size.height / 2
            val t = pick ?: Now.at
            val x = if (Now.length > 0) (t / Now.length).toFloat().coerceIn(0f, 1f) * size.width else 0f
            val s = 3.dp.toPx()
            drawLine(Color(0x59FFFFFF), Offset(0f, y), Offset(size.width, y), s)
            if (Now.length > 0) drawLine(Color(0x73FFFFFF), Offset(0f, y), Offset((Now.buffered / Now.length).toFloat().coerceIn(0f, 1f) * size.width, y), s)
            if (turn != null && x > 8) { wave(path, 0f, x, y, 3.2.dp.toPx(), 34.dp.toPx(), turn.value); drawPath(path, w.flow, style = Stroke(s, cap = StrokeCap.Round)) } else drawLine(Color(0xFF1FA8FF), Offset(0f, y), Offset(x, y), s)
            if (Now.length > 0) for (c in Now.page?.chapters.orEmpty().drop(1)) drawRect(Color(0xFF041A45), Offset((c.start / Now.length).toFloat() * size.width - 1.dp.toPx(), y - s), Size(2.dp.toPx(), s * 2))
            drawCircle(Color(0xFFE9FBFF), (if (pick != null) 10 else 6).dp.toPx(), Offset(x, y))
            drawCircle(Color(0xFF1F9BFF), (if (pick != null) 6 else 3).dp.toPx(), Offset(x, y))
        }
    }
}

/** The still nearest to a moment, cut out of the sheet it's on. */
@Composable
private fun Preview(t: Double) {
    val b = Now.addresses?.board ?: return
    val i = (t * 1000 / b.everyMs).toInt().coerceIn(0, b.count - 1)
    val sheet = i / (b.cols * b.rows)
    val (col, row) = i % (b.cols * b.rows) % b.cols to i % (b.cols * b.rows) / b.cols
    Box(Modifier.padding(bottom = 5.dp).width(160.dp).height((160f * b.h / b.w).dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF0A2354)).clipToBounds()) {
        AsyncImage(ImageRequest.Builder(LocalContext.current).data(b.url.replace("\$M", "$sheet")).size(CoilSize.ORIGINAL).build(), null, Modifier.layout { m, c ->
            val (w, h) = c.maxWidth to c.maxHeight
            val left = b.count - sheet * b.cols * b.rows
            val rows = minOf(b.rows, (left + b.cols - 1) / b.cols)
            val p = m.measure(Constraints.fixed(w * b.cols, h * rows))
            layout(w, h) { p.place(-w * col, -h * row) }
        }, contentScale = androidx.compose.ui.layout.ContentScale.FillBounds)
    }
}

@Composable
private fun PlayerMenu(which: String, close: () -> Unit, go: (String) -> Unit, onDownload: (Clip) -> Unit) = when (which) {
    "quality" -> Sheet(close, "Kualitas video") {
        val a = Now.addresses
        if (a == null) Empty("Video offline", "Kualitas mengikuti file yang diunduh.") else {
            Line(null, "Otomatis", "Sampai ${Store.quality}p di jaringan ini") { Now.choose(0); close() }
            a.heights.forEach { h -> Line(null, a.pick(h, Store.fast).label, on = h == Now.height) { Now.choose(h); close() } }
        }
    }
    "speed" -> Sheet(close, "Kecepatan putar") { listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { s -> Line(null, if (s == 1f) "Normal" else "$s×".replace('.', ','), on = Now.speed == s) { Now.go(s); close() } } }
    "sleep" -> Sheet(close, "Timer tidur") {
        Line(null, "Mati", on = Now.sleepAt == 0L) { Now.sleepAt = 0; close() }
        listOf(15, 30, 45, 60).forEach { m -> Line(null, "$m menit") { Now.sleepAt = System.currentTimeMillis() + m * 60_000L; close() } }
        Line(null, "Sampai video ini selesai", on = Now.sleepAt == -1L) { Now.sleepAt = -1; close() }
    }
    "cc" -> Sheet(close, "Subtitle") {
        val all = Now.addresses?.captions.orEmpty()
        if (all.isEmpty()) Empty("Tidak ada subtitle", "Video ini tidak menyediakan subtitle.") else LazyColumn {
            item { Line(null, "Mati", on = Now.caption == null) { Now.showCaption(null); close() } }
            items(all) { c -> Line(null, c.name, on = Now.caption == c) { Now.showCaption(c); close() } }
        }
    }
    else -> Sheet(close) {
        Line(Icons.Rounded.HighQuality, "Kualitas", if (Now.height > 0) "${Now.height}p" else "Hanya suara") { go("quality") }
        Line(Icons.Rounded.Speed, "Kecepatan putar", if (Now.speed == 1f) "Normal" else "${Now.speed}×") { go("speed") }
        Line(Icons.Rounded.ClosedCaption, "Subtitle", Now.caption?.name ?: "Mati") { go("cc") }
        Line(Icons.Rounded.Repeat, "Putar berulang", if (Now.loop) "Aktif" else "Mati", Now.loop) { Now.toggleLoop(); close() }
        Line(Icons.Rounded.Bedtime, "Timer tidur", when { Now.sleepAt == 0L -> "Mati"; Now.sleepAt < 0 -> "Sampai video selesai"; else -> "${(Now.sleepAt - System.currentTimeMillis()) / 60_000 + 1} menit lagi" }) { go("sleep") }
        Line(Icons.Rounded.Download, "Unduh") { close(); Now.clip?.let(onDownload) }
    }
}

/** What stands under the video. */
@Composable
private fun Details(onMenu: (Clip) -> Unit, onDownload: (Clip) -> Unit, onChannel: (String) -> Unit, related: Boolean) {
    val c = Now.clip ?: return
    val page = Now.page
    val ctx = LocalContext.current
    var more by remember(c.id) { mutableStateOf(false) }
    var comments by remember(c.id) { mutableStateOf(false) }
    val scroll = rememberLazyListState()
    LaunchedEffect(c.id) { scroll.scrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize(), scroll, contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 90.dp)) {
        item {
            Column(Modifier.clickable { more = true }.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(c.title.ifEmpty { "Memuat…" }, color = water.text, style = Type.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(listOf(if (c.views.isEmpty()) "" else countWords(c.views) + " ditonton", page?.date?.let(::dateWords) ?: ageWords(c.age)).filter { it.isNotEmpty() }.joinToString("  ·  ") + "  ·  selengkapnya", Modifier.padding(top = 4.dp), water.soft, style = Type.small)
            }
        }
        item {
            Row(Modifier.fillMaxWidth().clickable(enabled = c.channelId.isNotEmpty()) { onChannel(c.channelId) }.padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(c.avatar, 40.dp, c.channel)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(c.channel, color = water.text, style = Type.head, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (page?.subscribers?.isNotEmpty() == true) Text(countWords(page.subscribers) + " subscriber", color = water.soft, style = Type.small)
                }
                if (c.channelId.isNotEmpty()) Pill(if (Store.follows(c.channelId)) "Diikuti" else "Ikuti", strong = !Store.follows(c.channelId)) { Store.toggleFollow(Channel(c.channelId, c.channel, c.avatar)) }
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                Pill(page?.likes?.takeIf { it.isNotEmpty() }?.let(::countWords) ?: "Suka", Icons.Rounded.ThumbUp, Store.isLiked(c.id)) { Store.toggleLike(c) }
                val d = Downloads.find(c.id)
                Pill(if (d == null) "Unduh" else if (d.done) "Terunduh" else "${((Downloads.progress[c.id] ?: 0f) * 100).toInt()}%", if (d?.done == true) Icons.Rounded.DownloadDone else Icons.Rounded.Download, d?.done == true) { if (d == null) onDownload(c) else onMenu(c) }
                Pill("Simpan", Icons.Rounded.WatchLater, Store.isLater(c.id)) { Store.toggleLater(c) }
                Pill("Bagikan", Icons.Rounded.Share) { share(ctx, c) }
            }
        }
        if (page?.comments != null) item {
            Panel(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                Row(Modifier.fillMaxWidth().clickable { comments = true }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) { Sym(Icons.AutoMirrored.Rounded.Comment, null, 20.dp, water.accent); Text("Baca komentar", Modifier.padding(start = 12.dp), water.text, style = Type.action) }
            }
        }
        if (Now.queue.isNotEmpty()) {
            item { Row(Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) { Sym(Icons.AutoMirrored.Rounded.QueueMusic, null, 20.dp, water.accent); Text("Antrean berikutnya", Modifier.padding(start = 8.dp), water.text, style = Type.head) } }
            items(Now.queue.take(3), key = { "q" + it.id }) { q -> SmallCard(q, onMenu) { Now.play(q) } }
        }
        if (page == null) item { if (Now.pageProblem != null) { if (!Now.offline) Empty("Detail belum dimuat", Now.pageProblem.orEmpty(), "Coba lagi") { Now.loadPage() } } else Wait() }
        else if (related) {
            item { Text("Selanjutnya", Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp), water.text, style = Type.head) }
            items(page.related.filter { !it.isShort }, key = { it.id }, contentType = { "clip" }) { r -> SmallCard(r, onMenu) { Now.play(r) } }
        }
    }
    if (more) Sheet({ more = false }, "Deskripsi", true) {
        LazyColumn(Modifier.padding(horizontal = 20.dp)) {
            item { Text(c.title, color = water.text, style = Type.title); Text(listOf(page?.views?.let { countWords(it) + " ditonton" }, page?.date?.let(::dateWords)).filterNotNull().joinToString("  ·  "), Modifier.padding(vertical = 8.dp), water.soft, style = Type.small) }
            item { if (page != null) Linked(page.description.ifEmpty { "Tidak ada deskripsi." }, page.links) }
            if (page != null && page.chapters.isNotEmpty()) {
                item { Text("Bab", Modifier.padding(top = 18.dp, bottom = 6.dp), water.text, style = Type.head) }
                items(page.chapters) { ch -> Row(Modifier.fillMaxWidth().clickable { Now.seek(ch.start); more = false }.padding(vertical = 10.dp)) { Text(clock(ch.start), Modifier.width(66.dp), water.accent, style = Type.action); Text(ch.title, color = water.text, style = Type.body) } }
            }
        }
    }
    if (comments) CommentsSheet(page?.comments.orEmpty(), c.id) { comments = false }
}

@Composable
private fun Linked(text: String, links: List<Pair<IntRange, Link>>) {
    val uri = LocalUriHandler.current
    val color = water.accent
    val said = remember(text, links) {
        buildAnnotatedString {
            append(text)
            for ((r, l) in links) if (r.last < text.length) addLink(LinkAnnotation.Clickable("l", TextLinkStyles(SpanStyle(color = color))) {
                when (l) { is Link.Time -> Now.seek(l.at); is Link.Video -> Now.play(Clip(l.id)); is Link.Web -> runCatching { uri.openUri(l.url) }; is Link.Channel -> runCatching { uri.openUri("https://www.youtube.com/channel/${l.id}") } }
            }, r.first, r.last + 1)
        }
    }
    Text(said, color = water.text, style = Type.body)
}

@Composable
private fun CommentsSheet(token: String, id: String, close: () -> Unit) {
    var all by remember { mutableStateOf<Comments?>(null) }
    var why by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val replies = remember { androidx.compose.runtime.mutableStateMapOf<String, List<com.vickvam.lumitube.yt.Comment>>() }
    val scope = rememberCoroutineScope()
    val scroll = rememberLazyListState()
    fun load(t: String, new: Boolean) {
        if (busy) return
        busy = true; why = null
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { Videos.comments(t, id) } }.onSuccess { r -> val old = all; all = if (new || old == null) r else Comments(old.count, (old.list + r.list).distinctBy { it.id }, r.more, old.orders) }.onFailure { why = whyNot(it) }
            busy = false
        }
    }
    LaunchedEffect(token) { load(token, true) }
    LoadMore(scroll) { all?.more?.let { load(it, false) } }
    Sheet(close, "Komentar" + (all?.count?.takeIf { it.isNotEmpty() }?.let { "  $it" } ?: ""), true) {
        LazyColumn(Modifier.fillMaxWidth(), scroll) {
            all?.orders?.takeIf { it.size > 1 }?.let { o -> item { Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp)) { o.forEach { (name, t) -> Pill(if (name.startsWith("Top")) "Teratas" else "Terbaru") { load(t, true) } } } } }
            all?.list.orEmpty().forEach { c ->
                item(c.id) { CommentRow(c, 20) { val r = c.replies; if (r != null) if (c.id in replies) replies.remove(c.id) else scope.launch { runCatching { withContext(Dispatchers.IO) { Videos.comments(r.second, id) } }.onSuccess { replies[c.id] = it.list } } } }
                items(replies[c.id].orEmpty(), key = { it.id }) { CommentRow(it, 62) {} }
            }
            if (busy) item { Wait() }
            why?.let { item { Empty("Komentar belum dimuat", it, "Coba lagi") { load(token, true) } } }
        }
    }
}

@Composable
private fun CommentRow(c: com.vickvam.lumitube.yt.Comment, indent: Int, onReplies: () -> Unit) = Row(Modifier.fillMaxWidth().padding(start = indent.dp, end = 20.dp, top = 9.dp, bottom = 9.dp)) {
    Avatar(c.avatar, if (indent > 40) 26.dp else 34.dp, c.author.removePrefix("@"))
    Column(Modifier.padding(start = 12.dp)) {
        Text((if (c.pinned) "Disematkan  ·  " else "") + c.author + "  ·  " + ageWords(c.age.removeSuffix(" (edited)")), color = if (c.creator) water.accent else water.soft, style = Type.small)
        Linked(c.text, c.links)
        Row(Modifier.padding(top = 5.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Sym(Icons.Rounded.ThumbUp, null, 14.dp, water.soft); Text(c.likes.ifEmpty { "0" }.let(::countWords), color = water.soft, style = Type.small)
            c.replies?.let { Text("Balasan", Modifier.clip(CircleShape).clickable(onClick = onReplies).padding(horizontal = 10.dp, vertical = 3.dp), water.accent, style = Type.action) }
        }
    }
}
