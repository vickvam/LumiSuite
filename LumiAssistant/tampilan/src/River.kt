package lumi.assistant.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import lumi.assistant.inti.*
import kotlin.math.PI
import kotlin.math.sin

/** LumiAssistant's own trait: the team as a river. The lead's stream runs through; where work is shared out it parts, and what's finished flows back into it.
 *  A stream moves while its member works, lies still when it doesn't, and is a mere bed before its first task. */
@Composable
fun River(p: Project, modifier: Modifier = Modifier) {
    val mates = p.team.filter { !it.lead }; val w = water
    fun works(m: Member) = p.busy && (if (m.lead) p.msgs.any { it.live && it.from == m.id && it.task == 0 } || p.state == "jalan" && p.tasks.none { it.state == "kerja" } else p.tasks.any { it.member == m.id && it.state in listOf("kerja", "gabung") })
    val going = p.team.any(::works); val force = if (App.fast) null else Sea.force(going)
    val lanes = listOf(p.lead) + mates; val tall = if (mates.isEmpty()) 54 else 30 * lanes.size + 22
    // the lead in the middle, the others around it
    val order = remember(lanes.map { it.id }) { val l = lanes.drop(1).toMutableList(); val up = l.take(l.size / 2); val down = l.drop(l.size / 2); up + lanes[0] + down }
    val strong = lanes.associate { m -> m.id to animateFloatAsState(if (works(m)) 1f else if (m.lead || p.tasks.any { it.member == m.id }) 0.55f else 0.18f, tween(if (App.fast) 0 else 600), label = m.id) }
    Box(modifier.fillMaxWidth().height(tall.dp).semantics { contentDescription = "Aliran tim: " + lanes.joinToString { it.name + if (works(it)) " bekerja" else " tenang" } }) {
        Canvas(Modifier.fillMaxSize()) {
            val gap = size.height / order.size; val mid = gap * (order.indexOfFirst { it.lead } + 0.5f); val part = size.width * 0.16f; val join = size.width * 0.86f; val turn = Sea.turn; val f = force?.value ?: 0f
            fun stream(y: Float, n: Int, s: Float, on: Boolean, lead: Boolean) {
                val path = Path(); val a = if (lead) 0f else part; val b = if (lead) size.width else join; val bend = size.width * 0.09f; var x = a; path.moveTo(a, mid)
                while (x < b) {
                    x = minOf(x + 5f, b)
                    // out of the lead's stream, along its own lane, and back
                    val k = if (lead) 1f else (minOf((x - a) / bend, (b - x) / bend, 1f)).let { it * it * (3 - 2 * it) }
                    path.lineTo(x, mid + (y - mid) * k + (if (on) sin(x / 30.dp.toPx() * 2 * PI.toFloat() - turn) * 3.2.dp.toPx() * f * k else 0f))
                }
                val (c, d) = SHADES[n.mod(SHADES.size)]
                drawPath(path, Brush.horizontalGradient(listOf(c, d)), alpha = s.coerceIn(0.15f, 1f), style = Stroke((if (lead) 5.5f else 4f).dp.toPx() * (0.55f + 0.45f * s), cap = StrokeCap.Round))
                if (on && App.fast) drawCircle(c, 5.dp.toPx(), Offset((a + b) / 2, y))
            }
            order.forEachIndexed { i, m -> if (!m.lead) stream(gap * (i + 0.5f), p.team.indexOf(m), strong[m.id]!!.value, works(m), false) }
            stream(mid, p.team.indexOf(p.lead), strong[p.lead.id]!!.value, works(p.lead), true)
        }
        Column(Modifier.fillMaxSize()) { order.forEach { m -> Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) {
            val t = p.tasks.lastOrNull { it.member == m.id && it.state in listOf("kerja", "gabung") }
            Row(Modifier.chip(), verticalAlignment = Alignment.CenterVertically) { Drop(p.team.indexOf(m), m.name, 18.dp, works(m)); Text(m.name + (if (m.effort.isEmpty()) "" else " · ${effortName(m.effort)}") + (t?.let { " · #${it.no}" } ?: ""), Modifier.padding(start = 6.dp).widthIn(max = 230.dp), w.text, style = Type.tiny, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        } } }
    }
}
@Composable private fun Modifier.chip(): Modifier = clip(RoundedCornerShape(12.dp)).background(water.panel.copy(alpha = 0.86f)).padding(start = 4.dp, end = 9.dp, top = 2.dp, bottom = 2.dp)
