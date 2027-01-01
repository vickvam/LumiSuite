package lumi.assistant.pc

import com.sun.jna.Native
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import lumi.desk.Log
import lumi.desk.isWindows
import kotlin.concurrent.thread

/** News comes as a notification, so the button on the taskbar never has to flash. When something makes it flash all the same, that ends at once, and what was going on is written down. */
object Calmly {
    private interface Hook : StdCallLibrary { fun RegisterShellHookWindow(w: WinDef.HWND): Boolean }
    private const val FLASH = 0x8006
    // kept, or Java would clear it away while Windows still calls it
    private var ear: WinUser.WindowProc? = null
    @Volatile var ended = 0; private set

    fun watch(window: java.awt.Window, what: () -> String) {
        if (!isWindows) return
        val mine = runCatching { WinDef.HWND(Native.getWindowPointer(window)) }.getOrNull() ?: return
        thread(isDaemon = true, name = "tenang") {
            runCatching {
                val u = User32.INSTANCE; val hook = Native.load("user32", Hook::class.java, W32APIOptions.DEFAULT_OPTIONS); val told = u.RegisterWindowMessage("SHELLHOOK")
                ear = WinUser.WindowProc { h, m, w, l ->
                    if (m == told && (w.toInt() and 0xffff) == FLASH && l.toLong() == com.sun.jna.Pointer.nativeValue(mine.pointer)) {
                        val i = WinUser.FLASHWINFO(); i.cbSize = i.size(); i.hWnd = mine; i.dwFlags = WinUser.FLASHW_STOP; u.FlashWindowEx(i)
                        if (++ended <= 20) Log.w("tenang", "ikon berkedip dihentikan (${runCatching(what).getOrDefault("")})")
                    }
                    u.DefWindowProc(h, m, w, l)
                }
                val c = WinUser.WNDCLASSEX(); c.hInstance = Kernel32.INSTANCE.GetModuleHandle(null); c.lpfnWndProc = ear; c.lpszClassName = "LumiTenang"; u.RegisterClassEx(c)
                val w = u.CreateWindowEx(0, "LumiTenang", "", 0, 0, 0, 0, 0, null, null, c.hInstance, null) ?: return@runCatching
                hook.RegisterShellHookWindow(w); val m = WinUser.MSG(); while (u.GetMessage(m, null, 0, 0) > 0) { u.TranslateMessage(m); u.DispatchMessage(m) }
            }.onFailure { Log.w("tenang", "penjaga kedipan tidak jalan: $it") }
        }
    }
}
