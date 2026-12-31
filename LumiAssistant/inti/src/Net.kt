package lumi.assistant.inti

import kotlinx.serialization.json.JsonElement
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.URI
import java.net.URLEncoder

class Req(val method: String, val url: String, val headers: Map<String, String> = emptyMap(), val body: ByteArray? = null, val timeoutMs: Int = 60_000)
class Res(val code: Int, private val head: Map<String, String>, val stream: InputStream) : AutoCloseable {
    fun header(n: String) = head[n.lowercase()]
    fun text(max: Int = 40_000_000) = stream.use { s -> s.readUpTo(max).toString(Charsets.UTF_8) }
    override fun close() { runCatching { stream.close() } }
}
/** Android and Java have different ways to send something; redirects aren't followed there but here. */
interface Wire { fun send(r: Req): Res }

fun InputStream.readUpTo(max: Int): ByteArray { val o = java.io.ByteArrayOutputStream(); val b = ByteArray(32 * 1024); while (o.size() < max) { val n = read(b, 0, minOf(b.size, max - o.size())); if (n < 0) break; o.write(b, 0, n) }; return o.toByteArray() }

/** It didn't work, said so that a person understands it. */
open class Trouble(val say: String, val code: Int = 0, cause: Throwable? = null) : IOException(say, cause)
/** The allowance or the money is used up. `until`: when it's back, 0 when nobody says */
class Spent(say: String, val until: Long = 0) : Trouble(say, 429)

fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
/** For a path: the slashes stay */
fun encPath(s: String) = s.split('/').joinToString("/", transform = ::enc)

class Net(private val wire: Wire) {
    /** The key goes along only to the host it was meant for. */
    fun open(r: Req, inner: Boolean = true): Res {
        var now = r
        repeat(6) {
            if (!inner) outside(now.url)
            val a = try { wire.send(now) } catch (e: Trouble) { throw e } catch (e: IOException) { throw Trouble(whyNot(e), 0, e) }
            if (a.code !in listOf(301, 302, 303, 307, 308)) return a
            val to = a.header("location") ?: return a
            a.close()
            val next = URI(now.url).resolve(to.replace(" ", "%20")).toString()
            val same = URI(next).host == URI(now.url).host
            val keep = if (a.code == 303) "GET" else now.method
            now = Req(keep, next, if (same) now.headers else now.headers.filterKeys { it.lowercase() !in setOf("authorization", "x-api-key", "cookie") }, if (keep == "GET") null else now.body, now.timeoutMs)
        }
        throw Trouble("Alamatnya berputar-putar")
    }
    fun call(method: String, url: String, headers: Map<String, String> = emptyMap(), body: JsonElement? = null, timeoutMs: Int = 60_000): Pair<Int, String> =
        open(Req(method, url, headers + (if (body != null) mapOf("Content-Type" to "application/json") else emptyMap()), body?.toString()?.toByteArray(), timeoutMs)).use { it.code to it.text() }

    companion object {
        /** What a model asks to open must not lead into your own network. */
        fun outside(url: String) {
            val u = runCatching { URI(url) }.getOrNull() ?: throw Trouble("Alamat tidak dikenali")
            if (u.scheme != "https" && u.scheme != "http") throw Trouble("Hanya alamat http dan https")
            val all = runCatching { InetAddress.getAllByName(u.host ?: throw Trouble("Alamat tidak dikenali")) }.getOrElse { if (it is Trouble) throw it; throw Trouble("Situs ${u.host} tidak ditemukan") }
            if (all.any { inside(it) }) throw Trouble("Alamat di jaringan sendiri tidak dibuka")
        }
        internal fun inside(a: InetAddress): Boolean {
            val b = a.address.map { it.toInt() and 255 }
            if (a.isLoopbackAddress || a.isAnyLocalAddress || a.isLinkLocalAddress || a.isSiteLocalAddress || a.isMulticastAddress) return true
            if (b.size == 4) return b[0] == 100 && b[1] in 64..127 || b[0] == 0 || b[0] == 198 && b[1] in 18..19 || b[0] >= 240
            // unique local, and IPv4 dressed as IPv6
            return b[0] and 0xFE == 0xFC || b.take(12) == List(10) { 0 } + listOf(255, 255) && inside(InetAddress.getByAddress(a.address.copyOfRange(12, 16))) || b.take(2) == listOf(0, 0x64) && b[2] == 0xFF
        }
    }
}

fun whyNot(e: Throwable): String = when (e) {
    is Trouble -> e.say
    is java.net.UnknownHostException, is java.net.ConnectException, is java.net.NoRouteToHostException -> "Tidak bisa tersambung. Periksa internet"
    is java.net.SocketTimeoutException -> "Terlalu lama tidak ada jawaban"
    is javax.net.ssl.SSLException -> "Sambungan aman gagal"
    else -> if (e::class.java.simpleName.contains("Timeout")) "Terlalu lama tidak ada jawaban" else if (e::class.java.simpleName.contains("Connect")) "Tidak bisa tersambung. Periksa internet" else e.message?.take(200) ?: e::class.java.simpleName
}

/** The words of a web page, with its links, without the rest. */
object Page {
    private val LOST = Regex("(?is)<(script|style|noscript|svg|head|template|iframe)\\b.*?</\\1\\s*>|<!--.*?-->")
    fun title(h: String) = Regex("(?is)<title[^>]*>(.*?)</title>").find(h)?.groupValues?.get(1)?.let(::plain)?.trim().orEmpty()
    fun text(h: String, from: String = ""): String {
        var t = LOST.replace(h, " ")
        t = Regex("(?is)<a\\b[^>]*href=[\"']([^\"'#]+)[\"'][^>]*>(.*?)</a>").replace(t) { m ->
            val name = plain(Regex("<[^>]+>").replace(m.groupValues[2], " ")).trim().replace(Regex("\\s+"), " ")
            val to = runCatching { if (from.isEmpty()) m.groupValues[1] else URI(from).resolve(m.groupValues[1].trim()).toString() }.getOrDefault("")
            if (name.isEmpty()) " " else if (to.startsWith("http") && name.length > 3) " [$name]($to) " else " $name "
        }
        t = Regex("(?i)<(h[1-6])\\b[^>]*>").replace(t) { "\n\n" + "#".repeat(it.groupValues[1][1] - '0') + " " }
        t = Regex("(?i)<li\\b[^>]*>").replace(t, "\n- ")
        t = Regex("(?i)<(br|/p|/div|/tr|/h[1-6]|/section|/article|/pre|/table)\\b[^>]*>").replace(t, "\n")
        t = Regex("(?i)</t[dh]>").replace(t, " | ")
        t = plain(Regex("(?s)<[^>]+>").replace(t, " "))
        return t.lines().joinToString("\n") { it.replace(Regex("[ \\t\\u00a0]+"), " ").trim() }.replace(Regex("\n{3,}"), "\n\n").trim()
    }
    private val NAMES = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ", "ndash" to "–", "mdash" to "—", "hellip" to "…", "rsquo" to "’", "lsquo" to "‘", "rdquo" to "”", "ldquo" to "“", "copy" to "©", "times" to "×")
    fun plain(s: String) = Regex("&(#x?[0-9a-fA-F]+|[a-zA-Z]+);").replace(s) { m ->
        val k = m.groupValues[1]
        if (k[0] == '#') runCatching { String(Character.toChars(if (k[1] == 'x' || k[1] == 'X') k.drop(2).toInt(16) else k.drop(1).toInt())) }.getOrDefault("") else NAMES[k] ?: m.value
    }
}
