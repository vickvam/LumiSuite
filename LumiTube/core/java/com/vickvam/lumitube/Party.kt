package com.vickvam.lumitube

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vickvam.lumitube.yt.Clip
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs

/** Seals what a room says. The code is the key: the public server that passes it on sees neither the videos nor the chat. */
class RoomKey(code: String) {
    private val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(code.toCharArray(), "lumitube-nonton-bersama".toByteArray(), 60_000, 256)).encoded
    val topic = "lumitube/" + MessageDigest.getInstance("SHA-256").digest(key + 1).take(16).joinToString("") { "%02x".format(it) }

    fun seal(text: String): ByteArray {
        val iv = ByteArray(12).also(SecureRandom()::nextBytes)
        return iv + Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv)) }.doFinal(text.toByteArray())
    }

    /** Null when it isn't from somebody with the code. */
    fun open(b: ByteArray): String? = runCatching {
        String(Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, b, 0, 12)) }.doFinal(b, 12, b.size - 12))
    }.getOrNull()
}

/** As much of MQTT 3.1.1 as a room needs, over a web socket: one topic, no acknowledgements. */
class Mqtt(private val url: String, private val topic: String, private val onState: (Boolean) -> Unit, private val onMessage: (ByteArray) -> Unit) {
    private val http = OkHttpClient.Builder().pingInterval(25, TimeUnit.SECONDS).build()
    private var ws: WebSocket? = null
    @Volatile private var closed = false
    @Volatile private var ready = false
    private var rest = ByteArray(0)

    private fun text(s: String) = s.toByteArray().let { byteArrayOf((it.size shr 8).toByte(), it.size.toByte()) + it }
    private fun packet(head: Int, body: ByteArray): ByteString {
        val out = ByteArrayOutputStream()
        out.write(head)
        var n = body.size
        do { var b = n and 127; n = n shr 7; if (n > 0) b = b or 128; out.write(b) } while (n > 0)
        out.write(body)
        return out.toByteArray().toByteString()
    }

    fun connect() {
        if (closed) return
        rest = ByteArray(0)
        ws = http.newWebSocket(Request.Builder().url(url).header("Sec-WebSocket-Protocol", "mqtt").build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val id = "lumi" + ByteArray(8).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
                webSocket.send(packet(0x10, text("MQTT") + byteArrayOf(4, 2, 0, 60) + text(id)))
            }
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) { rest += bytes.toByteArray(); while (true) { if (!one(webSocket)) break } }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = again()
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = again()
        })
    }

    private fun again() {
        if (ready) { ready = false; onState(false) }
        if (!closed) { Thread.sleep(2500); connect() }
    }

    /** Takes one whole packet off the bytes that came in. */
    private fun one(s: WebSocket): Boolean {
        val b = rest
        var size = 0; var shift = 0; var i = 1
        while (true) { if (i >= b.size) return false; val x = b[i++].toInt(); size = size or ((x and 127) shl shift); shift += 7; if (x and 128 == 0) break }
        if (b.size < i + size) return false
        val body = b.copyOfRange(i, i + size)
        rest = b.copyOfRange(i + size, b.size)
        when (b[0].toInt() and 0xF0) {
            0x20 -> s.send(packet(0x82, byteArrayOf(0, 1) + text(topic) + byteArrayOf(0)))
            0x90 -> { ready = true; onState(true) }
            0x30 -> { val n = ((body[0].toInt() and 255) shl 8) or (body[1].toInt() and 255); onMessage(body.copyOfRange(2 + n, body.size)) }
        }
        return true
    }

    fun send(b: ByteArray): Boolean = ready && ws?.send(packet(0x30, text(topic) + b)) == true
    fun ping() { if (ready) ws?.send(packet(0xC0, ByteArray(0))) }
    fun close() { closed = true; ready = false; ws?.close(1000, null); http.dispatcher.executorService.shutdown() }
}

/** Watching together: one is the host, whose player the others follow. */
object Party {
    data class Member(val id: String, val name: String, val host: Boolean, val heard: Long)
    data class Line(val name: String, val text: String, val own: Boolean)

    private const val LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    /** Public servers for messages. The first letter of a code says which one, so all go to the same. */
    val SERVERS = listOf("https://broker.hivemq.com:8884/mqtt", "https://test.mosquitto.org:8081/mqtt")
    fun server(code: String) = SERVERS[LETTERS.indexOf(code[0]).coerceAtLeast(0) % SERVERS.size]

    var code by mutableStateOf<String?>(null); private set
    var host by mutableStateOf(false); private set
    /** Everybody may play, pause and choose */
    var shared by mutableStateOf(false); private set
    var connected by mutableStateOf(false); private set
    var members by mutableStateOf<List<Member>>(emptyList()); private set
    var chat by mutableStateOf<List<Line>>(emptyList()); private set
    var note by mutableStateOf<String?>(null)
    val guest get() = code != null && !host

    private val me = ByteArray(6).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
    private val name get() = Store.settings.partyName.ifBlank { Store.lib.me?.name?.ifBlank { null } ?: "Penonton" }
    private var key: RoomKey? = null
    private var line: Mqtt? = null
    private var beat: Job? = null
    private var applying = false
    private var lastSent = ""

    fun create(serverIndex: Int = 0) {
        val r = SecureRandom()
        enter((listOf(LETTERS[serverIndex]) + List(7) { LETTERS[r.nextInt(LETTERS.length)] }).joinToString(""), true)
    }

    fun join(typed: String): Boolean {
        val c = typed.uppercase().filter { it in LETTERS }
        if (c.length != 8) { note = "Kode ruang terdiri dari 8 huruf atau angka"; return false }
        enter(c, false)
        return true
    }

    private fun enter(c: String, asHost: Boolean) {
        leave()
        code = c; host = asHost; shared = false; members = emptyList(); chat = emptyList(); note = null; lastSent = ""
        Store.scope.launch {
            val k = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { RoomKey(c) }
            if (code != c) return@launch
            key = k
            line = Mqtt(server(c), k.topic, { on -> Store.scope.launch { connected = on; if (on) { say("hi"); if (host) state(true) else say("ask") } } }) { b -> k.open(b)?.let { text -> Store.scope.launch { if (code == c) hear(JSONObject(text)) } } }.also { it.connect() }
            beat = launch {
                var n = 0
                while (isActive) {
                    delay(1000); n++
                    if (host) state(n % 4 == 0)
                    if (n % 10 == 0) { say("hi"); val now = System.currentTimeMillis(); members = members.filter { now - it.heard < 32_000 } }
                    if (n % 25 == 0) line?.ping()
                }
            }
        }
    }

    fun leave() {
        if (code == null) return
        say("bye")
        beat?.cancel(); line?.close(); line = null; key = null
        code = null; host = false; connected = false; members = emptyList()
    }

    private fun say(what: String, more: JSONObject.() -> Unit = {}) {
        val k = key ?: return
        line?.send(k.seal(JSONObject().put("k", what).put("id", me).put("name", name.take(30)).put("host", host).apply(more).toString()))
    }

    fun write(text: String) {
        val t = text.trim().take(300)
        if (t.isEmpty()) return
        say("chat") { put("text", t) }
        chat = (chat + Line(name, t, true)).takeLast(200)
    }

    fun share(on: Boolean) { shared = on; state(true) }

    /** The host tells how its player stands: at once when something changed, and now and then. */
    private fun state(always: Boolean) {
        val c = Now.clip
        val now = "${c?.id} ${Now.exo.playWhenReady} ${Now.speed} $shared ${Now.loading}"
        if (!always && now == lastSent) return
        lastSent = now
        say("state") {
            put("shared", shared)
            if (c != null) put("video", c.id).put("title", c.title).put("channel", c.channel).put("length", c.length).put("live", c.live)
                .put("at", Now.exo.currentPosition / 1000.0).put("on", Now.exo.playWhenReady && !Now.loading).put("speed", Now.speed.toDouble())
        }
    }

    private fun hear(m: JSONObject) {
        val from = m.optString("id")
        if (from == me) return
        val who = Member(from, m.optString("name").take(30), m.optBoolean("host"), System.currentTimeMillis())
        if (m.optString("k") == "bye") { members = members.filter { it.id != from }; if (who.host && !host) note = "Tuan rumah keluar dari ruang"; return }
        if (members.none { it.id == from }) chat = (chat + Line("", "${who.name} bergabung", false)).takeLast(200)
        members = (members.filter { it.id != from } + who).sortedByDescending { it.host }
        when (m.optString("k")) {
            "ask" -> if (host) { say("hi"); state(true) }
            "chat" -> chat = (chat + Line(who.name, m.optString("text").take(300), false)).takeLast(200)
            "state" -> if (!host && who.host) follow(m)
            "do" -> if (host && shared) when (m.optString("what")) {
                "play" -> Now.exo.play()
                "pause" -> Now.exo.pause()
                "seek" -> { Now.jump(m.optDouble("to")); lastSent = "" }
                "video" -> { Now.follow(Clip(m.optString("video"), m.optString("title"), m.optString("channel"), length = m.optDouble("length", 0.0)), 0.0) }
            }
        }
    }

    private fun follow(m: JSONObject) {
        shared = m.optBoolean("shared")
        val id = m.optString("video").ifEmpty { return }
        val at = m.optDouble("at", 0.0)
        val on = m.optBoolean("on")
        applying = true
        try {
            if (Now.clip?.id != id) { Now.follow(Clip(id, m.optString("title"), m.optString("channel"), length = m.optDouble("length", 0.0), live = m.optBoolean("live")), at); return }
            if (Now.speed != m.optDouble("speed", 1.0).toFloat()) Now.go(m.optDouble("speed", 1.0).toFloat())
            if (Now.exo.playWhenReady != on) { if (on) Now.exo.play() else Now.exo.pause() }
            // a second and a half is hardly seen; less isn't worth a jump
            if (!Now.onAir && !Now.loading && abs(Now.exo.currentPosition / 1000.0 - at) > 1.5) Now.jump(at + if (on) 0.3 else 0.0)
        } finally { applying = false }
    }

    /** Whether you may do this yourself. In somebody else's room it's asked of the host, if the room is shared. */
    fun may(what: String, to: Double = 0.0): Boolean {
        if (!guest || applying) return true
        if (shared) say("do") { put("what", what).put("to", to) } else note = "Hanya tuan rumah yang mengatur video"
        return false
    }

    fun mayPick(c: Clip): Boolean {
        if (!guest || applying) return true
        if (shared) { say("do") { put("what", "video").put("video", c.id).put("title", c.title).put("channel", c.channel).put("length", c.length) }; note = "Video dikirim ke ruang" } else note = "Hanya tuan rumah yang memilih video. Keluar dari ruang untuk menonton sendiri"
        return false
    }
}
