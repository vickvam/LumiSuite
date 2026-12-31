package com.vickvam.lumimusic

import org.junit.Assert.*
import org.junit.Test
import java.nio.ShortBuffer
import kotlin.math.*
import kotlin.random.Random

/** Whether the equalizer does what its sliders say, and never makes a song softer by raising something. */
class ToneTest {
    private val rate = 48000
    /** Noise with a beat, in stereo. `loud`: up to the very top, as records are */
    private fun song(loud: Boolean): ShortArray {
        val r = Random(5); var low = 0.0; val l = DoubleArray(rate * 4) { i -> val t = i / rate.toDouble(); low = low * 0.96 + r.nextDouble(-1.0, 1.0) * 0.2; low + 0.5 * sin(2 * PI * 440 * t) * sin(2 * PI * 1.3 * t) + 0.8 * sin(2 * PI * 60 * t) * exp(-6 * (t % 0.5)) }
        val most = l.maxOf { abs(it) }; val g = if (loud) 1.6 / most else 0.12 / most
        return ShortArray(l.size * 2) { (tanh(l[it / 2] * g) * 32000).toInt().toShort() }
    }
    private fun run(x: ShortArray, bands: FloatArray, bass: Float = 0f): ShortArray {
        val s = Shaper(rate, 2); s.aim(bands, bass); val o = ShortArray(x.size); s.work(ShortBuffer.wrap(x), ShortBuffer.wrap(o), x.size / 2); return o
    }
    private fun level(x: ShortArray) = 20 * log10(sqrt(x.drop(rate).sumOf { (it / 32768.0).pow(2) } / (x.size - rate)))

    @Test fun `off nothing changes`() { val x = song(true); val o = run(x, FloatArray(5)); val w = Shaper(rate, 2).wait * 2; assertArrayEquals(x.copyOf(x.size - w), o.copyOfRange(w, o.size)) }
    @Test fun `more is never softer`() {
        for (loud in listOf(false, true)) { val x = song(loud); val plain = level(x); var was = plain
            for (g in listOf(1f, 3f, 6f, 9f, 15f)) { val y = run(x, FloatArray(5) { g }); val l = level(y); println("LIVE kencang=$loud semua +$g: ${"%+.1f".format(l - plain)} dB, puncak ${y.maxOf { abs(it.toInt()) }}"); assertTrue("$g", l > was - 0.05); assertTrue(y.all { abs(it.toInt()) <= 31800 }); was = l }
            assertTrue(was > plain + if (loud) 1.5 else 9.0)
            for ((n, b, d) in listOf(Triple("satu nada rendah", floatArrayOf(15f, 0f, 0f, 0f, 0f), 0f), Triple("satu nada tinggi", floatArrayOf(0f, 0f, 0f, 10f, 0f), 0f), Triple("bass", FloatArray(5), 10f))) { val l = level(run(x, b, d)); println("LIVE kencang=$loud $n: ${"%+.1f".format(l - plain)} dB"); assertTrue(n, l > plain) }
        }
    }
    @Test fun `each slider moves its own tone`() {
        val hz = 910.0; val x = ShortArray(rate * 4) { (sin(2 * PI * hz * (it / 2) / rate) * 1500).toInt().toShort() }
        assertEquals(6.0, level(run(x, floatArrayOf(0f, 0f, 6f, 0f, 0f))) - level(x), 0.3); assertEquals(-9.0, level(run(x, floatArrayOf(0f, 0f, -9f, 0f, 0f))) - level(x), 0.3)
        assertEquals(0.0, level(run(x, floatArrayOf(0f, 0f, 0f, 0f, 12f))) - level(x), 0.5)
    }
    @Test fun `changed while it plays, without a click`() {
        val x = ShortArray(rate * 2) { (sin(2 * PI * 200.0 * (it / 2) / rate) * 4000).toInt().toShort() }; val s = Shaper(rate, 2); val o = ShortArray(x.size); val a = ShortBuffer.wrap(x); val b = ShortBuffer.wrap(o)
        for (i in 0 until 100) { s.aim(if (i < 20 || i >= 80) FloatArray(5) else FloatArray(5) { if (i < 50) 6f else -6f }, if (i in 50..70) 6f else 0f); s.work(a, b, x.size / 200) }
        // the steepest that such a tone can be at twelve decibels more
        val steep = (4..o.lastIndex).maxOf { abs(o[it] - o[it - 2]) }; println("LIVE langkah terbesar $steep"); assertTrue("$steep", steep < 4000 * 5 * 2 * PI * 200 / rate)
    }
    @Test fun `levels of another phone`() { assertEquals(listOf(1500, 0, -1500), spread(listOf(1500, 750, 0, -750, -1500), 3)); assertEquals(List(5) { 1500 }, spread(List(10) { 1500 }, 5)); assertEquals(emptyList<Int>(), spread(emptyList(), 5)) }
}
