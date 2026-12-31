package com.vickvam.lumimusic

import android.content.Context
import android.media.AudioManager
import android.media.audiofx.Visualizer
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

/** How loud music really comes out of the phone, without an equalizer, with Android's own, and with LumiMusic's. */
@RunWith(AndroidJUnit4::class)
class LoudTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx: Context = inst.targetContext
    private fun <T> main(f: () -> T): T { var r: T? = null; inst.runOnMainSync { r = f() }; @Suppress("UNCHECKED_CAST") return r as T }

    private fun file(loud: Boolean): File {
        val rate = 48000; val r = java.util.Random(5); var low = 0.0; val n = rate * 6
        val x = DoubleArray(n) { i -> val t = i / rate.toDouble(); low = low * 0.96 + (r.nextDouble() * 2 - 1) * 0.2; low + 0.5 * sin(2 * PI * 440 * t) * sin(2 * PI * 1.3 * t) + 0.8 * sin(2 * PI * 60 * t) * exp(-6 * (t % 0.5)) }
        val g = (if (loud) 1.6 else 0.12) / x.maxOf { abs(it) }
        val b = ByteBuffer.allocate(44 + n * 4).order(ByteOrder.LITTLE_ENDIAN); b.put("RIFF".toByteArray()).putInt(36 + n * 4).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(2).putInt(rate).putInt(rate * 4).putShort(4).putShort(16).put("data".toByteArray()).putInt(n * 4)
        for (v in x) { val s = (tanh(v * g) * 32000).toInt().toShort(); b.putShort(s).putShort(s) }
        return File(ctx.cacheDir, "uji-$loud.wav").apply { writeBytes(b.array()) }
    }

    @Test fun loudness() {
        inst.uiAutomation.adoptShellPermissionIdentity(); val am = ctx.getSystemService(AudioManager::class.java)
        inst.uiAutomation.grantRuntimePermission(ctx.packageName, android.Manifest.permission.RECORD_AUDIO)
        val bad = ArrayList<String>()
        for (part in listOf(1.0, 0.5)) {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, (am.getStreamMaxVolume(AudioManager.STREAM_MUSIC) * part).toInt(), 0)
            for (loud in listOf(true, false)) for (ours in listOf(false, true)) {
                val f = file(loud); val sid = am.generateAudioSessionId()
                val p = main {
                    Tone.bands = FloatArray(5); Tone.bass = 0f
                    val sound = object : DefaultRenderersFactory(ctx) { override fun buildAudioSink(c: Context, float: Boolean, params: Boolean) = DefaultAudioSink.Builder(c).setAudioProcessors(if (ours) arrayOf(Tone) else emptyArray()).build() }
                    ExoPlayer.Builder(ctx, sound).build().apply { audioSessionId = sid; setMediaItem(MediaItem.fromUri(Uri.fromFile(f))); repeatMode = ExoPlayer.REPEAT_MODE_ONE; prepare(); play() }
                }
                val theirs = if (ours) null else android.media.audiofx.Equalizer(0, sid)
                val eq = if (ours) Equalizer(0, sid) else null
                val v = Visualizer(0).apply { measurementMode = Visualizer.MEASUREMENT_MODE_PEAK_RMS; enabled = true }
                fun hear(): Double { Thread.sleep(900); val m = Visualizer.MeasurementPeakRms(); var s = 0.0; var c = 0; repeat(40) { v.getMeasurementPeakRms(m); if (m.mRms > -9000) { s += 10.0.pow(m.mRms / 1000.0); c++ }; Thread.sleep(70) }; return if (c == 0) -99.0 else 10 * log10(s / c) }
                Thread.sleep(1200); val plain = hear()
                val line = StringBuilder("KENCANG volume=${(part * 100).toInt()}% lagu ${if (loud) "kencang" else "pelan"}, ${if (ours) "LumiMusic" else "bawaan Android"}: mati ${"%.1f".format(plain)} dB")
                val n = theirs?.numberOfBands ?: eq!!.numberOfBands; val top = (theirs?.bandLevelRange ?: eq!!.bandLevelRange)[1]
                theirs?.enabled = true; eq?.enabled = true
                for (level in listOf(300, 600, top.toInt())) { for (i in 0 until n) { theirs?.setBandLevel(i.toShort(), level.toShort()); eq?.setBandLevel(i.toShort(), level.toShort()) }; val l = hear(); line.append(", semua +${level / 100}: ${"%+.1f".format(l - plain)}"); if (ours && l < plain) bad += "$part $loud $level: ${l - plain}" }
                android.util.Log.i("KENCANG", "$line"); println(line)
                v.enabled = false; v.release(); theirs?.release(); main { p.release() }
            }
        }
        assertTrue("$bad", bad.isEmpty())
    }
}
