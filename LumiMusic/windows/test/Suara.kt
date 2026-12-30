package com.vickvam.lumimusic.laju

import com.vickvam.lumimusic.*
import com.vickvam.lumimusic.yt.*
import lumi.desk.media.Ears
import lumi.desk.media.Loud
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
    w.ui { Loud.set(0.5f) }; Thread.sleep(700); val b = Ears.listen(1500); w.check("volume setengah lebih pelan", b.first in 0.0005f..a.first * 0.6f, "$b")
    w.ui { Loud.mute() }; Thread.sleep(700); val c = Ears.listen(1500); w.check("bisu", c.first < 0.0005f, "$c"); w.ui { Loud.mute(); Loud.set(1f) }
    w.ui { Store.set { it.copy(equalizer = true, bass = 600) } }; Thread.sleep(1500); val d = Ears.listen(1500); w.check("terdengar dengan equalizer", d.first > 0.01f, "$d")
    Thread.sleep(4000); println("LAJU   selesai"); Runtime.getRuntime().halt(if (w.bad > 0) 1 else 0)
}
