package com.vickvam.lumibox.api

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** One shared, short client for the catalogue endpoints of MovieBox. */
internal val mbHttp: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()
}

/** The encrypted player is asked before anything plays, so a host that doesn't answer is left behind quickly. */
private val playHttp: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .build()
}

/**
 * MovieBox's encrypted play/v2, the same handshake the web player makes. A P-256 ECDH session is
 * negotiated once, then play requests are signed with HMAC-SHA256 and the answer comes back as
 * AES-256-GCM. The links inside are full-length MP4s (with the app in disguise).
 * The service is reachable on several of MovieBox's hosts; they all accept the same session, so a
 * host that is blocked or slow on one network is skipped for the next one.
 */
internal object PlayV2 {
    const val BASE = "https://officialmoviebox.com"
    const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    /** The media CDN expects the Android app, and refuses a Referer; only this User-Agent is sent with the video. */
    const val CDN_UA = "com.community.oneroom/50020117 (Linux; U; Android 12; en_US; 2201117TG; Build/S1B.220414.015; Cronet/135.0.7012.3)"
    private const val VERSION = 1
    private const val SIGN_VERSION = "1"
    private const val SESSION_PATH = "/wefeed-h5api-bff/play/crypto/session"
    private const val PLAY_PATH = "/wefeed-h5api-bff/subject/play/v2"
    private const val CAPTION_PATH = "/wefeed-h5api-bff/subject/caption"
    private const val PREVIEW_LIMIT = 960
    private const val TIMEZONE = "Asia/Jakarta"
    private val HOSTS = listOf(
        "https://officialmoviebox.com",
        "https://moviebox26.com",
        "https://h5-api.aoneroom.com",
        "https://netfilm.world",
        "https://mzfi.me",
    )
    private val RETRY_REASONS = setOf("KEY_MISSING", "KEY_EXPIRED_OR_NOT_FOUND", "IP_MISMATCH", "SITE_MISMATCH")

    data class Stream(val id: String, val url: String, val resolution: Int, val format: String, val size: Long, val signKey: String, val signCookie: String, val vip: Boolean = false)
    data class Caption(val language: String, val name: String, val url: String)
    data class Play(val streams: List<Stream>, val captions: List<Caption>, val restricted: Boolean = false)
    private data class Session(val kid: String, val site: String, val expiresAt: Long, val offsetMs: Long, val aesKey: ByteArray, val signKey: ByteArray)

    private val lock = Any()
    private val random = SecureRandom()
    @Volatile private var session: Session? = null
    /** The host that answered last, tried first next time so plays start without waiting on a blocked one. */
    @Volatile private var bestHost: String? = null

    private fun hosts(first: String? = null): List<String> {
        val order = LinkedHashSet<String>()
        first?.let(order::add)
        bestHost?.let(order::add)
        order += HOSTS
        return order.toList()
    }

    fun resolve(subjectId: String, detailPath: String, season: Int, episode: Int): Play? {
        if (subjectId.isBlank() || detailPath.isBlank()) return null
        val movie = season <= 0 && episode <= 0
        val referer = watchReferer(subjectId, detailPath, movie, season, episode)
        val entries = mutableListOf("subjectId" to subjectId, "detailPath" to detailPath)
        if (!movie) entries += "se" to season.coerceAtLeast(1).toString()
        if (!movie) entries += "ep" to episode.coerceAtLeast(1).toString()
        entries += "streamSignType" to "1"

        var body = fetchPlay(entries, referer) ?: return null
        // the play service sometimes answers with a signed link made long ago, which the media host refuses;
        // ask again (with a fresh query so a cache can't hand out the same old link) until it is recent
        var attempt = 0
        while (stale(body) && attempt < 2) {
            attempt++
            runCatching { Thread.sleep(280) }
            val extra = entries + ("_" to (System.currentTimeMillis().toString() + attempt.toString().last()))
            body = fetchPlay(extra, referer) ?: body
        }
        val code = body.optInt("code", -1)
        val data = body.optJSONObject("data")
        if (code != 0) return Play(emptyList(), emptyList(), restricted = data?.optBoolean("limited", false) == true)
        if (data == null) return null
        if (data.has("hasResource") && !data.optBoolean("hasResource", true)) return Play(emptyList(), emptyList())
        val restricted = data.optBoolean("limited", false) || data.optBoolean("vipLocked", false)
        val streams = streams(data, movie)
        if (streams.isEmpty()) return Play(emptyList(), emptyList(), restricted)
        val first = streams.first()
        val captions = if (first.id.isNotEmpty() && first.format.isNotEmpty()) captions(subjectId, detailPath, first.id, first.format, referer) else emptyList()
        return Play(streams, captions)
    }

    /** The play answer carries links signed at some time `t`; an old `t` is refused by the media host. */
    private fun stale(body: JSONObject, mostAge: Long = 420L): Boolean {
        val data = body.optJSONObject("data") ?: return false
        val urls = mutableListOf<String>()
        listOf("streams", "hls", "dash").forEach { key ->
            val arr = data.optJSONArray(key) ?: return@forEach
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.optString("url")?.let { urls += it }
        }
        if (urls.isEmpty()) return false
        val now = System.currentTimeMillis() / 1000L
        val ages = urls.mapNotNull { Regex("[?&]t=(\\d+)").find(it)?.groupValues?.getOrNull(1)?.toLongOrNull() }
        return ages.isNotEmpty() && ages.all { now - it > mostAge }
    }

    private fun streams(data: JSONObject, movie: Boolean): List<Stream> {
        val all = mutableListOf<JSONObject>()
        listOf("streams", "hls", "dash").forEach { key ->
            val arr = data.optJSONArray(key) ?: return@forEach
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { all += it }
        }
        val raw = all.filter { o ->
            val url = o.optString("url").trim()
            url.startsWith("https://") && !placeholder(url)
        }
        if (raw.isEmpty()) return emptyList()
        val noPreview = raw.filter { !it.optString("url").contains("/preview/", ignoreCase = true) }
        val full = if (movie) noPreview.filter { o ->
            val d = o.optInt("duration", 0)
            d <= 0 || d > PREVIEW_LIMIT
        } else noPreview
        val chosen = when {
            full.isNotEmpty() -> full
            noPreview.isNotEmpty() -> noPreview
            else -> raw
        }
        val seen = HashSet<String>()
        val out = mutableListOf<Stream>()
        for (o in chosen) {
            val url = o.optString("url").trim()
            if (!seen.add(url)) continue
            val declared = o.optString("format").trim().uppercase()
            val format = when {
                declared == "DASH" || declared == "MPD" || url.contains(".mpd", true) -> "DASH"
                declared == "HLS" || declared == "M3U8" || url.contains(".m3u8", true) -> "HLS"
                else -> "MP4"
            }
            val best = o.optString("resolutions").split(',').mapNotNull { it.trim().trimEnd('p', 'P').toIntOrNull() }.filter { it in 1..4320 }.maxOrNull()
                ?: o.optInt("resolution", 0)
            out += Stream(
                id = o.optString("id").trim(),
                url = url,
                resolution = best,
                format = format,
                size = o.optString("size").trim().toLongOrNull() ?: 0L,
                signKey = o.optString("signHeaderKey").trim(),
                signCookie = o.optString("signCookie").trim(),
                vip = o.optBoolean("vipLocked", false),
            )
        }
        return out.sortedWith(
            compareByDescending<Stream> { it.format == "MP4" }
                .thenBy { it.vip }
                .thenByDescending { it.resolution }
                .thenByDescending { it.size }
        ).take(12)
    }

    /** The site trailer / notice clip is the same 22 second file for every title. */
    private fun placeholder(url: String): Boolean {
        val l = url.lowercase()
        return l.contains("1c7de0bd3393702d9191801f15f88f8d") ||
            l.contains("9a0461bc39da389663bf3dbb17091d3f") ||
            l.contains("b164fbfb4347792950bdfbfb563d39d9") ||
            l.contains("/notice.mp4") ||
            (l.contains("macdn.aoneroom.com") && l.contains("/other/"))
    }

    private fun fetchPlay(entries: List<Pair<String, String>>, referer: String): JSONObject? {
        val query = entries.joinToString("&") { enc(it.first) + "=" + enc(it.second) }
        val hard = System.currentTimeMillis() + 16_000
        for (round in 0..1) {
            val s = session(referer, force = round > 0) ?: return null
            val until = minOf(hard, System.currentTimeMillis() + 8_000)
            if (System.currentTimeMillis() > hard) break
            var stale = false
            for (host in hosts()) {
                if (System.currentTimeMillis() > until) break
                val requestId = b64u(ByteArray(16).also(random::nextBytes))
                val timestamp = ((System.currentTimeMillis() + s.offsetMs) / 1000L).toString()
                val signature = b64u(hmacSha256(s.signKey, signPayload(entries, s.kid, requestId, timestamp)))
                val request = Request.Builder().url("$host$PLAY_PATH?$query")
                    .header("Cookie", "token=")
                    .header("Accept", "application/json")
                    .header("User-Agent", UA)
                    .header("x-client-info", "{\"timezone\":\"$TIMEZONE\"}")
                    .header("x-source", "")
                    .header("X-Request-Lang", "en")
                    .header("Referer", referer)
                    .header("Origin", BASE)
                    .header("X-Play-Fingerprint", fingerprint(referer))
                    .header("X-Play-Key-Id", s.kid)
                    .header("X-Play-Request-Id", requestId)
                    .header("X-Play-Sign-Version", SIGN_VERSION)
                    .header("X-Play-Timestamp", timestamp)
                    .header("X-Play-Signature", signature)
                    .get().build()
                val body = runCatching {
                    playHttp.newCall(request).execute().use { r -> JSONObject(r.body?.string().orEmpty()) }
                }.getOrNull()
                if (body == null) continue
                val reason = body.optString("reason").ifEmpty { body.optString("message") }
                if (reason in RETRY_REASONS) {
                    synchronized(lock) { session = null }
                    if (round == 0) { stale = true; break } else return null
                }
                if (body.optInt("code", -1) != 0) return body
                val encrypted = body.optJSONObject("data")
                if (encrypted != null && encrypted.has("iv") && encrypted.has("ciphertext")) {
                    val plain = runCatching {
                        val iv = b64uDecode(encrypted.getString("iv"))
                        val ct = b64uDecode(encrypted.getString("ciphertext"))
                        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(s.aesKey, "AES"), GCMParameterSpec(128, iv))
                        cipher.updateAAD(aad(s.kid, s.site, requestId))
                        val text = String(cipher.doFinal(ct), Charsets.UTF_8)
                        JSONObject().put("code", 0).put("data", JSONObject(text))
                    }.getOrNull()
                    if (plain != null) { bestHost = host; return plain }
                    continue
                }
                bestHost = host
                return body
            }
            if (!stale && round == 0) continue
        }
        return null
    }

    private fun session(referer: String, force: Boolean): Session? {
        synchronized(lock) {
            val current = session
            if (!force && current != null && current.expiresAt * 1000L > System.currentTimeMillis() + current.offsetMs + 10_000L) return current
        }
        val fresh = negotiate(referer) ?: return null
        synchronized(lock) { session = fresh }
        return fresh
    }

    private fun negotiate(referer: String): Session? {
        val until = System.currentTimeMillis() + 8_000
        for (host in hosts()) {
            if (System.currentTimeMillis() > until) break
            val made = negotiateOn(host, referer)
            if (made != null) { bestHost = host; return made }
        }
        return null
    }

    private fun negotiateOn(host: String, referer: String): Session? = runCatching {
        val gen = KeyPairGenerator.getInstance("EC")
        gen.initialize(ECGenParameterSpec("secp256r1"), random)
        val pair = gen.generateKeyPair()
        val pub = pair.public as ECPublicKey
        val raw = ByteArray(65)
        raw[0] = 0x04
        System.arraycopy(fixed32(pub.w.affineX), 0, raw, 1, 32)
        System.arraycopy(fixed32(pub.w.affineY), 0, raw, 33, 32)
        val payload = JSONObject().put("v", VERSION).put("client_public_key", b64u(raw)).toString()
        val request = Request.Builder().url("$host$SESSION_PATH")
            .header("Cookie", "token=")
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .header("User-Agent", UA)
            .header("x-client-info", "{\"timezone\":\"$TIMEZONE\"}")
            .header("x-source", "")
            .header("Referer", referer)
            .header("Origin", BASE)
            .post(payload.toRequestBody("application/json;charset=UTF-8".toMediaType()))
            .build()
        playHttp.newCall(request).execute().use { r ->
            if (!r.isSuccessful) return null
            val body = JSONObject(r.body?.string().orEmpty())
            if (body.optInt("code", -1) != 0) return null
            val crypto = body.optJSONObject("crypto") ?: return null
            if (crypto.optString("status") != "ok") return null
            val kid = crypto.getString("kid")
            val site = crypto.getString("site")
            val salt = b64uDecode(crypto.getString("salt"))
            val serverRaw = b64uDecode(crypto.getString("server_public_key"))
            if (serverRaw.size != 65 || serverRaw[0] != 0x04.toByte()) return null
            val point = ECPoint(BigInteger(1, serverRaw.copyOfRange(1, 33)), BigInteger(1, serverRaw.copyOfRange(33, 65)))
            val serverKey = KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(point, pub.params))
            val agreement = KeyAgreement.getInstance("ECDH")
            agreement.init(pair.private)
            agreement.doPhase(serverKey, true)
            val shared = agreement.generateSecret()
            val serverTime = crypto.optLong("server_time", body.optLong("server_time", System.currentTimeMillis() / 1000L))
            val expires = crypto.optLong("expires_at", (System.currentTimeMillis() / 1000L) + 600)
            Session(
                kid = kid,
                site = site,
                expiresAt = expires,
                offsetMs = serverTime * 1000L - System.currentTimeMillis(),
                aesKey = hkdf(shared, salt, info("wefeed-play", kid, site)),
                signKey = hkdf(shared, salt, info("wefeed-play-sign", kid, site)),
            )
        }
    }.getOrNull()

    private fun captions(subjectId: String, detailPath: String, streamId: String, format: String, referer: String): List<Caption> {
        val until = System.currentTimeMillis() + 4_000
        for (host in hosts()) {
            if (System.currentTimeMillis() > until) break
            val out = runCatching {
                val url = "$host$CAPTION_PATH?format=${enc(format)}&id=${enc(streamId)}&subjectId=${enc(subjectId)}&detailPath=${enc(detailPath)}"
                val request = Request.Builder().url(url)
                    .header("Cookie", "token=")
                    .header("Accept", "application/json")
                    .header("User-Agent", UA)
                    .header("x-client-info", "{\"timezone\":\"$TIMEZONE\"}")
                    .header("x-source", "")
                    .header("Referer", referer)
                    .get().build()
                playHttp.newCall(request).execute().use { r ->
                    if (!r.isSuccessful) return@runCatching emptyList()
                    val body = JSONObject(r.body?.string().orEmpty())
                    val data = body.optJSONObject("data") ?: return@runCatching emptyList()
                    val arr: JSONArray = data.optJSONArray("captions") ?: return@runCatching emptyList()
                    val got = mutableListOf<Caption>()
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val link = o.optString("url").trim()
                        if (!link.startsWith("https://")) continue
                        val lan = o.optString("lan").trim().ifEmpty { "und" }
                        val name = o.optString("lanName").trim().ifEmpty { lan }
                        got += Caption(lan, name, link)
                    }
                    got.distinctBy { it.language to it.url }
                }
            }.getOrElse { emptyList() }
            if (out.isNotEmpty()) { bestHost = host; return out }
        }
        return emptyList()
    }

    private fun watchReferer(subjectId: String, detailPath: String, movie: Boolean, season: Int, episode: Int): String {
        val se = if (movie) "" else season.coerceAtLeast(1).toString()
        val ep = if (movie) "" else episode.coerceAtLeast(1).toString()
        return "$BASE/movies/$detailPath?id=${enc(subjectId)}&type=/movie/detail&detailSe=$se&detailEp=$ep&lang=en"
    }

    private fun fingerprint(page: String): String {
        val errors = JSONObject()
        for (k in listOf("c", "g", "h", "m", "s", "t", "l", "a", "p", "w")) errors.put(k, "u")
        val payload = JSONObject().put("v", 1).put("d", JSONObject()).put("e", errors).put("url", page).put("pId", "ssr-movieboxId").toString()
        return b64u(payload.toByteArray(Charsets.UTF_8))
    }

    private fun aad(kid: String, site: String, requestId: String): ByteArray =
        "[$VERSION,${JSONObject.quote(kid)},${JSONObject.quote(site)},${JSONObject.quote(requestId)}]".toByteArray(Charsets.UTF_8)

    private fun info(label: String, kid: String, site: String): ByteArray =
        "[${JSONObject.quote(label)},$VERSION,${JSONObject.quote(kid)},${JSONObject.quote(site)}]".toByteArray(Charsets.UTF_8)

    private fun signPayload(entries: List<Pair<String, String>>, kid: String, requestId: String, timestamp: String): ByteArray {
        val sorted = entries.sortedWith(compareBy({ it.first }, { it.second }))
        val out = ByteArrayOutputStream()
        out.write("wefeed-play-sign-v1".toByteArray(Charsets.UTF_8))
        out.write(u32(sorted.size))
        for ((k, v) in sorted) { out.write(lenPrefixed(k)); out.write(lenPrefixed(v)) }
        out.write(lenPrefixed(kid))
        out.write(lenPrefixed(requestId))
        out.write(lenPrefixed(SIGN_VERSION))
        out.write(lenPrefixed(timestamp))
        return out.toByteArray()
    }

    private fun lenPrefixed(s: String): ByteArray { val b = s.toByteArray(Charsets.UTF_8); return u32(b.size) + b }
    private fun u32(n: Int): ByteArray = ByteBuffer.allocate(4).putInt(n).array()
    private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(data)
    private fun hkdf(ikm: ByteArray, salt: ByteArray, info: ByteArray): ByteArray {
        val prk = hmacSha256(if (salt.isEmpty()) ByteArray(32) else salt, ikm)
        return hmacSha256(prk, info + byteArrayOf(1))
    }
    private fun fixed32(v: BigInteger): ByteArray {
        val raw = v.toByteArray()
        return when {
            raw.size == 32 -> raw
            raw.size > 32 -> raw.copyOfRange(raw.size - 32, raw.size)
            else -> ByteArray(32 - raw.size) + raw
        }
    }
    private fun b64u(b: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
    private fun b64uDecode(s: String): ByteArray {
        val p = s + "=".repeat((4 - s.length % 4) % 4)
        return Base64.getUrlDecoder().decode(p)
    }
    private fun enc(v: String): String = URLEncoder.encode(v, "UTF-8").replace("+", "%20")
}
