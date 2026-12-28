package com.vickvam.lumimusic

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vickvam.lumimusic.yt.Song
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
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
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

/** Seals what a room says. The code is the key: the public server that passes it on sees neither the songs nor the chat. */
class RoomKey(code: String) {
    private val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(code.toCharArray(), "lumimusic-dengar-bersama".toByteArray(), 60_000, 256)).encoded
    val topic = "lumimusic/" + MessageDigest.getInstance("SHA-256").digest(key + 1).take(16).joinToString("") { "%02x".format(it) }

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

/** Listening together: one is the host, whose player the others follow. */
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
    val guest get() = code != null && !host

    private val me = ByteArray(6).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
    private val name get() = Store.settings.partyName.ifBlank { Store.lib.me?.name?.ifBlank { null } ?: "Pendengar" }
    private var key: RoomKey? = null
    private var line: Mqtt? = null
    private var beat: Job? = null
    private var applying = false
    /** Paused on this phone alone: a call, a headset pulled out, or its own button */
    private var held = false
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private fun written(s: Song) = json.encodeToString(s.copy(at = 0, plays = ""))
    private fun song(m: JSONObject): Song? = runCatching { json.decodeFromString<Song>(m.optString("song")) }.getOrNull()?.takeIf { Regex("[\\w-]{11}").matches(it.id) }
    private var lastSent = ""

    fun create(serverIndex: Int = 0) {
        val r = SecureRandom()
        enter((listOf(LETTERS[serverIndex]) + List(7) { LETTERS[r.nextInt(LETTERS.length)] }).joinToString(""), true)
    }

    fun join(typed: String): Boolean {
        val c = typed.uppercase().filter { it in LETTERS }
        if (c.length != 8) { Now.say("Kode ruang terdiri dari 8 huruf atau angka"); return false }
        enter(c, false)
        return true
    }

    private fun enter(c: String, asHost: Boolean) {
        leave()
        code = c; host = asHost; shared = false; members = emptyList(); chat = emptyList(); lastSent = ""; held = false
        // the video of a song runs differently from its recording
        if (Now.watching) Now.watch(false)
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
        val c = Now.song
        val on = Now.exo.playWhenReady && !Now.loading && Now.problem == null
        val now = "${c?.id} $on ${Now.speed} ${Now.pitch} $shared"
        if (!always && now == lastSent) return
        lastSent = now
        say("state") {
            put("shared", shared)
            if (c != null) put("song", written(c)).put("at", Now.here()).put("on", on).put("speed", Now.speed.toDouble()).put("pitch", Now.pitch.toDouble())
        }
    }

    private fun hear(m: JSONObject) {
        val from = m.optString("id")
        if (from == me) return
        val who = Member(from, m.optString("name").take(30), m.optBoolean("host"), System.currentTimeMillis())
        if (m.optString("k") == "bye") { members = members.filter { it.id != from }; if (who.host && !host) Now.say("Tuan rumah keluar dari ruang"); return }
        if (members.none { it.id == from }) chat = (chat + Line("", "${who.name} bergabung", false)).takeLast(200)
        members = (members.filter { it.id != from } + who).sortedByDescending { it.host }
        when (m.optString("k")) {
            "ask" -> if (host) { say("hi"); state(true) }
            "chat" -> chat = (chat + Line(who.name, m.optString("text").take(300), false)).takeLast(200)
            "state" -> if (!host && who.host) follow(m)
            "do" -> if (host && shared) when (m.optString("what")) {
                "play" -> Now.exo.play()
                "pause" -> Now.exo.pause()
                "seek" -> { Now.seek(m.optDouble("to")); lastSent = "" }
                "forward" -> Now.forward()
                "back" -> Now.back()
                "song" -> song(m)?.let { Now.radio(it) }
                "next" -> song(m)?.let { Now.next(listOf(it)) }
                "later" -> song(m)?.let { Now.later(listOf(it)) }
            }
        }
    }

    private fun follow(m: JSONObject) {
        shared = m.optBoolean("shared")
        if (!m.has("song")) return
        val s = song(m)
        val at = m.optDouble("at", 0.0)
        val on = m.optBoolean("on")
        applying = true
        try {
            // a file on the host's phone is there only
            if (s == null) { if (Now.exo.playWhenReady) { Now.exo.pause(); Now.say("Tuan rumah memutar file dari HP-nya sendiri") }; return }
            if (Now.song?.id != s.id) { if (!held) Now.follow(s, at, on); return }
            val speed = m.optDouble("speed", 1.0).toFloat(); val pitch = m.optDouble("pitch", 1.0).toFloat()
            if (Now.speed != speed || Now.pitch != pitch) Now.go(speed, pitch)
            if (held) return
            if (Now.exo.playWhenReady != on) { if (on) Now.exo.play() else Now.exo.pause() }
            // less than a second isn't worth a jump
            if (!Now.loading && Now.problem == null && abs(Now.here() - at) > 1.0) Now.seek(at + if (on) 0.2 else 0.0)
        } finally { applying = false }
    }

    /** The player on this phone was paused or started, by whomever. */
    fun turned(on: Boolean) { if (guest && !applying) held = !on }

    /** Play and pause: a guest may always stop listening, and come back in. */
    fun mayToggle(): Boolean {
        if (!guest || applying) return true
        if (held) { held = false; say("ask"); return true }
        if (shared) { may(if (Now.exo.playWhenReady) "pause" else "play"); return false }
        if (Now.exo.playWhenReady) Now.say("Dijeda di HP Anda saja")
        return true
    }

    /** Whether you may do this yourself. In somebody else's room it's asked of the host, if the room is shared. */
    fun may(what: String, to: Double = 0.0): Boolean {
        if (!guest || applying) return true
        if (shared) say("do") { put("what", what).put("to", to) } else Now.say("Hanya tuan rumah yang mengatur lagu")
        return false
    }

    /** `what`: "song", "next" or "later" */
    fun mayPick(all: List<Song>, what: String = "song"): Boolean {
        if (!guest || applying) return true
        val s = all.filter { !it.local }
        if (!shared) Now.say("Hanya tuan rumah yang memilih lagu") else if (s.isEmpty()) Now.say("File di HP tidak bisa didengar bersama")
        else { (if (what == "song") s.take(1) else s.take(10)).let { l -> if (what == "next") l.reversed() else l }.forEach { x -> say("do") { put("what", what).put("song", written(x)) } }; Now.say(if (what == "song") "Lagu dikirim ke ruang" else "Ditambahkan ke antrean ruang") }
        return false
    }
    fun mayList(): Boolean { if (!guest || applying) return true; Now.say(if (shared) "Pilih lagunya satu per satu di ruang ini" else "Hanya tuan rumah yang memilih lagu"); return false }
}
