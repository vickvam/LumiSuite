package com.vickvam.lumimusic.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.vickvam.lumimusic.R
import com.vickvam.lumimusic.Store
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The opening: the note glides aside and its sound runs out of it as a wave, while the home page loads behind. */
@Composable
fun Intro(halfway: () -> Unit, done: () -> Unit) {
    val w = water
    val go = remember { Animatable(0f) }
    val turn = remember { Animatable(0f) }
    val leave = remember { Animatable(1f) }
    val path = remember { Path() }
    LaunchedEffect(Unit) {
        val quick = Store.fast
        home().first()
        withFrameNanos {}; withFrameNanos {}
        if (!quick) launch { turn.animateTo(18f, tween(3000, easing = LinearEasing)) }
        go.animateTo(0.86f, tween(if (quick) 420 else 760, easing = FastOutSlowInEasing))
        halfway()
        withTimeoutOrNull(if (quick) 700 else 1000) { snapshotFlow { home().shelves != null || !Store.online }.first { it } }
        go.animateTo(1f, tween(130, easing = LinearEasing))
        leave.animateTo(0f, tween(if (quick) 90 else 180))
        done()
    }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = leave.value }.backdrop().drawBehind { drawRect(Color(0xFF061748), alpha = 1 - (go.value / 0.5f).coerceIn(0f, 1f)) }.clickable(remember { MutableInteractionSource() }, null) {}, Alignment.Center) {
        Canvas(Modifier.size(250.dp, 60.dp)) {
            val from = 62.dp.toPx()
            val flow = ((go.value - 0.22f) / 0.78f).coerceIn(0f, 1f)
            val to = from + (size.width - from) * flow
            val y = size.height / 2
            if (flow > 0f) {
                if (to < size.width) drawLine(w.line, Offset(to, y), Offset(size.width, y), 4.dp.toPx(), StrokeCap.Round, alpha = flow.coerceAtMost(0.4f) * 2)
                if (to - from > 4) { if (Store.fast) path.apply { rewind(); moveTo(from, y); lineTo(to, y) } else wave(path, from, to, y, 6.dp.toPx(), 34.dp.toPx(), turn.value); drawPath(path, w.flow, style = Stroke(5.dp.toPx(), cap = StrokeCap.Round)) }
            }
        }
        Image(painterResource(R.drawable.ic_drop), null, Modifier.size(56.dp).graphicsLayer { val p = (go.value / 0.4f).coerceIn(0f, 1f); translationX = -97.dp.toPx() * p; val s = 2.6f - 1.6f * p; scaleX = s; scaleY = s })
    }
}
