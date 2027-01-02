// The stream lookup is adapted from Sonavelt (https://github.com/Agapenordev/sonavelt),
// MIT License, Copyright (c) 2026 Agapenordev. See THIRD_PARTY.md. Every call here blocks: keep it off the main thread.
package com.vickvam.lumimusic.yt

import android.webkit.CookieManager
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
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

const val APP_UA = "LumiMusic/1.0 (https://github.com/vickvam/LumiSuite)"
private const val TV_UA = "Mozilla/5.0 (SMART-TV; Linux; Tizen 2.4.0) AppleWebKit/538.1 (KHTML, like Gecko) Version/2.4.0 TV Safari/538.1"
private const val PRODUCER_UA = "com.google.ios.youtubeproducer/0.147.945 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
private const val VISION_UA = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15"
private const val MWEB_UA = "Mozilla/5.0 (iPad; CPU OS 16_7_10 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/16.6 Mobile/15E148 Safari/604.1,gzip(gfe)"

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
data class Picture(val url: String, val height: Int, val vp9: Boolean, val size: Long, val fps: Int = 0)

/** One recording of the sound; `rate` in bits a second. */
data class Sound(val url: String, val rate: Int, val size: Long, val aac: Boolean)

/** Which file exactly an address leads to: parts of two different ones must never be put together. */
fun fileOf(url: String): String = listOf("itag", "lmt").joinToString("-") { k -> Regex("[?&]" + k + "=([^&]+)").find(url)?.groupValues?.get(1).orEmpty() }

/** Where a song is. `loud`: how many decibels it is above what YouTube plays everything at. */
class Addresses(val pictures: List<Picture>, val sounds: List<Sound>, val loud: Double = 0.0, val length: Double = 0.0, val at: Long = System.currentTimeMillis()) {
    /** Which way it came by, and as which visitor, where that matters */
    var way = ""; var visitor: String? = null
    val fresh get() = System.currentTimeMillis() - at < 3 * 3600_000L
    fun pick(max: Int): Picture? = pictures.filter { it.height <= max }.ifEmpty { listOfNotNull(pictures.minByOrNull { it.height }) }.let { fit -> fit.filter { it.height == fit.maxOf { p -> p.height } }.let { l -> l.firstOrNull { !it.vp9 } ?: l.firstOrNull() } }
    /** The best for `Quality.High`, the smallest that's still music for `Low`. */
    fun sound(q: com.vickvam.lumimusic.Quality): Sound = when (q) {
        com.vickvam.lumimusic.Quality.High -> sounds.maxBy { it.rate }
        com.vickvam.lumimusic.Quality.Normal -> sounds.minBy { kotlin.math.abs(it.rate - 100_000) }
        com.vickvam.lumimusic.Quality.Low -> sounds.filter { it.rate > 40_000 }.ifEmpty { sounds }.minBy { it.rate }
    }
}

/** An answer that isn't one. */
class Refused(val code: Int) : IOException("YouTube menolak permintaan ini ($code). Coba lagi sebentar lagi")

object YouTube {
    /** A visitor YouTube knows is refused less than one it has never seen; without one it's asked for as before. */
    fun visitorOrNull(): String? = runCatching { visitorId() }.getOrNull()
    fun anotherVisitor() = newVisitor()
    init { NewPipe.init(Dl) }

    /** Where the PO Tokens come from; null where none can be made (Windows), and then the ways that need none stay. */
    @Volatile var tokens: TokenSource? = null

    private val resolved = ConcurrentHashMap<String, Addresses>()
    @Volatile private var visitor: String? = null
    /** From now on only the older kind of connection: addresses were refused over the other */
    @Volatile private var four = false
    /** How often a song's address was refused lately, and the ways it came by */
    private class Denied(val times: Int, val ways: Set<String>, val at: Long = System.currentTimeMillis())
    private val denied = ConcurrentHashMap<String, Denied>()
    private fun deniedOf(id: String) = denied[id]?.takeIf { System.currentTimeMillis() - it.at < 10 * 60_000 }
    /** Whether the last addresses were made for an IPv6 connection: they are good for that one only */
    @Volatile private var six: Boolean? = null

    /** The line to the servers with the videos, one for all requests: a new one for each costs a round trip or three. */
    val net: okhttp3.OkHttpClient by lazy {
        val s = java.util.concurrent.TimeUnit.SECONDS
        okhttp3.OkHttpClient.Builder().connectTimeout(12, s).readTimeout(15, s).connectionPool(okhttp3.ConnectionPool(8, 5, java.util.concurrent.TimeUnit.MINUTES)).dns(object : okhttp3.Dns {
            override fun lookup(hostname: String): List<java.net.InetAddress> {
                val all = okhttp3.Dns.SYSTEM.lookup(hostname)
                val way = six
                if (four) return all.filter { it is java.net.Inet4Address }.ifEmpty { all }
                // an address is good for the kind of connection it was asked for on
                return if (way == null || !hostname.endsWith(".googlevideo.com")) all else all.filter { (it is java.net.Inet6Address) == way }.ifEmpty { all }
            }
        }).build()
    }

    fun forget(id: String) { resolved.remove(id) }
    /** Where a video is, when that is known from elsewhere. */
    fun keep(id: String, a: Addresses) { resolved[id] = a }
    /** YouTube answered 403 at this address. It's the visitor it was asked as that YouTube turns away, and then for every song (Prism measured
     *  one new visitor in four, github.com/Yigder/Prism): the next lookup is somebody new. Refused again and again, the song comes by another way. */
    fun refused(id: String, a: Addresses? = resolved[id]) {
        val now = resolved[id]
        if (a == null || now != null && now !== a) return
        resolved.remove(id)
        runCatching { net.connectionPool.evictAll() }
        val was = deniedOf(id)
        val v = a.visitor
        runCatching { tokens?.refused() }
        if (v == null) { denied[id] = Denied(was?.times ?: VISITORS, was?.ways.orEmpty() + a.way); return }
        if (visitor == v) newVisitor()
        resolved.entries.removeIf { it.value.visitor == v }
        val n = (was?.times ?: 0) + 1
        if (n == VISITORS - 1) four = true
        denied[id] = Denied(n, was?.ways.orEmpty())
        android.util.Log.w("LumiMusic", "$id refused, visitor $n")
    }
    private const val VISITORS = 4

    /** Does YouTube send what it said is there? Two bytes from beyond the first megabyte tell: some addresses stop there. Only a plain refusal counts as no. */
    private fun answers(a: Addresses): Boolean {
        val s = a.sound(com.vickvam.lumimusic.Quality.High)
        val at = if (s.size > 2) minOf(s.size - 2, 2_000_000L) else 0L
        val quick = net.newBuilder().callTimeout(6, java.util.concurrent.TimeUnit.SECONDS).build()
        return runCatching { quick.newCall(okhttp3.Request.Builder().url(s.url).apply { headersFor(s.url).forEach { (k, v) -> header(k, v) } }.header("Range", "bytes=$at-${at + 1}").build()).execute().use { it.code !in 400..499 } }.getOrDefault(true)
    }

    fun innertube(call: String, client: JSONObject, body: JSONObject = JSONObject(), site: String = "www", signedIn: Boolean = false, agent: String = VISION_UA, embed: Boolean = false, only: String? = null, poToken: String? = null): JSONObject {
        body.put("context", JSONObject().put("client", client).apply { if (embed) put("thirdParty", JSONObject().put("embedUrl", "https://github.com/")) })
        val headers = mutableMapOf("Content-Type" to "application/json", "User-Agent" to agent)
        // the token goes in the answer and beside the request, as YouTube's own page sends it
        poToken?.takeIf { it.isNotEmpty() }?.let { body.put("serviceIntegrityDimensions", JSONObject().put("poToken", it)) }
        // the parts of the answer that are wanted, which makes it much smaller
        if (only != null) headers["X-Goog-FieldMask"] = only
        if (signedIn) headers += Account.headers() ?: throw IOException("Belum masuk ke YouTube")
        val ask = okhttp3.Request.Builder().url("https://${if ('.' in site) site else "$site.youtube.com"}/youtubei/v1/$call?prettyPrint=false").apply { headers.forEach { (k, v) -> header(k, v) } }
            .post(body.toString().toByteArray().toRequestBody("application/json".toMediaType())).build()
        net.newCall(ask).execute().use { r ->
            if (r.code == 429) { pausedUntil = System.currentTimeMillis() + 10 * 60_000; throw IOException("YouTube sedang membatasi permintaan. Coba lagi beberapa menit lagi") }
            if (r.code == 401 || r.code == 403 && signedIn) throw IOException("Sesi YouTube berakhir, silakan masuk lagi")
            if (r.code >= 400) {
                android.util.Log.w("LumiMusic", "lumimusic $call ${client.optString("clientName")} ${r.code} ${runCatching { r.body.string().take(300).replace('\n', ' ') }.getOrNull()}")
                throw Refused(r.code)
            }
            return JSONObject(r.body.string())
        }
    }

    /** One visitor id for all lookups: a new one each time soon looks like a bot. */
    @Synchronized fun visitorId(): String = visitor ?: kept() ?: innertube("visitor_id", JSONObject().put("clientName", "WEB").put("clientVersion", "2.20260101.00.00"))
        .getJSONObject("responseContext").getString("visitorData").let { java.net.URLDecoder.decode(it.replace("+", "%2B"), "UTF-8") }.also { visitor = it; runCatching { box()?.edit()?.putString("visitor", it)?.putLong("since", System.currentTimeMillis())?.apply() } }

    /** Kept for some days, which saves a question each time the app starts. */
    private fun box() = runCatching { com.vickvam.lumimusic.Store.ctx.getSharedPreferences("youtube", 0) }.getOrNull()
    private fun kept(): String? = box()?.takeIf { System.currentTimeMillis() - it.getLong("since", 0) < 5 * 24 * 3600_000L }?.getString("visitor", null)?.also { visitor = it }
    @Synchronized private fun newVisitor() { visitor = null; runCatching { box()?.edit()?.clear()?.apply() } }

    /** Opens the way to YouTube before the first video is asked for. */
    fun warm() { runCatching { visitorId(); open("https://www.youtube.com/generate_204", 8_000, mapOf("User-Agent" to VISION_UA)).let { it.responseCode; it.inputStream.close() } } }

    /** The way the last lookup of a video failed, in YouTube's words. */
    private val refusals = ConcurrentHashMap<String, String>()

    /** Till then nothing is looked up that nobody asked for. */
    @Volatile private var pausedUntil = 0L

    /** For what may be watched next: one short question, never the other ways, and none at all while YouTube is reluctant. */
    fun peek(id: String): Addresses? {
        known(id)?.let { return it }
        if (instead != null) return video(id)
        if (System.currentTimeMillis() < pausedUntil) return null
        return synchronized(locks.getOrPut(id) { Any() }) { known(id) ?: runCatching {
            // refused, once more as somebody new: so the next song doesn't have to find out
            var a = visionOs(id, 1)
            if (a != null && !answers(a)) { resolved[id] = a; refused(id, a); a = visionOs(id, 1)?.takeIf(::answers) }
            a
        }.getOrNull()?.also { resolved[id] = it } }.also { locks.remove(id) }
    }

    private val locks = ConcurrentHashMap<String, Any>()
    fun known(id: String) = resolved[id]?.takeIf { it.fresh }

    /** Asked for twice at once, as by a preview and a tap, it's looked up once. */
    fun video(id: String): Addresses = known(id) ?: synchronized(locks.getOrPut(id) { Any() }) { known(id) ?: lookUp(id) }.also { locks.remove(id) }

    /** For tests, where YouTube doesn't answer */
    var instead: ((String) -> Addresses)? = null

    private fun lookUp(id: String): Addresses {
        instead?.let { return it(id).also { a -> resolved[id] = a } }
        val d = deniedOf(id)
        // the token first: what it gives plays to the end, where the others stop partway
        val quick = if ((d?.times ?: 0) >= VISITORS) null else runCatching { byToken(id) }.getOrNull()
            ?: runCatching { visionOs(id) }.getOrElse { e -> if (e is java.net.UnknownHostException || e is java.net.ConnectException) throw e; null }
        return (quick ?: byOther(id, d?.ways.orEmpty())).also { if (resolved.size > 80) resolved.clear(); resolved[id] = it }
    }

    /** YouTube's own web player, with the PO Token made from the same page's visitor: it alone serves a song whole. */
    private fun byToken(id: String): Addresses? {
        val pair = runCatching { tokens?.pair(id) }.getOrNull() ?: return null
        return runCatching { signed(id, WEB, pair)?.takeIf(::answers) }.getOrNull()?.also { it.way = "token" }
    }

    /** The other ways, for what the quick one can't have, like videos made for kids. */
    private fun byOther(id: String, not: Set<String>): Addresses {
        val said = refusals.remove(id).orEmpty()
        if ("members" in said) throw IOException(MEMBERS)
        if ("Private" in said || "private" in said) throw IOException("Lagu ini privat")
        if (lives.remove(id)) throw IOException("Siaran langsung belum didukung")
        // what these ways give is refused more often than not, so it's always tried first
        fun by(name: String, f: () -> Addresses?) = if (name in not) null else runCatching(f).getOrNull()?.also { it.way = name }
        by("producer") { producer(id) }?.let { return it }
        by("embedded") { signed(id, EMBEDDED)?.takeIf(::answers) }?.let { return it }
        by("tv") { signed(id, TV)?.takeIf(::answers) }?.let { return it }
        // every way was refused: the next time it starts from the first again
        fun over(): Nothing { denied.remove(id); throw IOException(DENIED) }
        if ("extracted" in not) over()
        val a = runCatching { extracted(id) }.getOrElse { e -> if (not.isNotEmpty() || e is SignInConfirmNotBotException) denied.remove(id); throw if (said.isNotEmpty() && e !is SignInConfirmNotBotException && e !is java.net.UnknownHostException) IOException(reason(said), e) else e }
        a.way = "extracted"
        return if (answers(a)) a else over()
    }

    /** Seen to be on the air, but without a playlist from the quick way. */
    private val lives = java.util.Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())

    private class Client(val body: () -> JSONObject, val agent: String, val embedded: Boolean = false)
    private val TV = Client({ JSONObject().put("clientName", "TVHTML5").put("clientVersion", "5.20260707").put("deviceMake", "Samsung").put("deviceModel", "SmartTV").put("osName", "Tizen").put("osVersion", "2.4.0") },
        "Mozilla/5.0 (SMART-TV; Linux; Tizen 2.4.0) AppleWebKit/538.1 (KHTML, like Gecko) Version/2.4.0 TV Safari/538.1")
    private val PRODUCER = Client({ JSONObject().put("clientName", "IOS_PRODUCER").put("clientVersion", "0.147.945").put("deviceMake", "Apple").put("deviceModel", "iPhone16,2").put("osName", "iPhone").put("osVersion", "18.3.2.22D82") }, PRODUCER_UA)
    private val EMBEDDED = Client({ JSONObject().put("clientName", "WEB_EMBEDDED_PLAYER").put("clientVersion", "2.20260708.00.00") },
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/15.5 Safari/605.1.15,gzip(gfe)", true)
    private val MWEB = Client({ JSONObject().put("clientName", "MWEB").put("clientVersion", "2.20260708.05.00") }, MWEB_UA)
    private val WEB = Client({ JSONObject().put("clientName", "WEB").put("clientVersion", "2.20261122.00.00") }, BROWSER_UA)

    /** Another of YouTube's own apps whose addresses come open. */
    private fun producer(id: String): Addresses? = read(innertube("player", PRODUCER.body().put("hl", "en").put("visitorData", visitorId()), JSONObject().put("videoId", id).put("contentCheckOk", true).put("racyCheckOk", true), agent = PRODUCER.agent))?.takeIf(::answers)

    /** Clients whose addresses come locked: the player's own code, run by `Solver`, opens them. A web player asked with
     *  a PO Token serves the song whole, and its request names the same visitor and page version the token was made for. */
    private fun signed(id: String, by: Client, token: PoTokenPair? = null): Addresses? {
        val stamp = Solver.stamp()
        val playback = JSONObject().put("html5Preference", "HTML5_PREF_WANTS").put("signatureTimestamp", stamp)
        val body = JSONObject().put("videoId", id).put("contentCheckOk", true).put("racyCheckOk", true)
        if (by.embedded) {
            val page = open("https://www.youtube.com/embed/$id?html5=1", 15_000, mapOf("User-Agent" to by.agent, "Referer" to "https://github.com/")).inputStream.use { it.bufferedReader().readText() }
            Regex("\"encryptedHostFlags\":\"([^\"]+)\"").find(page)?.let { playback.put("encryptedHostFlags", it.groupValues[1]) }
        }
        body.put("playbackContext", JSONObject().put("contentPlaybackContext", playback))
        val client = by.body().put("hl", "en").put("visitorData", token?.visitorData?.takeIf { it.isNotEmpty() } ?: visitorId())
        token?.clientVersion?.takeIf { it.isNotEmpty() }?.let { client.put("clientVersion", it) }
        val answer = innertube("player", client, body, agent = by.agent, embed = by.embedded, poToken = token?.player)
        val formats = answer.optJSONObject("streamingData")?.optJSONArray("adaptiveFormats")?.objects().orEmpty()
        val locks = formats.associateWith { f -> f.optString("signatureCipher").ifEmpty { null }?.let(::query) }
        fun raw(f: JSONObject) = locks[f]?.get("url") ?: f.optString("url")
        val solved = Solver.solve(locks.values.mapNotNull { it?.get("s") }.distinct(), formats.mapNotNull { query(raw(it).substringAfter('?'))["n"] }.distinct())
        for (f in formats) {
            var url = raw(f).ifEmpty { null } ?: continue
            locks[f]?.let { l -> l["s"]?.let { sig -> url += "&${l["sp"] ?: "signature"}=" + URLEncoder.encode(solved.first[sig] ?: return@let, "UTF-8") } }
            query(url.substringAfter('?'))["n"]?.let { n -> solved.second[n]?.let { url = url.replace(Regex("([?&]n=)[^&]+"), "$1" + URLEncoder.encode(it, "UTF-8")) } }
            f.put("url", url)
        }
        return (read(answer) ?: return null).let { a -> if (token == null) a else a.tokenized(token.stream) }
    }

    /** The same addresses, each carrying the token that says how they were made. */
    private fun Addresses.tokenized(stream: String) = Addresses(
        pictures.map { it.copy(url = withPoToken(it.url, stream)) }, sounds.map { Sound(withPoToken(it.url, stream), it.rate, it.size, it.aac) }, loud, length, at,
    )

    private fun query(q: String): Map<String, String> = q.split('&').filter { '=' in it }.associate { it.substringBefore('=') to java.net.URLDecoder.decode(it.substringAfter('='), "UTF-8") }

    private fun visionOs(id: String, most: Int = 2): Addresses? {
        repeat(most) { n ->
            val who = visitorId()
            val client = JSONObject().put("clientName", "VISIONOS").put("clientVersion", "1.02").put("deviceMake", "Apple").put("deviceModel", "RealityDevice17,1")
                .put("osName", "visionOS").put("osVersion", "26.5.23O471").put("hl", "en").put("visitorData", who)
            val answer = innertube("player", client, JSONObject().put("videoId", id).put("contentCheckOk", true).put("racyCheckOk", true))
            read(answer)?.let { refusals.remove(id); it.way = "vision"; it.visitor = who; return it }
            if (onAir(answer)) { lives += id; return null }
            val status = answer.optJSONObject("playabilityStatus")
            refusals[id] = status?.toString().orEmpty().let { all -> if ("members" in all) "members" else status?.optString("reason").orEmpty() }
            if (status?.optString("status") != "LOGIN_REQUIRED") return null
            pausedUntil = System.currentTimeMillis() + 10 * 60_000
            if (n + 1 < most) { newVisitor(); Thread.sleep(400) }
        }
        return null
    }

    private fun extracted(id: String): Addresses {
        val info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$id")
        val sounds = info.audioStreams.filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl }.sortedByDescending { it.audioTrackType == org.schabi.newpipe.extractor.stream.AudioTrackType.ORIGINAL }.let { l -> l.filter { it.audioTrackType == l.firstOrNull()?.audioTrackType } }
            .map { Sound(it.content, it.averageBitrate * 1000, clen(it.content), it.codec.orEmpty().startsWith("mp4a")) }
        if (sounds.isEmpty()) throw IOException("Lagu ini tidak punya suara yang bisa diputar")
        val pictures = info.videoOnlyStreams.filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl && it.height in 1..1080 }
            .map { Picture(it.content, minOf(it.height, it.width.takeIf { w -> w > 0 } ?: it.height), it.codec.orEmpty().startsWith("vp"), clen(it.content), it.fps) }
        return Addresses(pictures, sounds, length = info.duration.toDouble())
    }

    private fun clen(url: String) = Regex("[?&]clen=(\\d+)").find(url)?.groupValues?.get(1)?.toLongOrNull() ?: 0

    /** What a player answer has to play; null when it has nothing. */
    fun read(player: JSONObject): Addresses? {
        if (onAir(player)) return null
        val all = player.optJSONObject("streamingData")?.optJSONArray("adaptiveFormats")?.objects().orEmpty().filter { it.has("url") }
        // the sound the video was made with, never a dubbed one; and not the copy with its loudness flattened
        val sounds = original(all.filter { it.optString("mimeType").startsWith("audio/") && !it.optBoolean("isDrc") }).map { Sound(it.getString("url"), it.optInt("averageBitrate", it.optInt("bitrate")), it.optString("contentLength").toLongOrNull() ?: 0, "mp4a" in it.optString("mimeType")) }
        if (sounds.isEmpty()) return null
        val pictures = all.mapNotNull { f ->
            val mime = f.optString("mimeType")
            val side = minOf(f.optInt("width"), f.optInt("height"))
            val vp9 = "\"vp9\"" in mime || "\"vp09.00" in mime
            if (!mime.startsWith("video/") || side !in 1..1080 || !vp9 && "\"avc1" !in mime) null else Picture(f.getString("url"), side, vp9, f.optString("contentLength").toLongOrNull() ?: 0, f.optInt("fps"))
        }
        Regex("[?&]ip=([^&]+)").find(sounds[0].url)?.let { m -> six = ':' in m.groupValues[1] || "%3A" in m.groupValues[1].uppercase() }
        return Addresses(pictures, sounds, player.optJSONObject("playerConfig")?.optJSONObject("audioConfig")?.optDouble("loudnessDb")?.takeIf { !it.isNaN() } ?: 0.0, player.optJSONObject("videoDetails")?.optString("lengthSeconds")?.toDoubleOrNull() ?: 0.0)
    }

    /** On the air, however the player says it: not each says it in the same place. */
    fun onAir(player: JSONObject): Boolean = player.optJSONObject("videoDetails")?.optBoolean("isLive") == true || player.optJSONObject("playabilityStatus")?.has("liveStreamability") == true ||
        player.optJSONObject("streamingData")?.optJSONArray("adaptiveFormats")?.objects().orEmpty().any { it.has("targetDurationSec") }

    /** Of several languages, the original. The one YouTube calls the default follows the viewer's language and is often a dub. */
    fun original(sounds: List<JSONObject>): List<JSONObject> {
        fun track(f: JSONObject) = f.optJSONObject("audioTrack")
        if (sounds.none { track(it) != null }) return sounds
        fun tags(f: JSONObject) = java.net.URLDecoder.decode(f.optString("url").substringAfter("xtags=", "").substringBefore('&'), "UTF-8")
        return sounds.filter { "acont=original" in tags(it) || track(it)?.optString("displayName").orEmpty().contains("original", true) }
            .ifEmpty { sounds.filter { "dubbed" !in tags(it) && track(it)?.optBoolean("audioIsDefault") == true } }
            .ifEmpty { sounds.filter { "dubbed" !in tags(it) } }.ifEmpty { sounds }
    }

    /** Headers the stream's client expects, or the download is refused or slowed. */
    fun headersFor(url: String): Map<String, String> =
        if ("c=VISIONOS" in url) mapOf("User-Agent" to VISION_UA)
        else if ("c=MWEB" in url) mapOf("User-Agent" to MWEB_UA)
        else if ("c=WEB_EMBEDDED_PLAYER" in url) mapOf("User-Agent" to MWEB_UA)
        else if ("c=WEB" in url) mapOf("User-Agent" to BROWSER_UA)
        else if ("c=TVHTML5" in url) mapOf("User-Agent" to TV_UA) else if ("c=IOS_PRODUCER" in url) mapOf("User-Agent" to PRODUCER_UA) else if ("/manifest" in url || "/videoplayback/" in url) mapOf("User-Agent" to VISION_UA) else mapOf("Origin" to "https://www.youtube.com", "Referer" to "https://www.youtube.com/")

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
    const val ORIGIN = "https://music.youtube.com"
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

const val DENIED = "YouTube menolak lagu ini untuk sementara. Coba lagi sebentar lagi"
const val MEMBERS = "Lagu ini khusus pelanggan berbayar channel ini"

/** YouTube's reasons in Indonesian. */
fun reason(said: String): String = when {
    "members" in said -> MEMBERS
    "country" in said || "region" in said -> "Lagu ini tidak tersedia di negara Anda"
    "private" in said.lowercase() -> "Lagu ini privat"
    "age" in said && "confirm" in said || "inappropriate" in said -> "Lagu ini dibatasi umur"
    "bot" in said -> "YouTube menolak sementara. Coba lagi beberapa menit lagi"
    "copyright" in said || "removed" in said || "terminated" in said || "no longer" in said -> "Lagu ini sudah dihapus"
    "live event will begin" in said || "Premieres" in said || "offline" in said -> "Siaran ini belum dimulai atau sudah berakhir"
    else -> "Lagu ini tidak bisa diputar di sini"
}

/** Why something didn't load, in words. */
fun whyNot(e: Throwable?): String = when (e) {
    is SignInConfirmNotBotException, is ReCaptchaException -> "YouTube menolak sementara. Coba lagi beberapa menit lagi"
    is java.net.UnknownHostException, is java.net.ConnectException -> "Tidak ada koneksi internet"
    is java.net.SocketTimeoutException -> "Koneksi terlalu lambat. Coba lagi"
    else -> when (e?.cause) {
        is java.net.UnknownHostException, is java.net.ConnectException -> "Tidak ada koneksi internet"
        else -> e?.message?.let { m -> if ("esponse code" in m) (if ("403" in m || "410" in m) DENIED else "Server YouTube sedang bermasalah. Coba lagi") else if ("rror" in m || " is " in m || "video" in m && "Video" !in m) reason(m) else m.takeIf { it.length < 90 && "http" !in it } } ?: "Gagal memuat"
    }
}
