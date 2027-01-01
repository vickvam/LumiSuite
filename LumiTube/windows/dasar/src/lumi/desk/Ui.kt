package lumi.desk

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.PointerMatcher
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Indication
import androidx.compose.foundation.clickable as pressed
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.onClick
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.launch

typealias Bitmap = ImageBitmap

lateinit var theContext: Context
val LocalContext = staticCompositionLocalOf { theContext }

/** Vibrations have no place on a computer. */
object View { fun performHapticFeedback(n: Int) = false }
val LocalView = staticCompositionLocalOf { View }
object HapticFeedbackConstants { const val LONG_PRESS = 0; const val CLOCK_TICK = 4 }

/** How large the part beside the menu is, for what counts with the width of a phone's screen. */
class Screen(val screenWidthDp: Int)
val LocalConfiguration = staticCompositionLocalOf { Screen(900) }

@Composable fun painterResource(path: String): Painter = androidx.compose.ui.res.painterResource(path)
fun Font(path: String, weight: FontWeight) = androidx.compose.ui.text.platform.Font(path, weight)

/** A short line at the bottom of the window. */
object Toast { var text by mutableStateOf<String?>(null); fun say(s: String) { text = s } }

// ---------- back: Esc, Alt and left, the mouse's back button ----------

object Back {
    internal class Way(var on: Boolean, var go: () -> Unit)
    internal val ways = mutableStateListOf<Way>()
    /** Menus and questions that are open: Esc is theirs then */
    var over by androidx.compose.runtime.mutableIntStateOf(0); internal set
    /** The latest one that's on takes it. */
    fun go(): Boolean { val w = ways.lastOrNull { it.on } ?: return false; w.go(); return true }
}
@Composable internal fun Over(close: () -> Unit) { DisposableEffect(Unit) { Back.over++; onDispose { Back.over-- } }; BackHandler(onBack = close) }
/** A question in the middle of the window. */
@Composable
fun AlertDialog(onDismissRequest: () -> Unit, confirmButton: @Composable () -> Unit, modifier: Modifier = Modifier, dismissButton: @Composable (() -> Unit)? = null, title: @Composable (() -> Unit)? = null, text: @Composable (() -> Unit)? = null, containerColor: Color = MaterialTheme.colorScheme.surface) {
    Over(onDismissRequest)
    androidx.compose.material3.AlertDialog(onDismissRequest, confirmButton, modifier, dismissButton, title = title, text = text, containerColor = containerColor)
}
@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    val way = remember { Back.Way(enabled, onBack) }
    way.on = enabled; way.go = onBack
    DisposableEffect(Unit) { Back.ways += way; onDispose { Back.ways -= way } }
}

// ---------- the mouse ----------

/** A click on nothing. No button for the keyboard, or the space bar in a field inside would press it. */
fun Modifier.onBare(go: () -> Unit = {}) = pointerInput(Unit) { detectTapGestures { go() } }

/** Where the mouse last was, for menus to stand beside it */
object Mouse { var at = Offset.Zero; internal var held = false }
fun Modifier.followed() = pointerInput(Unit) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); Calm.touched = System.nanoTime(); e.changes.firstOrNull()?.let { if (e.type == PointerEventType.Press) Mouse.at = it.position } } } }

/** The mouse shows a hand on whatever can be pressed. What only keeps clicks from what lies under it has no indication, and no hand. */
fun Modifier.hand(on: Boolean = true) = if (on) pointerHoverIcon(PointerIcon.Hand) else this
fun Modifier.clickable(enabled: Boolean = true, onClickLabel: String? = null, role: Role? = null, onClick: () -> Unit): Modifier = hand(enabled).pressed(enabled, onClickLabel, role, onClick = onClick)
fun Modifier.clickable(interactionSource: MutableInteractionSource?, indication: Indication?, enabled: Boolean = true, onClickLabel: String? = null, role: Role? = null, onClick: () -> Unit): Modifier =
    hand(enabled && indication != null).pressed(interactionSource, indication, enabled, onClickLabel, role, onClick)
@Composable fun TextButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) = androidx.compose.material3.TextButton(onClick, modifier.hand(enabled), enabled, content = content)
@Composable fun IconButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit) = androidx.compose.material3.IconButton(onClick, modifier.hand(enabled), enabled, content = content)
@Composable fun Switch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) = androidx.compose.material3.Switch(checked, onCheckedChange, modifier.hand(enabled && onCheckedChange != null), enabled = enabled)

@Composable fun Slider(value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, valueRange: ClosedFloatingPointRange<Float> = 0f..1f) = androidx.compose.material3.Slider(value, onValueChange, modifier.hand(enabled), enabled, valueRange)

/** Pulled down to load anew: that's for fingers. Here it's F5 and the button, and the wheel at the top brings up no sign. */
@Composable fun PullToRefreshBox(isRefreshing: Boolean, onRefresh: () -> Unit, modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) = Box(modifier, content = content)

/** On a phone something held opens its menu; here it's the right button. */
fun Modifier.combinedClickable(enabled: Boolean = true, onClickLabel: String? = null, onLongClickLabel: String? = null, onLongClick: (() -> Unit)? = null, onDoubleClick: (() -> Unit)? = null, onClick: () -> Unit): Modifier =
    clickable(enabled, onClickLabel, onClick = onClick).then(if (onLongClick != null) Modifier.onClick(matcher = PointerMatcher.mouse(PointerButton.Secondary), onClick = onLongClick) else Modifier)

/** A row that moves sideways, with arrows for a mouse without a sideways wheel. */
@Composable
fun LazyRow(modifier: Modifier = Modifier, state: LazyListState = rememberLazyListState(), contentPadding: PaddingValues = PaddingValues(0.dp), reverseLayout: Boolean = false, horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    verticalAlignment: Alignment.Vertical = Alignment.Top, flingBehavior: FlingBehavior = ScrollableDefaults.flingBehavior(), userScrollEnabled: Boolean = true, content: LazyListScope.() -> Unit) {
    val over = remember { MutableInteractionSource() }
    val here by over.collectIsHoveredAsState()
    val scope = rememberCoroutineScope()
    Box(modifier.hoverable(over)) {
        androidx.compose.foundation.lazy.LazyRow(Modifier, state, contentPadding, reverseLayout, horizontalArrangement, verticalAlignment, flingBehavior, userScrollEnabled, content = content)
        if (here) {
            fun go(by: Float) { scope.launch {
                // comes to rest with one of them at the edge
                val i = state.layoutInfo
                val wide = i.viewportSize.width * 0.85f
                val to = if (by > 0) i.visibleItemsInfo.lastOrNull { it.offset <= wide && it.offset > 0 }?.offset?.toFloat() ?: wide else -wide
                state.animateScrollBy(to, tween(360))
            } }
            if (state.canScrollBackward) Arrow(Modifier.align(Alignment.CenterStart), false) { go(-1f) }
            if (state.canScrollForward) Arrow(Modifier.align(Alignment.CenterEnd), true) { go(1f) }
        }
    }
}
/** Pages beside each other inside a page, with the same arrows. */
@Composable
fun Turning(state: androidx.compose.foundation.pager.PagerState, modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(0.dp), pageSize: androidx.compose.foundation.pager.PageSize = androidx.compose.foundation.pager.PageSize.Fill, beyondViewportPageCount: Int = 0, pageSpacing: androidx.compose.ui.unit.Dp = 0.dp,
    verticalAlignment: Alignment.Vertical = Alignment.Top, flingBehavior: androidx.compose.foundation.gestures.TargetedFlingBehavior = androidx.compose.foundation.pager.PagerDefaults.flingBehavior(state), page: @Composable (Int) -> Unit) {
    val over = remember { MutableInteractionSource() }
    val here by over.collectIsHoveredAsState()
    val scope = rememberCoroutineScope()
    Box(modifier.hoverable(over)) {
        androidx.compose.foundation.pager.HorizontalPager(state, Modifier.fillMaxWidth(), contentPadding, pageSize, beyondViewportPageCount, pageSpacing, verticalAlignment, flingBehavior) { page(it) }
        val many = state.layoutInfo.visiblePagesInfo.size.coerceAtLeast(2) - 1
        fun go(by: Int) { scope.launch { state.animateScrollToPage((state.currentPage + by).coerceIn(0, state.pageCount - 1)) } }
        if (here && state.canScrollBackward) Arrow(Modifier.align(Alignment.CenterStart), false) { go(-many) }
        if (here && state.canScrollForward) Arrow(Modifier.align(Alignment.CenterEnd), true) { go(many) }
    }
}
@Composable
private fun Arrow(m: Modifier, on: Boolean, go: () -> Unit) = Box(m.padding(horizontal = 6.dp).shadow(8.dp, CircleShape).size(34.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface).border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape).clickable(onClick = go), Alignment.Center) {
    Icon(if (on) Icons.Rounded.ChevronRight else Icons.Rounded.ChevronLeft, if (on) "Geser ke kanan" else "Geser ke kiri", Modifier.size(24.dp), MaterialTheme.colorScheme.onSurface)
}

// ---------- menus ----------

/** Nothing moves */
var still: () -> Boolean = { false }
class SheetState
@Composable fun rememberModalBottomSheetState(skipPartiallyExpanded: Boolean = true) = remember { SheetState() }

/** What is a sheet from below on a phone: here a panel beside the place that was clicked, whole within the window. */
@Composable
fun ModalBottomSheet(onDismissRequest: () -> Unit, modifier: Modifier = Modifier, sheetState: SheetState? = null, containerColor: Color = MaterialTheme.colorScheme.surface, contentColor: Color = MaterialTheme.colorScheme.onSurface, shape: Shape? = null, content: @Composable ColumnScope.() -> Unit) {
    val at = remember { Mouse.at }
    Over(onDismissRequest)
    var room by remember { mutableStateOf(IntSize(1000, 700)) }
    val place = remember { object : PopupPositionProvider {
        override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
            room = windowSize
            val x = at.x.toInt().let { if (it + popupContentSize.width + 12 > windowSize.width) it - popupContentSize.width else it }
            val y = at.y.toInt().let { if (it + popupContentSize.height + 12 > windowSize.height) windowSize.height - popupContentSize.height - 12 else it }
            return IntOffset(x.coerceIn(12, (windowSize.width - popupContentSize.width - 12).coerceAtLeast(12)), y.coerceAtLeast(12))
        }
    } }
    Popup(place, onDismissRequest, PopupProperties(focusable = true)) {
        val come = remember { Animatable(if (still()) 1f else 0f) }
        LaunchedEffect(Unit) { come.animateTo(1f, tween(140)) }
        val s = RoundedCornerShape(18.dp)
        val tall = with(androidx.compose.ui.platform.LocalDensity.current) { (room.height - 24).coerceAtLeast(200).toDp() }
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Column(modifier.graphicsLayer { alpha = come.value; val k = 0.96f + 0.04f * come.value; scaleX = k; scaleY = k }.padding(6.dp).shadow(16.dp, s).width(360.dp).heightIn(max = tall).clip(s).background(containerColor).border(1.dp, MaterialTheme.colorScheme.outlineVariant, s).semantics { contentDescription = "Menu" }.padding(top = 12.dp)) { content() }
        }
    }
}
