@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
package lumi.uji

import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.sun.net.httpserver.HttpServer
import java.awt.Robot
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.io.File
import java.net.InetSocketAddress
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import kotlin.system.exitProcess

/** Walks through an app with a real mouse and keyboard, on a real window. */
class Walk(private val shots: File) {
    val robot = Robot().apply { autoDelay = 25 }
    private var n = 0; var bad = 0; private set
    init { shots.mkdirs() }

    val window: ComposeWindow get() = java.awt.Window.getWindows().filterIsInstance<ComposeWindow>().filter { it.isShowing }.maxBy { it.width * it.height }
    fun <T> ui(f: () -> T): T { var r: Result<T>? = null; SwingUtilities.invokeAndWait { r = runCatching(f) }; return r!!.getOrThrow() }
    @Suppress("UNCHECKED_CAST") private fun owners(w: ComposeWindow) = (w.javaClass.methods.first { it.name == "getSemanticsOwners" }.invoke(w) as Collection<androidx.compose.ui.semantics.SemanticsOwner>)
    private fun below(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::below)
    private fun nodes(w: ComposeWindow = window): List<SemanticsNode> = ui { owners(w).flatMap { below(it.rootSemanticsNode) } }
    private fun words(s: SemanticsNode) = (s.config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty() + s.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + listOfNotNull(s.config.getOrNull(SemanticsProperties.EditableText)?.text))
    private fun seen(s: SemanticsNode) = s.boundsInWindow.let { it.width > 0 && it.height > 0 }
    fun all(w: ComposeWindow = window) = ui { owners(w).flatMap { below(it.unmergedRootSemanticsNode) }.filter(::seen).flatMap(::words) }
    fun find(text: String, w: ComposeWindow = window): SemanticsNode? = nodes(w).filter(::seen).let { l -> l.lastOrNull { s -> words(s).any { it == text } } ?: l.lastOrNull { s -> words(s).any { it.startsWith(text) } } }
    fun wait(text: String, seconds: Int = 20): Boolean = until(seconds) { find(text) != null }
    fun until(seconds: Int, f: () -> Boolean): Boolean { val end = System.currentTimeMillis() + seconds * 1000L; while (System.currentTimeMillis() < end) { if (runCatching(f).getOrDefault(false)) return true; Thread.sleep(150) }; return false }

    private fun place(s: SemanticsNode, w: ComposeWindow): Pair<Int, Int> { val b = s.boundsInWindow; val k = w.graphicsConfiguration.defaultTransform.scaleX; val o = w.contentPane.locationOnScreen; return (o.x + b.center.x / k).toInt() to (o.y + b.center.y / k).toInt() }
    fun point(text: String, w: ComposeWindow = window, first: Boolean = false) { val (x, y) = place((if (first) nodes(w).filter(::seen).firstOrNull { s -> words(s).any { it == text } } else find(text, w)) ?: error("tidak ada: $text"), w); robot.mouseMove(x - 3, y - 2); robot.mouseMove(x, y); Thread.sleep(120) }
    fun click(text: String, right: Boolean = false, w: ComposeWindow = window, first: Boolean = false) { point(text, w, first); val b = if (right) InputEvent.BUTTON3_DOWN_MASK else InputEvent.BUTTON1_DOWN_MASK; robot.mousePress(b); robot.mouseRelease(b); Thread.sleep(350) }
    fun at(fx: Double, fy: Double, click: Boolean = false) { val w = window; val o = w.contentPane.locationOnScreen; robot.mouseMove(o.x + (w.contentPane.width * fx).toInt() - 2, o.y + (w.contentPane.height * fy).toInt()); robot.mouseMove(o.x + (w.contentPane.width * fx).toInt(), o.y + (w.contentPane.height * fy).toInt()); if (click) { robot.mousePress(InputEvent.BUTTON1_DOWN_MASK); robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK) }; Thread.sleep(300) }
    fun drag(fx: Double, fy: Double, dx: Int, dy: Int) {
        at(fx, fy); val p = java.awt.MouseInfo.getPointerInfo().location
        robot.mousePress(InputEvent.BUTTON1_DOWN_MASK); for (i in 1..12) robot.mouseMove(p.x + dx * i / 12, p.y + dy * i / 12); robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK)
    }
    fun wheel(n: Int) { robot.mouseWheel(n); Thread.sleep(500) }
    fun key(vararg k: Int) { k.forEach(robot::keyPress); k.reversed().forEach(robot::keyRelease); Thread.sleep(300) }
    fun type(s: String) { s.forEach { c -> val k = KeyEvent.getExtendedKeyCodeForChar(c.code); robot.keyPress(k); robot.keyRelease(k) }; Thread.sleep(300) }

    fun shot(name: String) { runCatching { val s = java.awt.Toolkit.getDefaultToolkit().screenSize; ImageIO.write(robot.createScreenCapture(java.awt.Rectangle(s)), "png", File(shots, "%02d-%s.png".format(++n, name))) } }
    fun check(name: String, ok: Boolean, more: String = "") { println((if (ok) "LOLOS  " else "GAGAL  ") + name + if (more.isEmpty()) "" else "  ($more)"); if (!ok) { bad++; shot("gagal-" + name.replace(Regex("[^A-Za-z0-9]+"), "-").take(40)) } }
    fun step(name: String, f: () -> Unit) { runCatching(f).onFailure { check("$name: ${it.message}", false); runCatching { println("   di layar: " + all().distinct().take(60)) } } }
    fun done(): Nothing { println(if (bad == 0) "SEMUA LOLOS" else "GAGAL: $bad"); Runtime.getRuntime().halt(if (bad == 0) 0 else 1); exitProcess(1) }
}

/** Gives out sample files in parts, as YouTube does, and refuses when told to. */
class Samples(private val dir: File) {
    @Volatile var refuse = 0
    @Volatile var asked = 0
    private val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        executor = java.util.concurrent.Executors.newCachedThreadPool()
        createContext("/") { x ->
            runCatching {
                asked++
                if (refuse > 0) { refuse--; x.sendResponseHeaders(403, -1); return@runCatching }
                val f = File(dir, x.requestURI.path.trim('/')); val all = f.readBytes()
                val r = Regex("bytes=(\\d+)-(\\d*)").find(x.requestHeaders.getFirst("Range").orEmpty())
                val a = r?.groupValues?.get(1)?.toInt() ?: 0; val b = minOf(r?.groupValues?.get(2)?.toIntOrNull() ?: (all.size - 1), all.size - 1)
                x.responseHeaders.add("Content-Range", "bytes $a-$b/${all.size}")
                x.sendResponseHeaders(206, (b - a + 1).toLong()); x.responseBody.write(all, a, b - a + 1)
            }; x.close()
        }; start()
    }
    fun url(name: String, more: String = "") = "http://127.0.0.1:${s.address.port}/$name?clen=${File(dir, name).length()}$more"
}
