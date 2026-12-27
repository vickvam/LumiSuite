package com.vickvam.lumitube

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.webkit.CookieManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Two devices agree on a key nobody on the network learns, and both show the same six digits: whoever stood in between would
 *  make them differ. The one that sends commits itself to its key first, so nobody can try keys till the digits fit. */
class Handshake private constructor(private val key: ByteArray, val digits: String) {
    private fun cipher(mode: Int, iv: ByteArray) = Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv)) }
    fun send(out: OutputStream, text: String) { val iv = random(12); out.put(iv + cipher(Cipher.ENCRYPT_MODE, iv).doFinal(text.toByteArray())) }
    fun receive(input: InputStream): String { val b = input.take(200_000); if (b.size < 28) throw IOException("Pesan terpotong"); return String(cipher(Cipher.DECRYPT_MODE, b.copyOf(12)).doFinal(b, 12, b.size - 12)) }

    companion object {
        private fun random(n: Int) = ByteArray(n).also(SecureRandom()::nextBytes)
        private fun sha(vararg all: ByteArray) = MessageDigest.getInstance("SHA-256").apply { all.forEach(::update) }.digest()
        private fun OutputStream.put(b: ByteArray) { DataOutputStream(this).run { writeInt(b.size); write(b); flush() } }
        private fun InputStream.take(most: Int): ByteArray { val d = DataInputStream(this); val n = d.readInt(); if (n !in 1..most) throw IOException("Pesan tidak dikenal"); return ByteArray(n).also(d::readFully) }

        private fun finish(own: java.security.PrivateKey, theirs: ByteArray, words: ByteArray): Handshake {
            val other = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(theirs))
            val shared = KeyAgreement.getInstance("ECDH").run { init(own); doPhase(other, true); generateSecret() }
            val n = sha("angka".toByteArray(), words).let { ((it[0].toInt() and 127) shl 24) or ((it[1].toInt() and 255) shl 16) or ((it[2].toInt() and 255) shl 8) or (it[3].toInt() and 255) }
            return Handshake(sha("kunci".toByteArray(), shared, words), "%06d".format(n % 1_000_000))
        }
        private fun pair() = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

        /** The phone's side. */
        fun ask(input: InputStream, out: OutputStream): Handshake {
            val k = pair(); val mine = k.public.encoded; val salt = random(32)
            out.put(sha(mine, salt))
            val theirs = input.take(400); val theirSalt = input.take(32)
            out.put(mine); out.put(salt)
            return finish(k.private, theirs, sha(mine, theirs, salt, theirSalt))
        }
        /** The television's side. */
        fun answer(input: InputStream, out: OutputStream): Handshake {
            val k = pair(); val mine = k.public.encoded; val salt = random(32)
            val promise = input.take(32)
            out.put(mine); out.put(salt)
            val theirs = input.take(400); val theirSalt = input.take(32)
            if (!sha(theirs, theirSalt).contentEquals(promise)) throw IOException("Perangkat lain tidak dikenali")
            return finish(k.private, theirs, sha(theirs, mine, theirSalt, salt))
        }
    }
}

private const val KIND = "_lumitube._tcp"

/** The television waits for the phone, while its sign-in page is open and no longer. */
object PairTv {
    /** The digits to compare; null while nobody has called */
    var digits by mutableStateOf<String?>(null); private set
    var problem by mutableStateOf<String?>(null); private set
    val name: String get() = "LumiTube TV " + Build.MODEL.take(24)
    private var job: Job? = null
    private var door: ServerSocket? = null
    private var sign: NsdManager.RegistrationListener? = null

    fun open(onDone: () -> Unit) {
        if (job != null) return
        problem = null
        job = Store.scope.launch(Dispatchers.IO) {
            try {
                val s = ServerSocket(0); door = s
                val nsd = Store.ctx.getSystemService(NsdManager::class.java)
                val l = object : NsdManager.RegistrationListener {
                    override fun onRegistrationFailed(i: NsdServiceInfo, e: Int) { problem = "TV tidak bisa dikenali di jaringan ini. Pakai cara masuk langsung di TV" }
                    override fun onUnregistrationFailed(i: NsdServiceInfo, e: Int) {}
                    override fun onServiceRegistered(i: NsdServiceInfo) {}
                    override fun onServiceUnregistered(i: NsdServiceInfo) {}
                }
                sign = l
                nsd.registerService(NsdServiceInfo().apply { serviceName = name; serviceType = KIND; port = s.localPort }, NsdManager.PROTOCOL_DNS_SD, l)
                while (isActive) {
                    val c = s.accept()
                    try {
                        c.soTimeout = 15_000
                        val h = Handshake.answer(c.getInputStream(), c.getOutputStream())
                        digits = h.digits
                        // now it waits for the yes on the phone
                        c.soTimeout = 120_000
                        val got = JSONObject(h.receive(c.getInputStream())).getString("cookies")
                        val ok = withContext(Dispatchers.Main) { take(got) }
                        h.send(c.getOutputStream(), if (ok) "ok" else "gagal")
                        if (ok) { withContext(Dispatchers.Main) { onDone() }; break }
                        problem = "Sesi dari HP tidak bisa dipakai. Masuk ulang di HP, lalu coba lagi"
                    } catch (e: Exception) { if (!isActive) break; if (digits != null) problem = "Sambungan dari HP terputus. Coba lagi dari HP" } finally { digits = null; runCatching { c.close() } }
                }
            } catch (e: Exception) { if (isActive) problem = "TV belum tersambung ke jaringan" }
        }
    }

    private fun take(all: String): Boolean {
        val m = CookieManager.getInstance()
        m.setAcceptCookie(true)
        for (one in all.split(';').map { it.trim() }.filter { '=' in it }) m.setCookie("https://www.youtube.com", one + (if (one.startsWith("__Host-")) "" else "; Domain=.youtube.com") + "; Path=/; Secure; Max-Age=31536000")
        m.flush()
        return com.vickvam.lumitube.yt.Account.signedIn
    }

    fun close() {
        job?.cancel(); job = null
        runCatching { door?.close() }; door = null
        sign?.let { l -> runCatching { Store.ctx.getSystemService(NsdManager::class.java).unregisterService(l) } }; sign = null
        digits = null
    }
}

/** The phone finds televisions with their sign-in page open, and hands one of them the session, only after your yes. */
object PairPhone {
    var found by mutableStateOf<List<NsdServiceInfo>>(emptyList()); private set
    var digits by mutableStateOf<String?>(null); private set
    var problem by mutableStateOf<String?>(null); private set
    var done by mutableStateOf(false); private set
    var busy by mutableStateOf(false); private set
    private var looking: NsdManager.DiscoveryListener? = null
    private var job: Job? = null
    private var line: Socket? = null
    private var yes: CompletableDeferred<Boolean>? = null

    fun look(ctx: Context) {
        stop()
        found = emptyList(); problem = null; done = false; digits = null
        val l = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(t: String, e: Int) { Store.scope.launch(Dispatchers.Main) { problem = "Pencarian TV tidak bisa dimulai. Pastikan HP tersambung ke Wi-Fi" } }
            override fun onStopDiscoveryFailed(t: String, e: Int) {}
            override fun onDiscoveryStarted(t: String) {}
            override fun onDiscoveryStopped(t: String) {}
            override fun onServiceFound(i: NsdServiceInfo) { Store.scope.launch(Dispatchers.Main) { found = found.filter { it.serviceName != i.serviceName } + i } }
            override fun onServiceLost(i: NsdServiceInfo) { Store.scope.launch(Dispatchers.Main) { found = found.filter { it.serviceName != i.serviceName } } }
        }
        looking = l
        runCatching { ctx.getSystemService(NsdManager::class.java).discoverServices(KIND, NsdManager.PROTOCOL_DNS_SD, l) }.onFailure { problem = "Pencarian TV tidak bisa dimulai" }
    }

    @Suppress("DEPRECATION")
    fun call(ctx: Context, tv: NsdServiceInfo) {
        if (busy) return
        busy = true; problem = null
        val answer = CompletableDeferred<Boolean>(); yes = answer
        val where = CompletableDeferred<NsdServiceInfo>()
        ctx.getSystemService(NsdManager::class.java).resolveService(tv, object : NsdManager.ResolveListener {
            override fun onResolveFailed(i: NsdServiceInfo, e: Int) { where.completeExceptionally(IOException("TV tidak menjawab")) }
            override fun onServiceResolved(i: NsdServiceInfo) { where.complete(i) }
        })
        job = Store.scope.launch {
            try {
                val at = where.await()
                val s = Socket(); line = s
                val h = withContext(Dispatchers.IO) { s.connect(InetSocketAddress(at.host, at.port), 8000); s.soTimeout = 15_000; Handshake.ask(s.getInputStream(), s.getOutputStream()) }
                digits = h.digits
                if (!answer.await()) return@launch
                val cookies = CookieManager.getInstance().getCookie("https://www.youtube.com").orEmpty()
                val said = withContext(Dispatchers.IO) { h.send(s.getOutputStream(), JSONObject().put("cookies", cookies).toString()); h.receive(s.getInputStream()) }
                if (said == "ok") done = true else problem = "TV tidak bisa memakai sesi ini. Coba masuk langsung di TV"
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { problem = "TV tidak bisa dihubungi. Pastikan HP dan TV memakai Wi-Fi yang sama" } finally { busy = false; digits = null; runCatching { line?.close() }; line = null }
        }
    }
    fun answer(on: Boolean) { yes?.complete(on) }

    fun stop() {
        looking?.let { l -> runCatching { Store.ctx.getSystemService(NsdManager::class.java).stopServiceDiscovery(l) } }; looking = null
        job?.cancel(); job = null; runCatching { line?.close() }; busy = false; digits = null
    }
}
