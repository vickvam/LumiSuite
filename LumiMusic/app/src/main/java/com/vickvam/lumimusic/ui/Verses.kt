package com.vickvam.lumimusic.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.vickvam.lumimusic.Now
import com.vickvam.lumimusic.Store
import com.vickvam.lumimusic.yt.Verse
import com.vickvam.lumimusic.yt.Words
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/** The time in the song for each picture drawn. The player's own clock goes in small steps; this one runs with the screen and is only nudged towards it. */
@Composable
private fun beat(run: Boolean = true): State<Double> {
    val t = remember { mutableDoubleStateOf(Now.here()) }
    // Now.at too, so a jump while it's paused is seen
    LaunchedEffect(run, Now.playing, if (Now.playing) 0.0 else Now.at) {
        t.doubleValue = Now.here()
        var last = 0L
        while (run && Now.playing) withFrameNanos { n ->
            val step = if (last == 0L) 0.0 else (n - last) / 1e9
            last = n
            val on = t.doubleValue + step * Now.speed
            val off = Now.here() - on
            t.doubleValue = if (abs(off) > 0.25) Now.here() else on + off * (step * 3).coerceAtMost(1.0)
        }
    }
    return t
}

/** Which line is sung, seen the moment it changes. */
@Composable
fun lineNow(all: List<Verse>): Int {
    var i by remember(all) { mutableIntStateOf(Words.lineAt(all, Now.here())) }
    LaunchedEffect(all, Now.playing, if (Now.playing) 0.0 else Now.at) {
        i = Words.lineAt(all, Now.here())
        while (Now.playing) withFrameNanos { i = Words.lineAt(all, Now.here()) }
    }
    return i
}

/** A word on the screen: `ink` is the word itself and `shine` the light behind it, each kept as a picture that is only moved. Along the line, taken as one long row, it reaches from `from` to `to`. */
private class Drop(val ink: GraphicsLayer, val shine: GraphicsLayer?, val x: Float, val from: Float, val to: Float)

/** Where the singing is along that row at a time in the song. */
private class Course(private val at: DoubleArray, private val to: FloatArray) {
    fun of(t: Double): Float {
        if (t <= at[0]) return to[0]
        for (i in 1 until at.size) if (t < at[i]) { val span = at[i] - at[i - 1]; return if (span <= 0) to[i] else to[i - 1] + (to[i] - to[i - 1]) * ((t - at[i - 1]) / span).toFloat() }
        return to.last()
    }
}
private class Drawn(val drops: List<Drop>, val course: Course)

private const val UNSUNG = 0.36f

/** A line that's sung: light flows through its letters without a stop, and a low, wide wave goes along with it. `on` fades it in and out. */
@Composable
fun SungLine(v: Verse, style: TextStyle, modifier: Modifier = Modifier, on: Boolean = true, lines: Int = Int.MAX_VALUE) {
    val w = water
    val lively = !Store.fast
    val here by animateFloatAsState(if (on) 1f else 0f, tween(if (lively) 420 else 0, easing = FastOutSlowInEasing), label = "here")
    val live by remember { derivedStateOf { here > 0f } }
    var lay by remember(v, style) { mutableStateOf<TextLayoutResult?>(null) }
    if (!on && !live) { Text(v.text, modifier, w.text, style = style, maxLines = lines, overflow = TextOverflow.Ellipsis); return }

    val t = beat()
    val d = LocalDensity.current; val way = LocalLayoutDirection.current
    val shop = LocalGraphicsContext.current
    val ruler = rememberTextMeasurer(0)
    val em = with(d) { style.fontSize.toPx() }
    val pad = with(d) { 16.dp.toPx() }
    val drawn = remember(lay, w, lively) { lay?.let { l -> build(v, l, style, w, lively, em, pad, d, way, shop, ruler) } }
    DisposableEffect(drawn) { onDispose { drawn?.drops?.forEach { x -> shop.releaseGraphicsLayer(x.ink); x.shine?.let(shop::releaseGraphicsLayer) } } }

    // the light follows the words softly, so a pause between two of them is a slowing down and not a halt
    val head = remember(drawn) { mutableFloatStateOf(drawn?.course?.of(t.value + EASE) ?: 0f) }
    LaunchedEffect(drawn, Now.playing, if (Now.playing) 0.0 else Now.at) {
        val c = drawn?.course ?: return@LaunchedEffect
        if (!Now.playing) { head.floatValue = c.of(Now.here() + EASE); return@LaunchedEffect }
        var last = 0L; var was = t.value
        while (true) withFrameNanos { n ->
            val step = if (last == 0L) 0.0 else (n - last) / 1e9
            last = n
            val now = t.value
            val goal = c.of(now + EASE)
            head.floatValue = if (abs(now - was) > 0.4) goal else head.floatValue + (goal - head.floatValue) * (1 - exp(-step / EASE)).toFloat()
            was = now
        }
    }
    val paint = remember { Paint() }
    Text(v.text, modifier.drawWithContent {
        val all = drawn?.drops
        if (all.isNullOrEmpty()) return@drawWithContent drawContent()
        val k = here; val s = head.floatValue
        val edge = em * 0.9f; val tail = em * 2.6f; val high = 2.6f.dp.toPx() * k
        val dim = 1f + (UNSUNG - 1f) * k
        val fresh = lerp(w.text, w.accent, 0.75f * k)
        for (x in all) {
            val mid = (x.from + x.to) / 2
            // a wave about five letters wide on both sides, with the singing at its top
            val swell = if (!lively) 0f else cos(PI / 2 * (abs(s - mid) / ((x.to - x.from) / 2 + em * 2.4f)).coerceAtMost(1f)).toFloat().let { it * it }
            val up = -high * swell
            x.shine?.let { l ->
                val lit = ((s - x.from) / (x.to - x.from).coerceAtLeast(1f)).coerceIn(0f, 1f)
                val a = 0.75f * k * lit * swell * swell
                if (a > 0.01f) { l.alpha = a; l.translationY = up; drawLayer(l) }
            }
            x.ink.translationY = up
            if (x.from >= s + edge) { x.ink.alpha = dim; drawLayer(x.ink) }
            else if (x.to <= s - edge - tail) { x.ink.alpha = 1f; drawLayer(x.ink) }
            else {
                x.ink.alpha = 1f
                // from the long row back to where the word stands
                val o = x.x - x.from
                val left = x.ink.topLeft.x.toFloat(); val top = x.ink.topLeft.y.toFloat() + up - 1; val right = left + x.ink.size.width; val bottom = top + x.ink.size.height + 2
                drawContext.canvas.saveLayer(Rect(left, top, right, bottom), paint)
                drawLayer(x.ink)
                val a = s - edge - tail; val whole = tail + 2 * edge
                drawRect(Brush.horizontalGradient(0f to w.text, tail / whole to fresh, 1f to w.text.copy(alpha = dim), startX = a + o, endX = a + o + whole), Offset(left, top), Size(right - left, bottom - top), blendMode = BlendMode.SrcIn)
                drawContext.canvas.restore()
            }
        }
    }, w.text, style = style, maxLines = lines, overflow = TextOverflow.Ellipsis, onTextLayout = { lay = it })
}
/** How far behind the words the light trails, in seconds; it's sent off as much earlier. */
private const val EASE = 0.09

private fun build(v: Verse, l: TextLayoutResult, style: TextStyle, w: Water, lively: Boolean, em: Float, pad: Float, d: Density, way: LayoutDirection, shop: GraphicsContext, ruler: TextMeasurer): Drawn? {
    val text = l.layoutInput.text.text
    if (v.words.isEmpty() || l.hasVisualOverflow || l.getParagraphDirection(0) == ResolvedTextDirection.Rtl) return null
    val drops = mutableListOf<Drop>(); val at = mutableListOf<Double>(); val to = mutableListOf<Float>()
    var row = -1; var base = 0f; var begin = 0f; var reach = 0f
    // what stands between two words that are timed goes with the one before it
    val marks = v.words.mapIndexed { i, x -> x.copy(from = if (i == 0) 0 else x.from, to = v.words.getOrNull(i + 1)?.from ?: text.length) }
    for (m in marks) {
        var first = true
        for (n in l.getLineForOffset(m.from)..l.getLineForOffset((m.to - 1).coerceAtLeast(m.from))) {
            var a = maxOf(m.from, l.getLineStart(n)); var b = minOf(m.to, l.getLineEnd(n, true))
            while (a < b && text[a].isWhitespace()) a++
            while (b > a && text[b - 1].isWhitespace()) b--
            if (b <= a) continue
            val x = l.getBoundingBox(a).left; val end = l.getBoundingBox(b - 1).right
            if (n != row) { row = n; base = reach; begin = x }
            val from = base + x - begin; reach = maxOf(reach, base + end - begin)
            val word = ruler.measure(text.substring(a, b), style.copy(textAlign = TextAlign.Start), softWrap = false, maxLines = 1)
            val size = IntSize(ceil(word.size.width + 2 * pad).toInt(), ceil(word.size.height + 2 * pad).toInt())
            val place = IntOffset((x - pad).roundToInt(), (l.getLineBaseline(n) - word.firstBaseline - pad).roundToInt())
            fun layer(draw: DrawScope.() -> Unit) = shop.createGraphicsLayer().apply { compositingStrategy = CompositingStrategy.Offscreen; topLeft = place; record(d, way, size, draw) }
            // the part of a pixel that rounding took away
            val o = Offset(x - place.x, l.getLineBaseline(n) - word.firstBaseline - place.y)
            drops += Drop(layer { drawText(word, w.text, o) }, if (!lively) null else layer { drawText(word, w.accent, o, shadow = Shadow(w.accent, blurRadius = pad * 0.7f)) }, x, from, reach)
            if (first) { at += m.at; to += from; first = false }
        }
        if (!first) { at += maxOf(m.end, m.at + 0.05); to += reach }
    }
    if (drops.isEmpty()) return null
    // it comes in from before the first letter, and leaves after the last
    val out = em * 3.5f
    return Drawn(drops, Course(doubleArrayOf(at.first() - 0.2) + at.runningReduce { a, b -> maxOf(a, b) } + (at.max() + 0.5), floatArrayOf(-em) + to + (reach + out)))
}

/** Where nobody sings: three drops that fill until the next line. */
@Composable
fun Drops(from: Double, to: Double, modifier: Modifier = Modifier) {
    val w = water
    val t = beat()
    val lively = !Store.fast
    Spacer(modifier.size(66.dp, 30.dp).drawBehind {
        val p = ((t.value - from) / (to - from).coerceAtLeast(0.1)).coerceIn(0.0, 1.0).toFloat() * 3
        for (i in 0..2) {
            val f = (p - i).coerceIn(0f, 1f)
            val r = 6.dp.toPx() * (1 + if (lively) 0.18f * sin(t.value * 3 - i * 0.8).toFloat() else 0f)
            val c = Offset(10.dp.toPx() + i * 22.dp.toPx(), size.height / 2)
            drawCircle(w.text.copy(alpha = 0.25f), r, c)
            if (f > 0) drawCircle(w.accent.copy(alpha = f), r * (0.4f + 0.6f * f), c)
        }
    })
}

/** The words in the small window over other apps. */
@Composable
fun FloatingWords() {
    val s = Now.song
    BoxWithConstraints(Modifier.fillMaxSize().backdrop(true)) {
        if (s == null) { Box(Modifier.fillMaxSize(), Alignment.Center) { Logo(48.dp) }; return@BoxWithConstraints }
        LaunchedEffect(s.id) { Now.loadLyrics() }
        val d = LocalDensity.current
        fun type(base: TextStyle, part: Float) = with(d) { base.copy(fontSize = (maxWidth * part).toSp(), lineHeight = (maxWidth * part * 1.28f).toSp(), letterSpacing = 0.toSp(), textAlign = TextAlign.Center) }
        val l = Now.lyrics?.getOrNull()?.takeIf { it.timed }
        val edge = maxWidth * 0.05f; val tall = maxHeight
        if (l == null) Column(Modifier.fillMaxSize().padding(edge), Arrangement.Center, Alignment.CenterHorizontally) {
            Cover(s.cover, Modifier.size(tall * 0.46f), RoundedCornerShape(12.dp), 300)
            Text(s.title, Modifier.padding(top = edge / 2), water.text, style = type(Type.title, 0.066f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.by, color = water.soft, style = type(Type.small, 0.046f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else {
            val all = l.sung
            val at = lineNow(all)
            Column(Modifier.fillMaxSize().padding(horizontal = edge, vertical = edge * 0.8f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${s.title}  ·  ${s.by}", color = water.soft, style = type(Type.small, 0.04f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                AnimatedContent(at, Modifier.weight(1f).fillMaxWidth(), {
                    (slideInVertically(tween(460, easing = LinearOutSlowInEasing)) { it / 4 } + fadeIn(tween(340))) togetherWith (slideOutVertically(tween(340, easing = FastOutLinearInEasing)) { -it / 4 } + fadeOut(tween(260)))
                }, Alignment.Center, label = "line") { i ->
                    val v = all.getOrNull(i)
                    Box(Modifier.fillMaxSize(), Alignment.Center) {
                        if (v == null || v.text.isEmpty()) Drops(v?.at ?: 0.0, all.getOrNull(i + 1)?.at ?: Now.length)
                        else SungLine(v, type(Type.big, if (v.text.length > 52) 0.064f else 0.08f), Modifier.fillMaxWidth(), lines = 4)
                    }
                }
                Text(all.drop(at + 1).firstOrNull { it.text.isNotEmpty() }?.text.orEmpty(), Modifier.fillMaxWidth(), water.text.copy(alpha = 0.45f), style = type(Type.action, 0.046f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
