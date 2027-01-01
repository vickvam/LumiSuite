package com.vickvam.lumibox.ui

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
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.vickvam.lumibox.*
import com.vickvam.lumibox.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlin.math.abs

/** Where the app can go. */
sealed interface Place {
    data class Of(val film: Film) : Place
    data class Genre(val name: String) : Place
    /** A topic row of the home page, opened as its own list */
    data class Topic(val title: String, val films: List<Film>) : Place
    data object Find : Place
    /** "downloads", "list", "liked", "history", "files" */
    data class Own(val list: String) : Place
    data object Setup : Place
    data object People : Place
}

/** `menu`: the small page of a film when it's held down; `going`: it stands in "Lanjutkan Menonton". */
class Nav(val go: (Place) -> Unit, val back: () -> Unit, val menu: (Film, Boolean) -> Unit, val play: (Film, Episode?, String) -> Unit, val download: (Film, Episode?, String) -> Unit, val rate: (Film) -> Unit)
fun Nav.open(f: Film) = go(Place.Of(f))

/** Something of the catalogue, asked for once and kept while the app runs. */
class Load<T>(private val read: suspend () -> T) {
    var value by mutableStateOf<T?>(null)
    var problem by mutableStateOf<String?>(null); private set
    var busy by mutableStateOf(false); private set
    private var at = 0L
    private var job: Job? = null
    fun go(again: Boolean = false, done: () -> Unit = {}) {
        if (busy && !again || !again && value != null && System.currentTimeMillis() - at < 3 * 3600_000L) return done()
        busy = true; problem = null; job?.cancel()
        job = Store.scope.launch {
            runCatching { withTimeout(30_000) { read() } }.onSuccess { value = it; at = System.currentTimeMillis() }.onFailure { if (it is kotlinx.coroutines.CancellationException && it !is kotlinx.coroutines.TimeoutCancellationException) throw it; problem = if (it is kotlinx.coroutines.TimeoutCancellationException) "Terlalu lama tidak ada jawaban. Coba lagi." else whyNot(it) }
            busy = false; done()
        }
    }
    companion object {
        private val all = LinkedHashMap<String, Load<*>>()
        @Suppress("UNCHECKED_CAST") fun <T> of(key: String, read: suspend () -> T): Load<T> = all.getOrPut(key) { if (all.size > 60) all.remove(all.keys.first()); Load(read) } as Load<T>
        fun forget() = all.clear()
    }
}
/** Loads it when it's first seen, and again by itself once the internet is back. */
@Composable fun <T> Load<T>.wake(): Load<T> { LaunchedEffect(this, Store.online) { if (Store.online || value == null) go(again = Store.online && problem != null) }; return this }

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
@Composable fun Trouble(why: String, again: () -> Unit) = Empty(if (Store.online) "Belum bisa dimuat" else "Anda sedang offline", if (Store.online) why else "Yang sudah diunduh tetap bisa ditonton di halaman Saya.", "Coba lagi", again)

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

@Composable fun Panel(modifier: Modifier = Modifier, content: @Composable () -> Unit) = Box(modifier.clip(RoundedCornerShape(18.dp)).background(water.glass).border(1.dp, water.line, RoundedCornerShape(18.dp))) { content() }
/** A gauge that fills like water. */
@Composable fun Fill(part: Float, modifier: Modifier = Modifier) { val w = water; Canvas(modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(w.line)) { drawRect(w.flow, size = size.copy(width = size.width * part.coerceIn(0f, 1f))) } }

@Composable
fun NameDialog(title: String, start: String, onClose: () -> Unit, onDone: (String) -> Unit) {
    var name by remember { mutableStateOf(start) }
    AlertDialog(onClose, title = { Text(title) }, text = { OutlinedTextField(name, { name = it.take(20) }, singleLine = true, label = { Text("Nama") }) },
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


// ---------- films ----------

/** For what went wrong */
val alarm: Color @Composable get() = if (water.dark) Color(0xFFFF9C9C) else Color(0xFFB3261E)

/** A picture on water, so there's never a hole where one is missing. */
@Composable
fun Cover(url: String?, modifier: Modifier, shape: Shape = RoundedCornerShape(12.dp), title: String? = null) = Box(modifier.clip(shape).background(water.flow), Alignment.Center) {
    var broken by remember(url) { mutableStateOf(url == null) }
    if (broken) { if (title != null) Text(title, Modifier.padding(8.dp), Color.White, style = Type.action, textAlign = TextAlign.Center, maxLines = 4, overflow = TextOverflow.Ellipsis) else Image(painterResource(R.drawable.ic_stat), null, Modifier.fillMaxSize(0.4f), alpha = 0.85f) }
    else AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onError = { broken = true })
}

/** An upright picture: a tap opens the film, held down it shows its small page. */
@Composable
fun Poster(f: Film, nav: Nav, modifier: Modifier = Modifier.width(112.dp)) = Box(modifier.aspectRatio(2f / 3).semantics { contentDescription = f.title }.clip(RoundedCornerShape(12.dp)).combinedClickable(onLongClick = { nav.menu(f, false) }, onLongClickLabel = "Menu", onClickLabel = f.title) { nav.open(f) }) {
    Cover(f.poster ?: f.wide, Modifier.fillMaxSize(), RoundedCornerShape(12.dp), f.title)
    if (!f.titled && (f.poster ?: f.wide) != null) Box(Modifier.matchParentSize().background(SHADE), Alignment.BottomCenter) { Text(f.title, Modifier.padding(horizontal = 7.dp, vertical = 9.dp), Color.White, style = Type.name, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis) }
}
private val SHADE = androidx.compose.ui.graphics.Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xD9030F2C))

/** Year, age, length: what stands under a title. */
@Composable
fun Facts(f: Film, modifier: Modifier = Modifier, tint: Color = water.soft, extra: String? = null) = Row(modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    f.year?.let { Text("$it", color = tint, style = Type.small) }
    f.age?.let { Text(ageOf(it), Modifier.clip(RoundedCornerShape(4.dp)).border(1.dp, tint.copy(alpha = 0.5f), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp), tint, style = Type.tiny) }
    (f.amount.ifEmpty { null } ?: f.minutes?.let(::long))?.let { Text(it, color = tint, style = Type.small) }
    extra?.let { Text(it, color = tint, style = Type.small) }
}
/** "Lucu  ·  Hangat" */
@Composable fun Feels(words: List<String>, modifier: Modifier = Modifier, tint: Color = water.soft, align: TextAlign = TextAlign.Center) { if (words.isNotEmpty()) Text(words.take(4).joinToString("  ·  "), modifier, tint, style = Type.small, textAlign = align, maxLines = 1, overflow = TextOverflow.Ellipsis) }

/** A round button with its name under it. */
@Composable
fun Deed(icon: ImageVector, name: String, on: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) = Column(modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    // a small jump when it changes
    val size = remember { Animatable(1f) }
    var was by remember { mutableStateOf(on) }
    LaunchedEffect(on) { if (was != on && !Store.fast) { size.snapTo(0.6f); size.animateTo(1f, spring(0.4f, 500f)) }; was = on }
    Sym(icon, null, 26.dp, if (on) water.accent else water.text, Modifier.graphicsLayer { scaleX = size.value; scaleY = size.value })
    Text(name, Modifier.padding(top = 5.dp), if (on) water.accent else water.soft, style = Type.small, maxLines = 1)
}
fun rateIcon(r: Rate?) = when (r) { Rate.No -> Icons.Rounded.ThumbDown; Rate.Yes -> Icons.Rounded.ThumbUp; Rate.Love -> Icons.Rounded.Favorite; null -> Icons.Outlined.ThumbUp }

/** A round face for a profile: a drop of water that looks at you. */
@Composable
fun Face(p: Profile, size: Dp, modifier: Modifier = Modifier) = Canvas(modifier.size(size).clip(RoundedCornerShape(size * 0.26f))) {
    val c = FACES[p.face.mod(FACES.size)]
    drawRect(androidx.compose.ui.graphics.Brush.linearGradient(listOf(c.first, c.second)))
    val w = this.size.width
    val wave = androidx.compose.ui.graphics.Path().apply { moveTo(0f, w * 0.72f); cubicTo(w * 0.25f, w * 0.6f, w * 0.4f, w * 0.62f, w * 0.55f, w * 0.7f); cubicTo(w * 0.7f, w * 0.78f, w * 0.85f, w * 0.76f, w, w * 0.66f); lineTo(w, w); lineTo(0f, w); close() }
    drawPath(wave, Color.White.copy(alpha = 0.24f))
    val white = Color.White
    val line = w * 0.055f
    val style = androidx.compose.ui.graphics.drawscope.Stroke(line, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    when (p.face.mod(FACES.size) % 3) {
        0 -> { drawCircle(white, w * 0.055f, Offset(w * 0.34f, w * 0.42f)); drawCircle(white, w * 0.055f, Offset(w * 0.66f, w * 0.42f)) }
        1 -> { for (x in listOf(0.26f, 0.58f)) drawArc(white, 180f, 180f, false, Offset(w * x, w * 0.37f), Size(w * 0.16f, w * 0.13f), style = style) }
        else -> { drawCircle(white, w * 0.055f, Offset(w * 0.34f, w * 0.42f)); drawLine(white, Offset(w * 0.58f, w * 0.42f), Offset(w * 0.73f, w * 0.42f), line, androidx.compose.ui.graphics.StrokeCap.Round) }
    }
    drawArc(white, 20f, 140f, false, Offset(w * 0.32f, w * 0.4f), Size(w * 0.36f, w * 0.26f), style = style)
}
val FACES = listOf(Color(0xFF16B8F3) to Color(0xFF1F5BFF), Color(0xFF39D6C4) to Color(0xFF0B7FB8), Color(0xFF7DB4FF) to Color(0xFF3B4BE0), Color(0xFF0FA3E8) to Color(0xFF083C9C), Color(0xFF5FE0FF) to Color(0xFF1B8BE8), Color(0xFF8AA8FF) to Color(0xFF1A2F9E))
