package lumi.assistant.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

/** What the models write: Markdown, as far as it's used. */
private sealed interface Block { class P(val t: String) : Block; class H(val n: Int, val t: String) : Block; class Li(val mark: String, val deep: Int, val t: String) : Block; class Code(val lang: String, val t: String) : Block; class Quote(val t: String) : Block; class Table(val rows: List<List<String>>) : Block; object Rule : Block }

private fun blocks(s: String): List<Block> {
    val out = ArrayList<Block>(); val l = s.replace("\r\n", "\n").split('\n'); var i = 0; val p = StringBuilder()
    fun flush() { if (p.isNotBlank()) out += Block.P(p.toString().trim()); p.clear() }
    fun cells(r: String) = r.trim().trim('|').split(Regex("(?<!\\\\)\\|")).map { it.trim().replace("\\|", "|") }
    while (i < l.size) {
        val x = l[i]; val t = x.trimStart()
        val fence = Regex("^(`{3,}|~{3,})\\s*([\\w+#.-]*).*$").find(t)
        when {
            fence != null -> { flush(); val e = fence.groupValues[1]; val c = StringBuilder(); i++; while (i < l.size && !l[i].trimStart().startsWith(e)) { c.append(l[i]).append('\n'); i++ }; out += Block.Code(fence.groupValues[2], c.toString().trimEnd('\n')) }
            t.isEmpty() -> flush()
            Regex("^#{1,6} ").containsMatchIn(t) -> { flush(); val n = t.takeWhile { it == '#' }.length; out += Block.H(n, t.drop(n).trim().trimEnd('#').trim()) }
            Regex("^([-*_])(\\s*\\1){2,}\\s*$").matches(t) -> { flush(); out += Block.Rule }
            t.startsWith(">") -> { flush(); val q = StringBuilder(); while (i < l.size && l[i].trimStart().startsWith(">")) { q.append(l[i].trimStart().drop(1).trim()).append('\n'); i++ }; i--; out += Block.Quote(q.toString().trim()) }
            t.startsWith("|") && i + 1 < l.size && Regex("^\\s*\\|?[\\s:|-]+$").matches(l[i + 1]) && '-' in l[i + 1] -> { flush(); val r = ArrayList<List<String>>(); r += cells(t); i += 2; while (i < l.size && l[i].trimStart().startsWith("|")) { r += cells(l[i]); i++ }; i--; out += Block.Table(r) }
            Regex("^([-*+]|\\d{1,3}[.)]) ").containsMatchIn(t) -> { flush(); val m = Regex("^([-*+]|\\d{1,3}[.)]) +(.*)$").find(t)!!; val c = StringBuilder(m.groupValues[2]); while (i + 1 < l.size && l[i + 1].isNotBlank() && l[i + 1].startsWith("  ") && !Regex("^\\s*([-*+]|\\d{1,3}[.)]) |^\\s*(`{3}|~{3})").containsMatchIn(l[i + 1])) { i++; c.append(' ').append(l[i].trim()) }; out += Block.Li(m.groupValues[1].let { if (it[0].isDigit()) it.trimEnd(')', '.') + "." else "•" }, (x.length - t.length) / 2, c.toString()) }
            else -> p.append(if (p.isEmpty()) "" else "\n").append(x.trimEnd())
        }
        i++
    }
    flush(); return out
}
private val INLINE = Regex("`([^`]+)`|\\*\\*(.+?)\\*\\*|__(.+?)__|(?<![\\w*])\\*([^*\\s][^*]*?)\\*(?!\\w)|(?<!\\w)_([^_\\s][^_]*?)_(?!\\w)|~~(.+?)~~|\\[([^\\]]+)]\\((https?://[^)\\s]+)\\)|(https?://[^\\s<>\"')\\]]+[^\\s<>\"')\\].,;:!?])")
private fun AnnotatedString.Builder.inline(s: String, accent: Color, code: Color) {
    var at = 0
    for (m in INLINE.findAll(s)) {
        append(s.substring(at, m.range.first)); val g = m.groupValues
        when {
            g[1].isNotEmpty() -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = code, fontSize = androidx.compose.ui.unit.TextUnit(0.92f, androidx.compose.ui.unit.TextUnitType.Em))) { append(g[1]) }
            g[2].isNotEmpty() || g[3].isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { inline(g[2] + g[3], accent, code) }
            g[4].isNotEmpty() || g[5].isNotEmpty() -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { inline(g[4] + g[5], accent, code) }
            g[6].isNotEmpty() -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { append(g[6]) }
            g[7].isNotEmpty() -> withLink(LinkAnnotation.Clickable(g[8], TextLinkStyles(SpanStyle(accent, textDecoration = TextDecoration.Underline))) { openLink(g[8]) }) { append(g[7]) }
            else -> withLink(LinkAnnotation.Clickable(g[9], TextLinkStyles(SpanStyle(accent, textDecoration = TextDecoration.Underline))) { openLink(g[9]) }) { append(g[9]) }
        }
        at = m.range.last + 1
    }
    append(s.substring(at))
}
@Composable private fun rich(s: String): AnnotatedString { val a = water.accent; val c = water.line; return remember(s, a) { buildAnnotatedString { inline(s, a, c) } } }

@Composable
fun Markdown(s: String, modifier: Modifier = Modifier, tint: Color = water.text) {
    val b = remember(s) { blocks(s) }
    SelectionContainer { Column(modifier, Arrangement.spacedBy(8.dp)) { b.forEach { x -> when (x) {
        is Block.P -> Text(rich(x.t), color = tint, style = Type.body)
        is Block.H -> Text(rich(x.t), Modifier.padding(top = 4.dp), tint, style = if (x.n <= 1) Type.title else Type.head)
        is Block.Li -> Row(Modifier.padding(start = (x.deep.coerceAtMost(4) * 14).dp)) { Text(x.mark, Modifier.widthIn(min = 18.dp), water.accent, style = Type.body); Text(rich(x.t), Modifier.weight(1f), tint, style = Type.body) }
        is Block.Quote -> Row(Modifier.height(IntrinsicSize.Min)) { Box(Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(water.accent)); Text(rich(x.t), Modifier.padding(start = 10.dp), water.soft, style = Type.body) }
        is Block.Code -> CodeBox(x.t, x.lang)
        is Block.Table -> Column(Modifier.horizontalScroll(rememberScrollState()).clip(RoundedCornerShape(12.dp)).border(1.dp, water.line, RoundedCornerShape(12.dp))) { val wide = (0 until x.rows.maxOf { it.size }).map { c -> (x.rows.maxOf { r -> r.getOrElse(c) { "" }.length } * 8 + 24).coerceIn(64, 260) }; x.rows.forEachIndexed { n, r -> Row(Modifier.background(if (n == 0) water.glass else Color.Transparent)) { wide.forEachIndexed { c, w -> Text(rich(r.getOrElse(c) { "" }), Modifier.width(w.dp).padding(horizontal = 10.dp, vertical = 7.dp), tint, style = if (n == 0) Type.action else Type.small) } } } }
        Block.Rule -> Box(Modifier.fillMaxWidth().height(1.dp).background(water.line))
    } } } }
}
@Composable
fun CodeBox(t: String, lang: String = "", high: Int = 460, wrap: Boolean = false) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (water.dark) Color(0x66020A1E) else Color(0x99FFFFFF)).border(1.dp, water.line, RoundedCornerShape(12.dp))) {
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) { Text(lang.ifEmpty { "teks" }, Modifier.weight(1f), water.soft, style = Type.tiny); Box(Modifier.clip(RoundedCornerShape(10.dp)).press { copyWords(t); App.say("Tersalin") }.padding(8.dp)) { Sym(Icons.Rounded.ContentCopy, "Salin", 16.dp, water.soft) } }
    Text(t, Modifier.heightIn(max = high.dp).verticalScroll(rememberScrollState()).then(if (wrap) Modifier else Modifier.horizontalScroll(rememberScrollState())).padding(start = 12.dp, end = 12.dp, bottom = 12.dp), water.text, style = Type.code, softWrap = wrap)
}
