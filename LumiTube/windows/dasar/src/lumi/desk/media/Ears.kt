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

private class Com(p: Pointer) : Unknown(p) { fun ask(i: Int, vararg a: Any?): Int = _invokeNativeInt(i, arrayOf(pointer, *a)) }
private fun Com.get(i: Int, vararg a: Any?): Com? { val o = PointerByReference(); return if (ask(i, *a, o) == 0 && o.value != null) Com(o.value) else null }
private fun Com.also(id: String): Com? { val o = PointerByReference(); return if (QueryInterface(REFIID(IID(id)), o).toInt() == 0) Com(o.value) else null }
private fun devices(): Com? { val o = PointerByReference(); return if (Ole32.INSTANCE.CoCreateInstance(CLSID("{BCDE0395-E52F-467C-8E3D-C4579291692E}"), null, 23, IID("{A95664D2-9614-4F35-A746-DE8DB63617E6}"), o).toInt() == 0) Com(o.value) else null }

/** The volume of the computer itself. The slider in the app is this one, so there's only one volume and it says the same everywhere. */
object Master {
    private val asked = java.util.concurrent.LinkedBlockingQueue<Pair<Float?, Boolean?>>()
    fun ask(level: Float? = null, mute: Boolean? = null) { asked += level to mute }

    /** Tells what it is now and each time it changes, whoever changed it, for whatever device plays at the moment. `gone`: there's none. */
    fun follow(told: (Float, Boolean) -> Unit, gone: () -> Unit) = thread(isDaemon = true, name = "volume") {
        runCatching {
            Ole32.INSTANCE.CoInitializeEx(null, 0)
            var v: Com? = null; var since = 0L; var last: Pair<Float, Boolean>? = null; var none = false
            while (true) {
                val a = asked.poll(200, java.util.concurrent.TimeUnit.MILLISECONDS)
                // a headset may have come or gone
                if (v == null || System.currentTimeMillis() - since > 1500) {
                    v?.Release(); since = System.currentTimeMillis()
                    v = devices()?.let { all -> all.get(4, 0, 1)?.let { d -> d.get(3, REFIID(IID("{5CDF2C82-841E-4546-9722-0CF74078229A}")), 23, null).also { d.Release() } }.also { all.Release() } }
                }
                val e = v
                if (e == null) { if (!none) { none = true; last = null; gone() }; continue }
                none = false
                if (a != null) {
                    // of many while it's dragged only the latest counts
                    var level = a.first; var mute = a.second
                    while (true) { val n = asked.poll() ?: break; level = n.first ?: level; mute = n.second ?: mute }
                    level?.let { e.ask(7, it, null) }; mute?.let { e.ask(14, if (it) 1 else 0, null) }
                }
                val f = FloatByReference(); val m = IntByReference()
                if (e.ask(9, f) != 0 || e.ask(15, m) != 0) { e.Release(); v = null; continue }
                val now = f.value to (m.value != 0)
                if (asked.isEmpty() && (last == null || kotlin.math.abs(now.first - last!!.first) > 0.002f || now.second != last!!.second || a != null)) { last = now; told(now.first, now.second) }
            }
        }.onFailure { lumi.desk.Log.w("suara", "volume Windows tidak terbaca: $it"); gone() }
    }
}

/** Listens at Windows' own meters whether what's played really comes out of this app, and how loud. */
object Ears {
    private fun Com.peak(): Float { val f = FloatByReference(); return if (ask(3, f) == 0) f.value else -1f }
    private const val METER = "{C02216F6-8C67-4B5B-9D00-D008E73E0064}"

    /** The loudest within some time: of this app, and of the whole device. Below zero: Windows doesn't know it. */
    fun listen(ms: Long): Pair<Float, Float> {
        if (!isWindows) return -1f to -1f
        Ole32.INSTANCE.CoInitializeEx(null, 0)
        val all = devices() ?: return -1f to -1f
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
