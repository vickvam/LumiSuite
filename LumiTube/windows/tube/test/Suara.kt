package com.vickvam.lumitube.laju

import com.vickvam.lumitube.*
import com.vickvam.lumitube.yt.*
import lumi.desk.media.Ears
import lumi.uji.Samples
import lumi.uji.Walk
import java.io.File
import kotlin.concurrent.thread

/** Whether a video really comes out with its sound, on Windows' own meters. */
fun main(args: Array<String>) {
    File(System.getProperty("lumi.data")).deleteRecursively()
    val w = Walk(File(args[0])); val tools = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "LumiTube/tools") }.first { it.exists() }; val s = Samples(tools)
    YouTube.instead = { Addresses(listOf(Picture(s.url("sample.video"), 720, true, File(tools, "sample.video").length())), s.url("sample.audio"), 490366, emptyList(), null, plainSound = s.url("tall.audio"), plainSize = File(tools, "tall.audio").length()) }
    thread { begin(emptyArray()) }; w.until(40) { w.window.isShowing }; Thread.sleep(4000)
    w.ui { Now.play(Clip("aqz-KE-bpKQ", "Video", "Uji")) }; w.check("berjalan", w.until(25) { w.ui { Now.playing && Now.at > 1 } }, w.ui { "${Now.problem}" })
    val a = Ears.listen(2500); w.check("terdengar", a.first > 0.01f, "$a")
    Thread.sleep(6000); println("LAJU   selesai"); Runtime.getRuntime().halt(if (w.bad > 0) 1 else 0)
}
