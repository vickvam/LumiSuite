package lumi.assistant.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable fun Sym(icon: ImageVector, say: String?, size: Dp = 24.dp, tint: Color = water.text, modifier: Modifier = Modifier) = Icon(icon, say, modifier.size(size), tint)
@Composable fun Tap(icon: ImageVector, say: String, tint: Color = water.text, size: Dp = 24.dp, modifier: Modifier = Modifier, on: Boolean = true, onClick: () -> Unit) = Box(modifier.size(44.dp).clip(CircleShape).press(on, onClick = onClick), Alignment.Center) { Sym(icon, say, size, if (on) tint else tint.copy(alpha = 0.35f)) }
@Composable fun Logo(size: Dp = 30.dp) = Image(logo(), null, Modifier.size(size))
/** For what went wrong */
val alarm: Color @Composable get() = if (water.dark) Color(0xFFFF9C9C) else Color(0xFFB3261E)

@Composable
fun Header(title: String, back: (() -> Unit)? = null, sub: String? = null, whole: Boolean = false, actions: @Composable RowScope.() -> Unit = {}) = Row(Modifier.fillMaxWidth().then(if (isDesk) Modifier else Modifier.statusBarsPadding()).heightIn(min = 56.dp).padding(start = if (back == null) 16.dp else 4.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    if (back != null) Tap(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", onClick = back)
    Column(Modifier.weight(1f).padding(horizontal = 4.dp)) { Text(title, color = water.text, style = Type.title, maxLines = 1, overflow = TextOverflow.Ellipsis); if (sub != null) Text(sub, color = water.soft, style = Type.small, maxLines = if (whole) 3 else 1, overflow = TextOverflow.Ellipsis) }
    actions()
}

@Composable
fun Pill(text: String, icon: ImageVector? = null, strong: Boolean = false, modifier: Modifier = Modifier, tall: Dp = 38.dp, on: Boolean = true, ends: Boolean = false, onClick: () -> Unit) {
    val w = water; val color = (if (strong) Color.White else w.text).copy(alpha = if (on) 1f else 0.45f)
    Row(modifier.clip(RoundedCornerShape(tall / 2)).then(if (strong && on) Modifier.background(w.flow) else Modifier.background(w.glass)).press(on, onClick = onClick).heightIn(min = tall).padding(horizontal = 14.dp), Arrangement.Center, Alignment.CenterVertically) {
        if (icon != null) { Sym(icon, null, 18.dp, color); Spacer(Modifier.width(7.dp)) }
        // `ends`: names that differ only at their end are cut in the middle
        Text(text, color = color, style = Type.action, maxLines = 1, overflow = if (ends) TextOverflow.MiddleEllipsis else TextOverflow.Ellipsis)
    }
}
@Composable fun Choice(text: String, on: Boolean, onClick: () -> Unit) = Pill(text, strong = on, onClick = onClick)
@Composable
fun Segments(names: List<String>, on: Int, modifier: Modifier = Modifier, wide: Boolean = false, pick: (Int) -> Unit) = Row(modifier.clip(RoundedCornerShape(18.dp)).background(water.glass).padding(3.dp)) {
    names.forEachIndexed { i, n -> Box((if (wide) Modifier.weight(1f) else Modifier).clip(RoundedCornerShape(15.dp)).then(if (i == on) Modifier.background(water.flow) else Modifier).press { pick(i) }.heightIn(min = 32.dp).padding(horizontal = if (wide) 6.dp else 14.dp), Alignment.Center) { Text(n, color = if (i == on) Color.White else water.soft, style = Type.action, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
}
@Composable fun Wait(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().padding(22.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), water.accent, 3.dp) }
@Composable
fun Empty(title: String, text: String, action: String? = null, onClick: () -> Unit = {}) = Column(Modifier.fillMaxWidth().padding(horizontal = 34.dp, vertical = 48.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
    Logo(60.dp)
    Text(title, Modifier.padding(top = 6.dp), water.text, style = Type.title, textAlign = TextAlign.Center)
    Text(text, Modifier.widthIn(max = 460.dp), water.soft, style = Type.body, textAlign = TextAlign.Center)
    if (action != null) Pill(action, strong = true, modifier = Modifier.padding(top = 8.dp), onClick = onClick)
}
@Composable
fun Line(icon: ImageVector?, text: String, sub: String? = null, on: Boolean = false, end: String? = null, tint: Color = water.text, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().press(onClick = onClick).heightIn(min = if (isDesk) 42.dp else 50.dp).padding(horizontal = if (isDesk) 18.dp else 20.dp, vertical = if (isDesk) 6.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
    if (icon != null) { Sym(icon, null, 22.dp, if (on) water.accent else tint); Spacer(Modifier.width(16.dp)) }
    Column(Modifier.weight(1f)) { Text(text, color = if (on) water.accent else tint, style = if (on) Type.head else Type.body); if (sub != null) Text(sub, color = water.soft, style = Type.small) }
    if (end != null) Text(end, Modifier.padding(start = 10.dp), water.soft, style = Type.small)
    if (on) Sym(Icons.Rounded.WaterDrop, "Dipilih", 18.dp, water.accent, Modifier.padding(start = 6.dp))
}
@Composable fun Panel(modifier: Modifier = Modifier, content: @Composable () -> Unit) = Box(modifier.clip(RoundedCornerShape(18.dp)).background(water.glass).border(1.dp, water.line, RoundedCornerShape(18.dp))) { content() }
@Composable fun Fill(part: Float, modifier: Modifier = Modifier) { val w = water; Canvas(modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(w.line)) { drawRect(w.flow, size = size.copy(width = size.width * part.coerceIn(0f, 1f))) } }
@Composable fun Group(title: String, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.padding(top = 20.dp)) { Text(title, Modifier.padding(start = 6.dp, bottom = 8.dp), water.accent, style = Type.action); Panel(Modifier.fillMaxWidth()) { Column(content = content) } }
@Composable fun Toggle(name: String, sub: String?, on: Boolean, set: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().press { set(!on) }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f).padding(end = 10.dp)) { Text(name, color = water.text, style = Type.body); if (sub != null) Text(sub, color = water.soft, style = Type.small) }; Switch(on, set) }
@Composable fun Ask(name: String, now: String, icon: ImageVector? = null, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().press(onClick = onClick).padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) { if (icon != null) Sym(icon, null, 22.dp, water.text, Modifier.padding(end = 0.dp)); Column(Modifier.weight(1f).padding(start = if (icon != null) 14.dp else 0.dp)) { Text(name, color = water.text, style = Type.body); Text(now, color = water.accent, style = Type.small) }; Sym(Icons.Rounded.ChevronRight, null, 20.dp, water.soft) }
@Composable fun Tag(text: String, tint: Color = water.soft, icon: ImageVector? = null) = Row(Modifier.clip(RoundedCornerShape(8.dp)).background(water.glass).padding(horizontal = 7.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) { if (icon != null) { Sym(icon, null, 12.dp, tint); Spacer(Modifier.width(4.dp)) }; Text(text, color = tint, style = Type.tiny, maxLines = 1) }

/** A field for words. `secret`: hidden, and the keyboard learns nothing from it */
@Composable
fun Field(text: String, set: (String) -> Unit, hint: String, modifier: Modifier = Modifier, lines: Int = 1, secret: Boolean = false, style: TextStyle = Type.body, icon: ImageVector? = null, done: (() -> Unit)? = null, end: @Composable () -> Unit = {}) {
    val w = water; var seen by remember { mutableStateOf(false) }
    Row(modifier.clip(RoundedCornerShape(14.dp)).background(w.glass).border(1.dp, w.line, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = if (lines > 1) 11.dp else 0.dp).heightIn(min = 44.dp), verticalAlignment = if (lines > 1) Alignment.Top else Alignment.CenterVertically) {
        if (icon != null) { Sym(icon, null, 20.dp, w.soft); Spacer(Modifier.width(10.dp)) }
        BasicTextField(text, set, Modifier.weight(1f).semantics { contentDescription = hint }, textStyle = style.copy(color = w.text), cursorBrush = SolidColor(w.accent), singleLine = lines == 1, minLines = if (lines > 1) minOf(lines, 3) else 1, maxLines = lines, visualTransformation = if (secret && !seen) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = if (secret) KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false) else KeyboardOptions.Default, keyboardActions = androidx.compose.foundation.text.KeyboardActions(onAny = { done?.invoke() }),
            decorationBox = { inner -> Box(contentAlignment = if (lines > 1) Alignment.TopStart else Alignment.CenterStart) { if (text.isEmpty()) Text(hint, color = w.soft.copy(alpha = 0.8f), style = style, maxLines = if (lines > 1) 3 else 1, overflow = TextOverflow.Ellipsis); inner() } })
        if (secret && text.isNotEmpty()) Sym(if (seen) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (seen) "Sembunyikan" else "Tampilkan", 20.dp, w.soft, Modifier.press { seen = !seen })
        end()
    }
}
/** Asks something that can't be undone, or needs a word */
@Composable fun Sure(title: String, text: String, yes: String, close: () -> Unit, go: () -> Unit) = AlertDialog(close, title = { Text(title) }, text = { Text(text, color = water.text, style = Type.body) }, confirmButton = { TextButton({ close(); go() }) { Text(yes) } }, dismissButton = { TextButton(close) { Text("Batal") } }, containerColor = water.panel)
@Composable fun Name(title: String, start: String, hint: String, close: () -> Unit, done: (String) -> Unit) { var t by remember { mutableStateOf(start) }; AlertDialog(close, title = { Text(title) }, text = { Field(t, { t = it.take(80) }, hint, Modifier.fillMaxWidth()) }, confirmButton = { TextButton({ if (t.isNotBlank()) { close(); done(t.trim()) } }, enabled = t.isNotBlank()) { Text("Simpan") } }, dismissButton = { TextButton(close) { Text("Batal") } }, containerColor = water.panel) }

/** A member as a drop of its own shade of the same blue; it breathes while it works. */
val SHADES = listOf(Color(0xFF16B8F3) to Color(0xFF2A4FE6), Color(0xFF7BE3FF) to Color(0xFF1F9BFF), Color(0xFF8FB8FF) to Color(0xFF3F5BE8), Color(0xFF5FE0E0) to Color(0xFF1487C9), Color(0xFFB6D4FF) to Color(0xFF6A86F0))
@Composable
fun Drop(n: Int, name: String, size: Dp = 28.dp, going: Boolean = false) {
    val (a, b) = SHADES[n.mod(SHADES.size)]
    val high = if (going && !App.fast) { Sea.force(true); (0.5f + 0.12f * kotlin.math.sin(Sea.turn)) } else 0.5f
    Box(Modifier.size(size).clip(CircleShape).background(water.panel).border(1.dp, b.copy(alpha = 0.55f), CircleShape), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { val p = androidx.compose.ui.graphics.Path(); val y = this.size.height * high; p.moveTo(0f, y); p.cubicTo(this.size.width * 0.3f, y - 0.13f * this.size.height, this.size.width * 0.6f, y + 0.13f * this.size.height, this.size.width, y); p.lineTo(this.size.width, this.size.height); p.lineTo(0f, this.size.height); p.close(); drawPath(p, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(a, b))) }
        Text(name.trim().take(1).uppercase(), color = if (water.dark) Color.White else Color(0xFF05214D), style = Type.tiny.copy(fontSize = (size.value * 0.42f).coerceAtLeast(9f).let { androidx.compose.ui.unit.TextUnit(it, androidx.compose.ui.unit.TextUnitType.Sp) }))
    }
}
