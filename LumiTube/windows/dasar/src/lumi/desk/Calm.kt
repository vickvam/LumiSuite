package lumi.desk

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.round
import kotlin.math.sin

/** On a computer whatever moves has the whole window drawn anew, so water that never stops may cost only a little:
 *  it moves thirty times a second instead of at the screen's own rate, and not at all where nobody sees it. */
object Calm {
    /** Minimized, or only a sign beside the clock */
    @Volatile var away = false
    /** When the mouse or the keyboard was last used: left alone, the large waves come to rest, and then nothing is drawn at all */
    @Volatile var touched = System.nanoTime()
    internal fun rested() = (System.nanoTime() - touched) / 1e9f
    /** This computer can't keep up: the large waves lie still, everything else goes on */
    var slow by mutableStateOf(false)

    suspend fun each(f: (Long) -> Unit) { while (true) { delay(30); if (!away) withFrameNanos(f) } }

    /** How long opening took and what draws, for when somebody finds it slow */
    fun mark(what: String) { Log.w("laju", "$what setelah ${age()} ms") }
    private fun age() = ProcessHandle.current().info().startInstant().map { java.time.Duration.between(it, java.time.Instant.now()).toMillis() }.orElse(-1)
    /** The window's own machinery is made ready while the app reads its data */
    fun ahead() { kotlin.concurrent.thread(isDaemon = true, name = "siap") { runCatching { java.awt.Toolkit.getDefaultToolkit().screenSize; org.jetbrains.skiko.Library.load(); org.jetbrains.skia.FontMgr.default.familiesCount } } }
    fun opened(w: ComposeWindow, what: String) = runCatching {
        val g = w.graphicsConfiguration; val m = g.device.displayMode
        Log.w("laju", "$what setelah ${age()} ms; ${w.renderApi}, layar ${m.width}x${m.height} ${m.refreshRate} Hz ${(g.defaultTransform.scaleX * 100).toInt()}%, ${Runtime.getRuntime().availableProcessors()} inti")
    }
}

/** Lists make what comes next ready a little ahead, so it isn't built in the moment it scrolls into sight. */
@OptIn(ExperimentalFoundationApi::class)
fun listState() = LazyListState(LazyLayoutCacheWindow(ahead = 500.dp, behind = 300.dp))

private val soft = FilterMipmap(FilterMode.LINEAR, MipmapMode.NONE)
private fun drawn(wide: Int, tall: Int, f: DrawScope.() -> Unit): Image {
    val b = ImageBitmap(wide.coerceAtLeast(1), tall.coerceAtLeast(1))
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(b), Size(b.width.toFloat(), b.height.toFloat()), f)
    return Image.makeFromBitmap(b.asSkiaBitmap().apply { setImmutable() })
}
private fun DrawScope.put(i: Image, x: Float, y: Float, wide: Float, tall: Float) = drawIntoCanvas { it.nativeCanvas.drawImageRect(i, Rect.makeWH(i.width.toFloat(), i.height.toFloat()), Rect.makeXYWH(x, y, wide, tall), soft, null, true) }

/** The gradient behind a page. It stands behind everything and is drawn with every picture, so it's worked out once and then only laid down.
 *  `from` and `tall`: the piece of it that shows, for what stands somewhere on the page. */
fun Modifier.depth(brush: Brush, from: () -> Float = { 0f }, tall: (() -> Float)? = null): Modifier = drawWithCache {
    val i = drawn(2, 512) { drawRect(brush) }
    onDrawBehind { clipRect { put(i, 0f, -from(), size.width, tall?.invoke() ?: size.height) } }
}

/** The same gradient with slow waves near its top. Page and waves are put together away from the window, half as fine, which is enough for something this soft;
 *  the window only gets one finished picture. */
@Composable
fun Modifier.swell(brush: Brush, color: Color, alpha: Float): Modifier {
    val seen = LocalWindowInfo.current.isWindowFocused
    val d = LocalDensity.current
    var size by remember { mutableStateOf(IntSize.Zero) }
    val sea = remember(brush, color, size, d) { if (size.width < 2 || size.height < 2) null else Sea(brush, color, alpha, size, d.density) }
    var shown by remember { mutableStateOf<Image?>(null) }
    LaunchedEffect(sea, seen, Calm.slow) {
        if (sea == null) return@LaunchedEffect
        var sum = 0L; var n = 0; var last = System.nanoTime()
        do {
            val i = withContext(Dispatchers.Default) { sea.at(Sea.turn) }
            val t = System.nanoTime()
            withFrameNanos { val old = shown; shown = i; old?.close() }
            sum += (System.nanoTime() - t).coerceAtMost(400_000_000)
            if (++n == 60) { if (sum / n > 80_000_000) { Calm.slow = true; Log.w("laju", "ombak latar diistirahatkan: menunggu ${sum / n / 1_000_000} ms tiap gambar") }; n = 0; sum = 0 }
            delay(36); while (Calm.away || Calm.rested() > 12f) { delay(120); last = System.nanoTime() }
            val now = System.nanoTime(); Sea.turn = (Sea.turn + ((now - last) / 1e6f).coerceAtMost(120f) / 14_000 * ((12f - Calm.rested()) / 2).coerceIn(0f, 1f)) % 1f; last = now
        } while (seen && !Calm.slow)
    }
    return onSizeChanged { size = it }.depth(brush).drawBehind { shown?.let { put(it, 0f, 0f, this.size.width, this.size.height) } }
}
private class Sea(brush: Brush, color: Color, alpha: Float, size: IntSize, dp: Float) {
    private class Strip(val image: Image, val top: Float, val period: Float)
    private val wide = size.width / 2; private val tall = size.height / 2
    private val ground = drawn(wide, tall) { drawRect(brush) }
    // each wave is drawn once, longer than the window by one of its lengths, and then only pushed along
    private val strips = (0..2).map { i ->
        val high = (10 + i * 5) * dp / 2; val lead = high + 1; val period = wide / (1f + i * 0.35f)
        val b = drawn(ceil(wide + period).toInt() + 1, ceil(lead + 130 * dp).toInt()) {
            val path = Path(); path.moveTo(0f, this.size.height)
            var x = 0f; while (x <= this.size.width + 3) { path.lineTo(x, lead + sin(x / period * 2 * PI.toFloat() + i) * high); x += 3f }
            path.lineTo(this.size.width + 3, this.size.height); path.close()
            drawPath(path, Brush.verticalGradient(listOf(color.copy(alpha = alpha), Color.Transparent), lead - 10 * dp, lead + 120 * dp))
        }
        Strip(b, (120 + i * 46) * dp / 2 - lead, period)
    }
    fun at(turn: Float): Image {
        val s = Surface.makeRaster(ImageInfo.makeN32(wide.coerceAtLeast(1), tall.coerceAtLeast(1), ColorAlphaType.OPAQUE))
        // on whole points, so everything is only copied
        s.canvas.drawImage(ground, 0f, 0f)
        strips.forEachIndexed { i, w -> s.canvas.drawImage(w.image, -round(w.period * (if (i == 1) 1 - turn else turn)), round(w.top)) }
        return s.makeImageSnapshot().also { s.close() }
    }
    companion object { @Volatile var turn = 0f }
}

/** What is wholly behind something else isn't drawn. */
fun Modifier.unseen(on: () -> Boolean) = drawWithContent { if (!on()) drawContent() }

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
