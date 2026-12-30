package com.vickvam.lumitube.laju

import com.vickvam.lumitube.*
import com.vickvam.lumitube.yt.*
import com.vickvam.lumitube.ui.Feeds
import lumi.uji.Laju
import lumi.uji.parts
import lumi.uji.Walk
import lumi.desk.rise
import java.io.File
import kotlin.concurrent.thread

/** How smooth it is: opening, scrolling, standing still. */
fun main(args: Array<String>) {
    val t0 = System.nanoTime(); val data = File(System.getProperty("lumi.data")); data.deleteRecursively()
    val w = Walk(File(args[0])); val l = Laju(w)
    thread { begin(emptyArray()) }
    l.measure("membuka") { w.until(40) { w.window.isShowing }; println("LAJU   jendela tampil setelah ${(System.nanoTime() - t0) / 1000000} ms"); w.ui { (w.window as androidx.compose.ui.awt.ComposeWindow).rise() }; w.until(30) { w.ui { Feeds.of("Untuk Anda").clips.size > 4 } }; Thread.sleep(1500) }
    println("LAJU   penggambar: ${w.ui { (w.window as androidx.compose.ui.awt.ComposeWindow).renderApi }}")
    w.at(0.6, 0.6); Thread.sleep(3000)
    l.measure("diam di beranda") { Thread.sleep(6000) }
    l.measure("gulir pertama") { l.wheel(40, 60) }; Thread.sleep(1500); w.shot("laju")
    l.measure("gulir ke atas") { l.wheel(40, 60, false) }; Thread.sleep(500)
    l.measure("gulir kedua") { l.wheel(60, 50) }
    l.measure("gulir ketiga ke atas") { l.wheel(60, 50, false) }
    w.ui { App.open(3) }; Thread.sleep(1500); l.measure("diam di koleksi") { Thread.sleep(4000) }
    l.measure("berpindah halaman") { repeat(3) { for (i in listOf(0, 2, 3)) { w.ui { App.open(i) }; Thread.sleep(700) } } }
    runCatching { parts() }.onFailure { println("LAJU   unsur gagal: $it") }
    println("LAJU   selesai"); Runtime.getRuntime().halt(0)
}
