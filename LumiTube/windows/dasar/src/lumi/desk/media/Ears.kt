package lumi.desk.media

import com.sun.jna.Pointer
import com.sun.jna.platform.win32.COM.Unknown
import com.sun.jna.platform.win32.Guid.CLSID
import com.sun.jna.platform.win32.Guid.IID
import com.sun.jna.platform.win32.Guid.REFIID
import com.sun.jna.platform.win32.Ole32
import com.sun.jna.ptr.FloatByReference
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import lumi.desk.isWindows
import kotlin.concurrent.thread

/** Listens at Windows' own meters whether what's played really comes out of this app, and how loud. */
object Ears {
    private class Com(p: Pointer) : Unknown(p) { fun ask(i: Int, vararg a: Any?): Int = _invokeNativeInt(i, arrayOf(pointer, *a)) }
    private fun Com.get(i: Int, vararg a: Any?): Com? { val o = PointerByReference(); return if (ask(i, *a, o) == 0 && o.value != null) Com(o.value) else null }
    private fun Com.also(id: String): Com? { val o = PointerByReference(); return if (QueryInterface(REFIID(IID(id)), o).toInt() == 0) Com(o.value) else null }
    private fun Com.peak(): Float { val f = FloatByReference(); return if (ask(3, f) == 0) f.value else -1f }
    private const val METER = "{C02216F6-8C67-4B5B-9D00-D008E73E0064}"

    /** The loudest within some time: of this app, and of the whole device. Below zero: Windows doesn't know it. */
    fun listen(ms: Long): Pair<Float, Float> {
        if (!isWindows) return -1f to -1f
        Ole32.INSTANCE.CoInitializeEx(null, 0)
        val out = PointerByReference()
        if (Ole32.INSTANCE.CoCreateInstance(CLSID("{BCDE0395-E52F-467C-8E3D-C4579291692E}"), null, 23, IID("{A95664D2-9614-4F35-A746-DE8DB63617E6}"), out).toInt() != 0) return -1f to -1f
        val all = Com(out.value)
        val device = all.get(4, 0, 1) ?: return (-1f to -1f).also { all.Release() }
        val meter = device.get(3, REFIID(IID(METER)), 23, null)
        val sessions = device.get(3, REFIID(IID("{77AA99A0-1BD6-484F-8BC7-2C654C9A9B6F}")), 23, null)
        val me = ProcessHandle.current().pid().toInt()
        var mine = -1f; var whole = -1f; val end = System.currentTimeMillis() + ms
        do {
            whole = maxOf(whole, meter?.peak() ?: -1f)
            sessions?.get(5)?.let { list ->
                val n = IntByReference(); list.ask(3, n)
                for (i in 0 until n.value) list.get(4, i)?.let { s ->
                    val pid = IntByReference()
                    s.also("{BFB7FF88-7239-4FC9-8FA2-07C950BE9C6D}")?.let { c -> c.ask(14, pid); if (pid.value == me) c.also(METER)?.let { m -> mine = maxOf(mine, m.peak()); m.Release() }; c.Release() }
                    s.Release()
                }
                list.Release()
            }
            Thread.sleep(60)
        } while (System.currentTimeMillis() < end)
        listOf(sessions, meter, device, all).forEach { it?.Release() }
        return mine to whole
    }
    fun aside(f: () -> Unit) = thread(isDaemon = true, name = "telinga") { runCatching(f).onFailure { lumi.desk.Log.w("suara", "tidak terbaca: $it") } }
}
