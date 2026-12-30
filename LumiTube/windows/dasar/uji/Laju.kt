package lumi.desk

import java.lang.management.ManagementFactory
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities
import kotlin.concurrent.thread

/** How long the window can't answer while something is done, and what it was busy with then. */
class Laju(private val w: Walk) {
    private val threads = ManagementFactory.getThreadMXBean()
    private val os = ManagementFactory.getOperatingSystemMXBean() as com.sun.management.OperatingSystemMXBean
    private val edt = w.ui { Thread.currentThread() }

    fun measure(name: String, stacks: Boolean = true, f: () -> Unit) {
        val gaps = java.util.Collections.synchronizedList(ArrayList<Double>()); val on = AtomicBoolean(true)
        val seen = HashMap<String, Int>(); var samples = 0
        val beat = thread(isDaemon = true) { while (on.get()) { val t = System.nanoTime(); runCatching { SwingUtilities.invokeAndWait { } }; gaps += (System.nanoTime() - t) / 1e6; Thread.sleep(1) } }
        val look = thread(isDaemon = true) { while (stacks && on.get()) { val s = edt.stackTrace; samples++; for (k in s.map(::part).distinct()) if (k.isNotEmpty()) seen.merge(k, 1, Int::plus); Thread.sleep(4) } }
        val c0 = threads.getThreadCpuTime(edt.threadId()); val p0 = os.processCpuTime; val t0 = System.nanoTime()
        f()
        val s = (System.nanoTime() - t0) / 1e9; val c = (threads.getThreadCpuTime(edt.threadId()) - c0) / 1e9; val p = (os.processCpuTime - p0) / 1e9
        on.set(false); beat.join(2000); look.join(500)
        val g = gaps.toList().sorted(); fun at(q: Double) = g.getOrElse((g.size * q).toInt()) { 0.0 }
        println("LAJU   %-26s %5.1f s | tertahan p50 %5.1f p95 %5.1f p99 %5.1f maks %6.1f ms, >33ms %d, >80ms %d | jendela %3.0f%% proses %3.0f%%".format(name, s, at(.5), at(.95), at(.99), g.lastOrNull() ?: 0.0, g.count { it > 33 }, g.count { it > 80 }, c / s * 100, p / s * 100))
        if (stacks && samples > 0) println("       " + seen.entries.sortedByDescending { it.value }.take(26).joinToString("  ") { "${it.key} ${it.value * 100 / samples}%" })
    }
    /** What a line of a stack stands for */
    private fun part(e: StackTraceElement): String { val c = e.className; val m = e.methodName; return when {
        c.startsWith("com.vickvam") || c.startsWith("lumi.desk") -> c.substringAfterLast('.').substringBefore('$') + "." + m.take(24)
        c.startsWith("org.jetbrains.skia.") && "_n" in m -> "skia:" + m.take(34)
        c.endsWith("LayoutNodeSubcompositionsState") && m.startsWith("subcompose") -> "[susun]"
        c.endsWith("MeasureAndLayoutDelegate") && m.startsWith("measureAndLayout") -> "[ukur]"
        c.contains("Recomposer") && m.startsWith("performRecompose") -> "[susun ulang]"
        c.contains("Prefetch") -> "[siapkan]"
        c.contains("Redrawer") -> c.substringAfterLast('.').substringBefore('$') + "." + m.take(20)
        c.endsWith("RenderNodeLayer") && m == "drawLayer" -> "[lapisan]"
        c.contains("SkiaLayer") && m == "draw" -> "[gambar]"
        c.contains("WaitMessage") || m == "park" || c.endsWith("Unsafe") && m == "park" -> "(diam)"
        c == "java.lang.ClassLoader" && m == "loadClass" -> "[muat kelas]"
        else -> "" } }
    fun wheel(n: Int, every: Long, down: Boolean = true) = repeat(n) { w.robot.mouseWheel(if (down) 1 else -1); Thread.sleep(every) }
}
