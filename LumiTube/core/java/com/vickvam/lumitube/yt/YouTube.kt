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
data class Picture(val url: String, val height: Int, val vp9: Boolean, val size: Long, val fps: Int = 0,
    /** Where in the file its list of whole pictures is */
    val index: Pair<Long, Long>? = null) { val label get() = "${height}p" + if (fps > 30) "$fps" else "" }

/** Small stills of the whole video on sheets, for the preview while scrubbing. */
data class Board(val url: String, val w: Int, val h: Int, val count: Int, val cols: Int, val rows: Int, val everyMs: Int)

class Addresses(
    val pictures: List<Picture>, val sound: String, val soundSize: Long, val captions: List<Caption>, val board: Board?, val at: Long = System.currentTimeMillis(),
    /** A broadcast under way: its playlist of pieces. Then there are no pictures. */
    val hls: String? = null,
    /** What the player knows of the video: Shorts come without it. */
    val about: Clip? = null,
    /** The sound as AAC, which every gallery and player knows; for downloads */
    val plainSound: String = sound, val plainSize: Long = soundSize,
) {
    val fresh get() = System.currentTimeMillis() - at < 3 * 3600_000L

    /** The best picture that is no taller than `max`; on slow phones H.264, which nearly every chip decodes. */
    fun pick(max: Int, plain: Boolean): Picture {
        val fit = pictures.ifEmpty { throw IOException("Ini siaran langsung") }.filter { it.height <= max }.ifEmpty { listOf(pictures.minBy { it.height }) }
        val top = fit.maxOf { it.height }
        return fit.filter { it.height == top }.let { l -> l.firstOrNull { it.vp9 != plain } ?: l.first() }
    }
    val heights get() = pictures.map { it.height }.distinct().sortedDescending()
}

/** An answer that isn't one. */
class Refused(val code: Int) : IOException("YouTube menolak permintaan ini ($code). Coba lagi sebentar lagi")

object YouTube {
    /** A visitor YouTube knows is refused less than one it has never seen; without one it's asked for as before. */
    fun visitorOrNull(): String? = runCatching { visitorId() }.getOrNull()
    fun anotherVisitor() = newVisitor()
    init { NewPipe.init(Dl) }

    /** Where the PO Tokens come from; null where none can be made (Windows, the television), and then the ways that
     *  need none are all there is. */
    @Volatile var tokens: TokenSource? = null

    private val resolved = ConcurrentHashMap<String, Addresses>()
    @Volatile private var visitor: String? = null
    /** Till then every address is tried before it's given out: one was refused just now. */
    @Volatile private var strictTill = 0L
    private val strict get() = System.currentTimeMillis() < strictTill
    /** Whether the last addresses were made for an IPv6 connection: they are good for that one only */
    @Volatile private var six: Boolean? = null

    /** The line to the servers with the videos, one for all requests: a new one for each costs a round trip or three. */
    val net: okhttp3.OkHttpClient by lazy {
        val s = java.util.concurrent.TimeUnit.SECONDS
        okhttp3.OkHttpClient.Builder().connectTimeout(12, s).readTimeout(15, s).connectionPool(okhttp3.ConnectionPool(8, 5, java.util.concurrent.TimeUnit.MINUTES)).dns(object : okhttp3.Dns {
            override fun lookup(hostname: String): List<java.net.InetAddress> {
                val all = okhttp3.Dns.SYSTEM.lookup(hostname)
                val way = six
                return if (!strict || way == null || !hostname.endsWith(".googlevideo.com")) all else all.filter { (it is java.net.Inet6Address) == way }.ifEmpty { all }
            }
        }).build()
    }

    fun forget(id: String) { resolved.remove(id) }
    /** Where a video is, when that is known from elsewhere. */
    fun keep(id: String, a: Addresses) { resolved[id] = a }
    /** YouTube answered 403 at this one's address, as it does now and then: the next tokens and addresses are made new. */
    fun refused(id: String) {
        resolved.remove(id)
        if (!strict) runCatching { net.connectionPool.evictAll() }
        strictTill = System.currentTimeMillis() + 10 * 60_000
        runCatching { tokens?.refused() }
    }

    /** Does YouTube send what it said is there? Two bytes of the picture and of the sound tell. Only a plain refusal counts as no. */
    private fun answers(a: Addresses): Boolean {
        if (a.hls != null) return true
        val quick = net.newBuilder().callTimeout(6, java.util.concurrent.TimeUnit.SECONDS).build()
        fun ok(url: String) = runCatching { quick.newCall(okhttp3.Request.Builder().url(url).apply { headersFor(url).forEach { (k, v) -> header(k, v) } }.header("Range", "bytes=0-1").build()).execute().use { it.code !in 400..499 } }.getOrDefault(true)
        val picture = a.pick(runCatching { com.vickvam.lumitube.Store.quality }.getOrDefault(720), runCatching { com.vickvam.lumitube.Store.fast }.getOrDefault(false)).url
        val sound = java.util.concurrent.FutureTask { ok(a.sound) }.also { kotlin.concurrent.thread(block = it::run) }
        return ok(picture) && sound.get()
    }

    /** The quick way, tried out; refused, once more as somebody new. */
    private fun tried(id: String): Addresses? {
        byToken(id)?.let { return it }
        visionOs(id)?.let { if (answers(it)) return it }
        if (refusals[id].orEmpty().isNotEmpty() || id in lives) return null
        strictTill = System.currentTimeMillis() + 10 * 60_000
        newVisitor()
        return visionOs(id, 1)?.takeIf(::answers) ?: byToken(id)
    }

    /** YouTube's own web player, with the PO Token made from the same page's visitor: it alone serves a video past the
     *  minute the others stop at. */
    private fun byToken(id: String): Addresses? {
        val pair = runCatching { tokens?.pair(id) }.getOrNull() ?: return null
        return runCatching { signed(id, WEB, pair)?.takeIf(::answers) }.getOrNull()
    }

    fun innertube(call: String, client: JSONObject, body: JSONObject = JSONObject(), site: String = "www", signedIn: Boolean = false, agent: String = VISION_UA, embed: Boolean = false, only: String? = null, poToken: String? = null): JSONObject {
        body.put("context", JSONObject().put("client", client).apply { if (embed) put("thirdParty", JSONObject().put("embedUrl", "https://github.com/")) })
        val headers = mutableMapOf("Content-Type" to "application/json", "User-Agent" to agent)
        // the token goes in the answer and beside the request, as YouTube's own page sends it
        poToken?.takeIf { it.isNotEmpty() }?.let { body.put("serviceIntegrityDimensions", JSONObject().put("poToken", it)) }
        // the parts of the answer that are wanted, which makes it much smaller
        if (only != null) headers["X-Goog-FieldMask"] = only
        if (signedIn) headers += Account.headers() ?: throw IOException("Belum masuk ke YouTube")
        val c = open("https://${if ('.' in site) site else "$site.youtube.com"}/youtubei/v1/$call?prettyPrint=false", 15_000, headers)
        c.doOutput = true
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        if (c.responseCode == 429) { pausedUntil = System.currentTimeMillis() + 10 * 60_000; throw IOException("YouTube sedang membatasi permintaan. Coba lagi beberapa menit lagi") }
        if (c.responseCode == 401 || c.responseCode == 403 && signedIn) throw IOException("Sesi YouTube berakhir, silakan masuk lagi")
        if (c.responseCode >= 400) {
            android.util.Log.w("LumiTube", "lumitube $call ${client.optString("clientName")} ${c.responseCode} ${runCatching { c.errorStream?.bufferedReader()?.readText()?.take(300)?.replace('\n', ' ') }.getOrNull()}")
            throw Refused(c.responseCode)
        }
        return JSONObject(c.inputStream.use { it.bufferedReader().readText() })
    }

    /** One visitor id for all lookups: a new one each time soon looks like a bot. */
    @Synchronized fun visitorId(): String = visitor ?: kept() ?: innertube("visitor_id", JSONObject().put("clientName", "WEB").put("clientVersion", "2.20260101.00.00"))
        .getJSONObject("responseContext").getString("visitorData").let { java.net.URLDecoder.decode(it.replace("+", "%2B"), "UTF-8") }.also { visitor = it; runCatching { box()?.edit()?.putString("visitor", it)?.putLong("since", System.currentTimeMillis())?.apply() } }

    /** Kept for some days, which saves a question each time the app starts. */
    private fun box() = runCatching { com.vickvam.lumitube.Store.ctx.getSharedPreferences("youtube", 0) }.getOrNull()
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
        return synchronized(locks.getOrPut(id) { Any() }) { known(id) ?: runCatching { visionOs(id, 1)?.takeIf { a -> answers(a).also { ok -> if (!ok) strictTill = System.currentTimeMillis() + 10 * 60_000 } } }.getOrNull()?.also { resolved[id] = it } }.also { locks.remove(id) }
    }

    private val locks = ConcurrentHashMap<String, Any>()
    fun known(id: String) = resolved[id]?.takeIf { it.fresh }

    /** Asked for twice at once, as by a preview and a tap, it's looked up once. */
    fun video(id: String): Addresses = known(id) ?: synchronized(locks.getOrPut(id) { Any() }) { known(id) ?: lookUp(id) }.also { locks.remove(id) }

    /** For tests, where YouTube doesn't answer */
    var instead: ((String) -> Addresses)? = null

    private fun lookUp(id: String): Addresses {
        instead?.let { return it(id).also { a -> resolved[id] = a } }
        // the token first: what it gives plays to the end, where the others stop a minute in
        val quick = runCatching { if (strict) tried(id) else byToken(id) ?: visionOs(id) }.getOrNull()
        return (quick ?: byOther(id)).also { if (resolved.size > 80) resolved.clear(); resolved[id] = it }
    }

    /** The other ways, for what the quick one can't have, like videos made for kids. */
    private fun byOther(id: String): Addresses {
        val said = refusals.remove(id).orEmpty()
        if ("members" in said) throw IOException(MEMBERS)
        if ("Private" in said || "private" in said) throw IOException("Video ini privat")
        if (lives.remove(id)) return broadcast(id)
        // what these ways give is refused more often than not, so it's always tried first
        runCatching { producer(id) }.getOrNull()?.let { return it }
        for (client in listOf(EMBEDDED, TV)) runCatching { signed(id, client)?.takeIf(::answers) }.getOrNull()?.let { return it }
        return runCatching { extracted(id) }.getOrElse { e -> throw if (said.isNotEmpty() && e !is SignInConfirmNotBotException && e !is java.net.UnknownHostException) IOException(reason(said), e) else e }
    }

    /** Seen to be on the air, but without a playlist from the quick way. */
    private val lives = java.util.Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())

    /** A broadcast: whichever of YouTube's players gives its playlist. Its single pieces are never taken for a file, which would load without end. */
    private fun broadcast(id: String): Addresses {
        val said = StringBuilder()
        for ((name, client) in listOf("safari" to SAFARI, "mweb" to MWEB, "ios" to IOS)) {
            val answer = runCatching { innertube("player", client.body().put("hl", "en").put("visitorData", visitorId()), JSONObject().put("videoId", id).put("contentCheckOk", true).put("racyCheckOk", true).apply {
                if (client !== IOS) put("playbackContext", JSONObject().put("contentPlaybackContext", JSONObject().put("html5Preference", "HTML5_PREF_WANTS").put("signatureTimestamp", Solver.stamp())))
            }, agent = client.agent) }.getOrNull()
            val hls = answer?.optJSONObject("streamingData")?.optString("hlsManifestUrl").orEmpty()
            if (hls.isNotEmpty() && answer != null) return Addresses(emptyList(), "", 0, emptyList(), null, hls = runCatching { unlocked(hls) }.getOrDefault(hls), about = aboutOf(answer))
            said.append(' ').append(name).append(':').append(answer?.optJSONObject("playabilityStatus")?.optString("status") ?: "-")
        }
        runCatching { extracted(id) }.getOrNull()?.takeIf { it.hls != null }?.let { return it }
        throw IOException("Siaran ini belum bisa dibuka ($said )")
    }

    /** The web players' playlists carry the same lock as their videos, in the path. */
    private fun unlocked(hls: String): String {
        val n = Regex("/n/([^/]+)/").find(hls)?.groupValues?.get(1) ?: return hls
        return Solver.solve(emptyList(), listOf(n)).second[n]?.let { hls.replace("/n/$n/", "/n/$it/") } ?: hls
    }

    private class Client(val body: () -> JSONObject, val agent: String, val embedded: Boolean = false)
    private val TV = Client({ JSONObject().put("clientName", "TVHTML5").put("clientVersion", "5.20260707").put("deviceMake", "Samsung").put("deviceModel", "SmartTV").put("osName", "Tizen").put("osVersion", "2.4.0") },
        "Mozilla/5.0 (SMART-TV; Linux; Tizen 2.4.0) AppleWebKit/538.1 (KHTML, like Gecko) Version/2.4.0 TV Safari/538.1")
    private val SAFARI = Client({ JSONObject().put("clientName", "WEB").put("clientVersion", "2.20260708.00.00") }, "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/15.5 Safari/605.1.15,gzip(gfe)")
    private val MWEB = Client({ JSONObject().put("clientName", "MWEB").put("clientVersion", "2.20260708.05.00") }, "Mozilla/5.0 (iPad; CPU OS 16_7_10 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/16.6 Mobile/15E148 Safari/604.1,gzip(gfe)")
    private val WEB = Client({ JSONObject().put("clientName", "WEB").put("clientVersion", "2.20261122.00.00") }, BROWSER_UA)
    private val IOS = Client({ JSONObject().put("clientName", "IOS").put("clientVersion", "21.26.4").put("deviceMake", "Apple").put("deviceModel", "iPhone16,2").put("osName", "iPhone").put("osVersion", "18.3.2.22D82") }, "com.google.ios.youtube/21.26.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)")
    private val PRODUCER = Client({ JSONObject().put("clientName", "IOS_PRODUCER").put("clientVersion", "0.147.945").put("deviceMake", "Apple").put("deviceModel", "iPhone16,2").put("osName", "iPhone").put("osVersion", "18.3.2.22D82") }, PRODUCER_UA)
    private val EMBEDDED = Client({ JSONObject().put("clientName", "WEB_EMBEDDED_PLAYER").put("clientVersion", "2.20260708.00.00") },
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/15.5 Safari/605.1.15,gzip(gfe)", true)

    /** Another of YouTube's own apps whose addresses come open. */
    private fun producer(id: String): Addresses? = read(innertube("player", PRODUCER.body().put("hl", "en").put("visitorData", visitorId()), JSONObject().put("videoId", id).put("contentCheckOk", true).put("racyCheckOk", true), agent = PRODUCER.agent))?.takeIf(::answers)

    /** Clients whose addresses come locked: the player's own code, run by `Solver`, opens them. Web players asked with a
     *  PO Token serve a whole video, and the request then names the same visitor and page version the token was made for. */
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
        // the token was made for the page's own version and visitor: the request must be the same one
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
        pictures.map { it.copy(url = withPoToken(it.url, stream)) }, withPoToken(sound, stream), soundSize, captions, board, at, hls, about,
        withPoToken(plainSound, stream), plainSize,
    )

    private fun query(q: String): Map<String, String> = q.split('&').filter { '=' in it }.associate { it.substringBefore('=') to java.net.URLDecoder.decode(it.substringAfter('='), "UTF-8") }

    private fun visionOs(id: String, most: Int = 2): Addresses? {
        repeat(most) { n ->
            val client = JSONObject().put("clientName", "VISIONOS").put("clientVersion", "1.02").put("deviceMake", "Apple").put("deviceModel", "RealityDevice17,1")
                .put("osName", "visionOS").put("osVersion", "26.5.23O471").put("hl", "en").put("visitorData", visitorId())
            val answer = innertube("player", client, JSONObject().put("videoId", id).put("contentCheckOk", true).put("racyCheckOk", true))
            read(answer)?.let { refusals.remove(id); return it }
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
        if (info.streamType == org.schabi.newpipe.extractor.stream.StreamType.LIVE_STREAM && !info.hlsUrl.isNullOrEmpty()) return Addresses(emptyList(), "", 0, emptyList(), null, hls = info.hlsUrl)
        val sound = info.audioStreams.filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl }.sortedByDescending { it.audioTrackType == org.schabi.newpipe.extractor.stream.AudioTrackType.ORIGINAL }.let { l -> l.filter { it.audioTrackType == l.firstOrNull()?.audioTrackType } }.maxByOrNull { it.averageBitrate } ?: throw IOException("Video ini tidak punya suara yang bisa diputar")
        val pictures = info.videoOnlyStreams.filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl && it.height in 1..1440 }
            .map { Picture(it.content, minOf(it.height, it.width.takeIf { w -> w > 0 } ?: it.height), it.codec.orEmpty().startsWith("vp"), clen(it.content), it.fps) }
        if (pictures.isEmpty()) throw IOException("Video ini tidak punya gambar yang bisa diputar")
        val captions = info.subtitles.filter { it.isUrl }.distinctBy { it.languageTag to it.isAutoGenerated }
            .map { Caption(it.languageTag, it.displayLanguageName + if (it.isAutoGenerated) " (otomatis)" else "", it.isAutoGenerated, it.content.replace(Regex("&fmt=[^&]*"), "")) }
        return Addresses(pictures, sound.content, clen(sound.content), withTranslation(captions), null)
    }

    private fun clen(url: String) = Regex("[?&]clen=(\\d+)").find(url)?.groupValues?.get(1)?.toLongOrNull() ?: 0

    /** What a player answer has to play; null when it has nothing. */
    fun read(player: JSONObject): Addresses? {
        if (onAir(player)) return player.optJSONObject("streamingData")?.optString("hlsManifestUrl").orEmpty().ifEmpty { null }?.let { Addresses(emptyList(), "", 0, emptyList(), null, hls = it, about = aboutOf(player)) }
        val all = player.optJSONObject("streamingData")?.optJSONArray("adaptiveFormats")?.objects().orEmpty().filter { it.has("url") }
        // the sound the video was made with, never a dubbed one; and not the copy with its loudness flattened
        val sound = original(all.filter { it.optString("mimeType").startsWith("audio/") && !it.optBoolean("isDrc") }).maxByOrNull { it.optInt("averageBitrate", it.optInt("bitrate")) } ?: return null
        val pictures = all.mapNotNull { f ->
            val mime = f.optString("mimeType")
            val side = minOf(f.optInt("width"), f.optInt("height")) // upright videos count by their width
            val vp9 = "\"vp9\"" in mime || "\"vp09.00" in mime
            if (!mime.startsWith("video/") || side !in 1..1440 || !vp9 && "\"avc1" !in mime) null
            else Picture(f.getString("url"), side, vp9, f.optString("contentLength").toLongOrNull() ?: 0, f.optInt("fps"), f.optJSONObject("indexRange")?.let { r -> (r.optString("start").toLongOrNull() ?: return@let null) to (r.optString("end").toLongOrNull() ?: return@let null) })
        }
        if (pictures.isEmpty()) return null
        Regex("[?&]ip=([^&]+)").find(sound.getString("url"))?.let { m -> six = ':' in m.groupValues[1] || "%3A" in m.groupValues[1].uppercase() }
        val plain = original(all.filter { it.optString("mimeType").startsWith("audio/mp4") && "mp4a" in it.optString("mimeType") && !it.optBoolean("isDrc") }).maxByOrNull { it.optInt("averageBitrate", it.optInt("bitrate")) } ?: sound
        return Addresses(pictures, sound.getString("url"), sound.optString("contentLength").toLongOrNull() ?: 0, withTranslation(parseCaptions(player)), parseBoard(player), about = aboutOf(player), plainSound = plain.getString("url"), plainSize = plain.optString("contentLength").toLongOrNull() ?: 0)
    }

    /** On the air, however the player says it: not each says it in the same place. */
    fun onAir(player: JSONObject): Boolean = player.optJSONObject("videoDetails")?.optBoolean("isLive") == true || player.optJSONObject("playabilityStatus")?.has("liveStreamability") == true ||
        player.optJSONObject("streamingData")?.optJSONArray("adaptiveFormats")?.objects().orEmpty().any { it.has("targetDurationSec") }

    private fun aboutOf(player: JSONObject): Clip? = player.optJSONObject("videoDetails")?.let { d ->
        Clip(d.optString("videoId"), plainText(d.optString("title")), d.optString("author"), d.optString("channelId"), views = d.optString("viewCount").toLongOrNull()?.let { "${short(it)} views" }.orEmpty(), length = d.optString("lengthSeconds").toDoubleOrNull() ?: 0.0)
    }

    /** Of several languages, the original. The one YouTube calls the default follows the viewer's language and is often a dub. */
    fun original(sounds: List<JSONObject>): List<JSONObject> {
        fun track(f: JSONObject) = f.optJSONObject("audioTrack")
        if (sounds.none { track(it) != null }) return sounds
        fun tags(f: JSONObject) = java.net.URLDecoder.decode(f.optString("url").substringAfter("xtags=", "").substringBefore('&'), "UTF-8")
        return sounds.filter { "acont=original" in tags(it) || track(it)?.optString("displayName").orEmpty().contains("original", true) }
            .ifEmpty { sounds.filter { "dubbed" !in tags(it) && track(it)?.optBoolean("audioIsDefault") == true } }
            .ifEmpty { sounds.filter { "dubbed" !in tags(it) } }.ifEmpty { sounds }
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
        val level = (parts.size - 2).coerceAtMost(3)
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
        if ("c=VISIONOS" in url) mapOf("User-Agent" to VISION_UA)
        else if ("c=MWEB" in url) mapOf("User-Agent" to MWEB_UA)
        else if ("c=WEB_EMBEDDED_PLAYER" in url) mapOf("User-Agent" to MWEB_UA)
        else if ("c=TVHTML5" in url) mapOf("User-Agent" to TV_UA)
        else if ("c=IOS_PRODUCER" in url) mapOf("User-Agent" to PRODUCER_UA)
        else if ("/manifest" in url || "/videoplayback/" in url) mapOf("User-Agent" to VISION_UA)
        else mapOf("Origin" to "https://www.youtube.com", "Referer" to "https://www.youtube.com/")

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

const val MEMBERS = "Video ini khusus pelanggan berbayar channel ini"

/** YouTube's reasons in Indonesian. */
fun reason(said: String): String = when {
    "members" in said -> MEMBERS
    "country" in said || "region" in said -> "Video ini tidak tersedia di negara Anda"
    "private" in said.lowercase() -> "Video ini privat"
    "age" in said && "confirm" in said || "inappropriate" in said -> "Video ini dibatasi umur"
    "bot" in said -> "YouTube menolak sementara. Coba lagi beberapa menit lagi"
    "copyright" in said || "removed" in said || "terminated" in said || "no longer" in said -> "Video ini sudah dihapus"
    "live event will begin" in said || "Premieres" in said || "offline" in said -> "Siaran ini belum dimulai atau sudah berakhir"
    else -> "Video ini tidak bisa diputar di sini"
}

/** Why something didn't load, in words. */
fun whyNot(e: Throwable?): String = when (e) {
    is SignInConfirmNotBotException, is ReCaptchaException -> "YouTube menolak sementara. Coba lagi beberapa menit lagi"
    is java.net.UnknownHostException, is java.net.ConnectException -> "Tidak ada koneksi internet"
    is java.net.SocketTimeoutException -> "Koneksi terlalu lambat. Coba lagi"
    else -> when (e?.cause) {
        is java.net.UnknownHostException, is java.net.ConnectException -> "Tidak ada koneksi internet"
        else -> e?.message?.let { m -> if ("rror" in m || " is " in m || "video" in m && "Video" !in m) reason(m) else m.takeIf { it.length < 90 && "http" !in it } } ?: "Gagal memuat"
    }
}
