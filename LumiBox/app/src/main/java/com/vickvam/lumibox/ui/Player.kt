package com.vickvam.lumibox.ui

import android.app.Activity
import android.media.AudioManager
import android.view.HapticFeedbackConstants
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.vickvam.lumibox.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private val GLASS = Color(0x99041A45)

/** The words under the picture */
@Composable
fun Caption(text: String, modifier: Modifier = Modifier, small: Boolean = false) {
    val s = Store.settings
    val size = if (small) 9.sp else s.words.size.sp
    Text(text, modifier.then(if (s.wordsBox) Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xCC020A1E)) else Modifier).padding(horizontal = 8.dp, vertical = 2.dp), Color.White, textAlign = TextAlign.Center,
        style = Type.head.copy(fontSize = size, lineHeight = size * 1.3f, shadow = if (s.wordsBox) null else Shadow(Color.Black, Offset(0f, 2f), 7f)))
}

/** The film over the whole screen, lying on its side. `pip`: only its picture. */
@Composable
fun Player(pip: Boolean, close: () -> Unit) {
    val view = LocalView.current
    val ctx = LocalContext.current
    val window = (ctx as Activity).window
    val scope = rememberCoroutineScope()
    val sound = remember { ctx.getSystemService(AudioManager::class.java) }
    var shown by remember { mutableStateOf(true) }
    var touched by remember { mutableIntStateOf(0) }
    var locked by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<String?>(null) }
    var scrubbing by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    /** What a finger is pouring: 1 light, 2 sound */
    var pouring by remember { mutableIntStateOf(0) }
    var light by remember { mutableFloatStateOf(window.attributes.screenBrightness.takeIf { it >= 0 } ?: runCatching { android.provider.Settings.System.getInt(ctx.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS) / 255f }.getOrDefault(0.5f).coerceIn(0.02f, 1f)) }
    val loudest = remember { sound.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var loud by remember { mutableFloatStateOf(sound.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / loudest) }
    fun lighten(v: Float) { light = v.coerceIn(0.01f, 1f); window.attributes = window.attributes.apply { screenBrightness = light } }
    fun louden(v: Float) { loud = v.coerceIn(0f, 1f); val n = (loud * loudest + 0.5f).toInt(); if (n != sound.getStreamVolume(AudioManager.STREAM_MUSIC)) runCatching { sound.setStreamVolume(AudioManager.STREAM_MUSIC, n, 0) } }
    DisposableEffect(Unit) { onDispose { window.attributes = window.attributes.apply { screenBrightness = -1f } } }

    var zoom by remember { mutableFloatStateOf(1f) }
    val scale by animateFloatAsState(zoom, tween(if (Store.fast) 0 else 160), label = "zoom")
    var skipped by remember { mutableIntStateOf(0) }
    var skippedAt by remember { mutableLongStateOf(0L) }
    val bloom = remember { Animatable(1f) }
    val fall = remember { Animatable(0f) }
    LaunchedEffect(skippedAt) { delay(700); skipped = 0 }
    LaunchedEffect(shown, touched, Now.playing, menu, scrubbing) { if (shown && Now.playing && menu == null && !scrubbing) { delay(3600); shown = false } }
    LaunchedEffect(Now.film?.id, Now.episode?.id) { shown = true; touched++ }
    LaunchedEffect(Now.eased) { if (Now.eased) { note = "Kualitas diturunkan supaya lancar"; delay(3000); note = null; Now.eased = false } }
    LaunchedEffect(pip) { if (pip) { menu = null; shown = false } }
    BackHandler(!pip && menu == null) { if (locked) { shown = true; touched++ } else close() }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 1 - (fall.value / 900f).coerceIn(0f, 0.6f))).graphicsLayer { translationY = fall.value; val s = 1 - (fall.value / 3000f).coerceIn(0f, 0.25f); scaleX = s; scaleY = s }.clipToBounds(), Alignment.Center) {
        val box = maxWidth / maxHeight
        val r = Now.ratio
        val (w, h) = if (r > box) maxWidth to maxWidth / r else maxHeight * r to maxHeight
        val full = maxOf(r / box, box / r)
        AndroidView({ TextureView(it).also(Now.exo::setVideoTextureView) }, Modifier.requiredSize(w, h).graphicsLayer { scaleX = scale; scaleY = scale }, onRelease = { Now.exo.clearVideoTextureView(it) })
        // until it moves: the picture of the film, so there's never only black
        val f = Now.film
        val cover by animateFloatAsState(if (Now.drawn) 0f else 1f, tween(if (Store.fast) 0 else 350), label = "cover")
        if (cover > 0f && f != null) Box(Modifier.fillMaxSize().graphicsLayer { alpha = cover }) { if ((Now.episode?.picture ?: f.wide ?: f.poster) != null) Cover(Now.episode?.picture ?: f.wide ?: f.poster, Modifier.fillMaxSize(), RoundedCornerShape(0.dp)); Box(Modifier.fillMaxSize().background(Color(0xB3020A1E))); if (!pip && Now.problem == null) Column(Modifier.align(Alignment.Center).padding(bottom = 150.dp), horizontalAlignment = Alignment.CenterHorizontally) { Text(f.title, color = Color.White, style = Type.big, textAlign = TextAlign.Center); Now.episode?.let { Text("${mark(Now.season, it)}  ·  ${it.title}", color = Color(0xFFCBE6FF), style = Type.body) } } }
        Now.words.takeIf { it.isNotEmpty() }?.let { l -> Column(Modifier.align(Alignment.BottomCenter).padding(bottom = if (pip) 4.dp else if (shown && !locked) 118.dp else 22.dp).padding(horizontal = if (pip) 4.dp else 60.dp), horizontalAlignment = Alignment.CenterHorizontally) { l.forEach { Caption(it, small = pip) } } }

        if (!pip) Box(Modifier.fillMaxSize().semantics { contentDescription = "Layar film" }.pointerInput(Unit) {
            var lastTap = 0L
            var wait: Job? = null
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val onButton = down.isConsumed
                val slop = viewConfiguration.touchSlop
                var sum = Offset.Zero
                var mode = 0 // 1 light, 2 sound, 3 along the time, 4 held, 5 two fingers, 6 drawn down, 7 the phone's own
                val rim = 32.dp.toPx()
                val outer = down.position.let { it.x < rim * 0.6f || it.y < rim || it.x > size.width - rim * 0.6f || it.y > size.height - rim }
                var from = 0.0; var to = 0.0; var pinch = 1f
                Now.touched()
                while (true) {
                    val left = viewConfiguration.longPressTimeoutMillis - (currentEvent.changes.first().uptimeMillis - down.uptimeMillis)
                    val event = if (mode == 0 && !onButton && !locked) (if (left > 0) withTimeoutOrNull(left) { awaitPointerEvent() } else null) else awaitPointerEvent()
                    if (event == null) { if (Now.playing) { mode = 4; view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); Now.hurry(true); shown = false; note = "2×" } else mode = 7; continue }
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.isEmpty()) break
                    if (locked) { if ((pressed.first().position - down.position).getDistance() > slop) mode = 7; continue }
                    if (pressed.size > 1 && mode != 4) { mode = 5; pinch *= event.calculateZoom(); zoom = if (pinch > 1.12f) full.coerceAtLeast(1f) else if (pinch < 0.9f) 1f else zoom; note = if (full < 1.02f) "Sudah memenuhi layar" else if (zoom > 1f) "Memenuhi layar" else "Asli"; event.changes.forEach { it.consume() }; continue }
                    val e = pressed.first(); val by = e.positionChange(); sum += by
                    if (mode == 0 && sum.getDistance() > slop && !e.isConsumed) {
                        mode = when { outer -> 7; abs(sum.x) > abs(sum.y) -> { from = Now.at; to = from; scrubbing = true; 3 }; down.position.x < size.width * 0.34f -> 1; down.position.x > size.width * 0.66f -> { loud = sound.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / loudest; 2 }; sum.y > 0 -> 6; else -> 7 }
                        if (mode in 1..2) { pouring = mode; shown = false }
                    }
                    when (mode) {
                        1 -> lighten(light - by.y / (size.height * 0.75f))
                        2 -> louden(loud - by.y / (size.height * 0.75f))
                        3 -> if (Now.length > 0) { to = (from + sum.x / size.width * minOf(120.0, Now.length / 2)).coerceIn(0.0, Now.length); note = "${clock(to)}   ${if (to >= from) "+" else "−"}${clock(abs(to - from))}" }
                        6 -> scope.launch { fall.snapTo((fall.value + by.y).coerceAtLeast(0f)) }
                    }
                    if (mode != 0) e.consume()
                }
                when (mode) {
                    0 -> if (!onButton) {
                        val now = System.currentTimeMillis()
                        val x = down.position.x / size.width
                        val zone = if (locked) 0 else if (x < 0.4f) -1 else if (x > 0.6f) 1 else 0
                        if (now - skippedAt < 700 && skipped * zone > 0 || now - lastTap < 280 && zone != 0) {
                            wait?.cancel()
                            val s = Store.settings.skip * zone
                            skipped = if (skipped * zone > 0) skipped + s else s; skippedAt = now; shown = false; lastTap = 0
                            Now.seek(Now.at + s)
                            scope.launch { bloom.snapTo(0f); bloom.animateTo(1f, tween(450)) }
                        } else { lastTap = now; wait = scope.launch { delay(if (zone == 0) 0 else 260); shown = !shown; touched++ } }
                    }
                    1, 2 -> scope.launch { delay(700); pouring = 0 }
                    3 -> { if (Now.length > 0) Now.seek(to); scrubbing = false; note = null }
                    4 -> { Now.hurry(false); note = null }
                    5 -> scope.launch { delay(700); note = null }
                    6 -> if (sum.y > size.height * 0.24f) close() else scope.launch { fall.animateTo(0f, spring(0.8f, 500f)) }
                }
            }
        }, Alignment.Center) {
            if (skipped != 0) Skip(skipped, bloom.value, Modifier.align(if (skipped > 0) Alignment.CenterEnd else Alignment.CenterStart))
            AnimatedVisibility(shown && !locked && Now.problem == null && !Now.hurried && !Now.asking && !(Now.ended && Now.upNext == null), enter = fadeIn(tween(if (Store.fast) 0 else 160)), exit = fadeOut(tween(if (Store.fast) 0 else 220))) {
                Controls(close, { menu = it }, { locked = true; shown = false }, { scrubbing = it; touched++ }, light, { lighten(it); touched++ }) { touched++ }
            }
            if (locked) Locked(shown, { shown = false }) { locked = false; shown = true; touched++ }
            AnimatedVisibility(pouring != 0, Modifier.align(if (pouring == 2) Alignment.CenterEnd else Alignment.CenterStart), fadeIn(tween(90)), fadeOut(tween(220))) { Glass(if (pouring == 2) loud else light, if (pouring == 2) Icons.AutoMirrored.Rounded.VolumeUp else Icons.Rounded.LightMode, Modifier.padding(horizontal = 46.dp)) }
            if (Now.loading && Now.problem == null) Soon { CircularProgressIndicator(Modifier.size(56.dp), Color(0xFF6BD6FF), 3.5.dp) }
            note?.let { Text(it, Modifier.align(Alignment.TopCenter).padding(top = 18.dp).clip(CircleShape).background(GLASS).padding(horizontal = 16.dp, vertical = 8.dp), Color.White, style = Type.action) }
            if (!locked && Now.problem == null) Extras(shown, close)
            Now.problem?.let { why ->
                Column(Modifier.fillMaxSize().background(Color(0xD9020C24)).padding(20.dp), Arrangement.Center, Alignment.CenterHorizontally) { Text(why, color = Color.White, style = Type.head, textAlign = TextAlign.Center); Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp)) { Pill("Coba lagi", Icons.Rounded.Refresh, true) { Now.retry() }; Row(Modifier.clip(CircleShape).background(Color(0x4D9CD0FF)).clickable(onClick = close).padding(horizontal = 16.dp, vertical = 10.dp)) { Text("Tutup", color = Color.White, style = Type.action) } } }
            }
            if (!Store.online && !Now.offline && Now.problem == null) Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp).clip(CircleShape).background(Color(0xD926364F)).padding(horizontal = 10.dp, vertical = 4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Sym(Icons.Rounded.CloudOff, null, 13.dp, Color.White); Text("Anda sedang offline", color = Color.White, style = Type.tiny) }
        }
        if (!pip) CompositionLocalProvider(LocalFloating provides 1) { menu?.let { Menus(it) { menu = null; touched++ } } }
    }
}

/** Only when it takes a while, so it never flashes */
@Composable private fun Soon(content: @Composable () -> Unit) { var on by remember { mutableStateOf(false) }; LaunchedEffect(Unit) { delay(350); on = true }; if (on) content() }

@Composable
private fun Skip(by: Int, bloom: Float, modifier: Modifier) = Box(modifier.fillMaxHeight().fillMaxWidth(0.36f), Alignment.Center) {
    if (!Store.fast) Canvas(Modifier.fillMaxSize()) { for (i in 0..1) { val p = (bloom - i * 0.18f).coerceIn(0f, 1f); drawCircle(Color(0xFF6BD6FF), 30.dp.toPx() + p * 90.dp.toPx(), alpha = (1 - p) * 0.5f, style = Stroke(3.dp.toPx())) } }
    Column(horizontalAlignment = Alignment.CenterHorizontally) { Sym(if (by > 0) Icons.Rounded.FastForward else Icons.Rounded.FastRewind, null, 40.dp, Color.White); Text("${if (by > 0) "+" else "−"}${abs(by)} detik", color = Color.White, style = Type.head) }
}

private val Slosh = Current(1500)
/** Light and sound are poured: a glass with water to that height. */
@Composable
private fun Glass(level: Float, icon: ImageVector, modifier: Modifier = Modifier, tall: androidx.compose.ui.unit.Dp = 170.dp) {
    if (!Store.fast) Slosh.force(true)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(42.dp, tall).clip(RoundedCornerShape(21.dp)).background(Color(0x80041A45)).border(1.5.dp, Color(0x809CD0FF), RoundedCornerShape(21.dp))) { water(level) }
        Sym(icon, null, 22.dp, Color.White, Modifier.padding(top = 0.dp))
    }
}
private fun androidx.compose.ui.graphics.drawscope.DrawScope.water(level: Float) {
    val y = size.height * (1 - level)
    val p = Path().apply { moveTo(0f, y); for (k in 0..10) lineTo(size.width * k / 10, y + if (Store.fast || level < 0.02f) 0f else sin(k / 10f * 2 * PI.toFloat() + Slosh.turn) * size.width * 0.06f); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
    drawPath(p, Brush.verticalGradient(listOf(Color(0xFF6BE0FF), Color(0xFF1F7BFF), Color(0xFF2A4FE6)), y, size.height))
}

// ---------- the buttons ----------

@Composable
private fun Controls(close: () -> Unit, menu: (String) -> Unit, lock: () -> Unit, scrub: (Boolean) -> Unit, light: Float, lighten: (Float) -> Unit, touch: () -> Unit) {
    val f = Now.film ?: return
    var pulling by remember { mutableStateOf(false) }
    // as much room at both sides, so the middle is the middle of the picture
    val side = WindowInsets.displayCutout.asPaddingValues().run { maxOf(calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr), calculateRightPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)) }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0xB3020A1E), 0.3f to Color(0x40020A1E), 0.6f to Color(0x40020A1E), 1f to Color(0xD9020A1E))).padding(horizontal = 18.dp + side, vertical = 8.dp)) {
        Row(Modifier.align(Alignment.TopCenter).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Tap(Icons.AutoMirrored.Rounded.ArrowBack, "Tutup film", Color.White, 26.dp, onClick = close)
            Text(Now.episode?.let { "${f.title}  ·  ${mark(Now.season, it)} \"${it.title}\"" } ?: f.title, Modifier.weight(1f).padding(horizontal = 12.dp), Color.White, style = Type.head, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Tap(Icons.Rounded.Bedtime, if (Now.sleep != 0L) "Timer tidur aktif" else "Timer tidur", if (Now.sleep != 0L) Color(0xFF6BD6FF) else Color.White, 24.dp) { menu("sleep") }
        }
        // the light, always at hand at the left
        val glow by rememberUpdatedState(light)
        Slosh.force(Now.playing && !Store.fast)
        Column(Modifier.align(Alignment.CenterStart).offset(y = (-14).dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(34.dp, 118.dp).semantics { contentDescription = "Kecerahan" }.pointerInput(Unit) { detectVerticalDragGestures { c, by -> c.consume(); lighten(glow - by / size.height) } }.clip(RoundedCornerShape(17.dp)).background(Color(0x66041A45)).border(1.5.dp, Color(0x809CD0FF), RoundedCornerShape(17.dp))) { water(light) }
            Sym(Icons.Rounded.LightMode, null, 20.dp, Color.White, Modifier.padding(top = 0.dp))
        }
        if (!pulling) Row(Modifier.align(Alignment.Center).offset(y = (-10).dp), Arrangement.spacedBy(62.dp), Alignment.CenterVertically) {
            Jump(-1, touch)
            Box(Modifier.size(78.dp).clip(CircleShape).clickable { Now.toggle(); touch() }, Alignment.Center) { if (!Now.loading) Sym(if (Now.exo.playWhenReady && Now.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (Now.playing) "Jeda" else "Putar", 66.dp, Color.White) }
            Jump(1, touch)
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { TimeLine { pulling = it; scrub(it) } }; Text(clock((Now.length - Now.at).coerceAtLeast(0.0)), Modifier.widthIn(min = 58.dp), Color.White, style = Type.action, textAlign = TextAlign.End) }
            Row(Modifier.fillMaxWidth().graphicsLayer { alpha = if (pulling) 0f else 1f }, Arrangement.SpaceEvenly) {
                Foot(Icons.Rounded.Speed, "Kecepatan (${pace(Now.speed)})") { menu("speed") }
                if ((Now.stream?.videos?.size ?: 0) > 1 && !Now.offline || Now.stream?.videos?.singleOrNull()?.height == 0) Foot(Icons.Rounded.HighQuality, if (Now.height > 0) "Kualitas (${Now.height}p)" else "Kualitas") { menu("quality") }
                Foot(Icons.Rounded.Lock, "Kunci", lock)
                if (Now.episode != null) Foot(Icons.Rounded.VideoLibrary, "Episode") { menu("episodes") }
                Foot(Icons.Rounded.Subtitles, "Audio & Subtitel") { menu("tracks") }
                if (Now.upNext != null) Foot(Icons.Rounded.SkipNext, "Episode Berikutnya") { Now.next(true) }
            }
        }
    }
}
private fun pace(v: Float) = (if (v % 1f == 0f) "${v.toInt()}" else "$v".replace('.', ',')) + "×"
@Composable private fun Foot(icon: ImageVector, name: String, onClick: () -> Unit) = Row(Modifier.clip(CircleShape).clickable(onClick = onClick).heightIn(min = 44.dp).padding(horizontal = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Sym(icon, null, 20.dp, Color.White); Text(name, color = Color.White, style = Type.small, maxLines = 1) }
/** Ten seconds, or as many as chosen: the arrow turns with it. */
@Composable
private fun Jump(way: Int, touch: () -> Unit) {
    val turn = remember { Animatable(0f) }; val scope = rememberCoroutineScope(); val n = Store.settings.skip
    Box(Modifier.size(62.dp).clip(CircleShape).clickable(onClickLabel = if (way < 0) "Mundur $n detik" else "Maju $n detik") { Now.seek(Now.at + way * n); touch(); if (!Store.fast) scope.launch { turn.snapTo(way * 55f); turn.animateTo(0f, spring(0.55f, 260f)) } }, Alignment.Center) { Sym(if (way < 0) Icons.Rounded.Replay else Icons.Rounded.Refresh, if (way < 0) "Mundur $n detik" else "Maju $n detik", 50.dp, Color.White, Modifier.graphicsLayer { rotationZ = turn.value }); Text("$n", Modifier.padding(top = 4.dp), Color.White, style = Type.tiny.copy(fontSize = 12.sp)) }
}

/** Nothing reacts while it's locked. One touch shows the lock, a second one opens it. */
@Composable
private fun Locked(shown: Boolean, hide: () -> Unit, open: () -> Unit) {
    var sure by remember { mutableStateOf(false) }
    LaunchedEffect(shown, sure) { if (shown) { delay(if (sure) 3000 else 2600); sure = false; hide() } else sure = false }
    if (shown) Box(Modifier.fillMaxSize(), Alignment.BottomCenter) { Column(Modifier.padding(bottom = 26.dp).clip(RoundedCornerShape(24.dp)).clickable { if (sure) open() else sure = true }.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.size(58.dp).clip(CircleShape).background(water.flow), Alignment.Center) { Sym(if (sure) Icons.Rounded.LockOpen else Icons.Rounded.Lock, null, 28.dp, Color.White) }; Text(if (sure) "Buka kunci kontrol?" else "Layar terkunci", Modifier.padding(top = 8.dp), Color.White, style = Type.head); Text(if (sure) "Ketuk sekali lagi" else "Ketuk untuk membuka", color = Color(0xFFCBE6FF), style = Type.small) } }
}

/** The time line is a wave while it plays. Above the finger stands the picture of that moment. */
@Composable
private fun TimeLine(scrub: (Boolean) -> Unit) {
    val flow = water.flow
    var pick by remember { mutableStateOf<Double?>(null) }
    val path = remember { Path() }
    val force = Sea.force(Now.playing && pick == null && !Store.fast)
    LaunchedEffect(pick != null) { if (pick != null) { var last = -9.0; while (true) { val t = pick ?: break; if (abs(t - last) > 1.5) { last = t; Peek.still(t) }; delay(160) } } }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        pick?.let { t ->
            val wide = 176.dp
            // it takes no room of its own, so the line stays where the finger is
            Column(Modifier.offset(x = (maxWidth * (t / Now.length).toFloat() - wide / 2).coerceIn(0.dp, (maxWidth - wide).coerceAtLeast(0.dp)), y = (-4).dp).width(wide).layout { m, c -> val p = m.measure(c.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity)); layout(p.width, 0) { p.place(0, -p.height) } }, horizontalAlignment = Alignment.CenterHorizontally) {
                val there = Peek.key?.startsWith("still:") == true && Peek.drawn == Peek.key
                Box(Modifier.width(wide).aspectRatio(16f / 9).graphicsLayer { alpha = if (there) 1f else 0f }.clip(RoundedCornerShape(12.dp)).background(Color.Black).border(1.5.dp, Color(0xB39CD0FF), RoundedCornerShape(12.dp))) { StillPicture() }
                Text(clock(t), Modifier.padding(top = 4.dp), Color.White, style = Type.head)
            }
        }
        Canvas(Modifier.fillMaxWidth().height(34.dp).semantics { contentDescription = "Garis waktu" }.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                if (Now.length <= 0) return@awaitEachGesture
                down.consume()
                var x = down.position.x
                fun time() = (x / size.width).coerceIn(0f, 1f) * Now.length
                pick = time(); scrub(true)
                while (true) {
                    val e = awaitPointerEvent().changes.first()
                    if (!e.pressed) break
                    // the higher the finger, the finer the steps
                    val up = (-e.position.y).coerceAtLeast(0f) / 70.dp.toPx()
                    x = (x + e.positionChange().x * (if (up < 1) 1f else if (up < 2.2f) 0.25f else 0.08f)).coerceIn(0f, size.width.toFloat())
                    pick = time(); e.consume()
                }
                pick?.let(Now::seek); pick = null; scrub(false); Peek.stop()
            }
        }) {
            val y = size.height / 2; val t = pick ?: Now.at; val s = 3.5.dp.toPx()
            val x = if (Now.length > 0) (t / Now.length).toFloat().coerceIn(0f, 1f) * size.width else 0f
            drawLine(Color(0x59FFFFFF), Offset(x, y), Offset(size.width, y), s, StrokeCap.Round)
            if (Now.length > 0 && Now.buffered > t) drawLine(Color(0x73FFFFFF), Offset(x, y), Offset((Now.buffered / Now.length).toFloat().coerceIn(0f, 1f) * size.width, y), s)
            val high = force.value
            if (high > 0.01f && x > 8) { wave(path, 0f, x, y, 3.4.dp.toPx() * high, 34.dp.toPx(), Sea.turn); drawPath(path, flow, style = Stroke(s, cap = StrokeCap.Round)) } else if (x > 0) drawLine(flow, Offset(0f, y), Offset(x, y), s, StrokeCap.Round)
            drawCircle(Color(0xFFE9FBFF), (if (pick != null) 11 else 7).dp.toPx(), Offset(x, y)); drawCircle(Color(0xFF1F9BFF), (if (pick != null) 6 else 3.5f).toFloat().dp.toPx(), Offset(x, y))
        }
    }
}
@Composable private fun StillPicture() = AndroidView({ TextureView(it).also(Peek.exo::setVideoTextureView) }, Modifier.fillMaxSize(), onRelease = { runCatching { Peek.exo.clearVideoTextureView(it) } })

// ---------- what comes by itself: skip the intro, the next episode, the end ----------

@Composable
private fun BoxScope.Extras(shown: Boolean, close: () -> Unit) {
    val s = Now.stream
    val at = Now.at
    val low = if (shown) 122.dp else 34.dp
    if (Now.asking) { Column(Modifier.fillMaxSize().background(Color(0xCC020C24)).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}, Arrangement.Center, Alignment.CenterHorizontally) { Logo(54.dp); Text("Masih menonton ${Now.film?.title}?", Modifier.padding(top = 12.dp, bottom = 16.dp), Color.White, style = Type.big, textAlign = TextAlign.Center); Row(Modifier, Arrangement.spacedBy(12.dp)) { Pill("Lanjut menonton", Icons.Rounded.PlayArrow, true, Modifier, 46.dp) { Now.still() }; Dark("Sudah dulu", close) } }; return }
    fun within(p: Part?) = p != null && at >= p.from && at < p.to - 1 && !Now.ended
    if (within(s?.recap)) Offer("Lewati Ringkasan", low) { Now.seek(s!!.recap!!.to) }
    else if (within(s?.intro)) Offer("Lewati Intro", low) { Now.seek(s!!.intro!!.to) }
    val next = Now.upNext
    var stay by remember(Now.episode?.id) { mutableStateOf(false) }
    val over = Now.ended || s?.credits != null && at >= s.credits && Now.length > 0
    LaunchedEffect(over) { if (!over) stay = false }
    if (over && next != null && !(stay && !Now.ended)) {
        val fill = remember(Now.episode?.id) { Animatable(0f) }
        val run = Store.settings.follow && !stay && !Now.rest && Now.sleep != Now.AFTER && (Now.playing || Now.ended)
        LaunchedEffect(run) { if (run) { fill.animateTo(1f, tween(((1 - fill.value) * 7000).toInt().coerceAtLeast(1), easing = LinearEasing)); Now.next(false) } }
        Column(Modifier.align(Alignment.BottomEnd).padding(end = 34.dp, bottom = low), horizontalAlignment = Alignment.End) {
            Text(next.second.title, Modifier.padding(bottom = 8.dp).widthIn(max = 280.dp), Color.White, style = Type.head.copy(shadow = Shadow(Color.Black, Offset(0f, 2f), 7f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier, Arrangement.spacedBy(10.dp)) {
                if (!Now.ended) Dark("Tonton Kredit") { stay = true } else if (run) Dark("Batal") { stay = true }
                Box(Modifier.height(46.dp).width(IntrinsicSize.Max).clip(RoundedCornerShape(23.dp)).background(Color(0xFFE9F6FF)).clickable { Now.next(true) }, Alignment.Center) { Box(Modifier.matchParentSize().graphicsLayer { transformOrigin = TransformOrigin(0f, 0.5f); scaleX = fill.value }.background(Brush.horizontalGradient(listOf(Color(0xFF8FE3FF), Color(0xFF5FB4FF))))); Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) { Sym(Icons.Rounded.PlayArrow, null, 22.dp, Color(0xFF05214D)); Text("Episode Berikutnya", Modifier.padding(start = 6.dp), Color(0xFF05214D), style = Type.action) } }
            }
        }
    }
    if (Now.ended && next == null) End(close)
}
@Composable private fun Dark(text: String, onClick: () -> Unit) = Box(Modifier.height(46.dp).clip(RoundedCornerShape(23.dp)).background(Color(0xCC26364F)).border(1.dp, Color(0x669CD0FF), RoundedCornerShape(23.dp)).clickable(onClick = onClick).padding(horizontal = 18.dp), Alignment.Center) { Text(text, color = Color.White, style = Type.action) }
@Composable private fun BoxScope.Offer(text: String, low: androidx.compose.ui.unit.Dp, onClick: () -> Unit) = Box(Modifier.align(Alignment.BottomEnd).padding(end = 34.dp, bottom = low)) { Dark(text, onClick) }

/** The film is over: how it was, and what's like it. */
@Composable
private fun End(close: () -> Unit) {
    val f = Now.film ?: return
    Row(Modifier.fillMaxSize().background(Color(0xD9020C24)).displayCutoutPadding().padding(horizontal = 30.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        CompositionLocalProvider(LocalWater provides LocalWater.current) {
            Column(Modifier.weight(1f)) {
                Text("Selesai", color = Color(0xFF6BD6FF), style = Type.action); Text(f.title, color = Color.White, style = Type.big, maxLines = 2)
                if (!f.id.startsWith("content:")) { Text("Bagaimana filmnya?", Modifier.padding(top = 12.dp), Color(0xFFCBE6FF), style = Type.small); Row(Modifier.padding(top = 4.dp).offset(x = (-8).dp)) { val now = Store.mine.rates[f.id]; Rate.entries.forEach { r -> Column(Modifier.clip(RoundedCornerShape(14.dp)).clickable { Store.rate(f, if (now == r) null else r) }.padding(9.dp), horizontalAlignment = Alignment.CenterHorizontally) { Sym(rateIcon(r), r.label, 26.dp, if (now == r) Color(0xFF52CDFF) else Color.White) } } } }
                Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp)) { Dark("Putar lagi") { Now.toggle() }; Dark("Tutup", close) }
            }
            val like = Now.similar.take(3)
            if (like.isNotEmpty()) Column(Modifier.padding(start = 20.dp)) { Text("Setelah ini", Modifier.padding(bottom = 8.dp), Color.White, style = Type.head); Row(Modifier, Arrangement.spacedBy(10.dp)) { like.forEach { o -> Box(Modifier.width(108.dp).aspectRatio(2f / 3).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Putar ${o.title}") { Now.play(o) }) { Cover(o.poster ?: o.wide, Modifier.fillMaxSize(), title = o.title); Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xD9030F2C))), Alignment.BottomCenter) { Text(o.title, Modifier.padding(8.dp), Color.White, style = Type.name, textAlign = TextAlign.Center) } } } } }
        }
    }
}

// ---------- menus at the right edge ----------

@Composable
private fun Menus(which: String, close: () -> Unit) {
    val ctx = LocalContext.current
    when (which) {
        "speed" -> Sheet(close, "Kecepatan") { Choices(listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)) { v -> Line(null, pace(v), if (v == 1f) "Normal" else null, Now.speed == v) { Now.pace(v); close() } } }
        "quality" -> Sheet(close, "Kualitas gambar") { Column(Modifier.verticalScroll(rememberScrollState())) {
            val all = Now.stream?.videos.orEmpty().map { it.height }.filter { it > 0 }.distinct().sortedDescending().ifEmpty { listOf(1080, 720, 480, 360) }
            Choices(listOf(0) + all) { h -> Line(null, if (h == 0) "Otomatis" else "${h}p", if (h == 0) "Mengikuti pengaturan" else null, Now.wish == h) { Now.choose(h); close() } }
        } }
        "sleep" -> Sheet(close, "Timer tidur") {
            val left = if (Now.sleep > 0) ((Now.sleep - System.currentTimeMillis()) / 60000 + 1).toInt() else 0
            Choices(listOf(0, 15, 30, 45, 60, -1)) { n -> Line(null, when (n) { 0 -> "Mati"; -1 -> if (Now.episode != null) "Episode ini selesai" else "Film ini selesai"; else -> "$n menit" }, null, if (n == 0) Now.sleep == 0L else if (n < 0) Now.sleep == Now.AFTER else false) { Now.sleep = when (n) { 0 -> 0L; -1 -> Now.AFTER; else -> System.currentTimeMillis() + n * 60_000L }; close() } }
            if (left > 0) Text("Berhenti dalam $left menit", Modifier.padding(horizontal = 18.dp, vertical = 6.dp), water.accent, style = Type.small)
        }
        "episodes" -> Sheet(close, Now.film?.title) {
            var season by remember { mutableStateOf(Now.season) }
            val here = Now.seasons.firstOrNull { it.name == season } ?: Now.seasons.firstOrNull()
            Column(Modifier.heightIn(max = 330.dp)) {
                if (Now.seasons.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 6.dp), Arrangement.spacedBy(8.dp)) { Now.seasons.forEach { s -> Choice(s.name, s.name == here?.name) { season = s.name } } }
                if (here == null) Wait() else { val list = rememberLazyListState((here.episodes.indexOfFirst { it.id == Now.episode?.id }).coerceAtLeast(0)); LazyColumn(state = list) { items(here.episodes, { it.id }) { e ->
                    val on = e.id == Now.episode?.id; val seen = Store.mine.episodes[e.id]
                    Row(Modifier.fillMaxWidth().clickable { close(); if (!on) Now.play(Now.film!!, e, here.name) }.padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.width(104.dp).aspectRatio(16f / 9).clip(RoundedCornerShape(9.dp))) { Cover(e.picture ?: Now.film?.wide, Modifier.fillMaxSize(), RoundedCornerShape(0.dp)); if (seen != null) Fill(if (seen.done) 1f else seen.part, Modifier.align(Alignment.BottomCenter)) }; Column(Modifier.weight(1f).padding(start = 10.dp)) { Text("${e.number}. ${e.title}", color = if (on) water.accent else water.text, style = Type.action, maxLines = 2, overflow = TextOverflow.Ellipsis); Text(if (on) "Sedang diputar" else e.minutes?.let(::long) ?: "", color = water.soft, style = Type.small) } }
                } } }
            }
        }
        else -> Sheet(close, null) {
            val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
                if (u != null) runCatching {
                    val name = nameOf(ctx, u); val end = name.substringAfterLast('.', "").lowercase()
                    if (end !in setOf("srt", "vtt", "ass", "ssa", "ttml")) { Now.say("Pilih berkas .srt atau .vtt"); return@runCatching }
                    val f = java.io.File(ctx.cacheDir, "teks-${System.currentTimeMillis()}.$end"); ctx.contentResolver.openInputStream(u)!!.use { i -> f.outputStream().use { i.copyTo(it) } }; Now.bring(f, name); close()
                }.onFailure { Now.say("Berkas ini tidak bisa dibaca") }
            }
            Column(Modifier.heightIn(max = 330.dp).verticalScroll(rememberScrollState())) {
                Text("Audio", Modifier.padding(horizontal = 18.dp, vertical = 6.dp), water.text, style = Type.head)
                if (Now.sounds.isEmpty()) Text("Film ini tanpa suara", Modifier.padding(horizontal = 18.dp, vertical = 6.dp), water.soft, style = Type.body)
                Now.sounds.forEach { t -> Line(null, t.name, on = t.on || Now.sounds.size == 1) { Now.hear(t); close() } }
                Text("Subtitel", Modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 6.dp), water.text, style = Type.head)
                Line(null, "Mati", on = Now.texts.none { it.on }) { Now.read(null); close() }
                Now.texts.forEach { t -> Line(null, t.name, on = t.on) { Now.read(t); close() } }
                Line(Icons.Rounded.FolderOpen, "Buka berkas subtitel…", "SRT, VTT, atau ASS dari HP") { runCatching { pick.launch(arrayOf("*/*")) } }
                Segments(Words.entries.map { it.label }, Store.settings.words.ordinal, Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) { i -> Store.set { it.copy(words = Words.entries[i]) } }
            }
        }
    }
}
