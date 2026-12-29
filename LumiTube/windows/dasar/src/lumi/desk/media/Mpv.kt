package lumi.desk.media

import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.ptr.PointerByReference
import lumi.desk.Log
import lumi.desk.isWindows
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Pixmap
import java.io.File
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

private interface Lib : Library {
    fun mpv_create(): Pointer?
    fun mpv_initialize(h: Pointer): Int
    fun mpv_terminate_destroy(h: Pointer)
    fun mpv_wakeup(h: Pointer)
    fun mpv_set_option_string(h: Pointer, k: String, v: String): Int
    fun mpv_set_property_string(h: Pointer, k: String, v: String): Int
    fun mpv_get_property_string(h: Pointer, k: String): Pointer?
    fun mpv_free(p: Pointer)
    fun mpv_command(h: Pointer, args: Array<String?>): Int
    fun mpv_command_async(h: Pointer, id: Long, args: Array<String?>): Int
    fun mpv_observe_property(h: Pointer, id: Long, name: String, format: Int): Int
    fun mpv_request_log_messages(h: Pointer, level: String): Int
    fun mpv_wait_event(h: Pointer, timeout: Double): Pointer
    fun mpv_error_string(code: Int): String
    fun mpv_render_context_create(out: PointerByReference, h: Pointer, params: Pointer): Int
    fun mpv_render_context_set_update_callback(c: Pointer, f: Wake?, x: Pointer?)
    fun mpv_render_context_update(c: Pointer): Long
    fun mpv_render_context_render(c: Pointer, params: Pointer): Int
    fun mpv_render_context_free(c: Pointer)
}
interface Wake : Callback { fun invoke(x: Pointer?) }

sealed interface Said {
    class Started(val entry: Long) : Said
    class Ended(val entry: Long, val reason: Int, val error: String) : Said
    data object Loaded : Said
    data object Restarted : Said
    class Prop(val name: String, val number: Double?, val flag: Boolean?) : Said
    class Told(val words: List<String>) : Said
}

/** libmpv, which decodes and sounds. Its pictures come as plain pixels, so the app draws over them whatever it wants. */
class Mpv(options: Map<String, String>, private val tell: (Said) -> Unit, private val drawn: (Image) -> Unit) {
    companion object {
        /** Where libmpv-2.dll is */
        var folder: File? = null
        private val lib: Lib by lazy {
            folder?.let { NativeLibrary.addSearchPath("libmpv-2", it.path); NativeLibrary.addSearchPath("mpv", it.path) }
            Native.load(if (isWindows) "libmpv-2" else "mpv", Lib::class.java, mapOf(Library.OPTION_STRING_ENCODING to "UTF-8"))
        }
        val works by lazy { runCatching { lib }.onFailure { Log.w("mpv", "tidak ada", it) }.isSuccess }
    }

    private val h = lib.mpv_create() ?: error("mpv")
    @Volatile private var alive = true
    private var entries = 0L
    private val ready = Semaphore(0)
    /** The size its picture has, told by its properties */
    @Volatile var width = 0; @Volatile var height = 0
    /** How wide it's shown; 0: nowhere */
    @Volatile var seen = 0
    private var render: Pointer? = null
    private val wake = object : Wake { override fun invoke(x: Pointer?) { ready.release() } }
    private val painter: Thread
    private val listener: Thread

    init {
        for ((k, v) in options) lib.mpv_set_option_string(h, k, v).let { if (it < 0) Log.w("mpv", "$k=$v ${lib.mpv_error_string(it)}") }
        lib.mpv_initialize(h).let { check(it >= 0) { lib.mpv_error_string(it) } }
        lib.mpv_request_log_messages(h, "error")
        for (p in listOf("time-pos", "duration", "demuxer-cache-time", "dwidth", "dheight", "video-params/aspect", "speed")) lib.mpv_observe_property(h, 0, p, 5)
        for (p in listOf("paused-for-cache", "seeking", "eof-reached")) lib.mpv_observe_property(h, 0, p, 3)
        val api = Memory(4).apply { setString(0, "sw") }
        val params = Memory(32).apply { clear(); setInt(0, 1); setPointer(8, api) }
        val out = PointerByReference()
        if (options["vo"] == "libmpv") { if (lib.mpv_render_context_create(out, h, params) >= 0) { render = out.value; lib.mpv_render_context_set_update_callback(out.value, wake, null) } else Log.w("mpv", "tanpa gambar") }
        java.lang.ref.Reference.reachabilityFence(api)
        listener = thread(isDaemon = true, name = "mpv") { listen() }
        painter = thread(isDaemon = true, name = "mpv-gambar") { paint() }
    }

    private fun listen() {
        while (alive) {
            val e = lib.mpv_wait_event(h, 1.0)
            val data = e.getPointer(16)
            when (e.getInt(0)) {
                0 -> {}
                1 -> return
                2 -> { val from = data.getPointer(0).getString(0); val text = data.getPointer(16).getString(0, "UTF-8").trim(); if (from != "vd" && !from.startsWith("ffmpeg")) Log.w("mpv", "$from: ${text.replace(Regex("https?://\\S+"), "…").take(200)}") }
                6 -> tell(Said.Started(data.getLong(0)))
                7 -> tell(Said.Ended(data.getLong(8), data.getInt(0), lib.mpv_error_string(data.getInt(4))))
                8 -> tell(Said.Loaded)
                16 -> { val n = data.getInt(0); val a = data.getPointer(8); tell(Said.Told((0 until n).map { a.getPointer(it * 8L).getString(0, "UTF-8") })) }
                21 -> tell(Said.Restarted)
                22 -> {
                    val name = data.getPointer(0).getString(0)
                    val v = data.getPointer(16)
                    val said = when (data.getInt(8)) { 5 -> Said.Prop(name, v.getDouble(0), null); 3 -> Said.Prop(name, null, v.getInt(0) != 0); else -> Said.Prop(name, null, null) }
                    if (name == "dwidth") width = said.number?.toInt() ?: 0; if (name == "dheight") height = said.number?.toInt() ?: 0
                    tell(said)
                }
            }
        }
    }

    private fun paint() {
        val c = render ?: return
        var room: Memory? = null
        val size = Memory(8); val stride = Memory(8); val format = Memory(8).apply { setString(0, "bgr0") }
        val params = Memory(16 * 5).apply { clear() }
        try {
            while (alive) {
                ready.tryAcquire(500, TimeUnit.MILLISECONDS); ready.drainPermits()
                if (!alive) break
                if (lib.mpv_render_context_update(c) and 1L == 0L) continue
                var w = width; var t = height
                if (w <= 0 || t <= 0) { w = 64; t = 36 }
                // where nobody sees it, it's only taken; where it's small, half of it is enough
                val shown = seen
                if (shown <= 0) { w = 64; t = 36 } else if (shown < w * 0.45f) { w /= 2; t /= 2 }
                w = (w and 1.inv()).coerceAtLeast(2); t = (t and 1.inv()).coerceAtLeast(2)
                val row = (w * 4 + 63) / 64 * 64
                val need = row.toLong() * t
                if (room == null || room.size() < need || room.size() > need * 4 + 1_000_000) room = Memory(need + 64).let { it.align(64) }
                size.setInt(0, w); size.setInt(4, t); stride.setLong(0, row.toLong())
                listOf(17 to size, 18 to format, 19 to stride, 20 to room).forEachIndexed { i, (kind, p) -> params.setInt(i * 16L, kind); params.setPointer(i * 16L + 8, p) }
                if (lib.mpv_render_context_render(c, params) < 0 || shown <= 0) continue
                val pix = Pixmap.make(ImageInfo(w, t, ColorType.BGRA_8888, ColorAlphaType.OPAQUE), Pointer.nativeValue(room), row)
                val i = Image.makeFromPixmap(pix); pix.close()
                drawn(i)
            }
        } finally { lib.mpv_render_context_set_update_callback(c, null, null); lib.mpv_render_context_free(c) }
    }

    fun set(k: String, v: String) { if (alive) lib.mpv_set_property_string(h, k, v).let { if (it < 0) Log.w("mpv", "$k: ${lib.mpv_error_string(it)}") } }
    fun get(k: String): String? { if (!alive) return null; val p = lib.mpv_get_property_string(h, k) ?: return null; return p.getString(0, "UTF-8").also { lib.mpv_free(p) } }
    fun run(vararg a: String): Int = if (!alive) -1 else lib.mpv_command(h, arrayOf(*a, null)).also { if (it < 0) Log.w("mpv", "${a.first()}: ${lib.mpv_error_string(it)}") }
    /** The number mpv gives the file, to know which one its messages are about */
    fun load(url: String, how: String, options: String = ""): Long { if (options.isEmpty()) run("loadfile", url, how) else run("loadfile", url, how, "-1", options); return ++entries }

    fun close() {
        if (!alive) return
        alive = false; ready.release(); lib.mpv_wakeup(h)
        thread(name = "mpv-tutup") { painter.join(3000); listener.join(3000); lib.mpv_terminate_destroy(h) }
    }
}
