package com.vickvam.lumimusic.laju

import com.vickvam.lumimusic.*
import com.vickvam.lumimusic.yt.*
import lumi.desk.media.Ears
import lumi.desk.media.Loud
import lumi.desk.media.Master
import lumi.uji.Samples
import lumi.uji.Walk
import java.io.File
import kotlin.concurrent.thread

/** Whether music really comes out, on Windows' own meters. */
fun main(args: Array<String>) {
    File(System.getProperty("lumi.data")).deleteRecursively()
    val w = Walk(File(args[0])); val tools = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "LumiMusic/tools") }.first { it.exists() }; val s = Samples(tools)
    YouTube.instead = { Addresses(emptyList(), listOf(Sound(s.url("sample.audio", "&itag=251&lmt=1"), 130000, 490366, false)), 3.0, 60.0) }
    thread { begin(emptyArray()) }; w.until(40) { w.window.isShowing }; Thread.sleep(4000)
    w.ui { Now.play(listOf(Song("lYBUbBu4W08", "Lagu", listOf(Link("Artis")), length = 60.0)), 0, "Uji") }; w.check("berjalan", w.until(25) { w.ui { Now.playing && Now.at > 1 } }, w.ui { "${Now.problem}" })
    val a = Ears.listen(2500); w.check("terdengar", a.first > 0.01f, "$a")
    // one volume for the app and for Windows, both ways
    w.check("volume milik Windows", w.until(4) { w.ui { Loud.shared } })
    fun windows(v: Float) { Master.ask(v) }
    windows(0.3f); w.check("slider ikut volume Windows", w.until(3) { w.ui { Loud.level in 0.27f..0.33f } }, w.ui { "${Loud.level}" }); w.shot("volume-30")
    w.ui { Loud.set(0.5f) }; Thread.sleep(900); w.check("tetap di tempat yang digeser", w.ui { Loud.level in 0.48f..0.52f }, w.ui { "${Loud.level}" })
    Master.ask(mute = true); w.check("bisu dari Windows terlihat", w.until(3) { w.ui { Loud.off == 1 } }); w.ui { Loud.mute() }; w.check("dibunyikan lagi", w.until(3) { w.ui { Loud.off == 0 } }); Thread.sleep(700); w.check("tetap berbunyi", w.ui { Loud.off == 0 })
    windows(1f); w.until(3) { w.ui { Loud.level > 0.98f } }
    w.ui { Loud.mute() }; Thread.sleep(700); val c = Ears.listen(1500); w.check("bisu", c.first < 0.0005f, "$c"); w.ui { Loud.mute(); Loud.set(1f) }
    w.ui { Store.set { it.copy(equalizer = true, bass = 600) } }; Thread.sleep(1500); val d = Ears.listen(1500); w.check("terdengar dengan equalizer", d.first > 0.01f, "$d")
    // what's raised is louder than without the equalizer, a little of it too
    fun level(f: (Settings) -> Settings): Float { w.ui { Store.set(f); Now.equalize() }; Thread.sleep(1200); w.ui { Now.seek(8.0) }; Thread.sleep(1500); return Ears.listen(6000).first }
    val plain = level { it.copy(equalizer = false, bass = 0) }; val some = level { it.copy(equalizer = true, bands = List(10) { 200 }) }; val full = level { it.copy(equalizer = true, bands = List(10) { 1200 }) }
    w.check("sedikit dinaikkan, lebih kencang", some > plain * 1.1f, "$plain $some"); w.check("semua penuh, lebih kencang lagi", full > some, "$some $full")
    Thread.sleep(4000); println("LAJU   selesai"); Runtime.getRuntime().halt(if (w.bad > 0) 1 else 0)
}
