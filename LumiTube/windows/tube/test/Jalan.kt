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
    fun other(f: () -> Unit) { val p = ProcessBuilder("notepad.exe").start(); try { Thread.sleep(2500); f() } finally { p.destroyForcibly(); runCatching { ProcessBuilder("taskkill", "/F", "/IM", "notepad.exe").start().waitFor() }; Thread.sleep(500) } }
    fun small() = java.awt.Window.getWindows().filterIsInstance<androidx.compose.ui.awt.ComposeWindow>().filter { it.isShowing }.minByOrNull { it.width * it.height }!!
    fun hover() { Thread.sleep(400); val s = small(); val p = w.ui { s.locationOnScreen }; for (i in 0..6) w.robot.mouseMove(p.x + s.width / 2 - 12 + i * 2, p.y + s.height / 2 + 30); Thread.sleep(500) }
    fun back() { w.ui { (w.window as androidx.compose.ui.awt.ComposeWindow).rise() }; Thread.sleep(900) }
    w.step("pindah aplikasi") {
        w.at(0.6, 0.034, true); w.key(KeyEvent.VK_ESCAPE); w.ui { Now.play(clips[0]) }; w.check("video berjalan sebelum pindah", w.until(12) { w.ui { Now.playing } })
        other {
            w.check("jendela kecil muncul saat pindah aplikasi", w.until(4) { w.ui { Stage.floating } }, w.ui { "${lumi.desk.Elsewhere.out}" }); Thread.sleep(700); w.shot("pindah-aplikasi"); w.check("video tetap jalan", w.ui { Now.playing })
            hover(); w.click("Putar atau jeda", w = small()); w.check("dijeda dari jendela kecil", w.until(3) { w.ui { !Now.busy } }); w.check("tetap di aplikasi lain", w.ui { lumi.desk.Elsewhere.out && Stage.floating }); w.click("Putar atau jeda", w = small())
        }
        back(); w.check("jendela kecil hilang saat kembali", w.until(4) { w.ui { !Stage.floating && Now.playing } })
        w.click("Kecilkan"); w.check("jendela kecil saat diminimalkan", w.until(4) { w.ui { Stage.floating } }); hover(); w.click("Buka besar", w = small()); w.check("kembali ke jendela besar", w.until(4) { w.ui { !Stage.floating && !(w.window as androidx.compose.ui.awt.ComposeWindow).isMinimized } }); Thread.sleep(900)
        w.ui { Store.set { it.copy(pip = false) } }; w.click("Kecilkan"); w.check("tanpa jendela kecil video dijeda", w.until(4) { w.ui { !Now.busy && !Stage.floating } }); w.ui { App.front++ }; Thread.sleep(900); w.ui { Store.set { it.copy(pip = true) }; Now.close() }
    }
    w.step("shorts di jendela kecil") {
        w.click("Shorts", first = true); w.check("short berjalan lagi", w.until(25) { w.ui { Shown.slot?.playing == true } }); Thread.sleep(800)
        w.click("Kecilkan"); w.check("short di jendela kecil", w.until(4) { w.ui { Stage.reel && Shown.slot?.going == true } }); Thread.sleep(1200); w.shot("shorts-kecil")
        val one = w.ui { Shown.slot?.id }; hover(); w.shot("shorts-kecil-tombol"); w.click("Shorts berikutnya", w = small()); w.check("short berikutnya dari jendela kecil", w.until(8) { w.ui { Shown.slot?.id.let { it != null && it != one } && Shown.slot?.playing == true } }, w.ui { "${Shown.slot?.id}" })
        hover(); w.click("Buka besar", w = small()); w.check("short kembali ke jendela besar", w.until(4) { w.ui { !Stage.reel && Shown.slot?.going == true } }); Thread.sleep(900)
        other { w.check("short di jendela kecil saat pindah aplikasi", w.until(4) { w.ui { Stage.reel } }); w.shot("shorts-pindah") }
        back(); w.check("short tetap jalan saat kembali", w.until(4) { w.ui { !Stage.reel && Shown.slot?.going == true } }); w.click("Beranda", first = true); Thread.sleep(700)
    }
    w.step("pengaturan bawaan") {
        w.check("bawaan LumiTube", w.ui { Store.settings.let { it.wifiQuality == 720 && it.autoplay && it.pip && !it.background && it.closeWithPip && Store.previews } }, w.ui { "${Store.settings}" })
        val old = w.ui { Store.settingsOf("{\"ran\":\"1.0.5\"}") }; w.check("pilihan lama tidak berubah", old.wifiQuality == 1080 && old.background && !old.closeWithPip, "$old")
        w.ui { Store.set { it.copy(wifiQuality = 1080, skip = 30) }; App.places.clear(); App.go(Place.Setup) }; Thread.sleep(900); w.at(0.5, 0.6)
        fun reach(t: String) { for (i in 1..14) { if (w.find(t)?.let { it.boundsInWindow.bottom < w.window.height - 60 } == true) break; w.wheel(4) } }
        reach("Tutup aplikasi bersama jendela kecil"); w.shot("pasangan-saklar"); w.click("Tetap putar suara saat diminimalkan"); w.check("yang lain ikut mati", w.until(3) { w.ui { Store.settings.background && !Store.settings.closeWithPip } }); w.click("Tetap putar suara saat diminimalkan"); w.check("yang lain ikut menyala", w.until(3) { w.ui { !Store.settings.background && Store.settings.closeWithPip } })
        reach("Atur ke default"); w.click("Atur ke default"); Thread.sleep(500); w.shot("atur-default"); w.check("perubahan disebut", w.find("1080p  →  720p") != null); w.click("Atur ke default"); w.check("kembali ke bawaan", w.until(3) { w.ui { Store.settings.wifiQuality == 720 && Store.settings.skip == 10 } }); w.ui { App.open(0) }; Thread.sleep(600)
    }
    w.step("unduhan") {
        w.ui { Downloads.add(clips[2], 360) }; w.check("terunduh", w.until(30) { w.ui { Downloads.find(clips[2].id)?.done == true } }, w.ui { "${Downloads.find(clips[2].id)?.problem}" })
        w.check("salinan MP4 ada", w.until(20) { w.ui { Downloads.find(clips[2].id)?.gallery?.let { it != "-" && File(it).length() > 1_000_000 } == true } }, w.ui { "${Downloads.find(clips[2].id)?.gallery}" })
        w.click("Unduhan", first = true); Thread.sleep(800); w.shot("unduhan")
        YouTube.instead = { error("tidak boleh ditanya") }; w.ui { Now.play(clips[2]) }; w.check("unduhan diputar tanpa YouTube", w.until(10) { w.ui { Now.playing && Now.offline } }, w.ui { Now.problem.orEmpty() }); Thread.sleep(500); w.shot("unduhan-diputar"); w.ui { Now.close() }; YouTube.instead = { wide() }
    }
    w.step("pemutar resmi") {
        fun o() = w.ui { Now.official }
        YouTube.instead = { throw org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException("uji") }; Official.instead = File(tools, "pemutar-uji.js").readText(); clips.forEach { YouTube.forget(it.id) }
        w.ui { Now.play(clips[0]) }; w.check("ditolak, lalu pemutar resmi", w.until(40) { w.ui { Now.official != null && Now.playing && Now.at > 1 } }, w.ui { "${Now.problem} ${Now.at} ${Now.official?.ready}" }); Thread.sleep(800); w.shot("resmi")
        w.at(0.3, 0.35, true); w.check("dijeda dari dalam pemutarnya", w.until(4) { w.ui { !Now.busy && !Now.playing } }); w.ui { Now.toggle() }; w.check("dilanjutkan dari aplikasi", w.until(4) { w.ui { Now.playing } })
        w.ui { Now.seek(20.0) }; w.check("digeser", w.until(4) { w.ui { Now.at in 20.0..25.0 } }, w.ui { "${Now.at}" })
        w.ui { Stage.full = true }; Thread.sleep(1800); w.shot("resmi-penuh"); w.check("tetap diputar di layar penuh", w.ui { Now.playing }); w.ui { Stage.full = false }; Thread.sleep(1500); w.shot("resmi-kembali"); w.check("tetap diputar sesudahnya", w.ui { Now.playing && Now.at > 20 }, w.ui { "${Now.at}" })
        w.ui { Now.expanded = false }; w.check("berhenti saat halamannya ditutup", w.until(4) { w.ui { !Now.busy } }); Thread.sleep(500); w.shot("resmi-kecil"); val t = w.ui { Now.at }
        w.click("Buka pemutar"); w.check("lanjut dari tempat yang sama", w.until(8) { w.ui { Now.playing && Now.at > t } }, "$t ${w.ui { Now.at }}")
        w.ui { while (Now.again != Again.Off) Now.cycle(); Now.seek(38.0) }; val was = w.ui { Now.clip?.id }; w.check("video berikutnya sesudah habis", w.ui { Now.upNext } == null || w.until(12) { w.ui { Now.clip?.id != was } })
        w.ui { Now.play(Clip("TERTUTUP123", "Hanya di YouTube", "Uji")) }; w.check("sebabnya disebut", w.until(10) { w.ui { Now.problem != null } } && w.wait("Buka di YouTube", 4), w.ui { Now.problem.orEmpty() }); w.shot("resmi-tertutup"); w.ui { Now.close() }
        w.ui { App.deck = Deck(listOf(Clip("tPEE9ZwTmy0", "Short satu", "Uji", short = true), Clip("dQw4w9WgXcQ", "Short dua", "Uji", short = true)), 0) }; w.check("Shorts lewat pemutar resmi", w.until(20) { w.ui { Shown.slot?.official != null && Shown.slot?.playing == true } }); Thread.sleep(600); w.shot("resmi-shorts")
        w.ui { Shown.step(1) }; w.check("Short berikutnya", w.until(10) { w.ui { Shown.slot?.id == "dQw4w9WgXcQ" && Shown.slot?.playing == true } }); w.ui { App.deck = null }
        Official.instead = null; w.ui { Official.trust() }; YouTube.instead = { wide() }; clips.forEach { YouTube.forget(it.id) }; w.ui { Now.play(clips[0]) }; w.check("pemutar LumiTube lagi", w.until(15) { w.ui { Now.official == null && Now.playing } }); w.ui { Now.close() }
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
