package com.vickvam.lumitube

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.vickvam.lumitube.yt.Addresses
import com.vickvam.lumitube.yt.open
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Records and plays a public test broadcast, as a live video of YouTube is recorded and played. */
@RunWith(AndroidJUnit4::class)
class LiveTest {
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val ctx = ins.targetContext
    private fun <T> ui(f: () -> T): T { var r: T? = null; ins.runOnMainSync { r = f() }; @Suppress("UNCHECKED_CAST") return r as T }
    private fun text(u: String) = open(u, 10_000).inputStream.bufferedReader().readText()
    private val streams = listOf("https://demo.unified-streaming.com/k8s/live/scte35.isml/.m3u8", "https://demo.unified-streaming.com/k8s/live/stable/live.isml/.m3u8", "https://cph-p2p-msl.akamaized.net/hls/live/2000341/test/master.m3u8", "https://ntv1.akamaized.net/hls/live/2014075/NASA-NTV1-HLS/master.m3u8", "https://cbsn-us.cbsnstream.cbsnews.com/out/v1/55a8648e8f134e82a470f83d562deeca/master.m3u8", "https://dwamdstream102.akamaized.net/hls/live/2015525/dwstream102/index.m3u8", "https://rakuten-france24-1-eu.samsung.wurl.tv/manifest/playlist.m3u8", "https://static.france24.com/live/F24_EN_LO_HLS/live_web.m3u8")
    /** One that really is on the air. */
    private fun live() = streams.first { u -> runCatching { val v = M3u.choose(M3u.variants(text(u), u), 480); val l = M3u.pieces(text(v.url), v.url); !l.over && open(l.all.last().url, 10_000).responseCode == 200 }.onFailure { println("LUMI mati $u $it") }.getOrDefault(false) }

    private val screens = mutableListOf<Any>()
    private fun screen() = android.graphics.SurfaceTexture(false).let { t -> t.setDefaultBufferSize(1280, 720); android.view.Surface(t).also { screens += t; screens += it } }
    private fun play(name: String, seconds: Int, set: (androidx.media3.exoplayer.ExoPlayer) -> Unit) {
        val p = ui { Sources.small(ctx, false).also { it.setVideoSurface(screen()); set(it); it.prepare(); it.play() } }
        val end = System.currentTimeMillis() + 40_000
        var from = -1L; var at = 0L
        while (System.currentTimeMillis() < end) { Thread.sleep(250); ui { p.playerError }?.let { throw it }; if (ui { p.playbackState } == Player.STATE_READY) { at = ui { p.currentPosition + (if (p.currentTimeline.isEmpty) 0 else p.currentTimeline.getWindow(p.currentMediaItemIndex, androidx.media3.common.Timeline.Window()).windowStartTimeMs.coerceAtLeast(0)) }; if (from < 0) from = at; if (at - from > seconds * 1000) break } }
        println("LUMI $name: ${at - from} ms diputar, panjang ${ui { p.duration }} siaran=${ui { p.isCurrentMediaItemLive }} ${ui { p.videoSize.height }}p suara=${ui { p.audioFormat?.sampleMimeType }}")
        ui { p.release() }
        assertTrue(name, from >= 0 && at - from > seconds * 1000)
    }

    @Test fun sharpPictures() {
        val at = System.currentTimeMillis()
        val all = runBlocking { listOf(5.0, 60.0, 200.0).map { t -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { Frames.picture(MediaItem.fromUri("https://storage.googleapis.com/exoplayer-test-media-0/BigBuckBunny_320x180.mp4"), t, false) } } }
        println("LUMI gambar segmen: ${all.map { "${it.width}x${it.height}" }} ${System.currentTimeMillis() - at} ms")
        assertTrue(all.all { it.width >= 320 } && all[0].getPixel(160, 90) != all[1].getPixel(160, 90))
    }

    @Test fun broadcast() {
        val url = live()
        val a = Addresses(emptyList(), "", 0, emptyList(), null, hls = url)
        play("live $url", 4) { it.setMediaSource(Sources.online(a, 480, MediaItem.Builder().setMediaId("live").build())) }
        for (start in listOf(false, true)) {
            val dir = File(ctx.cacheDir, "rekam$start").apply { mkdirs() }
            var apart = false; var got = 0.0; var tall = 0
            runBlocking { withTimeoutOrNull(24_000) { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Recorder("live", 480, start, dir, { a }) { s, _ -> got = s }.run { x, h -> apart = x; tall = h } } } }
            println("LUMI rekam dariAwal=$start: $got detik ${tall}p terpisah=$apart " + dir.listFiles()!!.map { it.name + "=" + it.length() })
            assertTrue(got > 5)
            play("rekaman", 3) { it.setMediaSource(Sources.offline(ctx, File(dir, "live.video"), if (apart) File(dir, "live.audio") else null, MediaItem.Builder().setMediaId("rekaman").build())) }
        }
    }
}
