package com.vickvam.lumimusic.laju

import com.vickvam.lumimusic.*
import com.vickvam.lumimusic.yt.*
import com.vickvam.lumimusic.ui.home
import lumi.uji.Laju
import lumi.uji.Samples
import lumi.uji.Walk
import lumi.desk.rise
import java.io.File
import kotlin.concurrent.thread

/** How smooth it is: opening, scrolling, standing still, playing. */
fun main(args: Array<String>) {
    val t0 = System.nanoTime(); val data = File(System.getProperty("lumi.data")); data.deleteRecursively()
    val w = Walk(File(args[0])); val l = Laju(w)
    val tools = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "LumiMusic/tools") }.first { it.exists() }; val s = Samples(tools)
    YouTube.instead = { Addresses(emptyList(), listOf(Sound(s.url("sample.audio", "&itag=251&lmt=1"), 130000, 490366, false)), 3.0, 60.0) }
    thread { begin(emptyArray()) }
    l.measure("membuka") { w.until(40) { w.window.isShowing }; println("LAJU   jendela tampil setelah ${(System.nanoTime() - t0) / 1000000} ms"); w.ui { (w.window as androidx.compose.ui.awt.ComposeWindow).rise() }; w.until(30) { w.ui { home().shelves?.isNotEmpty() == true } }; Thread.sleep(1500) }
    w.at(0.6, 0.6); Thread.sleep(3000)
    l.measure("diam di beranda") { Thread.sleep(6000) }
    l.measure("gulir pertama") { l.wheel(40, 60) }; Thread.sleep(1000)
    l.measure("gulir ke atas") { l.wheel(40, 60, false) }; Thread.sleep(500)
    l.measure("gulir kedua") { l.wheel(60, 50) }
    w.ui { Now.play(listOf(Song("lYBUbBu4W08", "Never Gonna Give You Up", listOf(Link("Rick Astley")), length = 60.0)), 0, "Uji") }; w.until(20) { w.ui { Now.playing } }; Thread.sleep(1500)
    l.measure("memutar di beranda") { Thread.sleep(5000) }
    l.measure("gulir sambil memutar") { l.wheel(60, 50, false) }
    w.ui { Now.expanded = true }; Thread.sleep(2000); l.measure("pemutar besar") { Thread.sleep(5000) }
    println("LAJU   selesai"); Runtime.getRuntime().halt(0)
}
