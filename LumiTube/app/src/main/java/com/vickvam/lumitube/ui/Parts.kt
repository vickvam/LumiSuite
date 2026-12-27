package com.vickvam.lumitube.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.vickvam.lumitube.Downloads
import com.vickvam.lumitube.Now
import com.vickvam.lumitube.R
import com.vickvam.lumitube.Store
import com.vickvam.lumitube.about
import com.vickvam.lumitube.clock
import com.vickvam.lumitube.thumb
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.Found
import com.vickvam.lumitube.yt.whyNot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A list that grows as you scroll. */
class Pager(private val load: (more: String?, there: List<Clip>) -> Found) {
    var clips by mutableStateOf<List<Clip>>(emptyList()); private set
    var found by mutableStateOf<Found?>(null); private set
    var busy by mutableStateOf(false); private set
    var problem by mutableStateOf<String?>(null); private set
    private var more: String? = null
    val scroll = LazyListState()

    fun first() { if (found == null && !busy) refresh() }
    fun refresh() = ask(null, true)
    fun further() { val m = more; if (m != null && !busy) ask(m, false) }

    private fun ask(m: String?, new: Boolean) {
        if (busy) return
        busy = true
        problem = null
        val there = clips
        Store.scope.launch {
            runCatching { withContext(Dispatchers.IO) { load(m, there) } }.onSuccess { f ->
                val all = if (new) f.clips.distinctBy { it.id } else (there + f.clips).distinctBy { it.id }
                more = f.more?.takeIf { new || all.size > there.size }
                clips = all
                if (new) found = f
            }.onFailure { problem = whyNot(it) }
            busy = false
        }
    }
}

@Composable
fun LoadMore(state: LazyListState, further: () -> Unit) = LaunchedEffect(state) {
    snapshotFlow { state.layoutInfo.let { (it.visibleItemsInfo.lastOrNull()?.index ?: 0) >= it.totalItemsCount - 4 } }.collect { if (it) further() }
}

@Composable
fun Sym(icon: ImageVector, say: String?, size: Dp = 24.dp, tint: Color = water.text, modifier: Modifier = Modifier) = Icon(icon, say, modifier.size(size), tint)

@Composable
fun Tap(icon: ImageVector, say: String, tint: Color = water.text, size: Dp = 24.dp, onClick: () -> Unit) = IconButton(onClick) { Sym(icon, say, size, tint) }

@Composable
fun Header(title: String, back: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) =
    Row(Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(start = if (back == null) 16.dp else 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (back != null) Tap(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", onClick = back)
        Text(title, Modifier.weight(1f).padding(horizontal = 4.dp), water.text, style = Type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        actions()
    }

@Composable
fun Logo(size: Dp = 30.dp) = Image(painterResource(R.drawable.ic_drop), null, Modifier.size(size))

/** A pill to press: filled with the gradient, or glass. */
@Composable
fun Pill(text: String, icon: ImageVector? = null, strong: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val w = water
    val shape = RoundedCornerShape(20.dp)
    val color = if (strong) Color.White else w.text
    Row(
        modifier.clip(shape).then(if (strong) Modifier.background(w.flow) else Modifier.background(w.glass)).clickable(onClick = onClick).heightIn(min = 38.dp).padding(horizontal = 14.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        if (icon != null) { Sym(icon, null, 18.dp, color); Spacer(Modifier.width(7.dp)) }
        Text(text, color = color, style = Type.action, maxLines = 1)
    }
}

@Composable
fun Choice(text: String, on: Boolean, onClick: () -> Unit) = Pill(text, strong = on, onClick = onClick)

@Composable
fun Avatar(url: String?, size: Dp, name: String = "") = Box(Modifier.size(size).clip(CircleShape).background(water.flow), Alignment.Center) {
    if (url == null) Text(name.take(1).uppercase(), color = Color.White, style = if (size > 50.dp) Type.big else Type.action)
    else AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
}

/** The still of a video with its length and how far you watched it. */
@Composable
fun Still(c: Clip, modifier: Modifier, corner: Dp = 14.dp) = Box(modifier.aspectRatio(16f / 9).clip(RoundedCornerShape(corner)).background(water.glass)) {
    val d = Downloads.find(c.id)
    AsyncImage(if (d?.done == true && d.art().exists()) d.art() else thumb(c.id), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    Row(Modifier.align(Alignment.BottomEnd).padding(7.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
        if (d?.done == true) Box(Modifier.clip(CircleShape).background(Color(0xCC02102E)).padding(3.dp)) { Sym(Icons.Rounded.DownloadDone, "Terunduh", 13.dp, Color(0xFF7FE0FF)) }
        if (c.length > 0) Text(clock(c.length), Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xCC02102E)).padding(horizontal = 6.dp, vertical = 2.dp), Color.White, style = Type.tiny)
    }
    val seen = remember(c.id, Store.lib.history.size) { Store.lib.history.firstOrNull { it.id == c.id }?.let { h -> val l = if (c.length > 0) c.length else h.length; if (l > 0) (h.stopped / l).toFloat() else 0f } ?: 0f }
    if (seen > 0.02f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(seen.coerceAtMost(1f)).height(4.dp).background(water.flow))
}

/** A video as a wide card, like on the home page. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BigCard(c: Clip, onMenu: (Clip) -> Unit, onChannel: ((String) -> Unit)? = null, onClick: () -> Unit) = Column(Modifier.fillMaxWidth().combinedClickable(onLongClick = { onMenu(c) }, onClick = onClick).padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 12.dp)) {
    Still(c, Modifier.fillMaxWidth(), 18.dp)
    Row(Modifier.padding(top = 10.dp)) {
        Box(Modifier.clip(CircleShape).clickable(enabled = onChannel != null && c.channelId.isNotEmpty()) { onChannel?.invoke(c.channelId) }) { Avatar(c.avatar, 38.dp, c.channel) }
        Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
            Text(c.title, color = water.text, style = Type.head, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(about(c), Modifier.padding(top = 3.dp), water.soft, style = Type.small, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Sym(Icons.Rounded.MoreVert, "Menu", 20.dp, water.soft, Modifier.clip(CircleShape).clickable { onMenu(c) }.padding(1.dp))
    }
}

/** A video as a row. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SmallCard(c: Clip, onMenu: (Clip) -> Unit, sub: String? = null, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().combinedClickable(onLongClick = { onMenu(c) }, onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp)) {
    Still(c, Modifier.width(148.dp), 12.dp)
    Column(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp)) {
        Text(c.title, color = water.text, style = Type.action.copy(lineHeight = Type.body.lineHeight), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(sub ?: about(c), Modifier.padding(top = 3.dp), water.soft, style = Type.small, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    Sym(Icons.Rounded.MoreVert, "Menu", 20.dp, water.soft, Modifier.clip(CircleShape).clickable { onMenu(c) }.padding(1.dp))
}

/** While a list loads: the shapes of cards. */
@Composable
fun Ghosts(n: Int = 3) = Column { repeat(n) {
    Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9).clip(RoundedCornerShape(18.dp)).background(water.glass))
        Row(Modifier.padding(top = 10.dp)) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(water.glass))
            Column(Modifier.padding(start = 11.dp)) { listOf(0.9f, 0.55f).forEach { Box(Modifier.padding(bottom = 7.dp).fillMaxWidth(it).height(13.dp).clip(RoundedCornerShape(7.dp)).background(water.glass)) } }
        }
    }
} }

@Composable
fun Wait(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().padding(22.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), water.accent, 3.dp) }

/** Nothing here, or it didn't load. */
@Composable
fun Empty(title: String, text: String, action: String? = null, onClick: () -> Unit = {}) = Column(Modifier.fillMaxWidth().padding(horizontal = 34.dp, vertical = 54.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
    Logo(58.dp)
    Text(title, Modifier.padding(top = 6.dp), water.text, style = Type.title, textAlign = TextAlign.Center)
    Text(text, color = water.soft, style = Type.body, textAlign = TextAlign.Center)
    if (action != null) Pill(action, strong = true, modifier = Modifier.padding(top = 8.dp), onClick = onClick)
}

fun LazyListScope.clipsOf(p: Pager, big: Boolean, onMenu: (Clip) -> Unit, onChannel: (String) -> Unit, play: (Clip, List<Clip>) -> Unit) {
    if (p.clips.isEmpty() && p.busy) item { Ghosts() }
    else if (p.clips.isEmpty() && p.problem != null) item { Empty("Belum bisa dimuat", p.problem.orEmpty(), "Coba lagi") { p.refresh() } }
    else if (p.clips.isEmpty() && p.found != null) item { Empty("Tidak ada video", "Coba kata atau saringan lain.") }
    items(p.clips, key = { it.id }, contentType = { "clip" }) { c ->
        val go = { play(c, if (big) emptyList() else p.clips.dropWhile { it.id != c.id }.drop(1).take(40)) }
        if (big) BigCard(c, onMenu, onChannel, go) else SmallCard(c, onMenu, onClick = go)
    }
    if (p.clips.isNotEmpty() && p.busy) item { Wait() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onClose: () -> Unit, title: String? = null, full: Boolean = false, content: @Composable () -> Unit) =
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = !full), containerColor = water.panel, contentColor = water.text, shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)) {
        if (title != null) Text(title, Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp), water.text, style = Type.title)
        content()
        Spacer(Modifier.height(18.dp))
    }

@Composable
fun Line(icon: ImageVector?, text: String, sub: String? = null, on: Boolean = false, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 50.dp).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
) {
    if (icon != null) { Sym(icon, null, 22.dp, if (on) water.accent else water.text); Spacer(Modifier.width(16.dp)) }
    Column(Modifier.weight(1f)) {
        Text(text, color = if (on) water.accent else water.text, style = if (on) Type.head else Type.body)
        if (sub != null) Text(sub, color = water.soft, style = Type.small)
    }
    if (on) Sym(Icons.Rounded.WaterDrop, "Dipilih", 18.dp, water.accent)
}

/** What can be done with a video from a list. */
@Composable
fun ClipMenu(c: Clip, onClose: () -> Unit, onDownload: (Clip) -> Unit) {
    val ctx = LocalContext.current
    Sheet(onClose, c.title.ifEmpty { "Video" }) {
        val d = Downloads.find(c.id)
        Line(Icons.AutoMirrored.Rounded.PlaylistPlay, "Putar berikutnya") { Now.add(c, true); onClose() }
        Line(Icons.Rounded.WatchLater, if (Store.isLater(c.id)) "Hapus dari Tonton Nanti" else "Simpan ke Tonton Nanti") { Store.toggleLater(c); onClose() }
        if (d == null) Line(Icons.Rounded.Download, "Unduh") { onClose(); onDownload(c) } else Line(Icons.Rounded.DownloadDone, "Hapus unduhan") { Downloads.remove(c.id); onClose() }
        Line(Icons.Rounded.Share, "Bagikan") { share(ctx, c); onClose() }
        if (Store.lib.history.any { it.id == c.id }) Line(Icons.Rounded.Block, "Hapus dari riwayat") { Store.update { l -> l.copy(history = l.history.filter { it.id != c.id }) }; onClose() }
    }
}

fun share(ctx: android.content.Context, c: Clip) {
    val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, "${c.title}\nhttps://youtu.be/${c.id}")
    runCatching { ctx.startActivity(android.content.Intent.createChooser(i, "Bagikan").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** How good and how large a download will be. */
@Composable
fun DownloadSheet(c: Clip, onClose: () -> Unit) {
    var got by remember { mutableStateOf<Result<com.vickvam.lumitube.yt.Addresses>?>(null) }
    LaunchedEffect(c.id) { got = withContext(Dispatchers.IO) { runCatching { com.vickvam.lumitube.yt.YouTube.video(c.id) } } }
    Sheet(onClose, "Unduh untuk offline") {
        val a = got?.getOrNull()
        when {
            got == null -> Wait()
            a == null -> Empty("Belum bisa diunduh", whyNot(got?.exceptionOrNull()))
            else -> {
                for (h in a.heights.filter { it >= 144 }) {
                    val p = a.pick(h, Store.fast)
                    val size = com.vickvam.lumitube.bytes(if (p.size > 0) p.size + a.soundSize else 0)
                    Line(Icons.Rounded.Download, "${p.label}${if (h >= 1080) "  ·  tajam" else if (h == 360) "  ·  hemat" else ""}", size.ifEmpty { null }, h == a.heights.firstOrNull { it <= Store.settings.downloadQuality }) { Downloads.add(c, h); onClose() }
                }
                Line(Icons.Rounded.WaterDrop, "Hanya suara", com.vickvam.lumitube.bytes(a.soundSize).ifEmpty { null }) { Downloads.add(c, 0); onClose() }
            }
        }
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable () -> Unit) = Box(modifier.clip(RoundedCornerShape(18.dp)).background(water.glass).border(1.dp, water.line, RoundedCornerShape(18.dp))) { content() }

/** A gauge that fills like water. */
@Composable
fun Fill(part: Float, modifier: Modifier = Modifier) { val w = water; Canvas(modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(w.line)) { drawRect(w.flow, size = size.copy(width = size.width * part.coerceIn(0f, 1f))) } }
