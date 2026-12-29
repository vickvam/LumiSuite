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
import androidx.compose.foundation.layout.displayCutoutPadding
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
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotInterested
import androidx.compose.material.icons.rounded.PlaylistRemove
import androidx.compose.material.icons.rounded.RemoveCircleOutline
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A list that grows as you scroll. */
class Pager(private val renews: Boolean = false, private val load: (more: String?, there: List<Clip>) -> Found) {
    /** What was shown before: a refresh brings others */
    private val before = LinkedHashSet<String>()

    var clips by mutableStateOf<List<Clip>>(emptyList()); private set
    var found by mutableStateOf<Found?>(null); private set
    var busy by mutableStateOf(false); private set
    var problem by mutableStateOf<String?>(null); private set
    var shorts by mutableStateOf<List<Clip>>(emptyList()); private set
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
            runCatching { withContext(Dispatchers.IO) { if (new && renews && before.isNotEmpty()) others(there) else load(m, there) } }.onSuccess { f ->
                if (renews) { before += f.clips.map { it.id }; before += f.shorts.map { it.id }; while (before.size > 900) before.remove(before.first()) }
                val all = (if (new) f.clips else there + f.clips).distinctBy { it.id }.filter { !Store.isHidden(it) }
                more = f.more?.takeIf { new || all.size > there.size }
                clips = all
                shorts = (if (new) f.shorts else shorts + f.shorts).distinctBy { it.id }
                if (new) { if (found != null) scroll.requestScrollToItem(0); found = f }
            }.onFailure { problem = whyNot(it) }
            busy = false
        }
    }

    /** The first page without what was there before, and from the next pages till there's enough. */
    private fun others(there: List<Clip>): Found {
        val known = before.toSet()
        val first = load(null, there)
        val clips = first.clips.filter { it.id !in known }.toMutableList()
        val shorts = first.shorts.filter { it.id !in known }.toMutableList()
        var next = first.more
        var n = 0
        while (clips.size < 12 && next != null && n++ < 4) { val f = runCatching { load(next, there) }.getOrNull() ?: break; clips += f.clips.filter { it.id !in known }; shorts += f.shorts.filter { it.id !in known }; next = f.more }
        // hardly anything new: the old ones again, in another order and after the new
        if (clips.size < 6) clips += first.clips.shuffled()
        return Found(clips.distinctBy { it.id }, next, shorts = shorts.distinctBy { it.id }.ifEmpty { first.shorts.shuffled() })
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
/** A few choices in one piece, of which one is on. */
@Composable
fun Segments(names: List<String>, on: Int, modifier: Modifier = Modifier, pick: (Int) -> Unit) = Row(modifier.clip(RoundedCornerShape(16.dp)).background(water.glass).padding(3.dp)) {
    names.forEachIndexed { i, n -> Box(Modifier.clip(RoundedCornerShape(13.dp)).then(if (i == on) Modifier.background(water.accent.copy(alpha = 0.24f)) else Modifier).clickable { pick(i) }.heightIn(min = 32.dp).padding(horizontal = 14.dp), Alignment.Center) { Text(n, color = if (i == on) water.accent else water.soft, style = Type.action, maxLines = 1) } }
}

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
    // some channels' pictures are refused by YouTube itself: the letter stands there then
    var broken by remember(url) { mutableStateOf(url == null) }
    if (broken) Text(name.trim().take(1).uppercase(), color = Color.White, style = if (size > 50.dp) Type.big else Type.action)
    else AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onError = { broken = true })
}

/** The picture of a channel, with a ring and "LIVE" while it's on the air. */
@Composable
fun ChannelFace(url: String?, size: Dp, name: String, channel: String) {
    if (com.vickvam.lumitube.OnAir.of(channel) == null) { Avatar(url, size, name); return }
    Box(Modifier.size(size), Alignment.TopCenter) {
        Box(Modifier.size(size).border(2.dp, androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFFFF3B5C), Color(0xFFE1009E))), CircleShape).padding(4.dp)) { Avatar(url, size - 8.dp, name) }
        Text("LIVE", Modifier.align(Alignment.BottomCenter).graphicsLayer { translationY = 5.dp.toPx() }.clip(RoundedCornerShape(5.dp)).background(LIVE).padding(horizontal = 5.dp, vertical = 1.dp), Color.White, style = if (size > 50.dp) Type.tiny else Type.tiny.copy(fontSize = 9.sp, lineHeight = 11.sp), maxLines = 1)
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

fun LazyListScope.clipsOf(p: Pager, big: Boolean, onMenu: (Clip) -> Unit, onChannel: (String) -> Unit, quiet: Boolean = false, play: (Clip, List<Clip>) -> Unit) {
    if (p.clips.isEmpty() && p.busy) item { Ghosts() }
    else if (p.clips.isEmpty() && p.problem != null) item { LaunchedEffect(p) { snapshotFlow { Store.online }.drop(1).collect { if (it) p.refresh() } }; Empty(if (Store.online) "Belum bisa dimuat" else "Anda sedang offline", if (Store.online) p.problem.orEmpty() else "Dimuat sendiri begitu internet kembali. Unduhan tetap bisa ditonton di Koleksi.", "Coba lagi") { p.refresh() } }
    else if (p.clips.isEmpty() && p.found != null && !quiet) item { Empty("Tidak ada video", "Coba kata atau saringan lain.") }
    items(p.clips, key = { it.id }, contentType = { "clip" }) { c ->
        val go = { play(c, if (big) emptyList() else p.clips.dropWhile { it.id != c.id }.drop(1).take(40)) }
        if (big) BigCard(c, onMenu, onChannel, go) else SmallCard(c, onMenu, onClick = go)
    }
    if (p.clips.isNotEmpty() && p.busy) item { Wait() }
}

/** Over a video on the whole screen, lying on its side, menus are small and stand at its edge. 0: not so; 1: their rows are whole; 2: two in a row */
val LocalFloating = androidx.compose.runtime.compositionLocalOf { 0 }

/** A small menu on the picture itself. It's no window of its own, so the phone's bars stay away. */
@Composable
private fun Floating(onClose: () -> Unit, title: String?, content: @Composable () -> Unit) {
    androidx.activity.compose.BackHandler(onBack = onClose)
    val come = remember { androidx.compose.animation.core.Animatable(if (Store.fast) 1f else 0f) }
    LaunchedEffect(Unit) { come.animateTo(1f, androidx.compose.animation.core.tween(180)) }
    val still = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val shape = RoundedCornerShape(22.dp)
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = come.value }.background(androidx.compose.ui.graphics.Color(0x59000000)).clickable(still, null, onClickLabel = "Tutup menu", onClick = onClose).displayCutoutPadding().padding(horizontal = 16.dp, vertical = 10.dp), Alignment.CenterEnd) {
        Column(Modifier.width(330.dp).graphicsLayer { translationX = (1 - come.value) * 24.dp.toPx() }.clip(shape).background(water.panel).border(1.dp, water.line, shape).clickable(still, null) {}.padding(vertical = 8.dp)) {
            if (title != null) Text(title, Modifier.padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 6.dp), water.text, style = Type.head)
            androidx.compose.runtime.CompositionLocalProvider(LocalFloating provides 1, content = content)
        }
    }
}

/** Short choices: one under the other, or two in a row where there's little height. */
@Composable
fun <T> Choices(all: List<T>, one: @Composable (T) -> Unit) {
    if (LocalFloating.current == 0) all.forEach { one(it) } else androidx.compose.runtime.CompositionLocalProvider(LocalFloating provides 2) {
        Column { all.chunked(2).forEach { two -> Row(Modifier.fillMaxWidth()) { two.forEach { Box(Modifier.weight(1f)) { one(it) } }; if (two.size == 1) Spacer(Modifier.weight(1f)) } } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onClose: () -> Unit, title: String? = null, full: Boolean = false, content: @Composable () -> Unit) =
    if (LocalFloating.current > 0) Floating(onClose, title, content) else ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = water.panel, contentColor = water.text, shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)) {
        if (title != null) Text(title, Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp), water.text, style = Type.title)
        content()
        Spacer(Modifier.height(18.dp))
    }

@Composable
fun Line(icon: ImageVector?, text: String, sub: String? = null, on: Boolean = false, onClick: () -> Unit) = if (LocalFloating.current > 0) Slim(icon, text, sub, on, onClick) else Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 50.dp).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
) {
    if (icon != null) { Sym(icon, null, 22.dp, if (on) water.accent else water.text); Spacer(Modifier.width(16.dp)) }
    Column(Modifier.weight(1f)) {
        Text(text, color = if (on) water.accent else water.text, style = if (on) Type.head else Type.body)
        if (sub != null) Text(sub, color = water.soft, style = Type.small)
    }
    if (on) Sym(Icons.Rounded.WaterDrop, "Dipilih", 18.dp, water.accent)
}

/** The same in a small menu: what is set now stands at the right. */
@Composable
private fun Slim(icon: ImageVector?, text: String, sub: String?, on: Boolean, onClick: () -> Unit) {
    val half = LocalFloating.current == 2
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 42.dp).padding(horizontal = 18.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null && !half) { Sym(icon, null, 20.dp, if (on) water.accent else water.text); Spacer(Modifier.width(14.dp)) }
        Column(Modifier.weight(1f)) {
            Text(text, color = if (on) water.accent else water.text, style = if (on) Type.head else Type.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null && (half || sub.length > 22)) Text(sub, color = water.soft, style = Type.small, maxLines = 2)
        }
        if (sub != null && !half && sub.length <= 22) Text(sub, Modifier.padding(start = 10.dp), water.soft, style = Type.small, maxLines = 1)
        if (on && (half || sub == null)) Sym(Icons.Rounded.WaterDrop, "Dipilih", 16.dp, water.accent)
    }
}

/** What can be done with a video from a list. */
@Composable
fun ClipMenu(c: Clip, onClose: () -> Unit, onDownload: (Clip) -> Unit, onSave: (Clip) -> Unit, within: String? = null) {
    val ctx = LocalContext.current
    Sheet(onClose, c.title.ifEmpty { "Video" }) {
        val d = Downloads.find(c.id)
        Line(Icons.AutoMirrored.Rounded.PlaylistPlay, "Putar berikutnya") { Now.add(c, true); onClose() }
        // in one of your lists: out of it, first of all
        val list = within?.removePrefix("p:")?.let { id -> Store.lib.playlists.firstOrNull { it.id == id } }
        if (list != null) Line(Icons.Rounded.PlaylistRemove, "Hapus dari playlist", list.name + (if (list.fromYouTube) "  ·  di YouTube tetap ada" else "")) { Store.takeOut(within, setOf(c.id)); onClose() }
        if (within == "liked") Line(Icons.Rounded.PlaylistRemove, "Hapus dari Disukai") { Store.takeOut("liked", setOf(c.id)); onClose() }
        Line(Icons.Rounded.WatchLater, if (Store.isLater(c.id)) "Hapus dari Tonton Nanti" else "Simpan ke Tonton Nanti") { Store.toggleLater(c); onClose() }
        Line(Icons.AutoMirrored.Rounded.PlaylistAdd, if (list != null) "Simpan ke playlist lain" else "Simpan ke playlist") { onClose(); onSave(c) }
        if (c.members) Unit else if (d == null) Line(Icons.Rounded.Download, "Unduh") { onClose(); onDownload(c) } else Line(Icons.Rounded.DownloadDone, "Hapus unduhan") { Downloads.remove(c.id); onClose() }
        Line(Icons.Rounded.Share, "Bagikan") { share(ctx, c); onClose() }
        if (within == null) Line(Icons.Rounded.NotInterested, "Tidak tertarik") { Store.hide(c.id); onClose() }
        if (within == null && (c.channelId.isNotEmpty() || c.channel.isNotEmpty())) Line(Icons.Rounded.RemoveCircleOutline, "Jangan rekomendasikan channel ini") { Store.hide(c.channelId.ifEmpty { "@" + c.channel }); onClose() }
        if (Store.seen(c.id) != null) Line(Icons.Rounded.Block, "Hapus dari riwayat") { Store.edit { l -> l.copy(history = l.history.filter { it.id != c.id }) }; onClose() }
    }
}

/** Where to keep a video: Watch Later, your playlists, or a new one. */
@Composable
fun SaveSheet(c: Clip, onClose: () -> Unit) {
    var naming by remember { mutableStateOf(false) }
    Sheet(onClose, "Simpan ke playlist") {
        androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 460.dp)) {
            item { Line(Icons.Rounded.Add, "Buat playlist baru") { naming = true } }
            item { Line(Icons.Rounded.WatchLater, "Tonton Nanti", on = Store.isLater(c.id)) { Store.toggleLater(c) } }
            items(Store.lib.playlists, key = { it.id }) { p ->
                val has = p.clips.any { it.id == c.id }
                Line(Icons.AutoMirrored.Rounded.PlaylistPlay, p.name, "${p.clips.size} video" + (if (p.fromYouTube) "  ·  dari YouTube, perubahan hanya di LumiTube" else ""), has) { Store.togglePlaylist(p.id, c) }
            }
        }
    }
    if (naming) NameDialog("Playlist baru", "", { naming = false }) { Store.newPlaylist(it, c); naming = false }
}

@Composable
fun NameDialog(title: String, start: String, onClose: () -> Unit, onDone: (String) -> Unit) {
    var name by remember { mutableStateOf(start) }
    androidx.compose.material3.AlertDialog(onClose, title = { Text(title) }, text = { androidx.compose.material3.OutlinedTextField(name, { name = it.take(80) }, singleLine = true, label = { Text("Nama playlist") }) },
        confirmButton = { androidx.compose.material3.TextButton({ if (name.isNotBlank()) onDone(name) }, enabled = name.isNotBlank()) { Text("Simpan") } }, dismissButton = { androidx.compose.material3.TextButton(onClose) { Text("Batal") } }, containerColor = water.panel)
}

fun share(ctx: android.content.Context, c: Clip) {
    val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, "${c.title}\nhttps://youtu.be/${c.id}")
    runCatching { ctx.startActivity(android.content.Intent.createChooser(i, "Bagikan").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** A broadcast is recorded: from now on, or with what was before. */
@Composable
private fun LiveChoice(c: Clip, onClose: () -> Unit) = Column {
    var tall by remember { mutableStateOf(Store.settings.downloadQuality.coerceAtLeast(360)) }
    Text("Siaran langsung direkam terus sampai selesai atau Anda hentikan dari halaman Unduhan.", Modifier.padding(horizontal = 20.dp), water.soft, style = Type.body)
    Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp)) { listOf(360, 480, 720, 1080).forEach { h -> Choice("${h}p", h == tall) { tall = h } } }
    Line(Icons.Rounded.FirstPage, "Dari awal", "Sejauh yang masih disimpan YouTube, biasanya beberapa jam terakhir") { Downloads.record(c, true, tall); onClose() }
    Line(Icons.Rounded.FiberManualRecord, "Dari detik ini", "Hanya siaran mulai sekarang") { Downloads.record(c, false, tall); onClose() }
}

/** How good and how large a download will be. */
@Composable
fun DownloadSheet(c: Clip, onClose: () -> Unit) {
    var got by remember { mutableStateOf<Result<com.vickvam.lumitube.yt.Addresses>?>(null) }
    LaunchedEffect(c.id) { got = withContext(Dispatchers.IO) { runCatching { com.vickvam.lumitube.yt.YouTube.video(c.id) } } }
    Sheet(onClose, if (c.live || got?.getOrNull()?.hls != null) "Unduh siaran langsung" else "Unduh untuk offline") {
        val a = got?.getOrNull()
        when {
            // a broadcast can be chosen from at once
            c.live && (got == null || a?.hls != null) -> LiveChoice(c, onClose)
            got == null -> Wait()
            a == null -> Empty("Belum bisa diunduh", whyNot(got?.exceptionOrNull()))
            a.hls != null -> LiveChoice(c, onClose)
            else -> {
                Choices(a.heights.filter { it >= 144 } + 0) { h ->
                    if (h == 0) return@Choices Line(Icons.Rounded.WaterDrop, "Hanya suara", com.vickvam.lumitube.bytes(a.soundSize).ifEmpty { null }) { Downloads.add(c, 0); onClose() }
                    val p = a.pick(h, Store.fast)
                    val size = com.vickvam.lumitube.bytes(if (p.size > 0) p.size + a.soundSize else 0)
                    Line(Icons.Rounded.Download, "${p.label}${if (h >= 1080) "  ·  tajam" else if (h == 360) "  ·  hemat" else ""}", size.ifEmpty { null }, h == a.heights.firstOrNull { it <= Store.settings.downloadQuality }) { Downloads.add(c, h); onClose() }
                }
            }
        }
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable () -> Unit) = Box(modifier.clip(RoundedCornerShape(18.dp)).background(water.glass).border(1.dp, water.line, RoundedCornerShape(18.dp))) { content() }

/** A gauge that fills like water. */
@Composable
fun Fill(part: Float, modifier: Modifier = Modifier) { val w = water; Canvas(modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(w.line)) { drawRect(w.flow, size = size.copy(width = size.width * part.coerceIn(0f, 1f))) } }
