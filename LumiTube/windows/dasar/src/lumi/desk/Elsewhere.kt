package lumi.desk

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sun.jna.platform.win32.User32
import com.sun.jna.ptr.IntByReference
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import kotlinx.coroutines.delay

/** Whether you went on to another program. The desktop's own parts, such as the taskbar, the start menu and the switcher, aren't one:
 *  you're only on your way there. Nor are this app's own windows, or the page to sign in with. */
object Elsewhere {
    var out by mutableStateOf(false); private set
    private var asking by mutableStateOf(false)
    private val DESK = setOf("Shell_TrayWnd", "Shell_SecondaryTrayWnd", "NotifyIconOverflowWindow", "TopLevelWindowForOverflowXamlIsland", "TaskListThumbnailWnd", "MultitaskingViewFrame", "TaskSwitcherWnd", "XamlExplorerHostIslandWindow", "ForegroundStaging", "Windows.UI.Core.CoreWindow", "ControlCenterWindow", "#32768")

    /** What's in front belongs to another program. */
    private fun another(): Boolean {
        if (!isWindows) return true
        val u = User32.INSTANCE
        val w = u.GetForegroundWindow() ?: return false
        val name = CharArray(200).let { String(it, 0, u.GetClassName(w, it, it.size)) }
        if (name in DESK) return false
        val id = IntByReference().also { u.GetWindowThreadProcessId(w, it) }.value.toLong()
        return id != ProcessHandle.current().pid() && "LumiWeb" !in ProcessHandle.of(id).flatMap { it.info().command() }.orElse("")
    }

    @Composable
    fun Follow(window: java.awt.Window) {
        DisposableEffect(window) {
            val l = object : WindowAdapter() {
                override fun windowActivated(e: WindowEvent) { asking = false; out = false }
                override fun windowDeactivated(e: WindowEvent) { asking = true }
            }
            window.addWindowListener(l); onDispose { window.removeWindowListener(l) }
        }
        LaunchedEffect(asking) { while (asking) { delay(200); if (asking && runCatching { another() }.getOrDefault(false)) { out = true; asking = false } } }
    }
}
