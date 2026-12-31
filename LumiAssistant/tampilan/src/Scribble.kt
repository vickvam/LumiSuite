package lumi.assistant.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import lumi.assistant.inti.*

/** A mark on a picture: a numbered place, or a line. Places are parts of the picture, 0 to 1. */
class Dab(val points: List<Offset>, val no: Int = 0)

/** Draw on a screenshot, or number places on it: a tap sets the next number. */
@Composable
fun Scribble(live: Live, a: Attach, close: () -> Unit, done: (ByteArray, String) -> Unit) = Over {
    OnBack(true, close); val b by picture(live, a); val all = remember { mutableStateListOf<Dab>() }; var line by remember { mutableStateOf<List<Offset>>(emptyList()) }; var pen by remember { mutableStateOf(false) }; val words = remember { mutableStateMapOf<Int, String>() }; val measure = rememberTextMeasurer(); var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(water.deep).then(if (isDesk) Modifier else Modifier.imePadding())) {
        Header("Coret gambar", close) { Tap(Icons.AutoMirrored.Rounded.Undo, "Urungkan", on = all.isNotEmpty()) { all.removeAt(all.lastIndex) }; Pill(if (busy) "Menyimpan…" else "Pakai", Icons.Rounded.Check, true, on = !busy) { busy = true; App.act { try { val s = live.fetch(a)!!.readBytes(); val o = withContext(Dispatchers.Default) { marked(s, all.toList()) }; done(o, all.filter { it.no > 0 && !words[it.no].isNullOrBlank() }.joinToString("\n") { "${it.no}. ${words[it.no]!!.trim()}" }) } finally { busy = false } } } }
        Row(Modifier.padding(horizontal = 14.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Segments(listOf("Nomor", "Pena"), if (pen) 1 else 0) { pen = it == 1 }; Text(if (pen) "Geser untuk mencoret" else if (isDesk) "Klik tempat yang mau diberi nomor" else "Ketuk tempat yang mau diberi nomor", color = water.soft, style = Type.small) }
        val i = b
        if (i == null) Wait() else Box(Modifier.weight(1f).fillMaxWidth().padding(14.dp), Alignment.Center) {
            Image(i, a.name, Modifier.aspectRatio(i.width.toFloat() / i.height, i.height > i.width).pointerInput(pen) { if (pen) detectDragGestures({ line = listOf(Offset(it.x / size.width, it.y / size.height)) }, { if (line.size > 1) all += Dab(line); line = emptyList() }) { c, _ -> c.consume(); line = line + Offset((c.position.x / size.width).coerceIn(0f, 1f), (c.position.y / size.height).coerceIn(0f, 1f)) } else detectTapGestures { all += Dab(listOf(Offset(it.x / size.width, it.y / size.height)), (all.maxOfOrNull { d -> d.no } ?: 0) + 1) } }.drawWithContent {
                drawContent()
                fun at(o: Offset) = Offset(o.x * size.width, o.y * size.height)
                (all + Dab(line)).forEach { d -> if (d.no > 0) { val c = at(d.points[0]); drawCircle(Color.White, 15.dp.toPx(), c); drawCircle(Color(0xFFE5384F), 13.dp.toPx(), c); val t = measure.measure("${d.no}", Type.action.copy(color = Color.White)); drawText(t, topLeft = Offset(c.x - t.size.width / 2f, c.y - t.size.height / 2f)) } else if (d.points.size > 1) { val p = Path(); d.points.forEachIndexed { n, o -> val q = at(o); if (n == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; drawPath(p, Color(0xFFE5384F), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
            }, contentScale = ContentScale.Fit)
        }
        Column(Modifier.fillMaxWidth().heightIn(max = 190.dp).verticalScroll(rememberScrollState()).then(if (isDesk) Modifier else Modifier.navigationBarsPadding()).padding(horizontal = 14.dp, vertical = 6.dp), Arrangement.spacedBy(6.dp)) { all.filter { it.no > 0 }.forEach { d -> Row(verticalAlignment = Alignment.CenterVertically) { Text("${d.no}", Modifier.width(24.dp), water.accent, style = Type.head); Field(words[d.no].orEmpty(), { words[d.no] = it }, "Apa yang perlu diubah di sini?", Modifier.weight(1f)) } } }
    }
}
