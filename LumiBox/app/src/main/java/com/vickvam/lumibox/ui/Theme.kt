package com.vickvam.lumibox.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.TextStyle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vickvam.lumibox.Look
import com.vickvam.lumibox.R
import com.vickvam.lumibox.Store
import kotlin.math.PI
import kotlin.math.sin

/** The colors of water: light at the surface, deep blue below. */
@Immutable
class Water(val dark: Boolean, val top: Color, val mid: Color, val deep: Color, val text: Color, val soft: Color, val glass: Color, val line: Color, val accent: Color, val panel: Color) {
    val backdrop = Brush.verticalGradient(listOf(top, mid, deep))
    /** For buttons and progress. */
    val flow = Brush.linearGradient(listOf(Color(0xFF16B8F3), Color(0xFF1F7BFF), Color(0xFF2A4FE6)))
}

private val Night = Water(true, Color(0xFF0B3C8C), Color(0xFF07225A), Color(0xFF030F2C), Color(0xFFF0F8FF), Color(0xFFA6C1E4), Color(0x1F9CD0FF), Color(0x2E9CD0FF), Color(0xFF52CDFF), Color(0xFF0A2354))
private val Day = Water(false, Color(0xFFA9E0FF), Color(0xFFDDF2FF), Color(0xFFF5FBFF), Color(0xFF05214D), Color(0xFF456287), Color(0xB3FFFFFF), Color(0x330B4FD8), Color(0xFF0A5FE0), Color(0xFFEFF8FF))

val LocalWater = staticCompositionLocalOf { Night }
val water: Water @Composable get() = LocalWater.current

val Jakarta = FontFamily(
    Font(R.font.jakarta_regular, FontWeight.Normal), Font(R.font.jakarta_medium, FontWeight.Medium), Font(R.font.jakarta_semibold, FontWeight.SemiBold),
    Font(R.font.jakarta_bold, FontWeight.Bold), Font(R.font.jakarta_extrabold, FontWeight.ExtraBold),
)

object Type {
    val big = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.3).sp)
    val title = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp)
    val head = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp)
    /** The name of a film on its poster */
    val name = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, lineHeight = 15.sp, letterSpacing = (-0.2).sp)
    val body = TextStyle(fontFamily = Jakarta, fontSize = 14.sp, lineHeight = 20.sp)
    val action = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp)
    val small = TextStyle(fontFamily = Jakarta, fontSize = 12.sp, lineHeight = 16.sp)
    val tiny = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp)
}

@Composable
fun isDark() = when (Store.settings.look) { Look.Dark -> true; Look.Light -> false; Look.System -> isSystemInDarkTheme() }

@Composable
fun LumiTheme(dark: Boolean = isDark(), content: @Composable () -> Unit) {
    val w = if (dark) Night else Day
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = w.accent, onPrimary = if (dark) Color(0xFF00233F) else Color.White, background = w.deep, onBackground = w.text, surface = w.panel, onSurface = w.text, onSurfaceVariant = w.soft,
        surfaceContainer = w.panel, surfaceContainerHigh = w.panel, surfaceContainerLow = w.panel, surfaceContainerHighest = if (dark) Color(0xFF15356F) else Color(0xFFD3E9FC), outline = w.soft, outlineVariant = w.line,
        secondaryContainer = if (dark) Color(0xFF15417F) else Color(0xFFCBE8FF), onSecondaryContainer = w.text,
    )
    MaterialTheme(scheme, typography = Typography(bodyLarge = Type.body, bodyMedium = Type.body, titleLarge = Type.title, labelLarge = Type.action, headlineSmall = Type.title)) {
        CompositionLocalProvider(LocalWater provides w, content = content)
    }
}

/** Moving water that goes on from where it was: stopped, covered or drawn elsewhere, it never starts over. `period`: one round, in milliseconds. */
class Current(private val period: Int) {
    var turn by mutableFloatStateOf(0f); private set
    private var seen = 0L
    /** Once for each picture drawn, however many places show it. After a time unseen it simply goes on. */
    fun flow(now: Long, force: Float) {
        val gap = ((now - seen) / 1e6f).coerceAtMost(60f)
        if (gap <= 0f) return
        seen = now
        turn = (turn + gap / period * force * 2 * PI.toFloat()) % (2 * PI.toFloat())
    }

    /** How strong it is, 0 to 1: it calms down when stopped, and swells when it goes on. */
    @Composable
    fun force(on: Boolean): State<Float> {
        val force = animateFloatAsState(if (on) 1f else 0f, tween(if (on) 450 else 350), label = "force")
        val going by remember { derivedStateOf { force.value > 0.002f } }
        LaunchedEffect(on || going) { if (on || going) while (true) withFrameNanos { flow(it, force.value) } }
        return force
    }
}
/** The water of the time line, of the home page */
val Sea = Current(1600)
private val Swell = Current(14_000)

/** The gradient behind everything; with slow waves near the top in the balanced mode. */
@Composable
fun Modifier.backdrop(waves: Boolean = false): Modifier {
    val w = water
    if (!waves || Store.fast) return drawBehind { drawRect(w.backdrop) }
    Swell.force(true)
    return drawWithCache {
        val path = Path()
        val step = size.width / 24
        onDrawBehind {
            drawRect(w.backdrop)
            for (i in 0..2) {
                val y0 = 120.dp.toPx() + i * 46.dp.toPx()
                path.rewind()
                path.moveTo(0f, y0)
                for (k in 0..24) path.lineTo(k * step, y0 + sin(k / 24f * 2 * PI.toFloat() * (1f + i * 0.35f) + Swell.turn * (if (i == 1) -1 else 1) + i) * (10 + i * 5).dp.toPx())
                path.lineTo(size.width, y0 + 260.dp.toPx()); path.lineTo(0f, y0 + 260.dp.toPx()); path.close()
                drawPath(path, Brush.verticalGradient(listOf((if (w.dark) Color(0xFF3FB6FF) else Color.White).copy(alpha = if (w.dark) 0.10f else 0.34f), Color.Transparent), y0 - 20.dp.toPx(), y0 + 240.dp.toPx()))
            }
        }
    }
}

/** For what stays in place while the page moves under it: the piece of the backdrop that is behind it, so no edge shows. */
@Composable
fun Modifier.backdropHere(): Modifier {
    val w = water
    var y by remember { mutableFloatStateOf(0f) }
    var tall by remember { mutableFloatStateOf(1f) }
    return onGloballyPositioned { y = it.positionInRoot().y; tall = it.findRootCoordinates().size.height.toFloat() }
        .drawBehind { drawRect(Brush.verticalGradient(listOf(w.top, w.mid, w.deep), -y, tall - y)) }
}

/** A line of water: still when paused. */
fun wave(path: Path, from: Float, to: Float, y: Float, high: Float, long: Float, turn: Float) {
    path.rewind()
    path.moveTo(from, y)
    var x = from
    while (x < to) { x = minOf(x + 4f, to); val ease = minOf((x - from) / long, (to - x) / long, 1f).coerceAtLeast(0f); path.lineTo(x, y + sin((x / long) * 2 * PI.toFloat() - turn) * high * ease) }
}

