package com.vickvam.lumitube.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import lumi.desk.hand
import lumi.desk.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.ViewSidebar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import com.vickvam.lumitube.Downloads
import com.vickvam.lumitube.Now
import com.vickvam.lumitube.Party
import com.vickvam.lumitube.Store
import com.vickvam.lumitube.ageWords
import com.vickvam.lumitube.clock
import com.vickvam.lumitube.countWords
import com.vickvam.lumitube.dateWords
import com.vickvam.lumitube.yt.Channel
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.chapterNow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import lumi.desk.BackHandler
import lumi.desk.LocalContext
import lumi.desk.media.Loud
import lumi.desk.media.Picture
import java.awt.Point
import java.awt.Toolkit
import java.awt.image.BufferedImage
import kotlin.math.abs

/** How the large player stands in the window; the keyboard changes it too. */
object Stage {
    var full by mutableStateOf(false)
    /** The video alone, without the lists beside it */
    var wide by mutableStateOf(false)
    /** In a small window of its own, over everything */
    var floating by mutableStateOf(false)
    /** The Short you're at in that window instead */
    var reel by mutableStateOf(false)
    /** What a key just did, shown on the picture for a moment */
    var note by mutableStateOf<String?>(null); private set
    var noted by mutableLongStateOf(0L); private set
    fun say(s: String) { note = s; noted++ }
    fun quiet() { note = null }
    /** Seconds jumped with the keys, to show as rings on water */
    var leap by mutableIntStateOf(0); private set
    var leapt by mutableLongStateOf(0L); private set
    fun jump(by: Int) { if (!Now.open) return; val now = System.currentTimeMillis(); leap = if (leap * by > 0 && now - leapt < 700) leap + by else by; leapt = now; Now.seek(Now.at + by) }
    var side by mutableStateOf("next")
}

private val nothing by lazy { PointerIcon(Toolkit.getDefaultToolkit().createCustomCursor(BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), Point(0, 0), "tanpa")) }
private val Ice = Color(0xFF6BD6FF)

/** The watch page: the video with what's said about it on the left, and lists, words and comments on the right. */
@Composable
fun WatchPage(nav: Nav) {
    val c = Now.clip ?: return
    val page = Now.page
    val talk = remember(c.id, page?.chat) { page?.chat?.let(::LiveTalk) }
    LaunchedEffect(c.id) { Stage.side = if (Now.lineup != null) "list" else "next" }
    LaunchedEffect(talk, Now.onAir) { if (talk != null && Now.onAir) Stage.side = "talk" }
    BackHandler(!Stage.full) { Now.expanded = false }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val beside = maxWidth > 920.dp && !Stage.wide
        val right = if (maxWidth > 1500.dp) 440.dp else 380.dp
        val videoWide = if (beside) maxWidth - right - 30.dp else maxWidth
        // room for the title and the buttons below
        val videoTall = minOf(videoWide / Now.ratio.coerceIn(1f, 2.4f), maxHeight - if (Stage.wide) 96.dp else 168.dp)
        // what is left over below is shared out, so the video doesn't stick to the top
        val down = if (beside) ((maxHeight - videoTall - 168.dp) / 3).coerceIn(0.dp, 28.dp) else 0.dp
        Row(Modifier.fillMaxSize().padding(start = if (beside) 14.dp else 0.dp, top = down)) {
            Column(Modifier.width(videoWide).fillMaxHeight()) {
                Box(Modifier.fillMaxWidth().height(videoTall).clip(RoundedCornerShape(if (beside) 18.dp else 0.dp)).background(Color.Black)) { if (Stage.floating) Away() else Screen(nav) }
                Beneath(c, nav, !beside, talk)
            }
            if (beside) Box(Modifier.padding(start = 16.dp, bottom = 14.dp).width(right).fillMaxHeight()) { Side(c, nav, talk) }
        }
    }
}

@Composable
internal fun Away() = Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
    Text("Diputar di jendela kecil", color = Color.White, style = Type.head)
    Pill("Kembalikan ke sini", Icons.Rounded.OpenInFull, true, Modifier.padding(top = 12.dp)) { Stage.floating = false }
}

/** The picture with everything drawn over it. A click plays or halts, two make it fill the screen. */
@Composable
fun Screen(nav: Nav, small: Boolean = false) {
    Now.official?.let { o ->
        // never small, as YouTube's player needs room
        if (Now.problem != null) Box(Modifier.fillMaxSize().background(Color.Black)) { com.vickvam.lumitube.ui.OfficialFailed(o.id, Now.problem.orEmpty()) { Now.retry() } }
        else com.vickvam.lumitube.ui.OfficialView(o, Modifier.fillMaxSize(), full = Stage.full) { Stage.full = it }
        return
    }
    var shown by remember { mutableStateOf(true) }
    var moved by remember { mutableLongStateOf(0L) }
    var inside by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val bloom = remember { Animatable(1f) }
    var leaping by remember { mutableIntStateOf(0) }
    LaunchedEffect(moved, Now.playing, busy, menu) { if (Now.playing && !busy && menu == null) { delay(2600); shown = false } else shown = true }
    LaunchedEffect(Stage.noted) { if (Stage.note != null) { delay(1100); Stage.quiet() } }
    LaunchedEffect(Stage.leapt) { if (Stage.leapt > 0 && System.currentTimeMillis() - Stage.leapt < 300) { leaping = Stage.leap; launch { bloom.snapTo(0f); bloom.animateTo(1f, tween(450)) }; delay(650); leaping = 0 } }
    val see = shown && (inside || !Now.playing) || menu != null
    Box(Modifier.fillMaxSize().clipToBounds().background(Color.Black)
        .onPointerEvent(PointerEventType.Move) { moved++; shown = true; inside = true }.onPointerEvent(PointerEventType.Enter) { inside = true }.onPointerEvent(PointerEventType.Exit) { inside = false }
        .onPointerEvent(PointerEventType.Scroll) { if (Stage.full || small) { Loud.set(Loud.level - it.changes.first().scrollDelta.y * 0.05f); Stage.say("Volume ${(Loud.level * 100).toInt()}%") } }
        .then(if (!see && Stage.full) Modifier.pointerHoverIcon(nothing) else Modifier)
        .semantics { contentDescription = "Player video" }
        .then(if (small) Modifier else Modifier.pointerInput(Unit) { detectTapGestures(onDoubleTap = { Stage.full = !Stage.full }, onTap = { Now.toggle() }) }), Alignment.Center) {
        Picture(Now.exo, Modifier.shaped { Now.ratio })
        if (!Now.drawn) Now.clip?.let { c ->
            val still = Now.still
            Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) {
                if (still != null) androidx.compose.foundation.Image(still, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                else if (Now.offline && Now.height == 0) Thumb(c.id, Modifier.fillMaxSize())
                else if (!Now.midway && !c.live && !Now.onAir) FirstPicture(c.id, Modifier.fillMaxSize())
            }
        }
        Captions(Modifier.align(Alignment.BottomCenter).padding(bottom = if (see) 84.dp else 26.dp))
        if (leaping != 0) Skip(leaping, bloom.value, Modifier.align(if (leaping > 0) Alignment.CenterEnd else Alignment.CenterStart))
        if (Now.loading && Now.problem == null) Late { CircularProgressIndicator(Modifier.size(54.dp), Ice, 3.dp) }
        AnimatedVisibility(see && Now.problem == null && !small, Modifier.fillMaxSize(), fadeIn(tween(if (Store.fast) 0 else 160)), fadeOut(tween(if (Store.fast) 0 else 260))) { Controls(nav, { busy = it; moved++ }) { menu = it } }
        val said = Stage.note ?: Party.note ?: if (Now.eased) "Kualitas diturunkan ke ${Now.height}p supaya lancar" else null
        var last by remember { mutableStateOf("") }; var tell by remember { mutableStateOf(false) }
        LaunchedEffect(said, Stage.noted) { if (said != null) { last = said; tell = true; delay(if (Stage.note != null) 1100 else 3200); tell = false; Party.note = null } else tell = false }
        AnimatedVisibility(tell, Modifier.align(Alignment.TopCenter), fadeIn(tween(90)), fadeOut(tween(200))) { Text(last, Modifier.padding(top = 18.dp, start = 40.dp, end = 40.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xCC041A45)).padding(horizontal = 16.dp, vertical = 8.dp), Color.White, style = Type.action, textAlign = TextAlign.Center) }
        Now.problem?.let { why ->
            Column(Modifier.fillMaxSize().background(Color(0xD9020C24)).padding(16.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                Text(why, color = Color.White, style = Type.head, textAlign = TextAlign.Center)
                Pill("Coba lagi", Icons.Rounded.Replay, true, Modifier.padding(top = 12.dp)) { Now.retry() }
            }
        }
        if (!Store.online && !Now.offline) Late(1200) { Text("Offline", Modifier.align(Alignment.TopStart).padding(14.dp).clip(CircleShape).background(Color(0xD926364F)).padding(horizontal = 10.dp, vertical = 4.dp), Color.White, style = Type.tiny) }
    }
    menu?.let { PlayerMenu(it, { menu = null }, { m -> menu = m }, nav.download) }
}

@Composable
private fun Controls(nav: Nav, busy: (Boolean) -> Unit, menu: (String) -> Unit) = Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x66020C24), 0.25f to Color.Transparent, 0.6f to Color.Transparent, 1f to Color(0xD9020C24)))) {
    val white = Color.White
    if (Stage.full) Text(Now.clip?.title.orEmpty(), Modifier.align(Alignment.TopStart).padding(horizontal = 24.dp, vertical = 18.dp), white, style = Type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = if (Stage.full) 18.dp else 8.dp, vertical = 4.dp)) {
        Seek(busy)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Tap(Icons.Rounded.SkipPrevious, "Sebelumnya (Shift+P)", white, 26.dp) { Now.previous() }
            Tap(if (Now.ended) Icons.Rounded.Replay else if (Now.busy) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Putar atau jeda (K)", white, 32.dp) { Now.toggle() }
            Tap(Icons.Rounded.SkipNext, "Berikutnya (Shift+N)", if (Now.upNext != null) white else Color(0x66FFFFFF), 26.dp) { Now.next() }
            Volume(white, busy)
            val chapter = chapterNow(Now.page?.chapters.orEmpty(), Now.at)?.title
            if (Now.onAir) {
                val edge = Now.behind < 25
                Row(Modifier.padding(start = 8.dp).clip(CircleShape).clickable(enabled = !edge) { Now.toLive() }.background(if (edge) LIVE else Color(0x59FFFFFF)).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(7.dp).clip(CircleShape).background(white)); Text(if (edge) "LIVE" else "Ke siaran langsung  −${clock(Now.behind)}", Modifier.padding(start = 6.dp), white, style = Type.tiny) }
                Box(Modifier.weight(1f))
            } else Text("${clock(Now.at)} / ${clock(Now.length)}" + (chapter?.let { "   ·   $it" } ?: ""), Modifier.padding(start = 16.dp).weight(1f), white, style = Type.action, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (Now.offline) Text("Offline", Modifier.padding(end = 6.dp).clip(CircleShape).background(Color(0x5916B8F3)).padding(horizontal = 9.dp, vertical = 3.dp), white, style = Type.tiny)
            Tap(Icons.Rounded.ClosedCaption, "Subtitle (C)", if (Now.caption != null) Ice else white) { menu("cc") }
            Tap(Icons.Rounded.Settings, "Pengaturan player", white) { menu("main") }
            Tap(Icons.Rounded.PictureInPictureAlt, "Jendela kecil (P)", white) { Stage.full = false; Stage.floating = true }
            if (!Stage.full) Tap(Icons.Rounded.ViewSidebar, if (Stage.wide) "Tampilkan daftar (T)" else "Mode lebar (T)", if (Stage.wide) Ice else white) { Stage.wide = !Stage.wide }
            Tap(if (Stage.full) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, "Layar penuh (F)", white, 28.dp) { Stage.full = !Stage.full }
        }
    }
}

/** A vessel that's filled as high as it's loud. */
@Composable
fun Volume(ink: Color, busy: (Boolean) -> Unit = {}) = Row(Modifier.onPointerEvent(PointerEventType.Scroll) { Loud.set(Loud.level - it.changes.first().scrollDelta.y * 0.05f) }, verticalAlignment = Alignment.CenterVertically) {
    val now = if (Loud.off == 1) 0f else Loud.level
    Tap(if (now == 0f) Icons.AutoMirrored.Rounded.VolumeOff else if (now < 0.5f) Icons.AutoMirrored.Rounded.VolumeDown else Icons.AutoMirrored.Rounded.VolumeUp, "Bisukan (M)", ink) { Loud.mute() }
    val w = water
    Canvas(Modifier.width(84.dp).height(26.dp).semantics { contentDescription = "Volume" }.hand().pointerInput(Unit) {
        awaitEachGesture { val d = awaitFirstDown(); d.consume(); busy(true); Loud.set(d.position.x / size.width); while (true) { val e = awaitPointerEvent().changes.first(); if (!e.pressed) break; Loud.set(e.position.x / size.width); e.consume() }; busy(false) }
    }) {
        val y = size.height / 2; val x = size.width * now
        drawLine(ink.copy(alpha = 0.3f), Offset(0f, y), Offset(size.width, y), 4.dp.toPx(), StrokeCap.Round)
        if (x > 1) drawLine(w.flow, Offset(0f, y), Offset(x, y), 4.dp.toPx(), StrokeCap.Round)
        drawCircle(Color(0xFFE9FBFF), 6.dp.toPx(), Offset(x, y))
    }
}

/** The time line: what's played moves like a wave. The mouse over it shows the moment it points at. */
@Composable
private fun Seek(busy: (Boolean) -> Unit) {
    val w = water
    var pick by remember { mutableStateOf<Double?>(null) }
    var point by remember { mutableStateOf<Double?>(null) }
    val force = Sea.force(Now.playing && !Store.fast)
    val path = remember { Path() }
    val tell by rememberUpdatedState(busy)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        val total = maxWidth
        (pick ?: point)?.takeIf { Now.length > 0 }?.let { t ->
            val x = (total * (t / Now.length).toFloat() - 80.dp).coerceIn(0.dp, (total - 160.dp).coerceAtLeast(0.dp))
            Column(Modifier.offset(x = x, y = (-4).dp).width(160.dp).layout { m, c -> val p = m.measure(c.copy(minHeight = 0, maxHeight = Constraints.Infinity)); layout(p.width, 0) { p.place(0, -p.height) } }, horizontalAlignment = Alignment.CenterHorizontally) {
                Preview(t)
                chapterNow(Now.page?.chapters.orEmpty(), t)?.let { Text(it.title, color = Color.White, style = Type.tiny, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                Text(clock(t), color = Color.White, style = Type.action)
            }
        }
        Canvas(Modifier.fillMaxWidth().height(24.dp).semantics { contentDescription = "Garis waktu" }.hand()
            .onPointerEvent(PointerEventType.Move) { point = (it.changes.first().position.x / size.width).coerceIn(0f, 1f) * Now.length }.onPointerEvent(PointerEventType.Exit) { point = null }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val d = awaitFirstDown()
                    d.consume()
                    if (Now.length <= 0) return@awaitEachGesture
                    fun time(x: Float) = (x / size.width).coerceIn(0f, 1f) * Now.length
                    pick = time(d.position.x); tell(true)
                    while (true) { val e = awaitPointerEvent().changes.first(); if (!e.pressed) break; pick = time(e.position.x); e.consume() }
                    pick?.let(Now::seek); pick = null; tell(false)
                }
            }) {
            val y = size.height / 2
            val t = pick ?: Now.at
            val x = if (Now.length > 0) (t / Now.length).toFloat().coerceIn(0f, 1f) * size.width else 0f
            val s = (if (point != null || pick != null) 5 else 3.5f).toFloat().dp.toPx()
            drawLine(Color(0x59FFFFFF), Offset(x, y), Offset(size.width, y), s)
            if (Now.length > 0 && Now.buffered > t) drawLine(Color(0x73FFFFFF), Offset(x, y), Offset((Now.buffered / Now.length).toFloat().coerceIn(0f, 1f) * size.width, y), s)
            val high = force.value
            if (high > 0.01f && x > 8) { wave(path, 0f, x, y, 3.6.dp.toPx() * high, 40.dp.toPx(), Sea.turn); drawPath(path, w.flow, style = Stroke(s, cap = StrokeCap.Round)) } else if (Store.fast) drawLine(Color(0xFF1FA8FF), Offset(0f, y), Offset(x, y), s) else drawLine(w.flow, Offset(0f, y), Offset(x, y), s, StrokeCap.Round)
            if (Now.length > 0) for (c in Now.page?.chapters.orEmpty().drop(1)) if (high <= 0.01f || c.start > t) drawRect(Color(0xFF041A45), Offset((c.start / Now.length).toFloat() * size.width - 1.dp.toPx(), y - s), Size(2.dp.toPx(), s * 2))
            if (point != null || pick != null) { drawCircle(Color(0xFFE9FBFF), 7.dp.toPx(), Offset(x, y)); drawCircle(Color(0xFF1F9BFF), 3.5.dp.toPx(), Offset(x, y)) }
        }
    }
}

/** What stands under the video: its name, whose it is, and what can be done with it. */
@Composable
private fun Beneath(c: Clip, nav: Nav, alone: Boolean, talk: LiveTalk?) {
    val page = Now.page
    val ctx = LocalContext.current
    val inner = @Composable {
        if (Now.official != null) com.vickvam.lumitube.ui.OfficialBar(null)
        Column(Modifier.fillMaxWidth().padding(horizontal = if (alone) 20.dp else 6.dp, vertical = 12.dp)) {
            Linked(c.title.ifEmpty { "Memuat…" }, remember(c.title) { com.vickvam.lumitube.yt.tags(c.title) }, nav, style = Type.title, lines = 2)
            Row(Modifier.padding(top = 10.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(enabled = c.channelId.isNotEmpty()) { nav.go(Place.Of(c.channelId)) }, verticalAlignment = Alignment.CenterVertically) {
                    ChannelFace(c.avatar, 42.dp, c.channel, c.channelId)
                    Column(Modifier.padding(horizontal = 12.dp)) {
                        Text(c.channel, color = water.text, style = Type.head, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOf(page?.subscribers?.takeIf { it.isNotEmpty() }?.let { countWords(it) + " subscriber" }.orEmpty(), if (c.views.isEmpty()) "" else countWords(c.views) + (if (Now.onAir) " menonton" else " ditonton"), page?.date?.let(::dateWords) ?: ageWords(c.age)).filter { it.isNotEmpty() }.joinToString("  ·  "), color = water.soft, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (c.channelId.isNotEmpty()) Pill(if (Store.follows(c.channelId)) "Diikuti" else "Ikuti", strong = !Store.follows(c.channelId)) { Store.toggleFollow(Channel(c.channelId, c.channel, c.avatar)) }
            }
            Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                Pill(page?.likes?.takeIf { it.isNotEmpty() }?.let(::countWords) ?: "Suka", Icons.Rounded.ThumbUp, Store.isLiked(c.id)) { Store.toggleLike(c) }
                val d = Downloads.find(c.id)
                if (d?.live == true && !d.done) Pill("Merekam ${clock(Downloads.recorded[c.id] ?: 0.0)}", Icons.Rounded.Download, true) { nav.go(Place.List("downloads")) }
                else Pill(if (d == null) "Unduh" else if (d.done) "Terunduh" else "${((Downloads.progress[c.id] ?: 0f) * 100).toInt()}%", if (d?.done == true) Icons.Rounded.DownloadDone else Icons.Rounded.Download, d?.done == true) { if (d == null) nav.download(c.copy(live = Now.onAir)) else nav.menu(c) }
                Pill("Simpan", Icons.AutoMirrored.Rounded.PlaylistAdd, Store.kept(c.id)) { nav.save(c) }
                Pill("Bagikan", Icons.Rounded.Share) { share(ctx, c) }
                Pill(if (Party.code == null) "Nonton bersama" else "Ruang ${Party.members.size + 1} orang", Icons.Rounded.Groups, Party.code != null) { if (Party.code == null) nav.go(Place.Party) else { Stage.side = "party"; Stage.wide = false } }
            }
        }
    }
    if (!alone) inner()
    else Column(Modifier.fillMaxSize()) { inner(); if (!Stage.wide) Box(Modifier.padding(horizontal = 14.dp).fillMaxSize()) { Side(c, nav, talk) } }
}

/** The right side: one thing at a time, and the video always in sight. */
@Composable
private fun Side(c: Clip, nav: Nav, talk: LiveTalk?) {
    val page = Now.page
    val list = Now.lineup
    var count by remember(c.id) { mutableStateOf("") }
    val tabs = listOfNotNull(if (list != null) "list" to "Playlist" else null, if (talk != null) "talk" to "Obrolan" else null, if (Party.code != null) "party" to "Ruang" else null, "next" to "Berikutnya", "about" to "Deskripsi", if (page?.comments != null) "comments" to ("Komentar" + if (count.isEmpty()) "" else " ${countWords(count)}") else null)
    val on = tabs.indexOfFirst { it.first == Stage.side }.coerceAtLeast(0)
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.horizontalScroll(rememberScrollState())) { Segments(tabs.map { it.second }, on) { Stage.side = tabs[it].first } }
        Box(Modifier.padding(top = 10.dp).fillMaxSize()) {
            when (tabs[on].first) {
                "list" -> list?.let { l -> Column { Text("${l.name}  ·  ${l.place(c.id) + 1}/${l.clips.size}", Modifier.padding(start = 14.dp, bottom = 2.dp), water.text, style = Type.head, maxLines = 1, overflow = TextOverflow.Ellipsis); ListPanel(l, c, nav) } }
                "talk" -> talk?.let { TalkPanel(it) }
                "party" -> Chat(Modifier.fillMaxSize().padding(horizontal = 6.dp))
                "about" -> Said(c, nav)
                "comments" -> CommentList(page?.comments.orEmpty(), c.id, nav) { count = it }
                else -> Next(nav)
            }
        }
    }
}

@Composable
private fun Next(nav: Nav) {
    val page = Now.page
    LazyColumn(Modifier.fillMaxSize(), rememberLazyListState()) {
        if (Now.lineup == null && Now.queue.isNotEmpty()) {
            item { Text("Antrean Anda", Modifier.padding(start = 14.dp, top = 4.dp, bottom = 4.dp), water.text, style = Type.head) }
            items(Now.queue.take(8), key = { "q" + it.id }) { q -> SmallCard(q, nav.menu) { Now.play(q) } }
            item { Text("Terkait", Modifier.padding(start = 14.dp, top = 12.dp, bottom = 4.dp), water.text, style = Type.head) }
        }
        if (page == null) item { if (Now.pageProblem != null) { if (!Now.offline) Empty("Detail belum dimuat", Now.pageProblem.orEmpty(), "Coba lagi") { Now.loadPage() } } else Wait() }
        else items(page.related.filter { !it.isShort && !Store.isHidden(it) }, key = { it.id }, contentType = { "clip" }) { r -> SmallCard(r, nav.menu) { Now.play(r) } }
    }
}

/** The small player, along the bottom of the window. */
@Composable
fun MiniBar(nav: Nav, modifier: Modifier) {
    val c = Now.clip ?: return
    val w = water
    Column(modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp).clip(RoundedCornerShape(18.dp)).background(if (w.dark) Color(0xFF12397F) else Color(0xFFD0EBFF)).clickable(onClickLabel = "Buka pemutar") { Now.expanded = true; Stage.floating = false }) {
        Row(Modifier.fillMaxWidth().height(72.dp).padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.semantics { contentDescription = "Buka pemutar" }.padding(5.dp).height(62.dp).aspectRatio(16f / 9).clip(RoundedCornerShape(13.dp)).background(Color.Black), Alignment.Center) { if (Stage.floating || Now.official != null) Thumb(c.id, Modifier.fillMaxSize()) else { if (!Now.drawn) Thumb(c.id, Modifier.fillMaxSize()); Picture(Now.exo, Modifier.shaped { Now.ratio }) }; if (Now.loading) Late { CircularProgressIndicator(Modifier.size(24.dp), Ice, 2.dp) } }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text(c.title.ifEmpty { "Memuat…" }, color = w.text, style = Type.head, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(Now.problem ?: c.channel, color = w.soft, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Text("${clock(Now.at)} / ${clock(Now.length)}", Modifier.padding(horizontal = 10.dp), w.soft, style = Type.small)
            Tap(Icons.Rounded.SkipPrevious, "Sebelumnya", w.text) { Now.previous() }
            Tap(if (Now.problem != null) Icons.Rounded.Replay else if (Now.busy) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Putar atau jeda", w.text, 30.dp) { if (Now.official != null && !Now.expanded) { Now.expanded = true; Now.exo.play() } else if (Now.problem != null) Now.retry() else Now.toggle() }
            Tap(Icons.Rounded.SkipNext, "Berikutnya", if (Now.upNext != null) w.text else w.line) { Now.next() }
            Volume(w.text)
            Tap(Icons.Rounded.Close, "Tutup player", w.text) { Stage.floating = false; Now.close() }
        }
        Canvas(Modifier.fillMaxWidth().height(3.dp)) { drawRect(w.line); if (Now.length > 0) drawRect(w.flow, size = size.copy(width = size.width * (Now.at / Now.length).toFloat().coerceIn(0f, 1f))) }
    }
}
