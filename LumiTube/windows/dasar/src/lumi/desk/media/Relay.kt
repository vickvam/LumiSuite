package lumi.desk.media

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import lumi.desk.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/** What the server answered when it wouldn't send something */
class HttpRefused(val code: Int) : IOException("YouTube menolak ($code)")

/** Something to play, given out from any place in it. */
abstract class Supply {
    /** Why it couldn't go on */
    @Volatile var problem: Throwable? = null
    abstract fun size(): Long
    abstract fun from(at: Long): InputStream
}

/** Hands sound and pictures to the player inside this computer only (127.0.0.1), under names nobody can guess. This way every request to YouTube
 *  goes through the app's own line, in parts, and a refusal is seen for what it is. */
object Relay {
    private val all = ConcurrentHashMap<String, Supply>()
    private val order = java.util.concurrent.ConcurrentLinkedQueue<String>()
    private val key = java.security.SecureRandom().let { r -> ByteArray(16).also(r::nextBytes).joinToString("") { "%02x".format(it) } }
    private val n = AtomicLong()
    private val server: HttpServer by lazy {
        HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0).apply {
            executor = Executors.newCachedThreadPool { r -> Thread(r, "relay").apply { isDaemon = true } }
            createContext("/") { x -> runCatching { serve(x) }; x.close() }
            start()
        }
    }

    fun add(s: Supply): String {
        val name = "$key-${n.incrementAndGet()}"
        all[name] = s; order += name
        while (all.size > 60) order.poll()?.let(all::remove)
        return "http://127.0.0.1:${server.address.port}/$name"
    }

    private fun serve(x: HttpExchange) {
        val s = all[x.requestURI.path.removePrefix("/")] ?: return x.sendResponseHeaders(404, -1)
        try {
            val size = s.size()
            val range = x.requestHeaders.getFirst("Range")?.let { Regex("bytes=(\\d+)-(\\d*)").find(it) }
            val from = range?.groupValues?.get(1)?.toLong() ?: 0
            val to = range?.groupValues?.get(2)?.toLongOrNull()?.coerceAtMost(size - 1) ?: (size - 1)
            x.responseHeaders.add("Accept-Ranges", "bytes"); x.responseHeaders.add("Content-Type", "application/octet-stream")
            if (from >= size) { x.responseHeaders.add("Content-Range", "bytes */$size"); return x.sendResponseHeaders(416, -1) }
            if (range != null) x.responseHeaders.add("Content-Range", "bytes $from-$to/$size")
            if (x.requestMethod == "HEAD") return x.sendResponseHeaders(200, -1)
            // the first bytes before anything is promised: a refusal comes as one
            val input = s.from(from)
            input.use {
                val buf = ByteArray(64 * 1024)
                var n = it.read(buf)
                if (n < 0) throw EOFException("kosong")
                x.sendResponseHeaders(if (range != null) 206 else 200, to - from + 1)
                var left = to - from + 1
                val out = x.responseBody
                while (n >= 0 && left > 0) {
                    val m = minOf(n.toLong(), left).toInt()
                    try { out.write(buf, 0, m); out.flush() } catch (e: IOException) { return } // the player went elsewhere
                    left -= m
                    if (left > 0) n = it.read(buf)
                }
            }
        } catch (e: Throwable) {
            s.problem = e
            Log.w("relay", "berhenti: ${e.javaClass.simpleName} ${e.message?.take(120)}")
            runCatching { x.sendResponseHeaders(502, -1) }
        }
    }
}

/** One address, asked for in parts of four megabytes: asked for whole, YouTube sends hardly faster than it plays. */
class UrlSupply(private val net: OkHttpClient, private val url: String, private val headers: Map<String, String>) : Supply() {
    private val known = Regex("[?&]clen=(\\d+)").find(url)?.groupValues?.get(1)?.toLongOrNull()
    @Volatile private var size = known ?: -1
    override fun size(): Long { if (size < 0) part(net, url, headers, 0, 1).use { r -> size = total(r) }; return size }
    override fun from(at: Long): InputStream = Parts(at, size()) { a, b -> part(net, url, headers, a, b).body.byteStream() }
    companion object {
        fun total(r: okhttp3.Response) = r.header("Content-Range")?.substringAfter('/')?.toLongOrNull() ?: r.body.contentLength()
        /** Bytes `a` until `b` */
        fun part(net: OkHttpClient, url: String, headers: Map<String, String>, a: Long, b: Long): okhttp3.Response {
            val r = net.newCall(Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.header("Range", "bytes=$a-${b - 1}").build()).execute()
            if (r.code != 206 && !(r.code == 200 && a == 0L)) { r.close(); throw HttpRefused(r.code) }
            return r
        }
    }
}

class FileSupply(private val f: File) : Supply() {
    override fun size() = f.length()
    override fun from(at: Long): InputStream = f.inputStream().also { it.channel.position(at) }
}

/** Reads on from part to part, and over a line that breaks off. */
class Parts(private var at: Long, private val end: Long, private val big: Long = 4_000_000, private val ask: (Long, Long) -> InputStream) : InputStream() {
    private var on: InputStream? = null
    private var to = 0L
    private var tries = 0
    override fun read(): Int { val b = ByteArray(1); return if (read(b, 0, 1) < 0) -1 else b[0].toInt() and 255 }
    override fun read(b: ByteArray, off: Int, len: Int): Int {
        while (true) {
            if (at >= end) return -1
            try {
                if (on == null || at >= to) { on?.close(); on = null; to = minOf(at + big, end); on = ask(at, to) }
                val n = on!!.read(b, off, minOf(len.toLong(), to - at).toInt())
                if (n < 0) throw EOFException("terputus")
                at += n; tries = 0
                return n
            } catch (e: IOException) {
                runCatching { on?.close() }; on = null
                if (e is HttpRefused || ++tries > 4) throw e
                Thread.sleep(400L * tries)
            }
        }
    }
    override fun close() { on?.close() }
}

/** Songs heard, kept in pieces on the disk so they're played again without the network. The one not heard for longest goes first when it's full. */
class Store(private val dir: File, private val room: () -> Long) {
    private val block = 256 * 1024
    private val open = HashMap<String, Kept>()
    init { dir.mkdirs() }

    inner class Kept(val key: String, val size: Long, private val f: File, private val note: File, private val has: java.util.BitSet) {
        val whole get() = synchronized(this) { has.cardinality() == blocks }
        private val blocks = ((size + block - 1) / block).toInt()
        fun has(at: Long) = synchronized(this) { has[(at / block).toInt()] }
        fun touch() { f.setLastModified(System.currentTimeMillis()) }
        fun read(at: Long, b: ByteArray, off: Int, len: Int): Int = RandomAccessFile(f, "r").use { it.seek(at); it.read(b, off, minOf(len.toLong(), block - at % block, size - at).toInt()) }
        fun put(i: Int, data: ByteArray, n: Int) = synchronized(this) { RandomAccessFile(f, "rw").use { it.seek(i.toLong() * block); it.write(data, 0, n) }; has.set(i); note.writeText("$key\n$size\n" + java.util.Base64.getEncoder().encodeToString(has.toByteArray())) }
        /** The end of what's missing from here on, at most `most` further */
        fun gap(at: Long, most: Long): Long { var i = (at / block).toInt(); val from = i; synchronized(this) { while (i < blocks && !has[i] && (i - from) * block.toLong() < most) i++ }; return minOf(i.toLong() * block, size) }
        fun start(at: Long) = at / block * block
        val bit get() = block
    }

    private fun name(key: String) = java.security.MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
    private fun load(note: File): Kept? = runCatching { val (k, s, b) = note.readLines(); Kept(k, s.toLong(), File(note.path.removeSuffix(".isi") + ".lagu"), note, java.util.BitSet.valueOf(java.util.Base64.getDecoder().decode(b))) }.getOrNull()
    @Synchronized private fun all() { if (open.isEmpty()) dir.listFiles().orEmpty().filter { it.name.endsWith(".isi") }.mapNotNull(::load).forEach { open[it.key] = it } }

    @Synchronized fun find(start: String): List<Kept> { all(); return open.values.filter { it.key.startsWith(start) } }
    @Synchronized fun of(key: String, size: Long): Kept {
        all()
        open[key]?.takeIf { it.size == size }?.let { return it }
        val n = name(key)
        File(dir, "$n.lagu").delete()
        fit(size)
        return Kept(key, size, File(dir, "$n.lagu").apply { createNewFile() }, File(dir, "$n.isi"), java.util.BitSet()).also { open[key] = it }
    }
    val used get() = dir.listFiles().orEmpty().sumOf { it.length() }
    @Synchronized fun fit(more: Long = 0) {
        all()
        var sum = used + more
        for (f in dir.listFiles().orEmpty().filter { it.name.endsWith(".lagu") }.sortedBy { it.lastModified() }) {
            if (sum <= room()) return
            sum -= f.length()
            // one that's being read can't be taken away on Windows; it goes the next time
            if (f.delete()) { val note = File(f.path.removeSuffix(".lagu") + ".isi"); note.delete(); open.values.removeAll { name(it.key) == f.name.removeSuffix(".lagu") } }
        }
    }
    @Synchronized fun clear() { dir.listFiles().orEmpty().forEach { it.delete() }; open.clear() }
}
