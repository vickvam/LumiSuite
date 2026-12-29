package com.vickvam.lumitube.ui

import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import com.vickvam.lumitube.yt.ClipSet
import android.view.TextureView
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil3.compose.AsyncImage
import com.vickvam.lumitube.Downloads
import com.vickvam.lumitube.Frames
import com.vickvam.lumitube.Now
import com.vickvam.lumitube.OnAir
import com.vickvam.lumitube.Previews
import com.vickvam.lumitube.Store
import com.vickvam.lumitube.about
import com.vickvam.lumitube.clock
import com.vickvam.lumitube.countWords
import com.vickvam.lumitube.yt.Chapter
import com.vickvam.lumitube.yt.Clip
import kotlinx.coroutines.delay

val LIVE = Color(0xFFFF4D6D)
private val SHADE = Color(0xCC02102E)

/** A still that tries the sharp one first; not every video has it. */
@Composable
fun Thumb(id: String, modifier: Modifier, short: Boolean = false, alpha: Float = 1f) {
    val names = if (short) (if (Store.fast) listOf("mqdefault") else listOf("oardefault", "hqdefault")) else if (Store.fast) listOf("mqdefault") else listOf("hq720", "hqdefault")
    var n by remember(id, names) { mutableStateOf(0) }
    AsyncImage("https://i.ytimg.com/vi/$id/${names[n]}.jpg", null, modifier, contentScale = ContentScale.Crop, alpha = alpha, onError = { if (n < names.lastIndex) n++ })
}

/** The very first picture of a video in its own shape: when the video starts over it, nothing jumps. */
@Composable
fun FirstPicture(id: String, modifier: Modifier) {
    var n by remember(id) { mutableStateOf(0) }
    if (n < 2) AsyncImage("https://i.ytimg.com/vi/$id/${if (n == 0) "frame0" else "oar2"}.jpg", null, modifier, contentScale = ContentScale.Fit, onError = { n++ })
}

/** Takes the largest place with this shape. */
fun Modifier.shaped(ratio: () -> Float) = layout { m, c ->
    val r = ratio()
    val (w, h) = if (c.maxWidth / r <= c.maxHeight) c.maxWidth to (c.maxWidth / r).toInt() else (c.maxHeight * r).toInt() to c.maxHeight
    val p = m.measure(Constraints.fixed(w.coerceAtLeast(1), h.coerceAtLeast(1)))
    layout(c.maxWidth, c.maxHeight) { p.place((c.maxWidth - w) / 2, (c.maxHeight - h) / 2) }
}

/** Only shown when something takes longer. */
@Composable
fun Late(ms: Long = 450, content: @Composable () -> Unit) { var on by remember { mutableStateOf(false) }; LaunchedEffect(Unit) { delay(ms); on = true }; if (on) content() }

@Composable
private fun Tag(text: String, color: Color = SHADE, content: @Composable () -> Unit = {}) = Row(Modifier.clip(RoundedCornerShape(6.dp)).background(color).padding(horizontal = 6.dp, vertical = 2.dp), Arrangement.spacedBy(3.dp), Alignment.CenterVertically) { content(); Text(text, color = Color.White, style = Type.tiny, maxLines = 1) }

/** The small player of the lists, over the still of the video it plays. */
@Composable
fun PreviewOf(id: String) {
    if (Previews.id != id) return
    val exo = Previews.player ?: return
    Box(Modifier.fillMaxSize().clipToBounds()) {
        AndroidView({ TextureView(it).apply { isOpaque = false }.also(Previews::show) }, Modifier.layout { m, c ->
            // fills the frame, whatever the shape of the picture
            val r = Previews.ratio
            val (w, h) = if (c.maxWidth / r >= c.maxHeight) c.maxWidth to (c.maxWidth / r).toInt() else (c.maxHeight * r).toInt() to c.maxHeight
            val p = m.measure(Constraints.fixed(w.coerceAtLeast(1), h.coerceAtLeast(1)))
            layout(c.maxWidth, c.maxHeight) { p.place((c.maxWidth - w) / 2, (c.maxHeight - h) / 2) }
        }, onRelease = { exo.clearVideoTextureView(it) })
        if (!Previews.drawn) Thumb(id, Modifier.fillMaxSize(), Previews.ratio < 0.8f)
        else if (!com.vickvam.lumitube.BuildConfig.TV) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).clip(CircleShape).background(SHADE).clickable { Previews.toggleSound() }.padding(7.dp)) { Sym(if (Previews.sound) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff, "Suara pratinjau", 18.dp, Color.White) }
    }
}

/** The still of a video with its length, what's special about it and how far you watched it. */
@Composable
fun Still(c: Clip, modifier: Modifier, corner: Dp = 14.dp, preview: Boolean = false) = Box(modifier.aspectRatio(16f / 9).clip(RoundedCornerShape(corner)).background(water.glass)) {
    val d = Downloads.find(c.id)
    if (d?.done == true && d.art().exists()) AsyncImage(d.art(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Thumb(c.id, Modifier.fillMaxSize())
    if (preview) PreviewOf(c.id)
    if (c.members) Box(Modifier.align(Alignment.TopStart).padding(7.dp)) { Tag("Khusus pelanggan", Color(0xE61B7F4B)) { Sym(Icons.Rounded.Star, null, 12.dp, Color.White) } }
    Row(Modifier.align(Alignment.BottomEnd).padding(7.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
        if (d?.done == true) Box(Modifier.clip(CircleShape).background(SHADE).padding(3.dp)) { Sym(Icons.Rounded.DownloadDone, "Terunduh", 13.dp, Color(0xFF7FE0FF)) }
        if (c.live) Tag("LIVE", LIVE) { Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White)) }
        else if (c.length > 0) Tag(clock(c.length))
    }
    val seen = Store.seen(c.id)
    val length = if (c.length > 0) c.length else seen?.length ?: 0.0
    val part = if (length > 0) (maxOf(seen?.stopped ?: 0.0, c.stopped) / length).toFloat() else 0f
    if (part > 0.02f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x66FFFFFF))) { Box(Modifier.fillMaxWidth(part.coerceAtMost(1f)).height(4.dp).background(water.flow)) }
}

/** A video as a wide card, like on the home page. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BigCard(c: Clip, onMenu: (Clip) -> Unit, onChannel: ((String) -> Unit)? = null, onClick: () -> Unit) = Column(Modifier.fillMaxWidth().combinedClickable(onLongClick = { onMenu(c) }, onClick = onClick).padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 12.dp)) {
    Still(c, Modifier.fillMaxWidth(), 18.dp, true)
    Row(Modifier.padding(top = 10.dp)) {
        Box(Modifier.clickable(enabled = onChannel != null && c.channelId.isNotEmpty()) { val on = OnAir.of(c.channelId); if (on != null && on != c.id) Now.play(Clip(on, channel = c.channel, channelId = c.channelId, avatar = c.avatar, live = true)) else onChannel?.invoke(c.channelId) }) { ChannelFace(c.avatar, 38.dp, c.channel, c.channelId) }
        Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
            Text(c.title, color = water.text, style = Type.head, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(about(c), Modifier.padding(top = 3.dp), water.soft, style = Type.small, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Sym(Icons.Rounded.MoreVert, "Menu", 20.dp, water.soft, Modifier.clip(CircleShape).clickable { onMenu(c) }.padding(1.dp))
    }
    if (c.segments.size > 1) Segments(c)
}

/** "13 segmen": closed a few stills, opened the whole list to start from. */
@Composable
private fun Segments(c: Clip) {
    var open by remember(c.id) { mutableStateOf(false) }
    Column(Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(water.glass)) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Text("${c.segments.size} segmen", Modifier.weight(1f), water.text, style = Type.action, maxLines = 1)
            if (!open) c.segments.take(4).forEach { s -> AsyncImage(s.picture, null, Modifier.width(48.dp).aspectRatio(16f / 9).clip(RoundedCornerShape(6.dp)).background(water.line), contentScale = ContentScale.Crop) }
            Sym(if (open) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, if (open) "Tutup segmen" else "Buka segmen", 24.dp)
        }
        if (open) c.segments.forEach { s ->
            Row(Modifier.fillMaxWidth().clickable { Now.play(c, from = s.start) }.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(s.picture, null, Modifier.width(92.dp).aspectRatio(16f / 9).clip(RoundedCornerShape(9.dp)).background(water.line), contentScale = ContentScale.Crop)
                Column(Modifier.padding(start = 12.dp)) { Text(s.title, color = water.text, style = Type.action, maxLines = 2, overflow = TextOverflow.Ellipsis); Text(clock(s.start), color = water.accent, style = Type.small) }
            }
        }
    }
}

/** The segments beside each other over a time line, as under a video. */
@Composable
fun SegmentRow(all: List<Chapter>, now: Double, id: String? = null, pick: (Chapter) -> Unit) {
    val on = all.indexOfLast { it.start <= now }
    // sometimes YouTube gives the same picture for all of them
    val board = Now.addresses?.board?.takeIf { Now.page?.chapters === all && all.mapNotNull { c -> c.picture?.substringBefore('?') }.distinct().size < 2 }
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp)) {
        itemsIndexed(all) { i, s ->
            Column(Modifier.width(172.dp).clickable { pick(s) }) {
                Modifier.padding(end = 10.dp).fillMaxWidth().aspectRatio(16f / 9).clip(RoundedCornerShape(12.dp)).background(water.glass).let { m -> Box(m) {
                    if (board != null) Frame(board, s.start + 1, Modifier.fillMaxSize()) else AsyncImage(s.picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    // the sharp one from the video itself, once it's there
                    if (id != null) { LaunchedEffect(id, s.start) { delay(300); Frames.want(id, s.start) }; Frames.ready[Frames.key(id, s.start)]?.let { AsyncImage(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
                } }
                Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(clock(s.start), Modifier.clip(RoundedCornerShape(6.dp)).then(if (i == on) Modifier.background(water.flow) else Modifier.background(water.glass)).padding(horizontal = 7.dp, vertical = 2.dp), if (i == on) Color.White else water.text, style = Type.tiny)
                    Box(Modifier.weight(1f).height(1.dp).background(water.line))
                }
                Text(s.title, Modifier.padding(end = 12.dp), water.text, style = if (i == on) Type.action else Type.small, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A Short, upright with its title on it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ShortCard(c: Clip, modifier: Modifier, corner: Dp = 14.dp, onMenu: ((Clip) -> Unit)? = null, onClick: () -> Unit) = Box(modifier.aspectRatio(9f / 15).clip(RoundedCornerShape(corner)).background(water.glass).combinedClickable(onLongClick = { onMenu?.invoke(c) }, onClick = onClick)) {
    Thumb(c.id, Modifier.fillMaxSize(), true)
    PreviewOf(c.id)
    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xD902102E)))).padding(start = 10.dp, end = 10.dp, top = 34.dp, bottom = 9.dp)) {
        if (c.title.isNotEmpty()) Text(c.title, color = Color.White, style = Type.action, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (c.views.isNotEmpty()) Text(countWords(c.views) + " ditonton", color = Color(0xFFD3E8FA), style = Type.tiny)
    }
    if (onMenu != null) Sym(Icons.Rounded.MoreVert, "Menu", 32.dp, Color.White, Modifier.align(if (Previews.id == c.id) Alignment.TopStart else Alignment.TopEnd).clip(CircleShape).clickable { onMenu(c) }.padding(7.dp))
}

@Composable
private fun ShortsHead(title: String = "Shorts") = Row(Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) { Sym(Icons.Rounded.WaterDrop, null, 22.dp, water.accent); Text(title, Modifier.padding(start = 7.dp), water.text, style = Type.title) }

/** Four Shorts in a square, between the videos of the home page. */
@Composable
fun ShortsGrid(four: List<Clip>, onMenu: (Clip) -> Unit, open: (List<Clip>, Int) -> Unit) = Column(Modifier.padding(bottom = 14.dp)) {
    ShortsHead()
    four.chunked(2).forEachIndexed { r, two ->
        Row(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp)) { two.forEachIndexed { i, c -> ShortCard(c, Modifier.weight(1f), 16.dp, onMenu) { open(four, r * 2 + i) } }; if (two.size == 1) Box(Modifier.weight(1f)) }
    }
}

@Composable
fun ShortsRow(all: List<Clip>, open: (List<Clip>, Int) -> Unit, title: String = "Shorts", head: Boolean = true) = Column(Modifier.padding(bottom = 12.dp)) {
    if (head) ShortsHead(title)
    LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) { itemsIndexed(all, key = { _, c -> c.id }) { i, c -> ShortCard(c, Modifier.width(150.dp)) { open(all, i) } } }
}

/** What can be done with a whole list. */
@Composable
fun ListTools(clips: List<Clip>, name: String, onPick: (() -> Unit)? = null) {
    var asking by remember { mutableStateOf(false) }
    var stopping by remember { mutableStateOf(false) }
    val waiting = clips.count { c -> Downloads.find(c.id)?.done == false }
    val done = clips.count { c -> Downloads.find(c.id)?.done == true }
    val can = clips.count { !it.members && !it.live }
    Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            Pill("Putar semua", Icons.Rounded.PlayArrow, true) { Now.playList(name, clips) }
            if (waiting > 0) Pill("Mengunduh $done/${done + waiting}  ·  Batal", Icons.Rounded.Close) { stopping = true }
            else if (done < can) Pill("Unduh semua", Icons.Rounded.Download) { asking = true } else Pill("Terunduh semua", Icons.Rounded.DownloadDone) {}
            if (onPick != null) Pill("Pilih", Icons.Rounded.Checklist, onClick = onPick)
        }
        Text("${clips.size} video" + (if (done > 0) "  ·  $done terunduh" else ""), Modifier.padding(top = 8.dp), water.soft, style = Type.small)
    }
    if (stopping) Sheet({ stopping = false }, "Unduhan sedang berjalan") {
        Line(Icons.Rounded.Close, "Batalkan $waiting unduhan yang belum selesai", if (done > 0) "$done video yang sudah terunduh tetap ada" else null) { Downloads.cancel(clips.map { it.id }); stopping = false }
        if (done + waiting < can) Line(Icons.Rounded.Download, "Unduh juga yang lainnya", "${can - done - waiting} video") { stopping = false; asking = true }
    }
    if (asking) QualitySheet(clips) { asking = false }
}

/** In which quality to download several. */
@Composable
fun QualitySheet(clips: List<Clip>, close: () -> Unit) {
    val new = clips.count { !it.members && !it.live && Downloads.find(it.id) == null }
    Sheet(close, "Unduh $new video") {
        Text("Pilih kualitas. Video yang tidak punya kualitas itu diunduh dengan yang terdekat di bawahnya.", Modifier.padding(horizontal = 20.dp, vertical = 4.dp), water.soft, style = Type.body)
        listOf(1080, 720, 480, 360).forEach { h -> Line(Icons.Rounded.Download, "${h}p", on = h == Store.settings.downloadQuality) { Downloads.addAll(clips, h); close() } }
        Line(Icons.AutoMirrored.Rounded.VolumeUp, "Hanya suara") { Downloads.addAll(clips, 0); close() }
    }
}

/** The cover of a playlist with how many are in it. */
@Composable
fun SetPicture(s: ClipSet, modifier: Modifier) = Box(modifier.aspectRatio(16f / 9).clip(RoundedCornerShape(12.dp)).background(water.glass)) {
    AsyncImage(s.cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    Row(Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(RoundedCornerShape(6.dp)).background(androidx.compose.ui.graphics.Color(0xCC02102E)).padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) { Sym(Icons.AutoMirrored.Rounded.PlaylistPlay, null, 14.dp, androidx.compose.ui.graphics.Color.White); Text(s.count.replace("videos", "video"), Modifier.padding(start = 3.dp), androidx.compose.ui.graphics.Color.White, style = Type.tiny) }
}

