// The stream lookup is adapted from Sonavelt (https://github.com/Agapenordev/sonavelt),
// MIT License, Copyright (c) 2026 Agapenordev. See THIRD_PARTY.md. Every call here blocks: keep it off the main thread.
package com.vickvam.lumitube.yt

import android.webkit.CookieManager
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

const val APP_UA = "LumiTube/1.0 (https://github.com/vickvam/LumiSuite)"
private const val VISION_UA = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15"

fun open(url: String, timeoutMs: Int = 15_000, headers: Map<String, String> = emptyMap()): HttpURLConnection =
    (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = timeoutMs
        readTimeout = timeoutMs
        setRequestProperty("User-Agent", APP_UA)
        headers.forEach { (k, v) -> setRequestProperty(k, v) }
    }

fun fetchBytes(url: String, timeoutMs: Int = 10_000): ByteArray? = runCatching {
    val c = open(url, timeoutMs)
    try { if (c.responseCode >= 400) null else c.inputStream.use { it.readCapped(8 shl 20) } } finally { c.disconnect() }
}.getOrNull()

private fun InputStream.readCapped(max: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(16 * 1024)
    while (out.size() < max) { val n = read(buf); if (n < 0) break; out.write(buf, 0, n) }
    return out.toByteArray()
}

/** Turns "fancy" Unicode letters that titles use back into plain ones, so the app's font can draw them. */
fun plainText(s: String): String {
    val out = StringBuilder()
    var i = 0
    while (i < s.length) {
        val cp = s.codePointAt(i)
        i += Character.charCount(cp)
        when (cp) {
            in 0x1D400..0x1D6A3 -> { val k = (cp - 0x1D400) % 52; out.append(if (k < 26) 'A' + k else 'a' + (k - 26)) }
            in 0x1D7CE..0x1D7FF -> out.append('0' + (cp - 0x1D7CE) % 10)
            in 0xFF01..0xFF5E -> out.append((cp - 0xFEE0).toChar())
            else -> out.appendCodePoint(cp)
        }
    }
    return out.toString()
}

/** One picture stream. `size` in bytes, 0 when unknown. */
data class Picture(val url: String, val height: Int, val vp9: Boolean, val size: Long, val fps: Int = 0) { val label get() = "${height}p" + if (fps > 30) "$fps" else "" }

/** Small stills of the whole video on sheets, for the preview while scrubbing. */
data class Board(val url: String, val w: Int, val h: Int, val count: Int, val cols: Int, val rows: Int, val everyMs: Int)

class Addresses(val pictures: List<Picture>, val sound: String, val soundSize: Long, val captions: List<Caption>, val board: Board?, val at: Long = System.currentTimeMillis()) {
    val fresh get() = System.currentTimeMillis() - at < 3 * 3600_000L

    /** The best picture that is no taller than `max`; on slow phones H.264, which nearly every chip decodes. */
    fun pick(max: Int, plain: Boolean): Picture {
        val fit = pictures.filter { it.height <= max }.ifEmpty { listOf(pictures.minBy { it.height }) }
        val top = fit.maxOf { it.height }
        return fit.filter { it.height == top }.let { l -> l.firstOrNull { it.vp9 != plain } ?: l.first() }
    }
    val heights get() = pictures.map { it.height }.distinct().sortedDescending()
}

object YouTube {
    init { NewPipe.init(Dl) }

    private val resolved = ConcurrentHashMap<String, Addresses>()
    @Volatile private var visitor: String? = null
    @Volatile private var quickRefusedAt = 0L

    fun forget(id: String) { resolved.remove(id) }
    /** A fresh address was refused: use the other way for an hour. */
    fun refusedQuickWay() { quickRefusedAt = System.currentTimeMillis() }

    fun innertube(call: String, client: JSONObject, body: JSONObject = JSONObject(), site: String = "www", signedIn: Boolean = false): JSONObject {
        body.put("context", JSONObject().put("client", client))
        val headers = mutableMapOf("Content-Type" to "application/json", "User-Agent" to VISION_UA)
        if (signedIn) headers += Account.headers() ?: throw IOException("Belum masuk ke YouTube")
        val c = open("https://$site.youtube.com/youtubei/v1/$call?prettyPrint=false", 15_000, headers)
        c.doOutput = true
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        if (c.responseCode == 401 || c.responseCode == 403 && signedIn) throw IOException("Sesi YouTube berakhir, silakan masuk lagi")
        return JSONObject(c.inputStream.use { it.bufferedReader().readText() })
    }

    /** One visitor id for all lookups: a new one each time soon looks like a bot. */
    @Synchronized fun visitorId(): String = visitor ?: innertube("visitor_id", JSONObject().put("clientName", "WEB").put("clientVersion", "2.20260101.00.00"))
        .getJSONObject("responseContext").getString("visitorData").let { java.net.URLDecoder.decode(it.replace("+", "%2B"), "UTF-8") }.also { visitor = it }

    fun video(id: String): Addresses {
        resolved[id]?.takeIf { it.fresh }?.let { return it }
        val quick = if (System.currentTimeMillis() - quickRefusedAt > 3600_000) runCatching { visionOs(id) }.getOrNull() else null
        return (quick ?: extracted(id)).also { if (resolved.size > 40) resolved.clear(); resolved[id] = it }
    }

    private fun visionOs(id: String): Addresses? {
        repeat(2) { n ->
            val client = JSONObject().put("clientName", "VISIONOS").put("clientVersion", "1.02").put("deviceMake", "Apple").put("deviceModel", "RealityDevice17,1")
                .put("osName", "visionOS").put("osVersion", "26.5.23O471").put("hl", "en").put("visitorData", visitorId())
            val answer = innertube("player", client, JSONObject().put("videoId", id).put("contentCheckOk", true).put("racyCheckOk", true))
            read(answer)?.let { return it }
            if (answer.optJSONObject("playabilityStatus")?.optString("status") != "LOGIN_REQUIRED") return null
            if (n == 0) Thread.sleep(600)
        }
        return null
    }

    private fun extracted(id: String): Addresses {
        val info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$id")
        val sound = info.audioStreams.filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl }.maxByOrNull { it.averageBitrate } ?: throw IOException("Video ini tidak punya suara yang bisa diputar")
        val pictures = info.videoOnlyStreams.filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl && it.height in 1..1440 }
            .map { Picture(it.content, minOf(it.height, it.width.takeIf { w -> w > 0 } ?: it.height), it.codec.orEmpty().startsWith("vp"), clen(it.content), it.fps) }
        if (pictures.isEmpty()) throw IOException("Video ini tidak punya gambar yang bisa diputar")
        val captions = info.subtitles.filter { it.isUrl }.distinctBy { it.languageTag to it.isAutoGenerated }
            .map { Caption(it.languageTag, it.displayLanguageName + if (it.isAutoGenerated) " (otomatis)" else "", it.isAutoGenerated, it.content.replace(Regex("&fmt=[^&]*"), "")) }
        return Addresses(pictures, sound.content, clen(sound.content), captions, null)
    }

    private fun clen(url: String) = Regex("[?&]clen=(\\d+)").find(url)?.groupValues?.get(1)?.toLongOrNull() ?: 0

    /** What a player answer has to play; null when it has nothing. */
    fun read(player: JSONObject): Addresses? {
        val all = player.optJSONObject("streamingData")?.optJSONArray("adaptiveFormats")?.objects().orEmpty().filter { it.has("url") }
        // not a dubbed track, nor the copy with its loudness flattened
        val sound = all.filter { it.optString("mimeType").startsWith("audio/") && !it.optBoolean("isDrc") && it.optJSONObject("audioTrack")?.optBoolean("audioIsDefault") != false }
            .maxByOrNull { it.optInt("averageBitrate", it.optInt("bitrate")) } ?: return null
        val pictures = all.mapNotNull { f ->
            val mime = f.optString("mimeType")
            val side = minOf(f.optInt("width"), f.optInt("height")) // upright videos count by their width
            val vp9 = "\"vp9\"" in mime || "\"vp09.00" in mime
            if (!mime.startsWith("video/") || side !in 1..1440 || !vp9 && "\"avc1" !in mime) null
            else Picture(f.getString("url"), side, vp9, f.optString("contentLength").toLongOrNull() ?: 0, f.optInt("fps"))
        }
        if (pictures.isEmpty()) return null
        return Addresses(pictures, sound.getString("url"), sound.optString("contentLength").toLongOrNull() ?: 0, parseCaptions(player), parseBoard(player))
    }

    private fun parseCaptions(player: JSONObject): List<Caption> =
        player.optJSONObject("captions")?.optJSONObject("playerCaptionsTracklistRenderer")?.optJSONArray("captionTracks")?.objects().orEmpty().mapNotNull { t ->
            val name = t.optJSONObject("name")?.let { n -> n.optString("simpleText").ifEmpty { n.optJSONArray("runs")?.optJSONObject(0)?.optString("text").orEmpty() } }.orEmpty()
            val url = t.optString("baseUrl").takeIf { it.startsWith("https://www.youtube.com/") }
            if (url == null || !t.has("languageCode")) null else Caption(t.getString("languageCode"), name.replace("auto-generated", "otomatis"), t.optString("kind") == "asr", url)
        }

    /** The spec is "address|w#h#count#cols#rows#ms#name#key|…", one part for each size. */
    fun parseBoard(player: JSONObject): Board? = runCatching {
        val parts = player.getJSONObject("storyboards").getJSONObject("playerStoryboardSpecRenderer").getString("spec").split('|')
        val level = (parts.size - 2).coerceAtMost(2)
        val f = parts[level + 1].split('#')
        val every = f[5].toInt()
        if (every <= 0) null else Board(parts[0].replace("\$L", "$level").replace("\$N", f[6]) + "&sigh=" + URLEncoder.encode(f[7], "UTF-8"), f[0].toInt(), f[1].toInt(), f[2].toInt(), f[3].toInt(), f[4].toInt(), every)
    }.getOrNull()

    fun suggestions(words: String): List<String> = runCatching {
        val text = fetchBytes("https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&hl=id&gl=${Videos.region}&oe=utf-8&q=" + URLEncoder.encode(words, "UTF-8"), 5_000)!!.decodeToString()
        JSONArray(text).getJSONArray(1).let { a -> List(a.length()) { a.getString(it) } }
    }.getOrDefault(emptyList())

    /** Headers the stream's client expects, or the download is refused or slowed. */
    fun headersFor(url: String): Map<String, String> =
        if ("c=VISIONOS" in url) mapOf("User-Agent" to VISION_UA) else mapOf("Origin" to "https://www.youtube.com", "Referer" to "https://www.youtube.com/")

    private object Dl : Downloader() {
        override fun execute(request: Request): Response {
            val c = (URL(request.url()).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                requestMethod = request.httpMethod()
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0")
                request.headers().forEach { (k, vs) -> setRequestProperty(k, null); vs.forEach { addRequestProperty(k, it) } }
            }
            try {
                request.dataToSend()?.let { data -> c.doOutput = true; c.outputStream.use { it.write(data) } }
                val code = c.responseCode
                if (code == 429) throw ReCaptchaException("reCaptcha challenge requested", request.url())
                val body = (if (code >= 400) c.errorStream else c.inputStream)?.use { it.bufferedReader().readText() }
                return Response(code, c.responseMessage, c.headerFields.filterKeys { it != null }, body, c.url.toString())
            } finally { c.disconnect() }
        }
    }
}

fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull(::optJSONObject)

/** The YouTube sign-in. The password is typed on Google's own page and never seen here; the session stays in the phone's
 *  WebView cookies and is sent to www.youtube.com only, to read your library. Playback always runs signed out. */
object Account {
    private const val ORIGIN = "https://www.youtube.com"
    private fun cookies() = runCatching { CookieManager.getInstance().getCookie(ORIGIN) }.getOrNull().orEmpty()
    fun cookie(all: String, name: String) = all.split(';').map { it.trim() }.firstOrNull { it.startsWith("$name=") }?.substringAfter('=')
    private fun secret(all: String) = cookie(all, "SAPISID") ?: cookie(all, "__Secure-3PAPISID")
    val signedIn get() = cookies().let { secret(it) != null && (cookie(it, "LOGIN_INFO") != null) }

    fun hash(secret: String, seconds: Long): String =
        "SAPISIDHASH ${seconds}_" + MessageDigest.getInstance("SHA-1").digest("$seconds $secret $ORIGIN".toByteArray()).joinToString("") { "%02x".format(it) }

    fun headers(): Map<String, String>? {
        val all = cookies()
        val secret = secret(all) ?: return null
        return mapOf("Cookie" to all, "Authorization" to hash(secret, System.currentTimeMillis() / 1000), "X-Origin" to ORIGIN, "Origin" to ORIGIN, "X-Goog-AuthUser" to "0")
    }

    fun signOut() { CookieManager.getInstance().removeAllCookies(null); CookieManager.getInstance().flush() }
}

/** Why something didn't load, in words. */
fun whyNot(e: Throwable?): String = when (e) {
    is SignInConfirmNotBotException, is ReCaptchaException -> "YouTube menolak sementara. Coba lagi beberapa menit lagi"
    is java.net.UnknownHostException, is java.net.ConnectException, is java.net.SocketTimeoutException -> "Tidak ada koneksi internet"
    else -> when (e?.cause) {
        is java.net.UnknownHostException, is java.net.ConnectException -> "Tidak ada koneksi internet"
        else -> e?.message?.takeIf { it.length < 90 && "http" !in it } ?: "Gagal memuat"
    }
}
