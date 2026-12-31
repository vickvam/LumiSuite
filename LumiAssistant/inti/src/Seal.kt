package lumi.assistant.inti

import java.math.BigInteger
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
fun b64(b: ByteArray): String = java.util.Base64.getEncoder().encodeToString(b)
fun unb64(s: String): ByteArray = java.util.Base64.getMimeDecoder().decode(s)
fun b64url(b: ByteArray): String = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(b)
fun sha256(b: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(b)

/** What a project keeps in a public repository is locked with a key that only your device and the project's own secrets have.
 *  The same content gives the same lock, so nothing is sent twice. */
class Locker(private val key: ByteArray) {
    private val k = SecretKeySpec(Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(key, "HmacSHA256")); doFinal("isi".toByteArray()) }, "AES")
    private val n = SecretKeySpec(Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(key, "HmacSHA256")); doFinal("nonce".toByteArray()) }, "HmacSHA256")
    fun close(b: ByteArray): ByteArray {
        val iv = Mac.getInstance("HmacSHA256").run { init(n); doFinal(b) }.copyOf(12)
        return iv + Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.ENCRYPT_MODE, k, GCMParameterSpec(128, iv)); doFinal(b) }
    }
    fun open(b: ByteArray): ByteArray = try { Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, b, 0, 12)); doFinal(b, 12, b.size - 12) } } catch (e: Exception) { throw Trouble("Isi proyek tidak bisa dibuka dengan kunci di perangkat ini", 0, e) }
    companion object { fun newKey() = ByteArray(32).also { SecureRandom().nextBytes(it) } }
}

/** GitHub wants a repository's secrets locked with libsodium's "sealed box": X25519, XSalsa20, Poly1305 and BLAKE2b. Checked against libsodium in the tests. */
object SealedBox {
    fun seal(plain: ByteArray, pub: ByteArray, own: ByteArray = ByteArray(32).also { SecureRandom().nextBytes(it) }): ByteArray {
        val mine = x25519(own, ByteArray(32).also { it[0] = 9 })
        val nonce = blake2b(mine + pub, 24)
        val shared = hsalsa(x25519(own, pub), ByteArray(16))
        val stream = xsalsa(shared, nonce, 32 + plain.size)
        val c = ByteArray(plain.size) { (plain[it].toInt() xor stream[32 + it].toInt()).toByte() }
        return mine + poly1305(c, stream.copyOf(32)) + c
    }

    private val P = BigInteger.ONE.shiftLeft(255) - BigInteger.valueOf(19)
    private fun num(b: ByteArray) = BigInteger(1, b.reversedArray())
    private fun bytes(n: BigInteger, size: Int) = ByteArray(size).also { o -> val b = n.toByteArray().reversedArray(); for (i in 0 until minOf(size, b.size)) o[i] = b[i] }
    fun x25519(scalar: ByteArray, point: ByteArray): ByteArray {
        val e = scalar.copyOf(); e[0] = (e[0].toInt() and 248).toByte(); e[31] = (e[31].toInt() and 127 or 64).toByte()
        val u = num(point.copyOf().also { it[31] = (it[31].toInt() and 127).toByte() }).mod(P)
        var x2 = BigInteger.ONE; var z2 = BigInteger.ZERO; var x3 = u; var z3 = BigInteger.ONE; var swap = 0
        for (t in 254 downTo 0) {
            val bit = e[t shr 3].toInt() shr (t and 7) and 1
            if (swap != bit) { x2 = x3.also { x3 = x2 }; z2 = z3.also { z3 = z2 } }
            swap = bit
            val a = (x2 + z2).mod(P); val aa = (a * a).mod(P); val b = (x2 - z2).mod(P); val bb = (b * b).mod(P); val ee = (aa - bb).mod(P)
            val da = ((x3 - z3).mod(P) * a).mod(P); val cb = ((x3 + z3).mod(P) * b).mod(P)
            x3 = (da + cb).pow(2).mod(P); z3 = (u * (da - cb).pow(2)).mod(P)
            x2 = (aa * bb).mod(P); z2 = (ee * (aa + BigInteger.valueOf(121665) * ee)).mod(P)
        }
        if (swap == 1) { x2 = x3; z2 = z3 }
        return bytes((x2 * z2.modPow(P - BigInteger.valueOf(2), P)).mod(P), 32)
    }

    private fun int(b: ByteArray, i: Int) = (b[i].toInt() and 255) or (b[i + 1].toInt() and 255 shl 8) or (b[i + 2].toInt() and 255 shl 16) or (b[i + 3].toInt() shl 24)
    private fun put(o: ByteArray, i: Int, v: Int) { for (k in 0..3) o[i + k] = (v ushr (8 * k)).toByte() }
    private val SIGMA = "expand 32-byte k".toByteArray()
    private fun rounds(key: ByteArray, input: ByteArray): Pair<IntArray, IntArray> {
        val s = IntArray(16)
        s[0] = int(SIGMA, 0); s[5] = int(SIGMA, 4); s[10] = int(SIGMA, 8); s[15] = int(SIGMA, 12)
        for (i in 0..3) { s[1 + i] = int(key, 4 * i); s[11 + i] = int(key, 16 + 4 * i); s[6 + i] = int(input, 4 * i) }
        val x = s.copyOf()
        fun q(a: Int, b: Int, c: Int, d: Int) { x[b] = x[b] xor (x[a] + x[d]).rotateLeft(7); x[c] = x[c] xor (x[b] + x[a]).rotateLeft(9); x[d] = x[d] xor (x[c] + x[b]).rotateLeft(13); x[a] = x[a] xor (x[d] + x[c]).rotateLeft(18) }
        repeat(10) { q(0, 4, 8, 12); q(5, 9, 13, 1); q(10, 14, 2, 6); q(15, 3, 7, 11); q(0, 1, 2, 3); q(5, 6, 7, 4); q(10, 11, 8, 9); q(15, 12, 13, 14) }
        return s to x
    }
    private fun hsalsa(key: ByteArray, input: ByteArray): ByteArray { val (_, x) = rounds(key, input); return ByteArray(32).also { o -> listOf(0, 5, 10, 15, 6, 7, 8, 9).forEachIndexed { i, k -> put(o, 4 * i, x[k]) } } }
    private fun xsalsa(key: ByteArray, nonce: ByteArray, size: Int): ByteArray {
        val sub = hsalsa(key, nonce.copyOf(16)); val o = ByteArray((size + 63) / 64 * 64); val input = ByteArray(16); System.arraycopy(nonce, 16, input, 0, 8)
        for (n in 0 until o.size / 64) { put(input, 8, n); val (s, x) = rounds(sub, input); for (i in 0..15) put(o, n * 64 + 4 * i, s[i] + x[i]) }
        return o.copyOf(size)
    }
    private fun poly1305(m: ByteArray, key: ByteArray): ByteArray {
        val r = num(key.copyOf(16)) and BigInteger("0ffffffc0ffffffc0ffffffc0fffffff", 16); val s = num(key.copyOfRange(16, 32)); val p = BigInteger.ONE.shiftLeft(130) - BigInteger.valueOf(5)
        var a = BigInteger.ZERO
        for (i in m.indices step 16) a = ((a + num(m.copyOfRange(i, minOf(i + 16, m.size)) + 1.toByte())) * r).mod(p)
        return bytes((a + s).mod(BigInteger.ONE.shiftLeft(128)), 16)
    }
    private val IV = longArrayOf(0x6a09e667f3bcc908, -0x4498517a7b3558c5, 0x3c6ef372fe94f82b, -0x5ab00ac5a0e2c90f, 0x510e527fade682d1, -0x64fa9773d4c193e1, 0x1f83d9abfb41bd6b, 0x5be0cd19137e2179)
    private val MIX = listOf("0123456789abcdef", "ea489fd61c02b753", "b8c052fdae367194", "7931dcbe265a40f8", "905724afe1bc683d", "2c6a0b834d75fe19", "c51fed4a0763928b", "db7ec13950f4862a", "6fe9b308c2d714a5", "a2847615fb9e3cd0", "0123456789abcdef", "ea489fd61c02b753")
    fun blake2b(m: ByteArray, size: Int): ByteArray {
        val h = IV.copyOf(); h[0] = h[0] xor (0x01010000L or size.toLong())
        val blocks = maxOf(1, (m.size + 127) / 128)
        for (n in 0 until blocks) {
            val b = m.copyOfRange(n * 128, minOf(m.size, n * 128 + 128)).copyOf(128)
            val w = LongArray(16) { i -> var v = 0L; for (k in 7 downTo 0) v = v shl 8 or (b[i * 8 + k].toLong() and 255); v }
            val v = LongArray(16) { if (it < 8) h[it] else IV[it - 8] }
            v[12] = v[12] xor minOf(m.size.toLong(), n * 128L + 128); if (n == blocks - 1) v[14] = v[14].inv()
            fun g(a: Int, b1: Int, c: Int, d: Int, x: Long, y: Long) { v[a] += v[b1] + x; v[d] = (v[d] xor v[a]).rotateRight(32); v[c] += v[d]; v[b1] = (v[b1] xor v[c]).rotateRight(24); v[a] += v[b1] + y; v[d] = (v[d] xor v[a]).rotateRight(16); v[c] += v[d]; v[b1] = (v[b1] xor v[c]).rotateRight(63) }
            for (r in MIX) { val s = r.map { it.digitToInt(16) }; g(0, 4, 8, 12, w[s[0]], w[s[1]]); g(1, 5, 9, 13, w[s[2]], w[s[3]]); g(2, 6, 10, 14, w[s[4]], w[s[5]]); g(3, 7, 11, 15, w[s[6]], w[s[7]]); g(0, 5, 10, 15, w[s[8]], w[s[9]]); g(1, 6, 11, 12, w[s[10]], w[s[11]]); g(2, 7, 8, 13, w[s[12]], w[s[13]]); g(3, 4, 9, 14, w[s[14]], w[s[15]]) }
            for (i in 0..7) h[i] = h[i] xor v[i] xor v[i + 8]
        }
        return ByteArray(size) { (h[it / 8] ushr (8 * (it % 8))).toByte() }
    }
}
