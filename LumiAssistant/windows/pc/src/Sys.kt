package lumi.assistant.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import lumi.assistant.inti.Picked
import lumi.assistant.inti.Trouble
import lumi.desk.*
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import java.awt.RenderingHints
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO

// What the shared pages ask the system for, as Windows has it.

val main: CoroutineDispatcher = Dispatchers.Swing
const val isDesk = true
val VERSION get() = System.getProperty("lumi.versi") ?: Built.VERSION
const val TAG = "lumiassistant-windows-v"; const val FILE = "LumiAssistant-Windows"; const val END = ".exe"; const val NOTE = "LumiAssistant/windows/version.properties"

val Jakarta = FontFamily(Font("font/jakarta_regular.ttf", FontWeight.Normal), Font("font/jakarta_medium.ttf", FontWeight.Medium), Font("font/jakarta_semibold.ttf", FontWeight.SemiBold), Font("font/jakarta_bold.ttf", FontWeight.Bold), Font("font/jakarta_extrabold.ttf", FontWeight.ExtraBold))
@Composable fun logo(): Painter = lumi.desk.painterResource("drawable/ic_drop.xml")
suspend fun frames(f: (Long) -> Unit) = Calm.each(f)
@Composable fun Modifier.backdrop(waves: Boolean = false): Modifier { val w = water; return if (!waves || App.fast) depth(w.backdrop) else swell(w.backdrop, if (w.dark) Color(0xFF3FB6FF) else Color.White, if (w.dark) 0.10f else 0.34f) }

@Composable fun OnBack(on: Boolean, go: () -> Unit) = BackHandler(on, go)
/** On a phone something held opens its menu; here it's the right button. */
fun Modifier.press(on: Boolean = true, hold: (() -> Unit)? = null, quiet: Boolean = false, onClick: () -> Unit): Modifier = if (hold == null) clickable(on, onClick = onClick) else combinedClickable(on, onLongClick = hold, onClick = onClick)
fun Modifier.quiet(onClick: () -> Unit): Modifier = composed { clickable(remember { MutableInteractionSource() }, null, onClick = onClick) }
@Composable fun Sheet(close: () -> Unit, title: String? = null, content: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(close, Modifier.width(440.dp), containerColor = water.panel, contentColor = water.text) { if (title != null) Text(title, Modifier.padding(start = 18.dp, end = 18.dp, bottom = 10.dp), water.text, style = Type.title, maxLines = 2); content(); Spacer(Modifier.height(10.dp)) }
private object Whole : PopupPositionProvider { override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) = IntOffset.Zero }
/** Over everything */
@Composable fun Over(content: @Composable () -> Unit) = Popup(Whole, null, PopupProperties(focusable = true), onKeyEvent = { e -> if (e.key == androidx.compose.ui.input.key.Key.Escape && e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown) { Back.go(); true } else false }) { Box(Modifier.fillMaxSize(), Alignment.Center) { content() } }

fun openLink(url: String) = openWeb(url)
fun copyWords(t: String) = copyText(t)
fun showFolder(d: File) = showFile(d)
/** Opened in the browser you use */
fun preview(name: String, html: String) { val f = File(theContext.cacheDir, "pratinjau/${name.filter { it.isLetterOrDigit() || it in ".-_" }}").apply { parentFile.mkdirs(); writeText(html) }; runCatching { java.awt.Desktop.getDesktop().browse(f.toURI()) }.onFailure { App.say("Browser tidak bisa dibuka") } }
fun saveText(name: String, text: String) { val d = java.awt.FileDialog(null as java.awt.Frame?, "Simpan", java.awt.FileDialog.SAVE).apply { file = name; isVisible = true }; val n = d.file ?: return; File(d.directory, if ('.' in n) n else "$n.md").writeText(text); App.say("Tersimpan") }

private fun png(i: java.awt.Image): ByteArray { val b = if (i is BufferedImage) i else BufferedImage(i.getWidth(null), i.getHeight(null), BufferedImage.TYPE_INT_ARGB).also { val g = it.createGraphics(); g.drawImage(i, 0, 0, null); g.dispose() }; return ByteArrayOutputStream().also { ImageIO.write(b, "png", it) }.toByteArray() }
fun pastedImage(): ByteArray? = runCatching { val c = Toolkit.getDefaultToolkit().systemClipboard; if (c.isDataFlavorAvailable(DataFlavor.imageFlavor)) png(c.getData(DataFlavor.imageFlavor) as java.awt.Image) else null }.getOrNull()
fun bitmap(b: ByteArray): ImageBitmap? = runCatching { org.jetbrains.skia.Image.makeFromEncoded(b).toComposeImageBitmap() }.getOrNull()
/** The picture with what was drawn on it */
fun marked(b: ByteArray, all: List<Dab>): ByteArray {
    val s = org.jetbrains.skia.Image.makeFromEncoded(b).encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)!!.bytes; val r = ImageIO.read(s.inputStream()); val i = BufferedImage(r.width, r.height, BufferedImage.TYPE_INT_RGB); val g = i.createGraphics(); g.drawImage(r, 0, 0, null)
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON); val u = maxOf(i.width, i.height) / 60.0; val red = java.awt.Color(0xE5384F)
    all.forEach { d -> if (d.no > 0) { val x = d.points[0].x * i.width; val y = d.points[0].y * i.height; fun dot(q: Double, c: java.awt.Color) { g.color = c; g.fill(java.awt.geom.Ellipse2D.Double(x - q, y - q, 2 * q, 2 * q)) }; dot(u * 1.2, java.awt.Color.WHITE); dot(u, red); g.color = java.awt.Color.WHITE; g.font = java.awt.Font("Segoe UI", java.awt.Font.BOLD, (u * 1.2).toInt().coerceAtLeast(9)); val m = g.fontMetrics; g.drawString("${d.no}", (x - m.stringWidth("${d.no}") / 2.0).toFloat(), (y + m.ascent / 2.0 - m.descent / 2.0).toFloat()) }
        else { g.color = red; g.stroke = java.awt.BasicStroke((u * 0.3).toFloat(), java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND); val p = java.awt.geom.Path2D.Double(); d.points.forEachIndexed { n, o -> if (n == 0) p.moveTo(o.x * i.width.toDouble(), o.y * i.height.toDouble()) else p.lineTo(o.x * i.width.toDouble(), o.y * i.height.toDouble()) }; g.draw(p) } }
    g.dispose(); return png(i)
}

fun kindOf(n: String) = when (n.substringAfterLast('.').lowercase()) { "png" -> "image/png"; "jpg", "jpeg" -> "image/jpeg"; "webp" -> "image/webp"; "gif" -> "image/gif"; "pdf" -> "application/pdf"; "json" -> "application/json"; "md" -> "text/markdown"; "txt", "log", "csv", "html", "css", "xml" -> "text/plain"; else -> "application/octet-stream" }
@Composable fun filePicker(kind: String, done: (String, String, ByteArray) -> Unit): () -> Unit = {
    val d = java.awt.FileDialog(null as java.awt.Frame?, "Pilih file", java.awt.FileDialog.LOAD).apply { if (kind == "image/*") file = "*.png;*.jpg;*.jpeg;*.webp;*.gif" else if (kind == "text/*") file = "*.md;*.txt"; isMultipleMode = kind != "text/*"; isVisible = true }
    val l = d.files.toList(); App.act { l.forEach { f -> val b = withContext(Dispatchers.IO) { if (f.length() > 50_000_000) throw Trouble("${f.name} terlalu besar") else f.readBytes() }; done(f.name, kindOf(f.name), b) } }
}
/** Files of any size: they're read when they're taken over */
@Composable fun attachPicker(kind: String, done: (List<Picked>) -> Unit): () -> Unit = {
    val d = java.awt.FileDialog(null as java.awt.Frame?, "Pilih file", java.awt.FileDialog.LOAD).apply { if (kind == "image/*") file = "*.png;*.jpg;*.jpeg;*.webp;*.gif"; isMultipleMode = true; isVisible = true }
    d.files.toList().ifEmpty { null }?.let { l -> done(l.map { f -> Picked(f.name, kindOf(f.name), f.length()) { f.inputStream() } }) }
}
@Composable fun folderPicker(done: (String) -> Unit): () -> Unit = { val c = javax.swing.JFileChooser(System.getProperty("user.home")).apply { fileSelectionMode = javax.swing.JFileChooser.DIRECTORIES_ONLY; dialogTitle = "Pilih folder proyek" }; if (c.showDialog(null, "Pilih") == javax.swing.JFileChooser.APPROVE_OPTION) done(c.selectedFile.path) }
@Composable fun lookFolder(done: (String) -> Unit): () -> Unit = { val c = javax.swing.JFileChooser(System.getProperty("user.home")).apply { fileSelectionMode = javax.swing.JFileChooser.DIRECTORIES_ONLY; dialogTitle = "Pilih folder yang boleh dibaca AI" }; if (c.showDialog(null, "Izinkan") == javax.swing.JFileChooser.APPROVE_OPTION) done(c.selectedFile.path) }
@Composable fun cameraPicker(done: (String, String, ByteArray) -> Unit): (() -> Unit)? = null

fun updates() = File(theContext.cacheDir, "pembaruan")
fun trusted(f: File): String? = null
fun install(f: File) = Installer.run(f)
