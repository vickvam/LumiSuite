package lumi.desk

import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.IOException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Talks to LumiWeb.exe, a small program around Windows' own WebView2: it shows Google's sign-in page and runs the code of YouTube's player.
 *  Apart from the app, so nothing of a browser stays in memory. */
object Web {
    lateinit var exe: File
    /** Where WebView2 keeps its profile, with the sign-in */
    lateinit var home: File
    val there get() = isWindows && ::exe.isInitialized && exe.exists()

    private fun start(vararg args: String) = ProcessBuilder(listOf(exe.path) + args).directory(exe.parentFile).redirectError(ProcessBuilder.Redirect.DISCARD).start()

    /** Shows the sign-in and gives the session's cookies, or null when it was closed. Blocks. */
    fun signIn(title: String, url: String, icon: File?, dark: Boolean): String? {
        if (!there) throw IOException("Halaman masuk tidak tersedia di sini")
        val p = start("masuk", home.path, title, url, icon?.path ?: "-", if (dark) "gelap" else "terang")
        val said = p.inputStream.bufferedReader().readLines().mapNotNull { runCatching { JSONObject(it) }.getOrNull() }
        p.waitFor(5, TimeUnit.SECONDS)
        said.firstOrNull { it.has("error") }?.let { throw IOException(it.getString("error")) }
        return said.firstOrNull { it.has("cookies") }?.getString("cookies")
    }

    /** Google changes some cookies now and then: this fetches those of now, without showing anything. */
    fun renew(): String? {
        if (!there || !home.exists()) return null
        val p = start("segarkan", home.path)
        val out = LinkedBlockingQueue<String>()
        thread(isDaemon = true) { runCatching { p.inputStream.bufferedReader().forEachLine(out::add) } }
        val line = out.poll(40, TimeUnit.SECONDS)
        if (p.isAlive) { p.waitFor(3, TimeUnit.SECONDS); p.destroy() }
        return line?.let { runCatching { JSONObject(it).optString("cookies").ifEmpty { null } }.getOrNull() }
    }

    fun forget() { if (::home.isInitialized) thread { repeat(10) { if (home.deleteRecursively()) return@thread; Thread.sleep(700) } } }

    // ---------- running the player's code ----------

    private var p: Process? = null
    private var reader: BufferedReader? = null
    @Volatile private var used = 0L

    /** Gives a question to the solver's code and returns its answer. Nothing it runs has a page, cookies or a way to the network. */
    @Synchronized fun solve(ask: String, codes: List<File>): String {
        if (!there) throw IOException("Pemecah tidak tersedia di sini")
        used = System.currentTimeMillis()
        val run = p?.takeIf { it.isAlive } ?: start("hitung", File(home.parentFile, "web-hitung").path, *codes.map { it.path }.toTypedArray()).also { n ->
            p = n; reader = n.inputStream.bufferedReader()
            // it goes after a minute without work
            thread(isDaemon = true) { while (n.isAlive) { Thread.sleep(10_000); if (System.currentTimeMillis() - used > 60_000) { n.destroy(); break } } }
        }
        val file = File.createTempFile("lumi", ".json"); val back = File(file.path + ".jawab")
        try {
            file.writeText(ask)
            run.outputStream.write((file.path + "\n").toByteArray()); run.outputStream.flush()
            val out = LinkedBlockingQueue<String>()
            val r = reader!!
            thread(isDaemon = true) { out.add(runCatching { r.readLine() }.getOrNull() ?: "habis") }
            val line = out.poll(45, TimeUnit.SECONDS)
            if (line != "siap") { run.destroy(); p = null; throw IOException(if (line == null) "Pemecah terlalu lama" else "Pemecah gagal: $line") }
            return back.readText()
        } finally { file.delete(); back.delete(); used = System.currentTimeMillis() }
    }
    fun close() { p?.destroy() }
}
