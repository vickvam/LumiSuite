package lumi.desk

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import java.io.File
import java.util.concurrent.Executors
import javax.swing.SwingUtilities
import javax.swing.Timer
import kotlin.concurrent.thread

/** The place in the app's window where YouTube's own player is shown. LumiWeb.exe draws it there, a window in this one; it lies over what's
 *  drawn here, so nothing of the app is ever on it, and it goes away while a menu or a question is open. Use on the main thread. */
object Pane {
    var window: ComposeWindow? = null
    private var p: Process? = null
    private var handle = 0L
    private var key: Any? = null
    private var hear: (String) -> Unit = {}
    private var gone: () -> Unit = {}
    private var page = ""
    private var host = ""
    private var spot: Any? = null
    private var last = ""
    private var file: File? = null
    private val pen = Executors.newSingleThreadExecutor { Thread(it, "pemutar").apply { isDaemon = true } }
    private fun tell(s: String) { val to = p ?: return; pen.execute { runCatching { to.outputStream.write((s + "\n").toByteArray()); to.outputStream.flush() } } }

    /** `k` is what plays; asked for again by another part of the window, it just goes on. */
    fun show(k: Any, name: String, html: () -> String, gone: () -> Unit, hear: (String) -> Unit) {
        this.hear = hear
        if (key === k) { this.gone = gone; return }
        val before = this.gone.takeIf { key != null }
        key = k; this.gone = gone; page = html(); host = name
        before?.invoke()
        if (!Web.there) return hear("{\"t\":\"galat\",\"code\":-3}")
        begin()
    }

    private fun begin() {
        val h = window?.windowHandle ?: return
        if (p?.isAlive != true || h != handle) {
            stop(); handle = h
            val n = runCatching { ProcessBuilder(Web.exe.path, "putar", File(Web.home.parentFile, "web-putar").path, host, h.toString()).directory(Web.exe.parentFile).redirectError(ProcessBuilder.Redirect.DISCARD).start() }.getOrElse { Log.w("Pemutar", "tidak bisa dimulai: $it"); return hear("{\"t\":\"galat\",\"code\":-2}") }
            p = n
            thread(isDaemon = true) {
                runCatching { n.inputStream.bufferedReader().forEachLine { l -> SwingUtilities.invokeLater { if (p === n) { if ("\"error\"" in l) Log.w("Pemutar", l) else if (key != null) hear(l) } } } }
                SwingUtilities.invokeLater { if (p === n) { p = null; if (key != null) hear("{\"t\":\"galat\",\"code\":-2}") } }
            }
        }
        val f = File.createTempFile("lumi", ".html").apply { deleteOnExit(); writeText(page) }
        file?.delete(); file = f
        last = ""; tell("buka ${f.path}")
    }

    /** No part of the window shows it any more. Not at once: it may only be moving to another place in it. */
    fun leave(k: Any) { Timer(450) { if (key === k && spot == null) { val g = gone; key = null; gone = {}; g(); tell("kosong"); last = ""; rest.restart() } }.apply { isRepeats = false; start() } }
    private val rest = Timer(60_000) { if (key == null) stop() }.apply { isRepeats = false }

    fun js(s: String) = tell("js $s")
    internal fun place(me: Any, x: Int, y: Int, w: Int, h: Int) {
        spot = me
        // another window of Windows' own, as when it was made anew for the whole screen
        if (key != null && p != null && window?.windowHandle != handle) begin()
        val s = if (Back.over > 0 || w < 2 || h < 2) "sembunyi" else "di $x $y $w $h"
        if (s != last) { last = s; tell(s) }
    }
    internal fun away(me: Any) { if (spot === me) { spot = null; last = "sembunyi"; tell(last) } }
    fun stop() { p?.let { n -> p = null; pen.execute { runCatching { n.outputStream.close() } }; thread(isDaemon = true) { if (!n.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) n.destroy() } }; last = "" }
}

@Composable
fun PaneView(modifier: Modifier) {
    val me = remember { Any() }
    val at = remember { IntArray(4) }
    fun put() = Pane.place(me, at[0], at[1], at[2], at[3])
    LaunchedEffect(Back.over) { if (at[2] > 0) put() }
    DisposableEffect(Unit) { onDispose { Pane.away(me) } }
    Box(modifier.onGloballyPositioned { c -> val o = c.positionInWindow(); at[0] = o.x.toInt(); at[1] = o.y.toInt(); at[2] = c.size.width; at[3] = c.size.height; put() })
}
