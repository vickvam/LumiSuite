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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vickvam.lumimusic.Now
import com.vickvam.lumimusic.Store
import com.vickvam.lumimusic.yt.Verse
import com.vickvam.lumimusic.yt.Word
import com.vickvam.lumimusic.yt.Words
import kotlin.math.PI
import kotlin.math.sin

/** The time in the song, for each picture drawn while it plays. */
@Composable
private fun beat(): State<Double> {
    val t = remember { mutableDoubleStateOf(Now.here()) }
    // Now.at too, so a jump while it's paused is seen
    LaunchedEffect(Now.playing, if (Now.playing) 0.0 else Now.at) { t.doubleValue = Now.here(); while (Now.playing) withFrameNanos { t.doubleValue = Now.here() } }
    return t
}

/** Where a word stands; one that's broken over two lines stands in two places. */
private fun places(l: TextLayoutResult, w: Word): List<Rect> {
    val last = l.layoutInput.text.text.substring(w.from, w.to).trimEnd().length + w.from - 1
    if (last < w.from) return emptyList()
    return (l.getLineForOffset(w.from)..l.getLineForOffset(last)).mapNotNull { n ->
        val a = maxOf(w.from, l.getLineStart(n)); val b = minOf(last, l.getLineEnd(n, true) - 1)
        if (b < a) return@mapNotNull null
        val p = l.getBoundingBox(a); val q = l.getBoundingBox(b)
        Rect(minOf(p.left, q.left), l.getLineTop(n), maxOf(p.right, q.right), l.getLineBottom(n))
    }
}

/** The line that's sung: water runs through its words as they come, and each is lifted by a small wave. */
@Composable
fun SungLine(v: Verse, style: TextStyle, modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE) {
    val w = water
    val t = beat()
    var lay by remember(v, style) { mutableStateOf<TextLayoutResult?>(null) }
    val spots = remember(lay) { lay?.let { l -> v.words.map { it to places(l, it) } }.orEmpty() }
    val lively = !Store.fast
    Text(v.text, modifier.drawWithContent {
        val l = lay
        if (l == null || spots.isEmpty()) return@drawWithContent drawContent()
        val now = t.value
        val soft = 16.dp.toPx(); val high = 4.dp.toPx()
        for ((word, rects) in spots) {
            val full = rects.sumOf { it.width.toDouble() }
            val part = ((now - word.at) / (word.end - word.at)).coerceIn(0.0, 1.0)
            // the wave comes a little before the word and lingers after it
            val swell = if (!lively) 0f else ((now - word.at + 0.12) / (word.end - word.at + 0.5)).let { if (it <= 0 || it >= 1) 0f else sin(it * PI).toFloat() }
            var before = 0.0
            for (r in rects) {
                val done = if (r.width <= 0) 0f else ((part * full - before) / r.width).coerceIn(0.0, 1.0).toFloat()
                before += r.width
                if (swell > 0) drawOval(Brush.radialGradient(listOf(w.accent.copy(alpha = 0.30f * swell), Color.Transparent), r.center, r.width * 0.5f + soft), Offset(r.left - soft, r.top - high), androidx.compose.ui.geometry.Size(r.width + 2 * soft, r.height + 2 * high))
                withTransform({ translate(0f, -high * swell); val z = 1 + 0.05f * swell; scale(z, z, Offset(r.center.x, r.bottom)) }) {
                    clipRect(r.left, r.top, r.right, r.bottom) {
                        if (done < 1f) drawText(l, w.text.copy(alpha = 0.36f))
                        if (done >= 1f) drawText(l, w.text)
                        else if (done > 0f) {
                            val edge = r.left + r.width * done
                            drawText(l, Brush.horizontalGradient(0f to w.text, 0.45f to w.accent, 1f to Color.Transparent, startX = edge - soft * 2.2f, endX = edge + soft * 0.5f))
                        }
                    }
                }
            }
        }
    }, w.text, style = style, maxLines = lines, overflow = TextOverflow.Ellipsis, onTextLayout = { lay = it })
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
            val at by remember(l) { derivedStateOf { Words.lineAt(all, Now.at) } }
            Column(Modifier.fillMaxSize().padding(horizontal = edge, vertical = edge * 0.8f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${s.title}  ·  ${s.by}", color = water.soft, style = type(Type.small, 0.04f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                AnimatedContent(at, Modifier.weight(1f).fillMaxWidth(), {
                    (slideInVertically(tween(320)) { it / 3 } + fadeIn(tween(260))) togetherWith (slideOutVertically(tween(260)) { -it / 3 } + fadeOut(tween(180)))
                }, Alignment.Center, label = "line") { i ->
                    val v = all.getOrNull(i)
                    Box(Modifier.fillMaxSize(), Alignment.Center) {
                        if (v == null || v.text.isEmpty()) Drops(v?.at ?: 0.0, all.getOrNull(i + 1)?.at ?: Now.length)
                        else SungLine(v, type(Type.big, if (v.text.length > 52) 0.064f else 0.08f), Modifier.fillMaxWidth(), 4)
                    }
                }
                Text(all.drop(at + 1).firstOrNull { it.text.isNotEmpty() }?.text.orEmpty(), Modifier.fillMaxWidth(), water.text.copy(alpha = 0.45f), style = type(Type.action, 0.046f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
