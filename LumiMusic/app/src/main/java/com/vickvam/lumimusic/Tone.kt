package com.vickvam.lumimusic

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tanh

/*
 * The equalizer. Android has one of its own, but it turns the whole song down as far as the bands are turned up, so nothing can crackle:
 * with every band at the top the music got softer. And it differs from phone to phone. This one is part of the player and the same everywhere:
 * what's raised gets louder, and only the peaks that don't fit are rounded off.
 */

/** Speaks as Android's own does, so the player, and the one for Windows, needn't know which it is. */
class Equalizer(@Suppress("UNUSED_PARAMETER") priority: Int, @Suppress("UNUSED_PARAMETER") session: Int) {
    private val gain = FloatArray(Shaper.HZ.size)
    val numberOfBands: Short get() = Shaper.HZ.size.toShort()
    /** Thousandths of a bel */
    val bandLevelRange = shortArrayOf(-1500, 1500)
    fun getCenterFreq(i: Short) = Shaper.HZ[i.toInt()] * 1000
    var enabled = false; set(v) { field = v; tell() }
    fun setBandLevel(i: Short, v: Short) { gain[i.toInt()] = v / 100f; tell() }
    private fun tell() { Tone.bands = if (enabled) gain.copyOf() else FloatArray(gain.size) }
}
class BassBoost(@Suppress("UNUSED_PARAMETER") priority: Int, @Suppress("UNUSED_PARAMETER") session: Int) {
    private var strong = 0f
    var enabled = false; set(v) { field = v; tell() }
    /** 0 to 1000 */
    fun setStrength(s: Short) { strong = s / 100f; tell() }
    private fun tell() { Tone.bass = if (enabled) strong else 0f }
}

/** Its place in the player's sound */
@OptIn(UnstableApi::class)
object Tone : BaseAudioProcessor() {
    /** Decibels, replaced as a whole: the sound is made on a thread of its own */
    @Volatile var bands = FloatArray(Shaper.HZ.size)
    @Volatile var bass = 0f
    private var shaper: Shaper? = null

    override fun onConfigure(f: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat { if (f.encoding != C.ENCODING_PCM_16BIT) throw AudioProcessor.UnhandledAudioFormatException(f); return f }
    override fun onFlush() { shaper = Shaper(inputAudioFormat.sampleRate, inputAudioFormat.channelCount) }
    override fun onReset() { shaper = null }
    override fun queueInput(b: ByteBuffer) {
        val s = shaper; if (s == null || !b.hasRemaining()) return
        val size = b.remaining(); val out = replaceOutputBuffer(size)
        s.aim(bands, bass)
        s.work(b.order(ByteOrder.nativeOrder()).asShortBuffer(), out.asShortBuffer(), size / 2 / s.channels)
        b.position(b.limit()); out.position(0); out.limit(size)
    }
    /** What still waits in it at the very end */
    override fun onQueueEndOfStream() {
        val s = shaper ?: return; val n = s.wait
        val out = replaceOutputBuffer(n * s.channels * 2)
        s.work(ShortBuffer.allocate(n * s.channels), out.asShortBuffer(), n)
        out.position(0); out.limit(n * s.channels * 2)
    }
}

/** Bands, bass and a limiter for 16-bit sound. Off, the song goes through untouched, only a two hundredth of a second later. */
class Shaper(private val rate: Int, val channels: Int) {
    companion object {
        val HZ = intArrayOf(60, 230, 910, 3600, 14000)
        private const val ROOF = 1.3f; private const val KNEE = 0.75f; private const val TOP = 0.97f
    }
    private val n = HZ.size + 1
    private val now = FloatArray(n); private val aim = FloatArray(n)
    /** b0 b1 b2 a1 a2 of each */
    private val k = Array(n) { FloatArray(5) }
    private val z = Array(channels) { FloatArray(n * 2) }
    private var before = 1f; private var mix = 0f; private var on = false
    private val step = 1f / (rate * 0.012f)

    private val look = (rate / 200).coerceAtLeast(8)
    /** Samples it keeps back */
    val wait = look - 1
    private val dry = Array(channels) { FloatArray(look) }; private val wet = Array(channels) { FloatArray(look) }
    private val held = FloatArray(look) { 1f }; private var sum = look.toDouble(); private var at = 0
    // the smallest of the last `look` values, kept as a rising row
    private val low = FloatArray(look + 1); private val lowAt = LongArray(look + 1); private var head = 0; private var many = 0; private var time = 0L
    private var level = 1f; private val rise = 1 - exp(-1f / (rate * 0.06f))

    fun aim(bands: FloatArray, bass: Float) { for (i in HZ.indices) aim[i] = bands[i]; aim[n - 1] = bass; on = aim.any { abs(it) > 0.05f } }

    private fun bell(c: FloatArray, f: Float, g: Float, wide: Float) {
        val a = 10f.pow(g / 40); val w = 2 * PI.toFloat() * f / rate; val s = sin(w); val al = s * sinh(ln(2f) / 2 * wide * w / s); val co = cos(w); val a0 = 1 + al / a
        c[0] = (1 + al * a) / a0; c[1] = -2 * co / a0; c[2] = (1 - al * a) / a0; c[3] = -2 * co / a0; c[4] = (1 - al / a) / a0
    }
    private fun shelf(c: FloatArray, f: Float, g: Float) {
        val a = 10f.pow(g / 40); val w = 2 * PI.toFloat() * f / rate; val co = cos(w); val r = 2 * sqrt(a) * sin(w) / 2 * sqrt(2f); val a0 = (a + 1) + (a - 1) * co + r
        c[0] = a * ((a + 1) - (a - 1) * co + r) / a0; c[1] = 2 * a * ((a - 1) - (a + 1) * co) / a0; c[2] = a * ((a + 1) - (a - 1) * co - r) / a0
        c[3] = -2 * ((a - 1) + (a + 1) * co) / a0; c[4] = ((a + 1) + (a - 1) * co - r) / a0
    }
    /** How much a filter turns up a tone, in decibels */
    private fun gives(c: FloatArray, f: Float): Float {
        val w = 2 * PI * f / rate; val c1 = cos(w); val s1 = sin(w); val c2 = cos(2 * w); val s2 = sin(2 * w)
        val p = (c[0] + c[1] * c1 + c[2] * c2).pow(2) + (c[1] * s1 + c[2] * s2).pow(2); val q = (1 + c[3] * c1 + c[4] * c2).pow(2) + (c[3] * s1 + c[4] * s2).pow(2)
        return (10 * log10(p / q)).toFloat()
    }

    /** Towards what's wanted, a little at a time, so dragging a band makes no clicks */
    private fun move() {
        var changed = false
        for (i in 0 until n) if (now[i] != aim[i]) { now[i] = if (abs(aim[i] - now[i]) < 0.05f) aim[i] else now[i] + (aim[i] - now[i]) * 0.2f; changed = true }
        if (!changed) return
        for (i in HZ.indices) if (HZ[i] < rate * 0.45f) bell(k[i], HZ[i].toFloat(), now[i], 2f) else { k[i].fill(0f); k[i][0] = 1f }
        shelf(k[n - 1], 90f, now[n - 1])
        // what all of them have in common is nothing but volume: beyond six decibels it only partly counts, or everything would be flat
        var least = 99f; var f = 50f
        while (f < min(14000f, rate * 0.44f)) { var s = 0f; for (c in k) s += gives(c, f); least = min(least, s); f *= 1.3f }
        before = 10f.pow(-(least - 6).coerceAtLeast(0f) * 0.6f / 20)
    }

    fun work(from: ShortBuffer, to: ShortBuffer, frames: Int) {
        for (t in 0 until frames) {
            if (on || mix > 0f) {
                if (mix == 0f) { z.forEach { it.fill(0f) }; if (now.all { it == 0f }) aim.copyInto(now); now[0] += 0.04f; move() }
                // turned off it fades out as it was
                if (on && time % 64 == 0L) move()
                mix = if (on) min(1f, mix + step) else maxOf(0f, mix - step)
            }
            val works = mix > 0f
            var peak = 0f
            for (c in 0 until channels) {
                val x = from.get() / 32768f
                dry[c][at] = x
                var y = x
                if (works) { y *= before; val s = z[c]; for (i in 0 until n) { val b = k[i]; val o = b[0] * y + s[i * 2]; s[i * 2] = b[1] * y - b[3] * o + s[i * 2 + 1]; s[i * 2 + 1] = b[2] * y - b[4] * o; y = o } }
                wet[c][at] = y; if (abs(y) > peak) peak = abs(y)
            }
            val want = if (works && peak > ROOF) ROOF / peak else 1f
            val size = low.size
            while (many > 0 && low[(head + many - 1) % size] >= want) many--
            low[(head + many) % size] = want; lowAt[(head + many) % size] = time; many++
            if (lowAt[head] <= time - look) { head = (head + 1) % size; many-- }
            level = min(low[head], level + (1 - level) * rise)
            sum += level - held[at]; held[at] = level
            val g = min(1.0, sum / look).toFloat()
            at = (at + 1) % look; time++
            // `at` is now the oldest
            for (c in 0 until channels) {
                val d = dry[c][at]
                if (!works) { to.put((d * 32768f).toInt().toShort()); continue }
                var y = wet[c][at] * g; val a = abs(y)
                if (a > KNEE) y = (KNEE + (TOP - KNEE) * tanh((a - KNEE) / (TOP - KNEE))) * (if (y < 0) -1 else 1)
                to.put(((d + (y - d) * mix) * 32767f).toInt().coerceIn(-32768, 32767).toShort())
            }
        }
    }
}
