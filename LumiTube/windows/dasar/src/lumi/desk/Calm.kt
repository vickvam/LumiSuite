package lumi.desk

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.sin

/** On a computer whatever moves has the whole window drawn anew, so water that never stops may cost only a little:
 *  it moves thirty times a second instead of at the screen's own rate, and not at all where nobody sees it. */
object Calm {
    /** Minimized, or only a sign beside the clock */
    @Volatile var away = false
    /** This computer can't keep up: the large waves lie still, everything else goes on */
    var slow by mutableStateOf(false)

    suspend fun each(large: Boolean = false, f: (Long) -> Unit) {
        var last = 0L; var sum = 0L; var n = 0
        while (true) {
            delay(30)
            if (away) { last = 0; continue }
            withFrameNanos { now ->
                if (large && last != 0L) { sum += (now - last).coerceAtMost(300_000_000); n++ }
                last = now; f(now)
            }
            if (n == 60) { if (sum / n > 90_000_000) { slow = true; Log.w("laju", "ombak latar diistirahatkan: ${sum / n / 1_000_000} ms tiap gambar") }; n = 0; sum = 0 }
        }
    }

    /** How long opening took and what draws, for when somebody finds it slow */
    fun opened(w: ComposeWindow, what: String) = runCatching {
        val since = ProcessHandle.current().info().startInstant().map { java.time.Duration.between(it, java.time.Instant.now()).toMillis() }.orElse(-1)
        val g = w.graphicsConfiguration; val m = g.device.displayMode
        Log.w("laju", "$what setelah $since ms; ${w.renderApi}, layar ${m.width}x${m.height} ${m.refreshRate} Hz ${(g.defaultTransform.scaleX * 100).toInt()}%, ${Runtime.getRuntime().availableProcessors()} inti")
    }
}

/** Lists make what comes next ready a little ahead, so it isn't built in the moment it scrolls into sight. */
@OptIn(ExperimentalFoundationApi::class)
fun listState() = LazyListState(LazyLayoutCacheWindow(ahead = 500.dp, behind = 300.dp))

/** The slow waves at the top of the home page. Each is drawn once, longer than the window by one of its waves, and then only pushed along. */
private object Swell {
    var turn by mutableFloatStateOf(0f)
    private var seen = 0L
    fun flow(now: Long) { val gap = ((now - seen) / 1e6f).coerceIn(0f, 100f); seen = now; turn = (turn + gap / 14_000) % 1f }
}
private class Strip(val image: Image, val top: Float, val wide: Float, val tall: Float, val period: Float)
private val soft = FilterMipmap(FilterMode.LINEAR, MipmapMode.NONE)

@Composable
fun Modifier.swell(color: Color, alpha: Float): Modifier {
    val seen = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(seen, Calm.slow) { if (seen && !Calm.slow) Calm.each(true) { Swell.flow(it) } }
    return drawWithCache {
        val strips = if (size.width < 2) emptyList() else (0..2).map { i ->
            val y0 = 120.dp.toPx() + i * 46.dp.toPx(); val high = (10 + i * 5).dp.toPx(); val lead = high + 2
            val period = size.width / (1f + i * 0.35f); val wide = size.width + period; val tall = lead + 260.dp.toPx()
            // half as fine is enough for something this soft
            val b = ImageBitmap(ceil(wide / 2).toInt(), ceil(tall / 2).toInt())
            CanvasDrawScope().draw(this, layoutDirection, Canvas(b), Size(b.width.toFloat(), b.height.toFloat())) {
                val path = Path(); path.moveTo(0f, tall / 2)
                var x = 0f; while (x <= b.width) { path.lineTo(x, (lead + sin(x * 2 / period * 2 * PI.toFloat() + i) * high) / 2); x += 3f }
                path.lineTo(b.width.toFloat(), tall / 2); path.close()
                drawPath(path, Brush.verticalGradient(listOf(color.copy(alpha = alpha), Color.Transparent), (lead - 20.dp.toPx()) / 2, (lead + 240.dp.toPx()) / 2))
            }
            Strip(Image.makeFromBitmap(b.asSkiaBitmap().apply { setImmutable() }), y0 - lead, b.width * 2f, b.height * 2f, period)
        }
        onDrawBehind {
            strips.forEachIndexed { i, s ->
                val x = -s.period * (if (i == 1) 1 - Swell.turn else Swell.turn)
                drawIntoCanvas { it.nativeCanvas.drawImageRect(s.image, Rect.makeWH(s.image.width.toFloat(), s.image.height.toFloat()), Rect.makeXYWH(x, s.top, s.wide, s.tall), soft, null, true) }
            }
        }
    }
}

/** Runs through the app by itself and ends: what Java has loaded by then is kept beside the app when it's packed, so it opens quickly on every computer. */
fun rehearse(steps: List<() -> Unit>, leave: () -> Unit) {
    kotlin.concurrent.thread(isDaemon = true, name = "siapkan") {
        Thread.sleep(12_000)
        for (s in steps) { javax.swing.SwingUtilities.invokeLater { runCatching(s) }; Thread.sleep(2500) }
        javax.swing.SwingUtilities.invokeLater(leave)
    }
}
/** Out of sight at once, whatever still has to be put away */
fun vanish() = java.awt.Window.getWindows().forEach { w -> runCatching { w.isVisible = false } }
