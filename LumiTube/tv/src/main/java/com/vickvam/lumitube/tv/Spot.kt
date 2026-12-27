@file:OptIn(ExperimentalFoundationApi::class)
package com.vickvam.lumitube.tv

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vickvam.lumitube.Store
import com.vickvam.lumitube.ui.Sym
import com.vickvam.lumitube.ui.Type
import com.vickvam.lumitube.ui.water
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val FIRST = "first"

/** Where the remote is. A page that is opened again gives the focus back to what had it. */
object Focus {
    var holder: FocusRequester? = null
    /** The key of what should take the focus as soon as it's there; FIRST: whatever offers itself as the page's first */
    private var want by mutableStateOf<String?>(FIRST)
    private var wantedAt = 0L
    /** When a key was last pressed */
    var keyAt = 0L
    var key = 0
    var wanted: String?
        get() = want
        set(v) { want = v; wantedAt = android.os.SystemClock.uptimeMillis() }
    /** Something got the focus. If it wasn't asked for and nobody pressed a key, it only came there by accident. */
    fun got(asked: Boolean) { if (asked || keyAt > wantedAt) want = null }
    private val last = HashMap<String, String>()
    fun left(page: String, key: String) { last[page] = key }
    fun enter(page: String) { wanted = last[page] ?: FIRST }
    fun forget(page: String) { last.remove(page) }
}

/** The page something stands on, for the focus. */
val LocalPage = staticCompositionLocalOf { "" }

private val OK = setOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BUTTON_A)
fun isOk(code: Int) = code in OK

/** Something the remote can stand on: it grows a little and gets a bright rim. OK presses it, OK held down opens its menu. */
@Composable
fun Spot(key: String?, onClick: () -> Unit, modifier: Modifier = Modifier, onLong: (() -> Unit)? = null, first: Boolean = false, shape: Shape = RoundedCornerShape(14.dp), zoom: Float = 1.06f, rim: Dp = 2.5.dp, say: String? = null, onFocus: (Boolean) -> Unit = {}, content: @Composable BoxScope.(Boolean) -> Unit) {
    val me = remember { FocusRequester() }
    var on by remember { mutableStateOf(false) }
    val page = LocalPage.current
    val click by rememberUpdatedState(onClick)
    val long by rememberUpdatedState(onLong)
    val told by rememberUpdatedState(onFocus)
    val wanted = Focus.wanted
    if (wanted != null && (key != null && wanted == key || first && wanted == FIRST)) LaunchedEffect(wanted) { var n = 0; while (n++ < 12 && !on && Focus.wanted == wanted) { withFrameNanos {}; runCatching { me.requestFocus() } } }
    val size = if (Store.fast) (if (on) zoom else 1f) else animateFloatAsState(if (on) zoom else 1f, tween(140), label = "zoom").value
    val armed = remember { booleanArrayOf(false) }
    Box(
        modifier.graphicsLayer { scaleX = size; scaleY = size }
            .focusRequester(me)
            .onFocusChanged {
                if (it.isFocused == on) return@onFocusChanged
                on = it.isFocused; armed[0] = false
                if (on) { Focus.got(Focus.wanted.let { w -> key != null && w == key || first && w == FIRST }); Focus.holder = me; if (key != null && Focus.wanted == null) Focus.left(page, key) }
                told(on)
            }
            .onKeyEvent { e ->
                val n = e.nativeKeyEvent
                if (!isOk(n.keyCode)) { if (n.keyCode == KeyEvent.KEYCODE_MENU && long != null) { if (n.action == KeyEvent.ACTION_UP) long?.invoke(); true } else false }
                else {
                    if (n.action == KeyEvent.ACTION_DOWN) { if (n.repeatCount == 0) armed[0] = true else if (armed[0] && long != null && (n.isLongPress || n.eventTime - n.downTime > 450)) { armed[0] = false; long?.invoke() } }
                    else if (n.action == KeyEvent.ACTION_UP && armed[0]) { armed[0] = false; click() }
                    true
                }
            }
            .focusable()
            .pointerInput(Unit) { detectTapGestures(onLongPress = { long?.invoke() }) { runCatching { me.requestFocus() }; click() } }
            .then(if (say != null) Modifier.semantics { contentDescription = say } else Modifier)
            .then(if (on && rim > 0.dp) Modifier.border(rim, if (water.dark) Color(0xFFDDF6FF) else Color(0xFF0A5FE0), shape) else Modifier)
            .clip(shape),
    ) { content(on) }
}

/** Something that lies over the rest: the remote stays inside till it's closed, then goes back to where it was. */
@Composable
fun Trap(onClose: () -> Unit, modifier: Modifier = Modifier, closable: Boolean = true, content: @Composable BoxScope.() -> Unit) {
    val before = remember { Focus.holder }
    val root = remember { FocusRequester() }
    BackHandler(closable) { onClose() }
    DisposableEffect(Unit) {
        Focus.wanted = FIRST
        onDispose { Store.scope.launch { delay(40); if (Focus.wanted == null || Focus.wanted == FIRST) { if (runCatching { before?.requestFocus() }.isFailure || before == null) Focus.wanted = FIRST } } }
    }
    LaunchedEffect(Unit) { runCatching { root.requestFocus() } }
    CompositionLocalProvider(LocalPage provides "over") {
        Box(modifier.focusRequester(root).focusProperties { onExit = { if (requestedFocusDirection == FocusDirection.Left || requestedFocusDirection == FocusDirection.Right || requestedFocusDirection == FocusDirection.Up || requestedFocusDirection == FocusDirection.Down) cancelFocusChange() } }.focusGroup().focusable(), content = content)
    }
}

/** A panel at the right with things to choose from. */
@Composable
fun SidePanel(title: String, onClose: () -> Unit, sub: String? = null, wide: Dp = 380.dp, dim: Boolean = true, list: LazyListScope.() -> Unit) = Trap(onClose, Modifier.fillMaxSize().then(if (dim) Modifier.background(Color(0x99020A1E)) else Modifier)) {
    Column(Modifier.align(Alignment.CenterEnd).width(wide).fillMaxHeight().clip(RoundedCornerShape(topStart = 26.dp, bottomStart = 26.dp)).background(water.panel).padding(top = 28.dp)) {
        Text(title, Modifier.padding(horizontal = 26.dp), water.text, style = Type.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (sub != null) Text(sub, Modifier.padding(start = 26.dp, end = 26.dp, top = 4.dp), water.soft, style = Type.small)
        Even { LazyColumn(Modifier.padding(top = 12.dp).fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = list) }
    }
}

/** What the remote stands on: bright in the dark theme, deep blue in the light one. */
val lit: Color @Composable get() = if (water.dark) Color(0xFFE2F6FF) else Color(0xFF0B3C8C)
val onLit: Color @Composable get() = if (water.dark) Color(0xFF04204E) else Color.White
val onLitSoft: Color @Composable get() = if (water.dark) Color(0xFF35557F) else Color(0xFFC4DCF7)

/** One line of a panel. */
@Composable
fun Row1(icon: ImageVector?, text: String, sub: String? = null, on: Boolean = false, first: Boolean = false, key: String? = text, onClick: () -> Unit) = Spot(key, onClick, Modifier.fillMaxWidth(), first = first, zoom = 1f, rim = 0.dp, shape = RoundedCornerShape(16.dp)) { f ->
    val ink = if (f) onLit else if (on) water.accent else water.text
    Row(Modifier.fillMaxWidth().background(if (f) lit else Color.Transparent).heightIn(min = 46.dp).padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        if (icon != null) Sym(icon, null, 21.dp, ink)
        Column(Modifier.weight(1f)) { Text(text, color = ink, style = Type.head, maxLines = 2, overflow = TextOverflow.Ellipsis); if (sub != null) Text(sub, color = if (f) onLitSoft else water.soft, style = Type.small, maxLines = 3, overflow = TextOverflow.Ellipsis) }
        if (on) Sym(Icons.Rounded.WaterDrop, "Dipilih", 17.dp, if (f) onLitSoft else water.accent)
    }
}

/** A button: glass, or filled; bright under the remote. */
@Composable
fun Button(text: String, icon: ImageVector? = null, strong: Boolean = false, first: Boolean = false, key: String? = text, modifier: Modifier = Modifier, onFocus: (Boolean) -> Unit = {}, onClick: () -> Unit) = Spot(key, onClick, modifier, first = first, zoom = 1.05f, rim = 0.dp, shape = RoundedCornerShape(21.dp), onFocus = onFocus) { f ->
    val w = water
    val ink = if (f) onLit else if (strong) Color.White else w.text
    Row(Modifier.then(if (f) Modifier.background(lit) else if (strong) Modifier.background(w.flow) else Modifier.background(w.glass)).heightIn(min = 40.dp).padding(horizontal = 17.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (icon != null) Sym(icon, null, 18.dp, ink)
        Text(text, color = ink, style = Type.action, maxLines = 1)
    }
}

/** What has the focus stands at the same height while the list moves under it. */
private val Upper = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = if (size > containerSize * 0.8f) offset else offset - (containerSize - size) * 0.32f
}
private val Side = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float { val m = containerSize * 0.07f; return if (offset < m) offset - m else if (offset + size > containerSize - m) offset + size - containerSize + m else 0f }
}
private val Middle = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = offset - (containerSize - size) * 0.45f
}
@Composable fun Even(content: @Composable () -> Unit) = CompositionLocalProvider(LocalBringIntoViewSpec provides Middle, content = content)
@Composable fun Pages(content: @Composable () -> Unit) = CompositionLocalProvider(LocalBringIntoViewSpec provides Upper, content = content)
@Composable fun Lane(content: @Composable () -> Unit) = CompositionLocalProvider(LocalBringIntoViewSpec provides Side, content = content)

/** What pages want to lie over everything, drawn by the shell. */
object Overs { val all = androidx.compose.runtime.mutableStateListOf<androidx.compose.runtime.State<@Composable () -> Unit>>() }
@Composable
fun Over(content: @Composable () -> Unit) { val now = rememberUpdatedState(content); DisposableEffect(Unit) { Overs.all += now; onDispose { Overs.all -= now } } }
