package com.vickvam.lumibox.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vickvam.lumibox.*
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/*
 * "Botol hanyut": for an evening without a plan. You say how much time there is and how it should feel, and the sea brings one film.
 */

private val Tide = Current(4200)

@Composable
fun BottleCard(onClick: () -> Unit) = Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 26.dp).fillMaxWidth().height(112.dp).clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(listOf(Color(0xFF0B4FD8), Color(0xFF0A2E93)))).clickable(onClick = onClick)) {
    if (!Store.fast) Tide.force(true)
    Canvas(Modifier.matchParentSize().clipToBounds()) { sea(Tide.turn, 0.66f); bottle(Offset(size.width - 78.dp.toPx(), size.height * 0.6f + sin(Tide.turn) * 4.dp.toPx()), 46.dp.toPx(), 62f + sin(Tide.turn + 1) * 6) }
    Column(Modifier.align(Alignment.CenterStart).padding(start = 18.dp, end = 120.dp)) { Text("Bingung mau nonton apa?", color = Color.White, style = Type.title); Text("Ambil botol hanyut, isinya satu film untuk Anda", Modifier.padding(top = 3.dp), Color(0xFFCBE6FF), style = Type.small) }
}

private fun DrawScope.sea(turn: Float, level: Float) {
    for (i in 0..1) {
        val p = Path(); val y = size.height * (level + i * 0.14f); val step = size.width / 24
        p.moveTo(0f, y); for (k in 0..24) p.lineTo(k * step, y + sin(k / 24f * 3 * PI.toFloat() + turn * (if (i == 0) 1 else -1) + i) * 5.dp.toPx()); p.lineTo(size.width, size.height); p.lineTo(0f, size.height); p.close()
        drawPath(p, if (i == 0) Color(0x5916C6FF) else Color(0x662F8BFF))
    }
}
/** A bottle with a rolled paper in it, `tall` pixels long, turned by `angle`. */
private fun DrawScope.bottle(at: Offset, tall: Float, angle: Float) = rotate(angle, at) { translate(at.x - tall * 0.21f, at.y - tall / 2) {
    val w = tall * 0.42f
    val glass = Path().apply { moveTo(w * 0.36f, tall * 0.1f); lineTo(w * 0.36f, tall * 0.26f); cubicTo(w * 0.36f, tall * 0.34f, 0f, tall * 0.34f, 0f, tall * 0.48f); lineTo(0f, tall * 0.9f); quadraticTo(0f, tall, w * 0.24f, tall); lineTo(w * 0.76f, tall); quadraticTo(w, tall, w, tall * 0.9f); lineTo(w, tall * 0.48f); cubicTo(w, tall * 0.34f, w * 0.64f, tall * 0.34f, w * 0.64f, tall * 0.26f); lineTo(w * 0.64f, tall * 0.1f); close() }
    drawPath(glass, Brush.linearGradient(listOf(Color(0xE6F3FDFF), Color(0x99A9ECFF)), Offset.Zero, Offset(w, tall)))
    drawRoundRect(Color(0xFF7FB4E8), Offset(w * 0.33f, -tall * 0.02f), Size(w * 0.34f, tall * 0.13f), CornerRadius(w * 0.08f))
    drawRoundRect(Color(0xFF1F7BFF), Offset(w * 0.28f, tall * 0.48f), Size(w * 0.44f, tall * 0.42f), CornerRadius(w * 0.1f))
    drawRoundRect(Color.White, Offset(w * 0.28f, tall * 0.64f), Size(w * 0.44f, tall * 0.07f), CornerRadius(0f))
} }

private val TIMES = listOf("Bebas", "15 menit", "1 jam", "Panjang")
@Composable
fun BottleSheet(nav: Nav, close: () -> Unit) {
    var time by remember { mutableIntStateOf(0) }
    var mood by remember { mutableStateOf<String?>(null) }
    var film by remember { mutableStateOf<Film?>(null) }
    val gone = remember { mutableStateListOf<String>() }
    var none by remember { mutableStateOf(false) }
    val come = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val pool = remember { known() }
    fun fits(f: Film) = (when (time) { 1 -> f.series || (f.minutes ?: 999) <= 15; 2 -> !f.series && (f.minutes ?: 999) in 16..70; 3 -> !f.series && (f.minutes ?: 0) > 70; else -> true }) && (mood == null || mood in f.mood)
    fun fish() = scope.launch {
        val all = pool.filter { fits(it) && Store.mine.rates[it.id] != Rate.No }
        none = all.isEmpty(); if (none) { film = null; return@launch }
        // not the same one twice, and rather something that wasn't seen yet
        val left = all.filter { it.id !in gone }.ifEmpty { gone.clear(); all }
        val f = left.shuffled().minBy { if (Store.seen(it.id) != null) 1 else 0 }
        come.animateTo(0f, tween(if (Store.fast || film == null) 0 else 220)); gone += f.id; film = f; come.animateTo(1f, tween(if (Store.fast) 0 else 700, easing = FastOutSlowInEasing))
    }
    Sheet(close, "Botol hanyut") {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text("Waktu yang ada", color = water.soft, style = Type.small)
            Row(Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { TIMES.forEachIndexed { i, t -> Choice(t, time == i) { time = i; film = null; none = false } } }
            Text("Suasana", Modifier.padding(top = 14.dp), water.soft, style = Type.small)
            Row(Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { Choice("Apa saja", mood == null) { mood = null; film = null }; remember { pool.flatMap { it.mood }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }.take(12) }.forEach { m -> Choice(m, mood == m) { mood = m; film = null; none = false } } }
            if (!Store.fast) Tide.force(true)
            Box(Modifier.padding(vertical = 16.dp).fillMaxWidth().height(236.dp).clip(RoundedCornerShape(20.dp)).background(Brush.verticalGradient(listOf(Color(0xFF0B4FD8), Color(0xFF061748)))), Alignment.Center) {
                val f = film
                Canvas(Modifier.matchParentSize()) { sea(Tide.turn, 0.62f); if (f == null || come.value < 0.5f) bottle(Offset(size.width / 2, size.height * 0.56f + sin(Tide.turn) * 7.dp.toPx() - come.value * 60.dp.toPx()), 92.dp.toPx(), 58f + sin(Tide.turn + 1) * 9) }
                if (f != null && come.value > 0.35f) Row(Modifier.graphicsLayer { val p = ((come.value - 0.35f) / 0.65f).coerceIn(0f, 1f); alpha = p; translationY = (1 - p) * 60.dp.toPx(); scaleX = 0.85f + 0.15f * p; scaleY = scaleX }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Poster(f, nav, Modifier.width(128.dp))
                    Column(Modifier.padding(start = 14.dp).weight(1f)) { Text(f.title, color = Color.White, style = Type.title, maxLines = 3, overflow = TextOverflow.Ellipsis); Facts(f, Modifier.padding(top = 5.dp), Color(0xFFCBE6FF)); Text(f.about, Modifier.padding(top = 7.dp), Color(0xFFE3F2FF), style = Type.small, maxLines = 6, overflow = TextOverflow.Ellipsis) }
                }
                if (none) Text("Tidak ada yang cocok. Coba waktu atau suasana lain.", Modifier.align(Alignment.TopCenter).padding(20.dp), Color.White, style = Type.action, textAlign = TextAlign.Center)
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                val f = film
                if (f == null) Pill("Ambil botolnya", Icons.Rounded.Waves, true, Modifier.weight(1f), 46.dp) { fish() }
                else { Pill("Putar", Icons.Rounded.PlayArrow, true, Modifier.weight(1f), 46.dp) { close(); nav.play(f, null, "") }; Pill("Info", Icons.Outlined.Info, false, Modifier, 46.dp) { close(); nav.open(f) }; Pill("Lempar lagi", Icons.Rounded.Refresh, false, Modifier, 46.dp) { fish() } }
            }
        }
    }
}
