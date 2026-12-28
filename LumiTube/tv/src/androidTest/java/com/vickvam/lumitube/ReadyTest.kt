package com.vickvam.lumitube

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.vickvam.lumitube.yt.Addresses
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.Picture
import com.vickvam.lumitube.yt.YouTube
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** How long a video takes to start, cold and after the remote rested on it. Picture and sound are apart, as on YouTube. */
@RunWith(AndroidJUnit4::class)
class ReadyTest {
    private val i = InstrumentationRegistry.getInstrumentation()
    private fun <T> main(f: () -> T): T { var r: Result<T>? = null; i.runOnMainSync { r = runCatching(f) }; return r!!.getOrThrow() }
    private val base = "https://storage.googleapis.com/wvmedia/clear/h264/tears/"

    private fun start(id: String): Long {
        val t = System.currentTimeMillis()
        main { Now.play(Clip(id, "uji", length = 700.0)) }
        while (!main { Now.playing }) { if (System.currentTimeMillis() - t > 25_000) error("tidak mulai: ${main { Now.problem }}"); Thread.sleep(10) }
        val ms = System.currentTimeMillis() - t
        Thread.sleep(2500); val w = System.currentTimeMillis(); while (!main { Now.playing } && System.currentTimeMillis() - w < 12_000) Thread.sleep(50); (System.currentTimeMillis() - w).let { if (it > 60) println("LUMI $id tersendat $it ms, ${main { "${Now.height} ${Now.eased} ${Now.problem}" }}") }; assertTrue("$id ${main { Now.problem }}", main { Now.playing }); main { Now.close() }; Thread.sleep(700)
        return ms
    }

    @Test fun startsAtOnce() {
        val all = Regex("<BaseURL>([^<]+)</BaseURL>\\s*<SegmentBase[^>]*indexRange=\"(\\d+)-(\\d+)\"").findAll(java.net.URL(base + "tears.mpd").readText()).map { it.groupValues }.toList()
        val parts = all.map { it[1] }
        fun index(n: String) = all.first { it[1] == n }.let { it[2].toLong() to it[3].toLong() }
        val pictures = parts.filter { "h264" in it }.mapNotNull { n -> Regex("(\\d+)p").find(n)?.let { Picture(base + n, it.groupValues[1].toInt(), false, 0, index = index(n)) } }.distinctBy { it.height }
        val sound = base + parts.first { "audio" in it }
        fun known(id: String) = YouTube.keep(id, Addresses(pictures, sound, 0, emptyList(), null))
        println("LUMI bagian ${pictures.map { it.height }} $sound")
        known("ujidingin_0"); start("ujidingin_0")
        // an address that is refused, as YouTube does now and then: another is found, also when the refused one had been made ready
        fun bad() = Addresses(pictures.map { it.copy(url = base + "tidak-ada.mp4") }, sound, 0, emptyList(), null)
        println("LUMI alamat ditolak: ${(java.net.URL(base + "tidak-ada.mp4").openConnection() as java.net.HttpURLConnection).responseCode}")
        var asked = 0
        YouTube.instead = { asked++; Addresses(pictures, sound, 0, emptyList(), null) }
        for (ahead in listOf(false, true)) { val id = "ujitolak_$ahead"; YouTube.keep(id, bad()); if (ahead) { main { Ready.look(Clip(id, "uji", length = 700.0)) }; Thread.sleep(2500) }; asked = 0; val ms = start(id); println("LUMI ditolak lalu diganti (disiapkan=$ahead): $ms ms, dicari $asked kali"); assertTrue(asked == 1) }
        YouTube.instead = null
        // goes on from the middle, as after you stopped watching
        val cut = com.vickvam.lumitube.yt.Cuts.before(pictures.first { it.height == 1080 }, 272_000)
        println("LUMI gambar utuh sebelum 272000: $cut"); assertTrue(cut in 257_000..271_999)
        fun middle(id: String, ahead: Boolean): Long { known(id); main { Store.watched(Clip(id, "uji", length = 700.0), 272.0); if (ahead) Ready.look(Clip(id, "uji", length = 700.0)) }; Thread.sleep(3500); return start(id) }
        // many after each other: nothing may pile up
        fun load() = java.io.File("/proc/loadavg").runCatching { readText().substringBefore(' ') }.getOrDefault("?")
        val cold = mutableListOf<Long>(); val warm = mutableListOf<Long>()
        for (n in 1..6) { cold += middle("tengahdin_$n", false); warm += middle("tengahhan_$n", true); val r = Runtime.getRuntime(); println("LUMI putaran $n: dingin ${cold.last()} ms, disiapkan ${warm.last()} ms, memori ${(r.totalMemory() - r.freeMemory()) / 1_000_000} MB, benang ${Thread.activeCount()}, beban ${load()}") }
        println("LUMI mulai dari tengah: dingin ${cold.sorted()[3]} ms, disiapkan ${warm.sorted()[3]} ms")
        assertTrue("$cold $warm", warm.sorted()[3] < cold.sorted()[3])
    }
}
