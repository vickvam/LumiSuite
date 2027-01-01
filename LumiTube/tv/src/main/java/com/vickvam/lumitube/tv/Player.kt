package com.vickvam.lumitube.tv

import android.view.KeyEvent
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil3.compose.AsyncImage
import com.vickvam.lumitube.Downloads
import com.vickvam.lumitube.Now
import com.vickvam.lumitube.Party
import com.vickvam.lumitube.Settings
import com.vickvam.lumitube.Store
import com.vickvam.lumitube.about
import com.vickvam.lumitube.ageWords
import com.vickvam.lumitube.clock
import com.vickvam.lumitube.countWords
import com.vickvam.lumitube.dateWords
import com.vickvam.lumitube.ui.Avatar
import com.vickvam.lumitube.ui.FirstPicture
import com.vickvam.lumitube.ui.Frame
import com.vickvam.lumitube.ui.LIVE
import com.vickvam.lumitube.ui.Late
import com.vickvam.lumitube.ui.LiveTalk
import com.vickvam.lumitube.ui.Logo
import com.vickvam.lumitube.ui.Still
import com.vickvam.lumitube.ui.Sym
import com.vickvam.lumitube.ui.TalkPanel
import com.vickvam.lumitube.ui.Thumb
import com.vickvam.lumitube.ui.Type
import com.vickvam.lumitube.ui.Wait
import com.vickvam.lumitube.ui.shaped
import com.vickvam.lumitube.ui.water
import com.vickvam.lumitube.ui.wave
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.Comment
import com.vickvam.lumitube.yt.Comments
import com.vickvam.lumitube.yt.Videos
import com.vickvam.lumitube.yt.chapterNow
import com.vickvam.lumitube.yt.whyNot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI

/** The video over the whole screen, with everything a remote can do to it. */
@Composable
fun Player(go: Go) {
    val clip = Now.clip ?: return
    Now.official?.let { return Theirs(it, clip) }
    val root = remember { FocusRequester() }
    var shown by remember { mutableStateOf(true) }
    var touched by remember { mutableIntStateOf(0) }
    var panel by remember { mutableStateOf<String?>(null) }
    /** Where the remote is about to jump to */
    var aim by remember { mutableStateOf<Double?>(null) }
    var chatting by remember(clip.id) { mutableStateOf(false) }
    val talk = remember(clip.id, Now.page?.chat) { Now.page?.chat?.let(::LiveTalk) }
    val before = remember { Focus.holder }
    DisposableEffect(Unit) { onDispose { Store.scope.launch { delay(60); if (Focus.wanted == null && !Now.expanded && runCatching { before?.requestFocus() }.isFailure) Focus.wanted = FIRST } } }
    BackHandler { if (aim != null) aim = null else if (chatting && !shown) chatting = false else if (shown && Now.playing) shown = false else Now.close() }
    LaunchedEffect(clip.id) { shown = true; aim = null; panel = null; com.vickvam.lumitube.Frames.fresh() }
    LaunchedEffect(shown, touched, Now.playing, panel, aim) { if (shown && Now.playing && panel == null && aim == null) { delay(4500); shown = false } }
    LaunchedEffect(shown, panel, Now.problem) { if (panel == null) { if (shown || Now.problem != null) { delay(30); if (Focus.wanted == null) Focus.wanted = "player:toggle" } else { Focus.wanted = null; runCatching { root.requestFocus() } } } }
    LaunchedEffect(Now.ended) { if (Now.ended) shown = true }
    // a moment after the last press it jumps
    LaunchedEffect(aim) { aim?.let { delay(650); Now.seek(it); aim = null } }

    fun step(by: Int, repeats: Int) { if (Now.length <= 0) return; val s = Store.settings.skip * (1 + repeats / 6).coerceAtMost(6); aim = ((aim ?: Now.at) + by * s).coerceIn(0.0, Now.length) }
    fun keys(e: KeyEvent): Boolean {
        val down = e.action == KeyEvent.ACTION_DOWN
        if (down) touched++
        when (e.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_SPACE -> { if (down && e.repeatCount == 0) { Now.toggle(); shown = true }; return true }
            KeyEvent.KEYCODE_MEDIA_PLAY -> { if (down && !Now.exo.playWhenReady) Now.toggle(); return true }
            KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_STOP -> { if (down && Now.exo.playWhenReady) { Now.toggle(); shown = true }; return true }
            KeyEvent.KEYCODE_MEDIA_NEXT -> { if (down && e.repeatCount == 0) Now.next(); return true }
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { if (down && e.repeatCount == 0) Now.previous(); return true }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { if (down) step(1, e.repeatCount); return true }
            KeyEvent.KEYCODE_MEDIA_REWIND -> { if (down) step(-1, e.repeatCount); return true }
        }
        if (panel != null || Now.problem != null) return false
        if (aim != null && isOk(e.keyCode)) { if (down) { aim?.let(Now::seek); aim = null }; return true }
        if (shown) return false
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> if (down) step(-1, e.repeatCount)
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (down) step(1, e.repeatCount)
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_MENU -> if (down) shown = true
            else -> if (isOk(e.keyCode)) { if (down && e.repeatCount == 0) { Now.toggle(); shown = true } } else return false
        }
        return true
    }

    Box(Modifier.fillMaxSize().background(Color.Black).onPreviewKeyEvent { keys(it.nativeKeyEvent) }.focusRequester(root).focusable()) {
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight(), Alignment.Center) {
                Box(Modifier.shaped { Now.ratio }) { AndroidView({ SurfaceView(it).also(Now.exo::setVideoSurfaceView) }, Modifier.fillMaxSize(), onRelease = { Now.exo.clearVideoSurfaceView(it) }) }
                if (!Now.drawn) Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) {
                    val still = Now.still
                    if (still != null) androidx.compose.foundation.Image(still.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    else if (Now.offline && Now.height == 0) Thumb(clip.id, Modifier.fillMaxSize())
                    else if (!Now.midway && !clip.live && !Now.onAir) FirstPicture(clip.id, Modifier.fillMaxSize())
                }
                val said = Now.saying
                if (said.isNotEmpty()) Text(said, Modifier.align(Alignment.BottomCenter).padding(bottom = if (shown || aim != null) 190.dp else 34.dp).widthIn(max = 720.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xB3000A20)).padding(horizontal = 14.dp, vertical = 6.dp), Color.White, style = Type.title.copy(fontSize = 21.sp, lineHeight = 28.sp), textAlign = TextAlign.Center)
                if (Now.loading && Now.problem == null) Late(900) { CircularProgressIndicator(Modifier.size(58.dp), Color(0xFF6BD6FF), 3.dp) }
                if (!Store.online && !Now.offline) Late(1200) { Row(Modifier.align(Alignment.TopEnd).padding(24.dp).clip(CircleShape).background(Color(0xD926364F)).padding(horizontal = 12.dp, vertical = 5.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Sym(Icons.Rounded.CloudOff, null, 15.dp, Color.White); Text("Offline", color = Color.White, style = Type.action) } }
                Party.note?.let { n -> LaunchedEffect(n) { delay(3500); Party.note = null }; Text(n, Modifier.align(Alignment.TopCenter).padding(top = 24.dp).clip(CircleShape).background(Color(0xCC041A45)).padding(horizontal = 18.dp, vertical = 8.dp), Color.White, style = Type.head) }
                if (Now.problem != null) Column(Modifier.fillMaxSize().background(Color(0xF5020C24)).padding(60.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                    Logo(56.dp)
                    Text(Now.problem.orEmpty(), color = Color.White, style = Type.title, textAlign = TextAlign.Center)
                    Row(Modifier, Arrangement.spacedBy(12.dp)) { Button("Coba lagi", Icons.Rounded.Replay, true, key = "player:toggle") { Now.retry() }; if (Now.upNext != null) Button("Video berikutnya", Icons.Rounded.SkipNext) { Now.next() }; Button("Kembali") { Now.close() } }
                }
                else {
                    val fade = if (Store.fast) 0 else 170
                    androidx.compose.animation.AnimatedVisibility(shown, Modifier.fillMaxSize(), enter = fadeIn(tween(fade)), exit = fadeOut(tween(fade))) { Controls(clip, talk, chatting, aim, { by, n -> step(by, n) }, { shown = false }) { w -> if (w == "chat") { chatting = !chatting; shown = false } else panel = w } }
                    if (!shown && aim != null) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xD9020C24)))).padding(start = 44.dp, end = 44.dp, top = 60.dp, bottom = 34.dp)) { TimeLine(aim, false) }
                }
            }
            if (chatting && talk != null) Column(Modifier.width(320.dp).fillMaxHeight().background(water.panel)) {
                Text("Obrolan live", Modifier.padding(start = 20.dp, top = 22.dp, bottom = 6.dp), water.text, style = Type.title)
                Box(Modifier.weight(1f).padding(bottom = 16.dp)) { TalkPanel(talk, true) }
            }
        }
        panel?.let { w -> PlayerPanel(w, clip, go, { panel = null }) { panel = it } }
    }
}

/** YouTube's own player over the whole screen. Nothing may lie over it, so the buttons come below and it makes room for them. */
@Composable
private fun Theirs(o: com.vickvam.lumitube.OfficialPlayer, clip: Clip) {
    val root = remember { FocusRequester() }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var row by remember { mutableStateOf(false) }
    val before = remember { Focus.holder }
    val open = row || Now.problem != null
    DisposableEffect(Unit) { onDispose { Store.scope.launch { delay(60); if (Focus.wanted == null && !Now.expanded && runCatching { before?.requestFocus() }.isFailure) Focus.wanted = FIRST } } }
    BackHandler { if (row && Now.problem == null) row = false else Now.close() }
    LaunchedEffect(clip.id) { row = false }
    LaunchedEffect(open) { delay(40); if (open) Focus.wanted = "resmi:awal" else { Focus.wanted = null; runCatching { root.requestFocus() } } }
    fun keys(e: KeyEvent): Boolean {
        val down = e.action == KeyEvent.ACTION_DOWN; val once = down && e.repeatCount == 0
        when (e.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_SPACE -> { if (once) Now.toggle(); return true }
            KeyEvent.KEYCODE_MEDIA_PLAY -> { if (once) Now.exo.play(); return true }
            KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_STOP -> { if (once) Now.exo.pause(); return true }
            KeyEvent.KEYCODE_MEDIA_NEXT -> { if (once) Now.next(); return true }
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { if (once) Now.previous(); return true }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { if (down) Now.seek(Now.at + Store.settings.skip); return true }
            KeyEvent.KEYCODE_MEDIA_REWIND -> { if (down) Now.seek(Now.at - Store.settings.skip); return true }
        }
        if (open) { if (e.keyCode == KeyEvent.KEYCODE_DPAD_UP && Now.problem == null) { if (once) row = false; return true }; return false }
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> if (down) Now.seek(Now.at - Store.settings.skip)
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (down) Now.seek(Now.at + Store.settings.skip)
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_MENU -> if (once) row = true
            else -> if (isOk(e.keyCode)) { if (once) Now.toggle() } else return false
        }
        return true
    }
    Column(Modifier.fillMaxSize().background(Color.Black).onPreviewKeyEvent { keys(it.nativeKeyEvent) }.focusRequester(root).focusable()) {
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            if (Now.problem != null) Text(Now.problem.orEmpty(), Modifier.padding(60.dp), Color.White, style = Type.title, textAlign = TextAlign.Center)
            else com.vickvam.lumitube.ui.OfficialView(o, Modifier.fillMaxSize(), focus = false)
        }
        if (open) Column(Modifier.fillMaxWidth().background(water.panel).padding(horizontal = 44.dp, vertical = 18.dp), Arrangement.spacedBy(10.dp)) {
            Text(clip.title, color = water.text, style = Type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Lewat pemutar resmi YouTube, karena YouTube sedang menolak pemutar LumiTube. Kiri dan kanan untuk memajukan, OK untuk menjeda.", color = water.soft, style = Type.small)
            Row(Modifier, Arrangement.spacedBy(12.dp)) {
                Button("Coba pemutar LumiTube", Icons.Rounded.Replay, true, key = "resmi:awal") { Now.retry() }
                if (Now.upNext != null) Button("Video berikutnya", Icons.Rounded.SkipNext) { Now.next() }
                Button("Buka di YouTube") { Now.exo.pause(); com.vickvam.lumitube.ui.openYouTube(ctx, clip.id) }
                Button("Tutup") { Now.close() }
            }
        }
    }
}

@Composable
private fun Controls(clip: Clip, talk: LiveTalk?, chatting: Boolean, aim: Double?, step: (Int, Int) -> Unit, hide: () -> Unit, open: (String) -> Unit) = Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xB3020C24), Color(0x26020C24), Color(0x40020C24), Color(0xF2020C24))))) {
    val page = Now.page
    Column(Modifier.align(Alignment.TopStart).padding(start = 44.dp, end = 44.dp, top = 28.dp)) {
        Text(clip.title.ifEmpty { "Memuat…" }, color = Color.White, style = Type.big, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(listOf(clip.channel, if (clip.views.isEmpty()) "" else countWords(clip.views) + if (Now.onAir) " sedang menonton" else " ditonton", page?.date?.let(::dateWords) ?: ageWords(clip.age)).filter { it.isNotEmpty() }.joinToString("  ·  "), Modifier.padding(top = 3.dp), Color(0xFFC9DDF5), style = Type.body, maxLines = 1)
    }
    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 44.dp, end = 44.dp, bottom = 24.dp)) {
        Box(Modifier.onPreviewKeyEvent { val e = it.nativeKeyEvent; if (e.keyCode == KeyEvent.KEYCODE_DPAD_UP) { if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) hide(); true } else if (e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || e.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) { if (e.action == KeyEvent.ACTION_DOWN) step(if (e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1, e.repeatCount); true } else false }) {
            Spot("player:line", { Now.toggle() }, Modifier.fillMaxWidth(), zoom = 1f, rim = 0.dp, shape = RoundedCornerShape(8.dp), say = "Garis waktu") { f -> TimeLine(aim, f) }
        }
        var name by remember { mutableStateOf("") }
        var at by remember { mutableStateOf("") }
        @Composable fun Do(icon: ImageVector, say: String, on: Boolean = false, key: String = "player:$say", onClick: () -> Unit) { if (at == key) LaunchedEffect(say) { name = say }; Spot(key, onClick, shape = CircleShape, zoom = 1.08f, rim = 0.dp, say = say, onFocus = { if (it) at = key else if (at == key) { at = ""; name = "" } }) { f -> Box(Modifier.size(46.dp).then(if (f) Modifier.background(Color(0xFFE2F6FF)) else Modifier.background(Color(0x2E9CD0FF))), Alignment.Center) { Sym(icon, null, 24.dp, if (f) Color(0xFF04204E) else if (on) Color(0xFF6BD6FF) else Color.White) } } }
        Row(Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()).padding(vertical = 4.dp).onPreviewKeyEvent { val e = it.nativeKeyEvent; if (e.keyCode == KeyEvent.KEYCODE_DPAD_DOWN) { if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) open("next"); true } else false }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Do(Icons.Rounded.SkipPrevious, "Sebelumnya") { Now.previous() }
            Do(if (Now.ended) Icons.Rounded.Replay else if (Now.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (Now.playing) "Jeda" else "Putar", key = "player:toggle") { Now.toggle() }
            Do(Icons.Rounded.SkipNext, "Berikutnya") { Now.next() }
            Spacer(Modifier.width(8.dp))
            Do(Icons.Rounded.ThumbUp, if (Store.isLiked(clip.id)) "Batal suka" else "Suka", Store.isLiked(clip.id), "player:like") { Store.toggleLike(clip) }
            Do(Icons.AutoMirrored.Rounded.PlaylistAdd, "Simpan", Store.kept(clip.id)) { open("save") }
            Do(Icons.Rounded.ClosedCaption, "Subtitle", Now.caption != null) { open("cc") }
            Do(Icons.Rounded.Settings, "Pengaturan") { open("main") }
            if (page != null && page.chapters.isNotEmpty()) Do(Icons.Rounded.Bookmarks, "Segmen") { open("segments") }
            if (talk != null) Do(Icons.AutoMirrored.Rounded.Chat, if (chatting) "Sembunyikan obrolan" else "Obrolan live", chatting, "player:chat") { open("chat") }
            if (page?.comments != null) Do(Icons.AutoMirrored.Rounded.Comment, "Komentar") { open("comments") }
            Do(Icons.Rounded.Info, "Deskripsi") { open("about") }
            if (clip.channelId.isNotEmpty()) Do(Icons.Rounded.AccountCircle, "Buka channel") { open("channel") }
            Do(Icons.AutoMirrored.Rounded.QueueMusic, "Selanjutnya") { open("next") }
            Text(name, Modifier.padding(start = 6.dp), Color.White, style = Type.action, maxLines = 1)
        }
    }
}

/** What's played moves like a wave. While the remote seeks, the picture there stands above it. */
@Composable
private fun TimeLine(aim: Double?, focused: Boolean) {
    val w = water
    val moving = Now.playing && !Store.fast
    val turn = if (moving) rememberInfiniteTransition(label = "sea").animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "turn") else null
    val path = remember { Path() }
    Column {
        if (aim != null && Now.length > 0) Box(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
            val part = (aim / Now.length).toFloat().coerceIn(0f, 1f)
            Column(Modifier.align(androidx.compose.ui.BiasAlignment(part * 2 - 1, 0f)), horizontalAlignment = Alignment.CenterHorizontally) {
                Now.addresses?.board?.let { b -> Frame(b, aim, Modifier.width(200.dp).height((200f * b.h / b.w).dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF0A2354))) }
                chapterNow(Now.page?.chapters.orEmpty(), aim)?.let { Text(it.title, Modifier.padding(top = 4.dp).widthIn(max = 220.dp), Color.White, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                Text(clock(aim), color = Color.White, style = Type.title)
            }
        }
        Row(Modifier.padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            if (Now.onAir) { val edge = Now.behind < 25; Row(Modifier.clip(CircleShape).background(if (edge) LIVE else Color(0x59FFFFFF)).padding(horizontal = 10.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(7.dp).clip(CircleShape).background(Color.White)); Text("LIVE", Modifier.padding(start = 6.dp), Color.White, style = Type.tiny) }; if (!edge) Text("  −${clock(Now.behind)}", color = Color.White, style = Type.action) }
            else Text("${clock(aim ?: Now.at)} / ${clock(Now.length)}" + (chapterNow(Now.page?.chapters.orEmpty(), Now.at)?.title?.let { "  ·  $it" } ?: ""), color = Color.White, style = Type.action, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.weight(1f))
            if (Now.height > 0) Text("${Now.height}p" + if (Now.offline) "  ·  Offline" else "", color = Color(0xFFC9DDF5), style = Type.tiny)
        }
        Canvas(Modifier.fillMaxWidth().height(26.dp)) {
            val y = size.height / 2
            val t = aim ?: Now.at
            val x = if (Now.length > 0) (t / Now.length).toFloat().coerceIn(0f, 1f) * size.width else 0f
            val s = (if (focused) 5 else 4).dp.toPx()
            drawLine(Color(0x59FFFFFF), Offset(x, y), Offset(size.width, y), s)
            if (Now.length > 0 && Now.buffered > t) drawLine(Color(0x73FFFFFF), Offset(x, y), Offset((Now.buffered / Now.length).toFloat().coerceIn(0f, 1f) * size.width, y), s)
            if (turn != null && x > 8) { wave(path, 0f, x, y, 4.dp.toPx(), 40.dp.toPx(), turn.value); drawPath(path, w.flow, style = Stroke(s, cap = StrokeCap.Round)) } else drawLine(Color(0xFF1FA8FF), Offset(0f, y), Offset(x, y), s)
            if (Now.length > 0) for (c in Now.page?.chapters.orEmpty().drop(1)) if (turn == null || c.start > t) drawRect(Color(0xFF041A45), Offset((c.start / Now.length).toFloat() * size.width - 1.dp.toPx(), y - s), androidx.compose.ui.geometry.Size(2.dp.toPx(), s * 2))
            drawCircle(Color(0xFFE9FBFF), (if (focused || aim != null) 11 else 7).dp.toPx(), Offset(x, y))
            drawCircle(Color(0xFF1F9BFF), (if (focused || aim != null) 6 else 3).dp.toPx(), Offset(x, y))
        }
    }
}

@Composable
private fun PlayerPanel(which: String, clip: Clip, go: Go, close: () -> Unit, open: (String) -> Unit) = key(which) { when (which) {
    "save" -> SavePanel(clip, close)
    "channel" -> LaunchedEffect(Unit) { val id = clip.channelId; Now.close(); go.to(Page.Of(id)) }
    "next" -> SidePanel("Selanjutnya", close, wide = 440.dp, dim = false) {
        val all = (Now.queue.take(30) + Now.page?.related.orEmpty().filter { !it.isShort && !Store.isHidden(it) }).distinctBy { it.id }
        if (all.isEmpty()) item { if (Now.page == null && Now.pageProblem == null) Wait() else Row1(null, "Belum ada video berikutnya", first = true) { close() } }
        itemsIndexed(all, key = { _, c -> c.id }) { i, c -> Small(c, i == 0) { close(); if (Now.queue.any { it.id == c.id }) Now.play(c) else Now.play(c) } }
    }
    "quality" -> SidePanel("Kualitas video", close, if (Now.addresses?.hls != null) "Siaran langsung mengikuti jaringan Anda secara otomatis." else if (Now.addresses == null) "Video offline mengikuti file yang diunduh." else null) {
        val a = Now.addresses
        if (a != null && a.hls == null) { item { Row1(null, "Otomatis", "Sampai ${Store.quality}p", first = true) { Now.choose(0); close() } }; items(a.heights) { h -> Row1(null, a.pick(h, Store.fast).label, on = h == Now.height) { Now.choose(h); close() } } } else item { Row1(null, "Tutup", first = true) { close() } }
    }
    "speed" -> SidePanel("Kecepatan putar", close) { items(listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)) { s -> Row1(null, if (s == 1f) "Normal" else "$s×".replace('.', ','), on = Now.speed == s, first = Now.speed == s) { Now.go(s); close() } } }
    "sleep" -> SidePanel("Timer tidur", close) {
        item { Row1(null, "Mati", on = Now.sleepAt == 0L, first = true) { Now.sleepAt = 0; close() } }
        items(listOf(15, 30, 45, 60, 90)) { m -> Row1(null, "$m menit") { Now.sleepAt = System.currentTimeMillis() + m * 60_000L; close() } }
        item { Row1(null, "Sampai video ini selesai", on = Now.sleepAt == -1L) { Now.sleepAt = -1; close() } }
    }
    "cc" -> SidePanel("Subtitle", close, if (Now.addresses?.captions.isNullOrEmpty()) "Video ini tidak menyediakan subtitle." else null) {
        item { Row1(null, "Mati", on = Now.caption == null, first = true) { Now.showCaption(null); close() } }
        items(Now.addresses?.captions.orEmpty()) { c -> Row1(null, c.name, on = Now.caption == c, key = c.key) { Now.showCaption(c); close() } }
    }
    "segments" -> SidePanel("Segmen", close, wide = 440.dp, dim = false) {
        val all = Now.page?.chapters.orEmpty(); val at = all.indexOfLast { it.start <= Now.at }.coerceAtLeast(0)
        itemsIndexed(all) { i, s -> Spot("seg$i", { Now.seek(s.start); close() }, Modifier.fillMaxWidth(), first = i == at || i == 0 && at > 6, zoom = 1f, rim = 0.dp, shape = RoundedCornerShape(16.dp)) { f ->
            Row(Modifier.fillMaxWidth().background(if (f) lit else Color.Transparent).padding(8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Box(Modifier.width(112.dp).aspectRatio(16f / 9).clip(RoundedCornerShape(10.dp)).background(water.glass)) { val b = Now.addresses?.board; if (b != null) Frame(b, s.start + 1, Modifier.fillMaxSize()) else AsyncImage(s.picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                Column(Modifier.weight(1f)) { Text(s.title, color = if (f) onLit else if (i == at) water.accent else water.text, style = Type.action, maxLines = 2, overflow = TextOverflow.Ellipsis); Text(clock(s.start), color = if (f) onLitSoft else water.soft, style = Type.small) }
            }
        } }
    }
    "about" -> SidePanel(clip.title, close, listOf(clip.channel, Now.page?.likes?.takeIf { it.isNotEmpty() }?.let { countWords(it) + " suka" }.orEmpty(), if (clip.views.isEmpty()) "" else countWords(clip.views) + " ditonton", Now.page?.date?.let(::dateWords).orEmpty()).filter { it.isNotEmpty() }.joinToString("  ·  "), 480.dp, false) { val t = Now.page?.description; if (t == null) item { Wait() } else reading(t.ifEmpty { "Tidak ada deskripsi." }) }
    "comments" -> CommentsPanel(Now.page?.comments.orEmpty(), clip.id, close)
    else -> SidePanel("Pengaturan video", close) {
        item { Row1(Icons.Rounded.HighQuality, "Kualitas", if (Now.height > 0) "${Now.height}p" else "Otomatis", first = true) { open("quality") } }
        item { Row1(Icons.Rounded.Speed, "Kecepatan putar", if (Now.speed == 1f) "Normal" else "${Now.speed}×") { open("speed") } }
        item { Row1(Icons.Rounded.ClosedCaption, "Subtitle", Now.caption?.name ?: "Mati") { open("cc") } }
        item { Row1(Icons.Rounded.Repeat, "Putar berulang", if (Now.loop) "Aktif" else "Mati", Now.loop) { Now.toggleLoop(); close() } }
        item { Row1(Icons.Rounded.Bedtime, "Timer tidur", when { Now.sleepAt == 0L -> "Mati"; Now.sleepAt < 0 -> "Sampai video selesai"; else -> "${(Now.sleepAt - System.currentTimeMillis()) / 60_000 + 1} menit lagi" }) { open("sleep") } }
        if (Now.onAir) item { Row1(Icons.Rounded.FastForward, "Ke siaran langsung", "Tertinggal ${clock(Now.behind)}") { Now.toLive(); close() } }
        else item { val d = Downloads.find(clip.id); if (d == null) Row1(Icons.Rounded.Download, "Unduh", "Kualitas ${Store.settings.downloadQuality}p") { Downloads.add(clip, Store.settings.downloadQuality); close() } else Row1(Icons.Rounded.DownloadDone, if (d.done) "Terunduh" else "Sedang diunduh") { close() } }
    }
} }

/** A video as a line of a panel. */
@Composable
private fun Small(c: Clip, first: Boolean, onClick: () -> Unit) = Spot("small:" + c.id, onClick, Modifier.fillMaxWidth(), first = first, zoom = 1f, rim = 0.dp, shape = RoundedCornerShape(16.dp), say = c.title) { f ->
    // not at the cost of what is playing
    if (f) LaunchedEffect(c.id) { delay(450); if (Now.offline || Now.buffered - Now.at > 8) com.vickvam.lumitube.Ready.look(c) }
    Row(Modifier.fillMaxWidth().background(if (f) lit else Color.Transparent).padding(8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Still(c, Modifier.width(140.dp), 11.dp)
        Column(Modifier.weight(1f)) { Text(c.title, color = if (f) onLit else water.text, style = Type.action, maxLines = 2, overflow = TextOverflow.Ellipsis); Text(about(c), Modifier.padding(top = 3.dp), if (f) onLitSoft else water.soft, style = Type.tiny, maxLines = 2, overflow = TextOverflow.Ellipsis) }
    }
}

/** The comments; OK opens the replies to one. */
@Composable
fun CommentsPanel(token: String, id: String, close: () -> Unit) {
    var all by remember { mutableStateOf<Comments?>(null) }
    var why by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val replies = remember { mutableStateMapOf<String, List<Comment>>() }
    val scope = rememberCoroutineScope()
    fun load(t: String) {
        if (busy) return
        busy = true; why = null
        scope.launch { runCatching { withContext(Dispatchers.IO) { Videos.comments(t, id) } }.onSuccess { r -> val old = all; all = Comments(r.count.ifEmpty { old?.count.orEmpty() }, (old?.list.orEmpty() + r.list).distinctBy { it.id }, r.more) }.onFailure { why = whyNot(it) }; busy = false }
    }
    LaunchedEffect(token) { load(token) }
    SidePanel("Komentar" + (all?.count?.takeIf { it.isNotEmpty() }?.let { "  ${countWords(it)}" } ?: ""), close, wide = 480.dp, dim = false) {
        val list = all?.list.orEmpty()
        list.forEachIndexed { i, c ->
            item(c.id) {
                if (i >= list.size - 4) LaunchedEffect(list.size) { all?.more?.let(::load) }
                Said(c, false, i == 0, replies[c.id] != null) { if (replies[c.id] != null) replies.remove(c.id) else c.replies?.second?.let { t -> scope.launch { runCatching { withContext(Dispatchers.IO) { Videos.comments(t, id) } }.onSuccess { replies[c.id] = it.list } } } }
            }
            replies[c.id]?.let { more -> items(more, key = { c.id + it.id }) { Said(it, true, false, false) {} } }
        }
        if (busy) item { Wait() }
        why?.let { item { Row1(null, "Coba lagi", it, first = list.isEmpty()) { load(all?.more ?: token) } } }
        if (!busy && why == null && all != null && list.isEmpty()) item { Row1(null, "Belum ada komentar", first = true) { close() } }
    }
}

@Composable
private fun Said(c: Comment, reply: Boolean, first: Boolean, open: Boolean, onClick: () -> Unit) = Spot("said:" + c.id, onClick, Modifier.padding(start = if (reply) 34.dp else 0.dp).fillMaxWidth(), first = first, zoom = 1f, rim = 0.dp, shape = RoundedCornerShape(16.dp)) { f ->
    Row(Modifier.fillMaxWidth().background(if (f) water.glass else Color.Transparent).padding(10.dp), Arrangement.spacedBy(12.dp)) {
        Avatar(c.avatar, if (reply) 26.dp else 34.dp, c.author.removePrefix("@"))
        Column(Modifier.weight(1f)) {
            Text(c.author + "  ·  " + ageWords(c.age.removeSuffix(" (edited)")) + if (c.pinned) "  ·  Disematkan" else "", color = if (c.creator) water.accent else water.soft, style = Type.tiny, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(c.text, Modifier.padding(top = 2.dp), water.text, style = Type.body, maxLines = if (f) 14 else 5, overflow = TextOverflow.Ellipsis)
            Text("${c.likes.ifEmpty { "0" }.let(::countWords)} suka" + (c.replies?.first?.let { r -> Regex("[\\d.,KM]+").find(r)?.value }?.let { "  ·  ${countWords(it)} balasan" + if (f) (if (open) ", OK untuk menutup" else ", OK untuk membuka") else "" } ?: ""), Modifier.padding(top = 4.dp), water.soft, style = Type.tiny)
        }
    }
}
