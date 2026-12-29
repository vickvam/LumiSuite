package com.vickvam.lumimusic.ui

import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.vickvam.lumimusic.*
import com.vickvam.lumimusic.R
import com.vickvam.lumimusic.yt.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Where the app can go. */
sealed interface Place {
    /** An album or playlist of YouTube Music */
    data class Of(val id: String, val name: String = "", val cover: String? = null) : Place
    data class Who(val id: String, val name: String = "") : Place
    data class Pages(val id: String, val params: String?, val title: String) : Place
    data class Find(val words: String = "") : Place
    /** "liked", "downloads", "most", "files", "history", or one of your playlists by its id */
    data class Own(val list: String) : Place
    data object Setup : Place
    data object Tone : Place
    data object Party : Place
}

/** `menu`: what can be done with a song; `within`: the list of yours it stands in. */
class Nav(val go: (Place) -> Unit, val back: () -> Unit, val menu: (Song, String?) -> Unit, val card: (Card) -> Unit, val save: (List<Song>) -> Unit, val download: (List<Song>) -> Unit)
fun Nav.open(c: Card) = go(when (c.kind) { Kind.Artist -> Place.Who(c.id, c.title); Kind.Page -> Place.Pages(c.id, c.params, c.title); else -> Place.Of(c.id, c.title, c.cover) })

/** Something of YouTube Music, asked for once and kept while the app runs. */
class Load<T>(private val read: () -> T) {
    var value by mutableStateOf<T?>(null)
    var problem by mutableStateOf<String?>(null); private set
    var busy by mutableStateOf(false); private set
    private var at = 0L
    fun go(again: Boolean = false, done: () -> Unit = {}) {
        if (busy || !again && value != null && System.currentTimeMillis() - at < 3 * 3600_000L) return done()
        busy = true; problem = null
        Store.scope.launch {
            withContext(Dispatchers.IO) { runCatching(read) }.onSuccess { value = it; at = System.currentTimeMillis() }.onFailure { problem = whyNot(it) }
            busy = false; done()
        }
    }
    companion object {
        private val all = LinkedHashMap<String, Load<*>>()
        @Suppress("UNCHECKED_CAST") fun <T> of(key: String, read: () -> T): Load<T> = all.getOrPut(key) { if (all.size > 60) all.remove(all.keys.first()); Load(read) } as Load<T>
        fun forget() = all.clear()
    }
}

/** A page that goes on: its lines, and more of them further down. */
class Pages(private val read: (String?) -> Page) {
    var shelves by mutableStateOf<List<Shelf>?>(null); private set
    var chips by mutableStateOf<List<Mood>>(emptyList()); private set
    var problem by mutableStateOf<String?>(null); private set
    var busy by mutableStateOf(false); private set
    private var more: String? = null
    private var at = 0L
    val scroll = LazyListState()
    fun first() { if (shelves == null || System.currentTimeMillis() - at > 3 * 3600_000L) ask(null) }
    fun refresh() = ask(null)
    fun further() { more?.let(::ask) }
    private fun ask(token: String?) {
        if (busy) return
        busy = true; problem = null
        Store.scope.launch {
            withContext(Dispatchers.IO) { runCatching { read(token) } }.onSuccess { p ->
                more = p.more?.takeIf { it != token }
                if (token == null) { shelves = p.shelves; if (p.chips.isNotEmpty()) chips = p.chips; at = System.currentTimeMillis() }
                // a list that goes on is one list
                else shelves = shelves.orEmpty().let { was -> val a = was.lastOrNull(); val b = p.shelves.firstOrNull(); if (a != null && b != null && b.title.isEmpty() && p.shelves.size == 1) was.dropLast(1) + Shelf(a.title, a.over, (a.songs + b.songs).distinctBy { it.id }, (a.cards + b.cards).distinctBy { it.id }, a.moods + b.moods, a.more, a.wide) else was + p.shelves }
            }.onFailure { problem = whyNot(it) }
            busy = false
        }
    }
    companion object { private val all = LinkedHashMap<String, Pages>(); fun of(key: String, read: (String?) -> Page) = all.getOrPut(key) { if (all.size > 30) all.remove(all.keys.first()); Pages(read) }; fun forget() = all.clear(); fun top() = all.values.forEach { it.scroll.requestScrollToItem(0) } }
}

@Composable
fun LoadMore(state: LazyListState, further: () -> Unit) { val f by rememberUpdatedState(further); LaunchedEffect(state) { snapshotFlow { state.layoutInfo.let { ((it.visibleItemsInfo.lastOrNull()?.index ?: 0) >= it.totalItemsCount - 4) to it.totalItemsCount } }.collect { (near, _) -> if (near) f() } } }

@Composable fun Sym(icon: ImageVector, say: String?, size: Dp = 24.dp, tint: Color = water.text, modifier: Modifier = Modifier) = Icon(icon, say, modifier.size(size), tint)
@Composable fun Tap(icon: ImageVector, say: String, tint: Color = water.text, size: Dp = 24.dp, modifier: Modifier = Modifier, onClick: () -> Unit) = IconButton(onClick, modifier) { Sym(icon, say, size, tint) }
@Composable fun Logo(size: Dp = 30.dp) = Image(painterResource(R.drawable.ic_drop), null, Modifier.size(size))

@Composable
fun Header(title: String, back: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) = Row(Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(start = if (back == null) 16.dp else 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    if (back != null) Tap(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", onClick = back)
    Text(title, Modifier.weight(1f).padding(horizontal = 4.dp), water.text, style = Type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
    actions()
}

/** A pill to press: filled with the gradient, or glass. */
@Composable
fun Pill(text: String, icon: ImageVector? = null, strong: Boolean = false, modifier: Modifier = Modifier, tall: Dp = 38.dp, onClick: () -> Unit) {
    val w = water
    val color = if (strong) Color.White else w.text
    Row(modifier.clip(RoundedCornerShape(tall / 2)).then(if (strong) Modifier.background(w.flow) else Modifier.background(w.glass)).clickable(onClick = onClick).heightIn(min = tall).padding(horizontal = 14.dp), Arrangement.Center, Alignment.CenterVertically) {
        if (icon != null) { Sym(icon, null, 18.dp, color); Spacer(Modifier.width(7.dp)) }
        Text(text, color = color, style = Type.action, maxLines = 1)
    }
}
@Composable fun Choice(text: String, on: Boolean, onClick: () -> Unit) = Pill(text, strong = on, onClick = onClick)

/** A few choices in one piece, of which one is on. */
@Composable
fun Segments(names: List<String>, on: Int, modifier: Modifier = Modifier, pick: (Int) -> Unit) = Row(modifier.clip(RoundedCornerShape(18.dp)).background(water.glass).padding(3.dp)) {
    names.forEachIndexed { i, n -> Box(Modifier.clip(RoundedCornerShape(15.dp)).then(if (i == on) Modifier.background(water.flow) else Modifier).clickable { pick(i) }.heightIn(min = 32.dp).padding(horizontal = 16.dp), Alignment.Center) { Text(n, color = if (i == on) Color.White else water.soft, style = Type.action, maxLines = 1) } }
}

@Composable fun Wait(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().padding(22.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), water.accent, 3.dp) }

/** Nothing here, or it didn't load. */
@Composable
fun Empty(title: String, text: String, action: String? = null, onClick: () -> Unit = {}) = Column(Modifier.fillMaxWidth().padding(horizontal = 34.dp, vertical = 48.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
    Logo(60.dp)
    Text(title, Modifier.padding(top = 6.dp), water.text, style = Type.title, textAlign = TextAlign.Center)
    Text(text, color = water.soft, style = Type.body, textAlign = TextAlign.Center)
    if (action != null) Pill(action, strong = true, modifier = Modifier.padding(top = 8.dp), onClick = onClick)
}
@Composable fun Trouble(why: String, again: () -> Unit) = Empty(if (Store.online) "Belum bisa dimuat" else "Anda sedang offline", if (Store.online) why else "Lagu yang diunduh tetap bisa diputar di Koleksi.", "Coba lagi", again)

/** While a page loads: the shapes of what will stand there. */
@Composable
fun Ghosts() = Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) { repeat(2) {
    Box(Modifier.padding(vertical = 12.dp).width(170.dp).height(20.dp).clip(RoundedCornerShape(10.dp)).background(water.glass))
    repeat(2) { Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(water.glass)); Column(Modifier.padding(start = 12.dp)) { listOf(0.7f, 0.4f).forEach { Box(Modifier.padding(bottom = 7.dp).fillMaxWidth(it).height(12.dp).clip(RoundedCornerShape(6.dp)).background(water.glass)) } } } }
    Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(12.dp)) { repeat(3) { Box(Modifier.size(140.dp).clip(RoundedCornerShape(18.dp)).background(water.glass)) } }
} }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onClose: () -> Unit, title: String? = null, content: @Composable ColumnScope.() -> Unit) =
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = water.panel, contentColor = water.text, shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)) {
        if (title != null) Text(title, Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp), water.text, style = Type.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
        content()
        Spacer(Modifier.height(18.dp))
    }

@Composable
fun Line(icon: ImageVector?, text: String, sub: String? = null, on: Boolean = false, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 50.dp).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    if (icon != null) { Sym(icon, null, 22.dp, if (on) water.accent else water.text); Spacer(Modifier.width(16.dp)) }
    Column(Modifier.weight(1f)) { Text(text, color = if (on) water.accent else water.text, style = if (on) Type.head else Type.body); if (sub != null) Text(sub, color = water.soft, style = Type.small) }
    if (on) Sym(Icons.Rounded.WaterDrop, "Dipilih", 18.dp, water.accent)
}

@Composable fun Panel(modifier: Modifier = Modifier, content: @Composable () -> Unit) = Box(modifier.clip(RoundedCornerShape(18.dp)).background(water.glass).border(1.dp, water.line, RoundedCornerShape(18.dp))) { content() }
/** A gauge that fills like water. */
@Composable fun Fill(part: Float, modifier: Modifier = Modifier) { val w = water; Canvas(modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(w.line)) { drawRect(w.flow, size = size.copy(width = size.width * part.coerceIn(0f, 1f))) } }

@Composable
fun NameDialog(title: String, start: String, onClose: () -> Unit, onDone: (String) -> Unit) {
    var name by remember { mutableStateOf(start) }
    AlertDialog(onClose, title = { Text(title) }, text = { OutlinedTextField(name, { name = it.take(80) }, singleLine = true, label = { Text("Nama playlist") }) },
        confirmButton = { TextButton({ if (name.isNotBlank()) onDone(name) }, enabled = name.isNotBlank()) { Text("Simpan") } }, dismissButton = { TextButton(onClose) { Text("Batal") } }, containerColor = water.panel)
}

fun share(ctx: Context, text: String) { runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Bagikan").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }

/** Follows a finger that moves what it's on. What a moving thing sees of the finger is less than how far it went, so its place on
 *  the screen counts here. A child that takes the movement keeps it. `axis` null: any direction. */
@Composable
fun Modifier.pull(axis: Orientation?, key: Any? = Unit, enabled: Boolean = true, onStart: () -> Unit = {}, onStop: (Offset) -> Unit = {}, onPull: (Offset) -> Unit): Modifier {
    if (!enabled) return this
    val place = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val start by rememberUpdatedState(onStart); val stop by rememberUpdatedState(onStop); val go by rememberUpdatedState(onPull)
    return onPlaced { place[0] = it }.pointerInput(key, axis) {
        awaitEachGesture {
            fun on(p: Offset) = place[0]?.takeIf { it.isAttached }?.localToRoot(p) ?: p
            val down = awaitFirstDown(requireUnconsumed = false)
            val from = on(down.position)
            var last = from
            var moving = false
            val speed = androidx.compose.ui.input.pointer.util.VelocityTracker().apply { addPosition(down.uptimeMillis, from) }
            while (true) {
                val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                val now = on(c.position)
                if (!c.pressed) { if (moving) { go(now - last); c.consume() }; break }
                if (!moving) {
                    if (c.isConsumed) return@awaitEachGesture
                    val d = now - from
                    val mine = when (axis) { Orientation.Vertical -> abs(d.y) > viewConfiguration.touchSlop && abs(d.y) > abs(d.x); Orientation.Horizontal -> abs(d.x) > viewConfiguration.touchSlop && abs(d.x) > abs(d.y); null -> d.getDistance() > viewConfiguration.touchSlop }
                    // the other way round: this finger wants something else
                    if (!mine && d.getDistance() > viewConfiguration.touchSlop * 1.6f) return@awaitEachGesture
                    if (mine) { moving = true; start(); speed.addPosition(c.uptimeMillis, now); last = from + d * (viewConfiguration.touchSlop / d.getDistance()); go(now - last); last = now; c.consume() }
                } else { speed.addPosition(c.uptimeMillis, now); go(now - last); last = now; c.consume() }
            }
            if (moving) stop(speed.calculateVelocity().let { Offset(it.x, it.y) })
        }
    }
}

// ---------- songs and what they stand in ----------

/** A cover on water, so there's never a hole where a picture is missing. */
@Composable
fun Cover(url: String?, modifier: Modifier, shape: Shape = RoundedCornerShape(12.dp), px: Int = 226) = Box(modifier.clip(shape).background(water.flow), Alignment.Center) {
    var broken by remember(url) { mutableStateOf(url == null) }
    val big = px > 544
    if (broken) Image(painterResource(R.drawable.ic_stat), null, Modifier.fillMaxSize(0.46f), alpha = 0.85f)
    if (url != null && !broken) AsyncImage(remember(url, px) { sized(url, if (big) 226 else px) }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onError = { broken = true })
    if (url != null && big) {
        // over the small one, which is there at once. Its size is told, since the place for it may still be small and grow
        val ctx = coil3.compose.LocalPlatformContext.current
        AsyncImage(remember(url, px) { (if (Store.fast) 720 else px).let { n -> coil3.request.ImageRequest.Builder(ctx).data(sharp(url, n)).size(n).build() } }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

private val Dance = Current(900)
/** Three little waves beside the song that plays. */
@Composable
fun Dancing(modifier: Modifier = Modifier, color: Color = Color.White) {
    val still = !Now.playing || Store.fast
    val force = Dance.force(!still)
    Canvas(modifier.size(18.dp)) {
        val w = size.width / 5
        for (i in 0..2) { val calm = listOf(0.4f, 0.75f, 0.5f)[i]; val h = size.height * (calm + force.value * (0.35f - calm + 0.6f * abs(kotlin.math.sin(Dance.turn / (if (i == 1) 1f else 2f) + i * 1.3f)))); drawRoundRect(color, Offset(i * w * 2, size.height - h), Size(w, h), androidx.compose.ui.geometry.CornerRadius(w / 2)) }
    }
}

fun about(s: Song, plays: Boolean = false) = listOf(if (s.video) "Video" else "", s.by, if (plays) s.plays else "", if (s.length > 0) clock(s.length) else "").filter { it.isNotEmpty() }.joinToString("  ·  ")

/** A song as a row. Drawn aside to the right it plays next, to the left it goes to the end of the queue. */
@Composable
fun SongRow(s: Song, nav: Nav, within: String? = null, number: Int? = null, sub: String = about(s), swipe: Boolean = true, modifier: Modifier = Modifier, trail: (@Composable () -> Unit)? = null, pick: Picking? = null, onClick: () -> Unit) {
    val here = Now.song?.id == s.id
    val ticks = pick?.on == true
    val aside = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val far = with(LocalDensity.current) { 84.dp.toPx() }
    val tick = LocalHapticFeedback.current
    Box(modifier.fillMaxWidth()) {
        if (aside.value != 0f) Row(Modifier.matchParentSize().background(water.accent.copy(alpha = 0.16f)).padding(horizontal = 22.dp), if (aside.value > 0) Arrangement.Start else Arrangement.End, Alignment.CenterVertically) { Sym(if (aside.value > 0) Icons.AutoMirrored.Rounded.PlaylistPlay else Icons.AutoMirrored.Rounded.PlaylistAdd, null, 26.dp, water.accent) }
        Row(Modifier.graphicsLayer { translationX = aside.value }.then(if (swipe && !ticks) Modifier.pull(Orientation.Horizontal, s.id, onPull = { by -> scope.launch { val was = abs(aside.value) > far; aside.snapTo((aside.value + by.x * 0.8f).coerceIn(-far * 1.5f, far * 1.5f)); if (!was && abs(aside.value) > far) tick.performHapticFeedback(HapticFeedbackType.LongPress) } }, onStop = {
            val v = aside.value
            scope.launch { aside.animateTo(0f, tween(180)) }
            if (v > far) Now.next(listOf(s)) else if (v < -far) Now.later(listOf(s))
        }) else Modifier).combinedClickable(onLongClick = { if (!ticks) nav.menu(s, within) }, onClick = { if (ticks) pick?.turn(s.id) else onClick() }).fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 7.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            if (ticks) Box(Modifier.padding(end = 12.dp)) { Tick(s.id in pick!!.ids) }
            if (number != null) Box(Modifier.width(30.dp), Alignment.CenterStart) { if (here) Dancing(color = water.accent) else Text("$number", color = water.soft, style = Type.head) }
            else Box { Cover(s.cover, Modifier.size(52.dp)); if (here) Box(Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x99041A45)), Alignment.Center) { Dancing() } }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(s.title, color = if (here) water.accent else water.text, style = Type.head, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val kept = Downloads.find(s.id)
                    if (kept?.done == true) Sym(Icons.Rounded.DownloadDone, "Terunduh", 14.dp, water.accent, Modifier.padding(end = 4.dp))
                    else if (kept != null && kept.problem == null) (Downloads.progress[s.id] ?: 0f).let { p -> CircularProgressIndicator({ p }, Modifier.padding(end = 5.dp).size(12.dp), water.accent, 2.dp) }
                    if (s.explicit) Text("E", Modifier.padding(end = 5.dp).clip(RoundedCornerShape(3.dp)).background(water.line).padding(horizontal = 4.dp), water.soft, style = Type.tiny)
                    Text(sub, color = water.soft, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (!ticks) { trail?.invoke(); Tap(Icons.Rounded.MoreVert, "Menu", water.soft, 20.dp) { nav.menu(s, within) } }
        }
    }
}

private val CARD = RoundedCornerShape(18.dp, 18.dp, 4.dp, 4.dp)
/** For what went wrong */
val alarm: Color @Composable get() = if (water.dark) Color(0xFFFF9C9C) else Color(0xFFB3261E)

/** An album, playlist or artist as a tile. */
@Composable
fun Tile(c: Card, nav: Nav, wide: Dp = 150.dp, modifier: Modifier = Modifier) {
    val round = c.kind == Kind.Artist
    Column(modifier.width(wide).clip(CARD).combinedClickable(onLongClick = { nav.card(c) }) { nav.open(c) }, horizontalAlignment = if (round) Alignment.CenterHorizontally else Alignment.Start) {
        Box {
            Cover(c.cover, Modifier.size(wide), if (round) CircleShape else RoundedCornerShape(18.dp), 400)
            if (c.play != null && !round) Box(Modifier.align(Alignment.BottomEnd).padding(8.dp).size(36.dp).clip(CircleShape).background(Color(0xB3041A45)).clickable { Now.list(c.play, c.title) }, Alignment.Center) { Sym(Icons.Rounded.PlayArrow, "Putar ${c.title}", 22.dp, Color.White) }
        }
        Text(c.title, Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp), water.text, style = Type.action, maxLines = if (round) 1 else 2, overflow = TextOverflow.Ellipsis, textAlign = if (round) TextAlign.Center else TextAlign.Start)
        if (c.sub.isNotEmpty()) Text(c.sub, Modifier.padding(horizontal = 2.dp), water.soft, style = Type.small, maxLines = if (round) 1 else 2, overflow = TextOverflow.Ellipsis, textAlign = if (round) TextAlign.Center else TextAlign.Start)
    }
}

/** The same as a row. */
@Composable
fun CardRow(c: Card, nav: Nav, sub: String = c.sub, onLong: () -> Unit = { nav.card(c) }, onClick: () -> Unit = { nav.open(c) }) = Row(Modifier.fillMaxWidth().combinedClickable(onLongClick = onLong, onClick = onClick).padding(start = 16.dp, end = 4.dp, top = 7.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
    Cover(c.cover, Modifier.size(58.dp), if (c.kind == Kind.Artist) CircleShape else RoundedCornerShape(12.dp))
    Column(Modifier.weight(1f).padding(start = 12.dp)) { Text(c.title, color = water.text, style = Type.head, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(sub.ifEmpty { when (c.kind) { Kind.Artist -> "Artis"; Kind.Album -> "Album"; else -> "Playlist" } }, color = water.soft, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    Tap(Icons.Rounded.MoreVert, "Menu", water.soft, 20.dp, onClick = onLong)
}

/** A video or an episode as a wide tile. */
@Composable
fun VideoTile(s: Song, nav: Nav, wide: Dp = 230.dp, square: Boolean = false, onClick: () -> Unit) = Column(Modifier.width(wide).clip(CARD).combinedClickable(onLongClick = { nav.menu(s, null) }, onClick = onClick)) {
    Cover(s.cover, Modifier.width(wide).aspectRatio(if (square) 1f else 16f / 9), RoundedCornerShape(16.dp), 400)
    Text(s.title, Modifier.padding(top = 8.dp), if (Now.song?.id == s.id) water.accent else water.text, style = Type.action, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Text(listOf(s.by, s.plays).filter { it.isNotEmpty() }.joinToString("  ·  "), color = water.soft, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
