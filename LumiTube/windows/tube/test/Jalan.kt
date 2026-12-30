package com.vickvam.lumitube

import androidx.compose.ui.window.WindowPlacement
import com.vickvam.lumitube.ui.Feeds
import com.vickvam.lumitube.ui.Place
import com.vickvam.lumitube.ui.Shown
import com.vickvam.lumitube.ui.Stage
import com.vickvam.lumitube.yt.Addresses
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.Picture
import com.vickvam.lumitube.yt.YouTube
import lumi.desk.media.Loud
import lumi.uji.Samples
import lumi.uji.Walk
import lumi.desk.rise
import java.awt.event.KeyEvent
import java.io.File
import kotlin.concurrent.thread

fun main(args: Array<String>) {
    val data = File(System.getProperty("lumi.data")); data.deleteRecursively(); File(System.getProperty("lumi.media")).deleteRecursively()
    val w = Walk(File(args[0]))
    val tools = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "LumiTube/tools") }.first { it.exists() }
    val s = Samples(tools)
    fun wide() = Addresses(listOf(Picture(s.url("sample.video"), 720, true, File(tools, "sample.video").length()), Picture(s.url("tall.video"), 360, false, File(tools, "tall.video").length())), s.url("sample.audio"), 490366, emptyList(), null, plainSound = s.url("tall.audio"), plainSize = File(tools, "tall.audio").length())
    YouTube.instead = { wide() }
    thread { begin(emptyArray()) }
    w.until(40) { w.window.isShowing }; w.ui { (w.window as androidx.compose.ui.awt.ComposeWindow).rise() }
    Thread.sleep(700); w.shot("pembuka")
    w.step("beranda") {
        w.check("beranda berisi video", w.until(45) { w.ui { Feeds.of("Untuk Anda").clips.size > 4 } }, w.ui { Feeds.of("Untuk Anda").problem.orEmpty() })
        Thread.sleep(5000); w.shot("beranda")
    }
    w.step("penunjuk") {
        fun now(): Int = w.ui { val p = java.awt.MouseInfo.getPointerInfo().location; val c = w.window; val q = java.awt.Point(p).also { javax.swing.SwingUtilities.convertPointFromScreen(it, c) }; var at: java.awt.Component? = javax.swing.SwingUtilities.getDeepestComponentAt(c, q.x, q.y); while (at != null && !at.isCursorSet) at = at.parent; at?.cursor?.type ?: -1 }
        w.point("Koleksi"); Thread.sleep(300); w.check("tangan di atas menu", now() == java.awt.Cursor.HAND_CURSOR, "${now()}")
        w.at(0.5, 0.034); Thread.sleep(300); w.check("garis tulis di kolom cari", now() == java.awt.Cursor.TEXT_CURSOR, "${now()}")
        w.at(0.6, 0.45); Thread.sleep(300); w.check("tangan di atas video", now() == java.awt.Cursor.HAND_CURSOR, "${now()}")
    }
    w.step("tombol jendela") {
        val win = w.window; fun up(p: WindowPlacement) = w.until(4) { w.ui { win.placement == p } }
        val x = w.ui { win.x }
        w.drag(0.2, 0.034, -60, 30); Thread.sleep(700); w.check("jendela digeser lewat bilahnya", w.ui { win.x } in x - 75..x - 45, "$x ${w.ui { win.x }}")
        w.click("Perbesar"); w.check("diperbesar", up(WindowPlacement.Maximized)); Thread.sleep(900); w.shot("diperbesar")
        w.click("Kembalikan ukuran"); w.check("dikembalikan", up(WindowPlacement.Floating)); Thread.sleep(700)
        w.click("Kecilkan"); w.check("dikecilkan", w.until(4) { w.ui { win.isMinimized } }); w.ui { win.isMinimized = false }; Thread.sleep(900)
        w.point("Tutup jendela"); Thread.sleep(300); w.shot("tombol-tutup")
    }
    val clips = w.ui { Feeds.of("Untuk Anda").clips }.ifEmpty { listOf(Clip("aqz-KE-bpKQ", "Big Buck Bunny", "Blender"), Clip("jNQXAc9IVRw", "Me at the zoo", "jawed"), Clip("dQw4w9WgXcQ", "Lagu", "Rick")) }
    w.step("putar") {
        if (w.find(clips[0].title) != null) w.click(clips[0].title) else w.ui { Now.play(clips[0]) }
        w.check("video tampil", w.until(25) { w.ui { Now.drawn } }, w.ui { Now.problem.orEmpty() })
        w.check("video berjalan", w.until(10) { w.ui { Now.playing && Now.at > 1.5 } }, w.ui { "${Now.at} ${Now.loading}" })
        w.check("panjangnya terbaca", w.ui { Now.length in 55.0..65.0 }, w.ui { "${Now.length}" })
        w.at(0.35, 0.4); Thread.sleep(600); w.shot("putar"); Thread.sleep(3500); w.shot("putar-tenang")
        w.key(KeyEvent.VK_SPACE); w.check("spasi menjeda", w.until(3) { w.ui { !Now.busy } }); val a = w.ui { Now.at }; Thread.sleep(700); w.check("diam saat dijeda", w.ui { kotlin.math.abs(Now.at - a) < 0.2 })
        w.key(KeyEvent.VK_K); w.check("K melanjutkan", w.until(3) { w.ui { Now.playing } })
        w.key(KeyEvent.VK_L); w.key(KeyEvent.VK_L); w.shot("lompat"); w.check("L melompat", w.until(4) { w.ui { Now.at > a + 18 } }, w.ui { "$a ${Now.at}" })
        val v = Loud.level; w.key(KeyEvent.VK_DOWN); w.check("volume turun", w.ui { Loud.level < v }); w.key(KeyEvent.VK_M); w.check("bisu", w.ui { Loud.off == 1 }); w.key(KeyEvent.VK_M)
        w.key(KeyEvent.VK_5); w.check("5 ke tengah", w.until(4) { w.ui { Now.at in 29.0..34.0 } }, w.ui { "${Now.at}" })
        w.key(KeyEvent.VK_F); Thread.sleep(1500); w.at(0.5, 0.5); w.at(0.4, 0.45); w.shot("layar-penuh"); w.check("layar penuh sampai ke tepi", w.ui { Stage.full && w.window.contentPane.let { c -> val s = java.awt.Toolkit.getDefaultToolkit().screenSize; c.locationOnScreen == java.awt.Point(0, 0) && c.width == s.width && c.height == s.height } }, w.ui { "${w.window.contentPane.locationOnScreen} ${w.window.contentPane.size}" })
        w.click("Pengaturan player"); w.shot("menu-penuh"); w.check("menu pemutar", w.find("Kecepatan putar") != null); w.key(KeyEvent.VK_ESCAPE); w.key(KeyEvent.VK_ESCAPE); Thread.sleep(1200); w.check("keluar layar penuh", w.ui { !Stage.full && Now.expanded })
        w.key(KeyEvent.VK_T); Thread.sleep(500); w.shot("mode-lebar"); w.key(KeyEvent.VK_T)
    }
    w.step("panel") {
        w.check("detail video", w.until(25) { w.ui { Now.page != null } }, w.ui { Now.pageProblem.orEmpty() })
        w.click("Deskripsi"); Thread.sleep(700); w.shot("deskripsi")
        if (w.find("Komentar") != null) { w.click("Komentar"); Thread.sleep(3500); w.shot("komentar") }
        w.click("Berikutnya"); Thread.sleep(400)
    }
    w.step("tolakan 403") {
        val at = w.ui { Now.at }; s.refuse = 2; w.ui { Now.choose(720) }
        w.check("pulih dari 403", w.until(20) { w.ui { Now.playing && Now.problem == null && Now.drawn } }, w.ui { "${Now.problem} ${Now.at}" })
        w.check("lanjut dari posisi yang sama", w.ui { Now.at >= at - 1.5 }, w.ui { "$at ${Now.at}" })
    }
    w.step("pemutar kecil") {
        w.key(KeyEvent.VK_ESCAPE); Thread.sleep(700); w.check("mengecil", w.ui { !Now.expanded && Now.open && Now.playing }); w.shot("pemutar-kecil")
        w.click("Buka pemutar"); Thread.sleep(600); w.check("membesar lagi", w.ui { Now.expanded }); w.key(KeyEvent.VK_ESCAPE)
    }
    w.step("cari") {
        w.key(KeyEvent.VK_CONTROL, KeyEvent.VK_F); w.type("kucing lucu"); Thread.sleep(1500); w.shot("saran")
        w.check("mengetik tidak menjeda video", w.ui { Now.busy }); w.key(KeyEvent.VK_ENTER)
        w.check("halaman hasil", w.until(5) { w.ui { App.places.lastOrNull() is Place.Search } }); Thread.sleep(6000); w.shot("hasil"); w.wheel(6); w.shot("hasil-turun")
        if (w.find("Channel") != null) { w.click("Channel"); Thread.sleep(3500); w.shot("hasil-channel") }
    }
    w.step("channel") { w.ui { App.go(Place.Of("UCBR8-60-B28hp2BmDPdntcQ")) }; Thread.sleep(7000); w.shot("channel"); if (w.find("Video") != null) { w.click("Video"); Thread.sleep(4000); w.shot("channel-video") } }
    w.step("beranda lagi") {
        w.click("Beranda", first = true); w.check("beranda dari atas", w.until(4) { w.ui { App.places.isEmpty() && App.tab == 0 && Feeds.of("Untuk Anda").scroll.firstVisibleItemIndex == 0 } }); Thread.sleep(800)
        w.click(clips[1].title, right = true); w.shot("klik-kanan"); w.check("menu klik kanan", w.find("Simpan ke Tonton Nanti") != null)
        w.click("Simpan ke Tonton Nanti"); w.check("tersimpan", w.until(3) { w.ui { Store.isLater(clips[1].id) } })
    }
    w.step("shorts") {
        w.ui { Now.close() }; w.click("Shorts", first = true); w.check("shorts ada", w.until(30) { w.ui { App.stream.clips.size > 2 } }, w.ui { App.stream.problem.orEmpty() })
        w.check("short berjalan", w.until(25) { w.ui { Shown.slot?.playing == true } }, w.ui { "${Shown.slot?.why}" }); Thread.sleep(1500); w.shot("shorts")
        val one = w.ui { Shown.slot?.id }; w.at(0.5, 0.5); w.wheel(1); Thread.sleep(1500); w.check("roda mouse ke short berikutnya", w.until(6) { w.ui { Shown.slot?.id != one && Shown.slot != null } }); w.shot("shorts-dua")
        w.key(KeyEvent.VK_UP); w.check("panah atas kembali", w.until(6) { w.ui { Shown.slot?.id == one } })
        w.click("Komentar"); Thread.sleep(2500); w.shot("shorts-komentar"); w.key(KeyEvent.VK_ESCAPE)
        w.click("Langganan", first = true); Thread.sleep(900); w.check("shorts berhenti", w.ui { Shown.slot == null }); w.shot("langganan")
    }
    w.step("playlist") {
        val l = clips.take(3)
        w.ui { Now.playList("Uji", l, l[0]) }; w.check("playlist mulai", w.until(15) { w.ui { Now.playing } }); Thread.sleep(700); w.shot("playlist")
        for (i in 1..2) { w.ui { Now.seek(58.0) }; w.check("lanjut ke ${i + 1}", w.until(20) { w.ui { Now.clip?.id == l[i].id && Now.playing && Now.at < 30 } }, w.ui { "${Now.clip?.title} ${Now.at}" }) }
        w.ui { Now.seek(58.0) }; w.check("berhenti di akhir", w.until(12) { w.ui { Now.ended && Now.clip?.id == l[2].id } })
        w.ui { Now.cycle(); Now.toggle() }; w.until(8) { w.ui { Now.playing } }; w.ui { Now.seek(58.0) }; w.check("ulangi semua kembali ke awal", w.until(20) { w.ui { Now.clip?.id == l[0].id && Now.playing } })
        w.ui { Now.cycle(); Now.seek(58.0) }; w.check("ulangi satu", w.until(12) { w.ui { Now.at < 20 && Now.clip?.id == l[0].id && Now.playing } })
    }
    w.step("jendela kecil") {
        w.key(KeyEvent.VK_P); Thread.sleep(1800); w.shot("jendela-kecil"); w.check("jendela kecil ada", w.ui { Stage.floating } && java.awt.Window.getWindows().count { it.isShowing && it is java.awt.Frame } >= 2); w.check("tetap berjalan", w.ui { Now.playing }); w.key(KeyEvent.VK_P); Thread.sleep(600)
        w.ui { Now.close() }
    }
    w.step("unduhan") {
        w.ui { Downloads.add(clips[2], 360) }; w.check("terunduh", w.until(30) { w.ui { Downloads.find(clips[2].id)?.done == true } }, w.ui { "${Downloads.find(clips[2].id)?.problem}" })
        w.check("salinan MP4 ada", w.until(20) { w.ui { Downloads.find(clips[2].id)?.gallery?.let { it != "-" && File(it).length() > 1_000_000 } == true } }, w.ui { "${Downloads.find(clips[2].id)?.gallery}" })
        w.click("Unduhan", first = true); Thread.sleep(800); w.shot("unduhan")
        YouTube.instead = { error("tidak boleh ditanya") }; w.ui { Now.play(clips[2]) }; w.check("unduhan diputar tanpa YouTube", w.until(10) { w.ui { Now.playing && Now.offline } }, w.ui { Now.problem.orEmpty() }); Thread.sleep(500); w.shot("unduhan-diputar"); w.ui { Now.close() }; YouTube.instead = { wide() }
    }
    w.step("offline") {
        File(data, "offline").writeText("x"); w.check("tahu sedang offline", w.until(20) { w.ui { !Store.online } }); Thread.sleep(1500); w.shot("offline"); File(data, "offline").delete(); w.check("online lagi", w.until(15) { w.ui { Store.online } })
    }
    w.step("koleksi dan pengaturan") {
        w.click("Koleksi", first = true); Thread.sleep(800); w.shot("koleksi")
        w.ui { App.places.clear(); App.go(Place.Setup) }; Thread.sleep(700); w.shot("pengaturan"); w.click("Tema"); w.shot("pilih-tema"); w.click("Permukaan (terang)"); Thread.sleep(500); w.check("tema terang", w.ui { Store.settings.look == Look.Light }); w.shot("pengaturan-terang")
        w.click("Beranda", first = true); Thread.sleep(1500); w.shot("beranda-terang"); w.ui { Now.play(clips[0]) }; w.until(10) { w.ui { Now.playing } }; w.at(0.3, 0.3); Thread.sleep(700); w.shot("putar-terang"); w.ui { Now.close() }
        w.ui { Store.set { it.copy(look = Look.Dark, mode = Mode.Performance) } }; w.ui { Now.play(clips[1]) }; w.check("mode Performa memutar", w.until(12) { w.ui { Now.playing } }); w.shot("performa"); w.ui { Now.close(); Store.set { it.copy(mode = Mode.Balance) } }
    }
    w.step("jendela sempit") { w.ui { w.window.setSize(800, 640); w.window.setLocation(10, 10) }; Thread.sleep(1200); w.shot("sempit"); w.ui { Now.play(clips[0]) }; w.until(10) { w.ui { Now.playing } }; w.at(0.4, 0.3); Thread.sleep(600); w.shot("sempit-putar"); w.ui { Now.close() } }
    w.step("tersimpan di disk") { Thread.sleep(1200); w.check("pengaturan ditulis berulang", File(data, "data/settings.json").readText().contains("Balance"), File(data, "data").list().orEmpty().joinToString()); w.check("pustaka ditulis", File(data, "data/library.json").readText().contains(clips[1].id)) }
    w.step("pemecah") { val r = runCatching { com.vickvam.lumitube.yt.Solver.solve(emptyList(), listOf("ZdZIqFPQK-Ty8wId")) }; w.check("pemecah menjawab", r.getOrNull()?.second?.isNotEmpty() == true, r.exceptionOrNull()?.toString().orEmpty().take(300)) }
    // for real, where YouTube answers this computer; it often doesn't answer a test server, so this only tells
    w.step("YouTube sungguhan") {
        YouTube.instead = null; clips.forEach { YouTube.forget(it.id) }
        w.ui { w.window.setSize(1300, 800); Now.close(); Now.play(clips[0]) }; val ok = w.until(45) { w.ui { Now.playing && Now.at > 3 } }
        println("INFO   streaming YouTube: " + (if (ok) "berjalan" else "tidak dijawab") + "  (${w.ui { "${Now.at} dari ${Now.length} ${Now.problem}" }})")
        if (ok) { w.ui { Now.seek(150.0) }; println("INFO   lompat jauh: " + w.until(20) { w.ui { Now.playing && Now.at > 153 } }); w.at(0.4, 0.3); Thread.sleep(500) }
        w.shot("youtube")
    }
    println("catatan:\n" + File(data, "catatan.txt").takeIf { it.exists() }?.readText().orEmpty().takeLast(5000))
    w.done()
}
