package com.vickvam.lumimusic.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import lumi.desk.hand
import lumi.desk.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vickvam.lumimusic.Downloads
import com.vickvam.lumimusic.Now
import com.vickvam.lumimusic.Party
import com.vickvam.lumimusic.Store
import com.vickvam.lumimusic.clock
import lumi.desk.BackHandler
import lumi.desk.LocalContext
import lumi.desk.combinedClickable
import lumi.desk.media.Loud
import lumi.desk.media.Picture
import lumi.desk.media.Player

/** What the large player shows beside the cover, and whether the words float in a window of their own */
object Stage { var side by mutableIntStateOf(0); var floating by mutableStateOf(false) }

/** The player, along the whole bottom of the window: what plays, its buttons and its time, and how loud it is. */
@Composable
fun PlayerBar(nav: Nav) {
    val s = Now.song ?: return
    val w = water
    var sheet by remember { mutableStateOf<String?>(null) }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp).clip(RoundedCornerShape(22.dp)).background(w.panel).background(w.glass)) {
        val roomy = maxWidth > 940.dp
        Row(Modifier.fillMaxWidth().height(86.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).combinedClickable(onClickLabel = "Buka pemutar", onLongClick = { sheet = "menu" }) { Now.expanded = !Now.expanded }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(s.cover, Modifier.size(60.dp), RoundedCornerShape(13.dp), 226)
                Column(Modifier.weight(1f, false).padding(horizontal = 12.dp)) {
                    Text(s.title, color = w.text, style = Type.head, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(Now.problem ?: if (Now.slow) "Mencari sumber lagu yang bisa diputar…" else s.by, color = if (Now.problem != null) alarm else w.soft, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val on = Store.isLiked(s.id)
                Tap(if (on) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (on) "Batal suka (L)" else "Suka (L)", if (on) w.accent else w.text, 22.dp) { Store.toggleLike(s) }
                Tap(Icons.Rounded.MoreVert, "Menu lagu", w.soft, 21.dp) { sheet = "menu" }
            }
            Column(Modifier.weight(if (roomy) 1.25f else 1.1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Tap(Icons.Rounded.Shuffle, if (Now.shuffled) "Acak aktif (S)" else "Acak (S)", if (Now.shuffled) w.accent else w.soft, 21.dp) { Now.shuffle() }
                    Tap(Icons.Rounded.SkipPrevious, "Sebelumnya (Ctrl+←)", size = 28.dp) { Now.back() }
                    Box(Modifier.padding(horizontal = 6.dp).size(42.dp).clip(CircleShape).background(w.flow).clickable { Now.toggle() }, Alignment.Center) { if (Now.loading) CircularProgressIndicator(Modifier.size(22.dp), Color.White, 2.5.dp) else Sym(if (Now.problem != null) Icons.Rounded.Refresh else if (Now.going) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (Now.going) "Jeda" else "Putar", 26.dp, Color.White) }
                    Tap(Icons.Rounded.SkipNext, "Berikutnya (Ctrl+→)", if (Now.upNext != null) w.text else w.line, 28.dp) { Now.forward() }
                    Tap(if (Now.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, when (Now.repeat) { Player.REPEAT_MODE_ONE -> "Ulangi satu lagu (R)"; Player.REPEAT_MODE_ALL -> "Ulangi semua (R)"; else -> "Ulangi (R)" }, if (Now.repeat != Player.REPEAT_MODE_OFF) w.accent else w.soft, 21.dp) { Now.turnRepeat() }
                }
                TimeLine()
            }
            Row(Modifier.weight(if (roomy) 1f else 0.7f), Arrangement.End, Alignment.CenterVertically) {
                Tap(Icons.Rounded.Lyrics, "Lirik (Y)", if (Now.expanded && Stage.side == 1) w.accent else w.text, 22.dp) { turn(1) }
                Tap(Icons.AutoMirrored.Rounded.QueueMusic, "Antrean", if (Now.expanded && Stage.side == 0) w.accent else w.text, 23.dp) { turn(0) }
                if (roomy) Tap(Icons.Rounded.PictureInPictureAlt, "Lirik mengambang (P)", if (Stage.floating) w.accent else w.text, 21.dp) { Stage.floating = !Stage.floating }
                Volume(roomy)
                Tap(if (Now.expanded) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowUp, if (Now.expanded) "Kecilkan pemutar (N)" else "Buka pemutar (N)") { Now.expanded = !Now.expanded }
                Tap(Icons.Rounded.Close, "Tutup pemutar", w.soft, 20.dp) { Now.close() }
            }
        }
    }
    Extra(sheet, nav) { sheet = it }
}
/** To that side of the large player, or back when it's there already. */
fun turn(i: Int) { if (Now.expanded && Stage.side == i) Now.expanded = false else { Stage.side = i; Now.expanded = true } }

@Composable
private fun Extra(sheet: String?, nav: Nav, set: (String?) -> Unit) {
    val s = Now.song ?: return
    when (sheet) {
        "menu" -> SongMenu(s, null, nav, true, { set(null) }) { if (it == "tone") { set(null); nav.go(Place.Tone) } else set(it) }
        "sleep" -> SleepSheet { set(null) }
        "speed" -> SpeedSheet { set(null) }
    }
}

/** What's heard is a wave, in the balanced mode. */
@Composable
private fun TimeLine() {
    val w = water
    var pick by remember { mutableStateOf<Float?>(null) }
    val force = Sea.force(Now.playing && !Store.fast)
    val path = remember { Path() }
    val long = Now.length.toFloat()
    Row(Modifier.fillMaxWidth().widthIn(max = 720.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(clock((pick ?: Now.at.toFloat()).toDouble()), Modifier.width(40.dp), w.soft, style = Type.tiny, textAlign = TextAlign.End)
        Canvas(Modifier.weight(1f).padding(horizontal = 10.dp).height(22.dp).semantics { contentDescription = "Garis waktu" }.hand().pointerInput(Unit) {
            awaitEachGesture {
                val d = awaitFirstDown()
                if (Now.length <= 0) return@awaitEachGesture
                d.consume()
                fun time(x: Float) = (x / size.width).coerceIn(0f, 1f) * Now.length.toFloat()
                pick = time(d.position.x)
                while (true) { val e = awaitPointerEvent().changes.first(); if (!e.pressed) break; pick = time(e.position.x); e.consume() }
                pick?.let { Now.seek(it.toDouble()) }; pick = null
            }
        }) {
            val y = size.height / 2
            val t = pick ?: Now.at.toFloat()
            val x = if (long > 0) (t / long).coerceIn(0f, 1f) * size.width else 0f
            drawLine(w.line, Offset(x, y), Offset(size.width, y), 4.dp.toPx(), StrokeCap.Round)
            val high = force.value
            if (high > 0.01f && x > 8) { wave(path, 0f, x, y, 3.2.dp.toPx() * high, 30.dp.toPx(), Sea.turn); drawPath(path, w.flow, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round)) } else drawLine(w.flow, Offset(0f, y), Offset(x, y), 4.dp.toPx(), StrokeCap.Round)
            drawCircle(Color(0xFFE9FBFF), (if (pick != null) 8 else 6).dp.toPx(), Offset(x, y)); drawCircle(Color(0xFF1F9BFF), (if (pick != null) 4 else 2.5f).toFloat().dp.toPx(), Offset(x, y))
        }
        Text(clock(Now.length), Modifier.width(40.dp), w.soft, style = Type.tiny)
    }
}

/** A vessel that's filled as high as it's loud. */
@Composable
private fun Volume(roomy: Boolean) = Row(Modifier.onPointerEvent(PointerEventType.Scroll) { Loud.set(Loud.level - it.changes.first().scrollDelta.y * 0.05f) }, verticalAlignment = Alignment.CenterVertically) {
    val now = if (Loud.off == 1) 0f else Loud.level
    val w = water
    Tap(if (now == 0f) Icons.AutoMirrored.Rounded.VolumeOff else if (now < 0.5f) Icons.AutoMirrored.Rounded.VolumeDown else Icons.AutoMirrored.Rounded.VolumeUp, "Bisukan (M)", w.text, 22.dp) { Loud.mute() }
    Canvas(Modifier.width(if (roomy) 96.dp else 60.dp).height(26.dp).semantics { contentDescription = "Volume" }.hand().pointerInput(Unit) {
        awaitEachGesture { val d = awaitFirstDown(); d.consume(); Loud.set(d.position.x / size.width); while (true) { val e = awaitPointerEvent().changes.first(); if (!e.pressed) break; Loud.set(e.position.x / size.width); e.consume() } }
    }) {
        val y = size.height / 2; val x = size.width * now
        drawLine(w.line, Offset(0f, y), Offset(size.width, y), 4.dp.toPx(), StrokeCap.Round)
        if (x > 1) drawLine(w.flow, Offset(0f, y), Offset(x, y), 4.dp.toPx(), StrokeCap.Round)
        drawCircle(Color(0xFFE9FBFF), 6.dp.toPx(), Offset(x, y))
    }
}

/** The large player: the cover or the video, with the water rising behind it as the song goes on, and beside it the queue, the words or what's like it. */
@Composable
fun NowPage(nav: Nav) {
    val s = Now.song ?: return
    val ctx = LocalContext.current
    var sheet by remember { mutableStateOf<String?>(null) }
    BackHandler { Now.expanded = false }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Tide(Modifier.matchParentSize())
        val both = maxWidth > 760.dp
        val room = maxHeight - 190.dp
        Row(Modifier.fillMaxSize().padding(horizontal = 26.dp)) {
            if (both) Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.Center, Alignment.CenterHorizontally) {
                if (!s.local) Segments(listOf("Lagu", if (Now.lookingForVideo) "Mencari…" else "Video"), if (Now.watching) 1 else 0, Modifier.padding(bottom = 14.dp)) { Now.watch(it == 1) }
                Box(Modifier.height(room.coerceIn(160.dp, 520.dp)).fillMaxWidth(), Alignment.Center) {
                    BoxWithConstraints(contentAlignment = Alignment.Center) {
                        val o = Now.official
                        if (o != null && Now.problem == null) { val wide = minOf(maxWidth, maxHeight * 16 / 9).coerceAtLeast(356.dp); com.vickvam.lumimusic.ui.OfficialView(o, Modifier.size(wide, wide * 9 / 16)) }
                        else if (Now.watching) { val r = Now.ratio.coerceIn(0.5f, 2.4f); val wide = minOf(maxWidth, maxHeight * r); Picture(Now.exo, Modifier.size(wide, wide / r).clip(RoundedCornerShape(18.dp)).background(Color.Black).clickable { Now.toggle() }) }
                        else Cover(s.cover, Modifier.size(minOf(maxWidth, maxHeight)), RoundedCornerShape(26.dp), 1080)
                    }
                }
                Text(s.title, Modifier.padding(top = 16.dp), water.text, style = Type.big, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                Text(s.by, Modifier.padding(top = 2.dp).clip(RoundedCornerShape(6.dp)).clickable(enabled = s.artists.any { it.id.isNotEmpty() }) { s.artists.first { it.id.isNotEmpty() }.let { nav.go(Place.Who(it.id, it.name)) } }.padding(horizontal = 6.dp), water.soft, style = Type.head, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (Now.official != null && Now.problem == null) Text(com.vickvam.lumimusic.Official.NOTE, Modifier.padding(top = 4.dp), water.soft, style = Type.small, maxLines = 2, textAlign = TextAlign.Center)
                Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    if (Now.official != null) Pill("Coba pemutar LumiMusic", Icons.Rounded.Refresh, tall = 34.dp) { Now.retry() }
                    if (Now.official != null || Now.problem != null && !s.local && Store.online) Pill("Buka di YouTube", tall = 34.dp) { Now.exo.pause(); com.vickvam.lumimusic.ui.openYouTube(ctx, s.id) }
                    if (!s.local) {
                        Pill("Simpan", Icons.AutoMirrored.Rounded.PlaylistAdd, tall = 34.dp) { nav.save(listOf(s)) }
                        val x = Downloads.find(s.id)
                        Pill(if (x?.done == true) "Terunduh" else if (x != null && x.problem == null) "${((Downloads.progress[s.id] ?: 0f) * 100).toInt()}%" else "Unduh", if (x?.done == true) Icons.Rounded.DownloadDone else Icons.Rounded.Download, tall = 34.dp) { if (x != null && x.problem == null) sheet = "menu" else nav.download(listOf(s)) }
                        Pill("Bagikan", Icons.Rounded.Share, tall = 34.dp) { share(ctx, "${s.title} – ${s.by}\nhttps://music.youtube.com/watch?v=${s.id}") }
                    }
                    Pill(if (Party.code != null) "Bersama ${Party.members.size + 1} orang" else "Dengar bersama", Icons.Rounded.Groups, Party.code != null, tall = 34.dp) { nav.go(Place.Party) }
                    Pill(if (Now.sleepAt != 0L) "Timer aktif" else "Timer", Icons.Rounded.Bedtime, tall = 34.dp) { sheet = "sleep" }
                    Pill("Tempo", Icons.Rounded.Speed, Now.speed != 1f || Now.pitch != 1f, tall = 34.dp) { sheet = "speed" }
                    Pill("Equalizer", Icons.Rounded.GraphicEq, tall = 34.dp) { nav.go(Place.Tone) }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight().padding(start = if (both) 26.dp else 0.dp, top = 6.dp)) {
                if (!both) Now.official?.takeIf { Now.problem == null }?.let { o -> com.vickvam.lumimusic.ui.OfficialView(o, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 10.dp).size(356.dp, 200.dp)) }
                Segments(listOf("Berikutnya", "Lirik", "Terkait"), Stage.side, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 10.dp)) { Stage.side = it }
                Box(Modifier.fillMaxSize()) { when (Stage.side) { 0 -> Upcoming(nav); 1 -> Sung(); else -> androidx.compose.runtime.CompositionLocalProvider(lumi.desk.LocalConfiguration provides lumi.desk.Screen((this@BoxWithConstraints.maxWidth.value / 2).toInt())) { Kin(nav) } } }
            }
        }
    }
    Extra(sheet, nav) { sheet = it }
}
