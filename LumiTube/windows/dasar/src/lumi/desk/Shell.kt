package lumi.desk

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import com.jetbrains.JBR
import com.jetbrains.WindowDecorations
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/** The title bar is a piece of the page; only Windows' own three buttons stay, drawn by the system. */
class TitleBar(private val w: ComposeWindow) {
    private val bar: WindowDecorations.CustomTitleBar? = runCatching { JBR.getWindowDecorations()!!.createCustomTitleBar() }
        .onFailure { Log.w("jendela", "memakai bilah judul Windows: $it ${it.cause ?: ""}; ${System.getProperty("os.name")} ${System.getProperty("os.version")}, java ${System.getProperty("java.vm.version")}, jbr ${runCatching { JBR.isAvailable() }.getOrElse { e -> e.toString() }}") }.getOrNull()
    /** Room for the system's buttons, in dp */
    var right by mutableFloatStateOf(0f); private set
    internal val spots = mutableStateMapOf<Any, Rect>()
    val own get() = bar != null

    fun show(tall: Float, dark: Boolean, on: Boolean) {
        val b = bar ?: return
        runCatching {
            b.height = if (on) tall else 1f
            b.putProperty("controls.dark", dark); b.putProperty("controls.visible", on)
            JBR.getWindowDecorations().setCustomTitleBar(w, b)
            if (on) right = b.rightInset.takeIf { it > 0 } ?: 138f
        }.onFailure { Log.w("jendela", "bilah judul", it) }
    }
    internal fun over(x: Float, y: Float) { bar?.forceHitTest(spots.values.any { it.contains(androidx.compose.ui.geometry.Offset(x, y)) }) }
}

/** On the title bar: the mouse there moves the window, except over what `client` marks. */
fun Modifier.grip(t: TitleBar?) = if (t == null) this else pointerInput(t) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); e.changes.firstOrNull()?.let { t.over(it.position.x, it.position.y) } } } }
fun Modifier.client(t: TitleBar?): Modifier = if (t == null) this else composed { val me = remember { Any() }; DisposableEffect(Unit) { onDispose { t.spots -= me } }; onGloballyPositioned { t.spots[me] = it.boundsInWindow() } }

/** Where the window was the last time. */
class Place(private val prefs: Prefs, wide: Int, tall: Int) {
    val state: WindowState
    init {
        val s = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
        val w = prefs.getLong("lebar", wide.toLong()).toInt().coerceIn(720, maxOf(720, s.width)); val h = prefs.getLong("tinggi", tall.toLong()).toInt().coerceIn(520, maxOf(520, s.height))
        val x = prefs.getLong("x", -1).toInt(); val y = prefs.getLong("y", -1).toInt()
        val inside = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.any { it.defaultConfiguration.bounds.contains(x + 60, y + 20) }
        state = WindowState(if (prefs.getLong("penuh", 0) == 1L) WindowPlacement.Maximized else WindowPlacement.Floating, false, if (x >= 0 && inside) WindowPosition(x.dp, y.dp) else WindowPosition(androidx.compose.ui.Alignment.Center), DpSize(w.dp, h.dp))
    }
    fun keep() {
        val e = prefs.edit()
        e.putLong("penuh", if (state.placement == WindowPlacement.Maximized) 1 else 0)
        if (state.placement == WindowPlacement.Floating && !state.isMinimized) { e.putLong("lebar", state.size.width.value.toLong()); e.putLong("tinggi", state.size.height.value.toLong()); (state.position as? WindowPosition.Absolute)?.let { e.putLong("x", it.x.value.toLong()); e.putLong("y", it.y.value.toLong()) } }
        e.apply()
    }
}

/** Something went wrong while drawing: written down, said plainly, and closed instead of standing there half drawn. */
fun oops(app: String, e: Throwable, leave: () -> Unit) {
    Log.w(app, "galat tampilan: ${e.stackTraceToString().take(3000)}")
    if (System.getProperty("lumi.uji") == null) javax.swing.JOptionPane.showMessageDialog(null, "$app mengalami galat dan harus dibuka ulang. Data Anda tetap aman.\n\nRincian ada di catatan.txt di folder data $app.", app, javax.swing.JOptionPane.INFORMATION_MESSAGE)
    leave()
}

/** One of each app runs: opened again, the one that's there comes to the front and gets the link. */
object Single {
    /** False when another one took over */
    fun start(dir: File, args: Array<String>, heard: (List<String>) -> Unit): Boolean {
        val note = File(dir.apply { mkdirs() }, "jendela.txt")
        runCatching {
            val (port, key) = note.readLines()
            Socket(InetAddress.getByName("127.0.0.1"), port.toInt()).use { s ->
                s.soTimeout = 3000
                s.getOutputStream().write((key + "\n" + args.joinToString("\u0001") + "\n").toByteArray()); s.getOutputStream().flush()
                if (s.getInputStream().bufferedReader().readLine() == "ya") return false
            }
        }
        val key = java.util.UUID.randomUUID().toString()
        val door = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        runCatching { note.writeText("${door.localPort}\n$key") }
        // on its way out it no longer answers for the one that comes
        Runtime.getRuntime().addShutdownHook(Thread { runCatching { door.close() }; runCatching { if (key in note.readText()) note.delete() } })
        thread(isDaemon = true, name = "satu") { while (!door.isClosed) runCatching { door.accept().use { s ->
            s.soTimeout = 3000
            val r = s.getInputStream().bufferedReader()
            if (r.readLine() == key) { val said = r.readLine().orEmpty(); s.getOutputStream().write("ya\n".toByteArray()); javax.swing.SwingUtilities.invokeLater { heard(said.split('\u0001').filter { it.isNotEmpty() }) } }
        } } }
        return true
    }
}
/** Over the whole screen, whatever rim Windows keeps around a window. */
fun ComposeWindow.cover() {
    val s = graphicsConfiguration.bounds; val i = contentPane.locationOnScreen
    val right = s.x + s.width - (i.x + contentPane.width); val low = s.y + s.height - (i.y + contentPane.height)
    if (i.x != s.x || i.y != s.y || right != 0 || low != 0) setBounds(x - (i.x - s.x), y - (i.y - s.y), width + (i.x - s.x) + right, height + (i.y - s.y) + low)
}
/** To the front, though another window has the keyboard. */
fun ComposeWindow.rise() {
    isVisible = true; isAlwaysOnTop = true; toFront(); isAlwaysOnTop = false
    // the keys go to what's drawn, not to the frame around it
    fun inner(c: java.awt.Component): java.awt.Component? = if (c is java.awt.Container && c.componentCount > 0) c.components.firstNotNullOfOrNull(::inner) ?: c.takeIf { it.isFocusable } else c.takeIf { it.isFocusable }
    (inner(contentPane) ?: this).requestFocus()
}
