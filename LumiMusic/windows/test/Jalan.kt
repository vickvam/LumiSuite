package com.vickvam.lumimusic

import com.vickvam.lumimusic.ui.Place
import com.vickvam.lumimusic.ui.Stage
import com.vickvam.lumimusic.ui.home
import com.vickvam.lumimusic.yt.Addresses
import com.vickvam.lumimusic.yt.Link
import com.vickvam.lumimusic.yt.Picture
import com.vickvam.lumimusic.yt.Song
import com.vickvam.lumimusic.yt.Sound
import com.vickvam.lumimusic.yt.YouTube
import lumi.desk.media.Loud
import lumi.desk.media.Player
import lumi.uji.Samples
import lumi.uji.Walk
import lumi.desk.rise
import java.awt.event.KeyEvent
import java.io.File
import kotlin.concurrent.thread

fun main(args: Array<String>) {
    val data = File(System.getProperty("lumi.data")); data.deleteRecursively(); val media = File(System.getProperty("lumi.media")); media.deleteRecursively(); media.mkdirs()
    val w = Walk(File(args[0]))
    val tools = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "LumiMusic/tools") }.first { it.exists() }
    val s = Samples(tools)
    YouTube.instead = { Addresses(listOf(Picture(s.url("sample.video"), 180, false, File(tools, "sample.video").length())), listOf(Sound(s.url("sample.audio", "&itag=251&lmt=1"), 130000, 490366, false)), 3.0, 60.0) }
    val was = YouTube.instead
    val songs = listOf(Song("lYBUbBu4W08", "Lagu satu", listOf(Link("Artis A"))), Song("dQw4w9WgXcQ", "Lagu dua", listOf(Link("Artis B"))), Song("9bZkp7q19f0", "Lagu tiga", listOf(Link("Artis C")))).map { it.copy(length = 60.0, cover = "https://i.ytimg.com/vi/${it.id}/hqdefault.jpg") }
    File(tools, "sample.audio").copyTo(File(media, "Rekaman sendiri.opus"))
    thread { begin(emptyArray()) }
    w.until(40) { w.window.isShowing }; w.ui { (w.window as androidx.compose.ui.awt.ComposeWindow).rise() }
    Thread.sleep(700); w.shot("pembuka"); w.at(0.3, 0.03, true)
    w.step("beranda") { w.check("beranda berisi", w.until(45) { w.ui { home().shelves?.isNotEmpty() == true } }, w.ui { home().problem.orEmpty() }); Thread.sleep(5000); w.shot("beranda"); w.at(0.6, 0.6); w.wheel(6); Thread.sleep(1500); w.shot("beranda-turun") }
    w.ui { Store.set { it.copy(radio = false, radioList = false) } }
    w.step("putar") {
        w.ui { Now.play(songs, 0, "Uji") }; w.check("lagu berjalan", w.until(25) { w.ui { Now.playing && Now.at > 1 } }, w.ui { "${Now.problem} ${Now.loading}" }); w.check("panjang", w.ui { Now.length in 59.0..61.0 }, w.ui { "${Now.length}" }); Thread.sleep(800); w.shot("bilah")
        w.key(KeyEvent.VK_SPACE); w.check("spasi menjeda", w.until(3) { w.ui { !Now.going } }); w.key(KeyEvent.VK_SPACE); w.check("lanjut", w.until(3) { w.ui { Now.playing } })
        w.key(KeyEvent.VK_CONTROL, KeyEvent.VK_RIGHT); w.check("Ctrl+kanan ke lagu dua", w.until(12) { w.ui { Now.song?.id == songs[1].id && Now.playing } }, w.ui { "${Now.song?.title} ${Now.problem}" })
        w.ui { Now.seek(56.0) }; w.check("lanjut sendiri ke lagu tiga", w.until(16) { w.ui { Now.song?.id == songs[2].id && Now.playing } }, w.ui { "${Now.song?.title} ${Now.at} ${Now.problem}" })
        w.ui { Now.seek(57.0) }; w.check("berhenti di akhir", w.until(12) { w.ui { !Now.going && Now.song?.id == songs[2].id } }, w.ui { "${Now.song?.title} ${Now.at}" })
        w.check("tidak ada lagu dari luar", w.ui { Now.queue.size == 3 })
        w.key(KeyEvent.VK_R); w.check("ulangi semua", w.ui { Now.repeat == Player.REPEAT_MODE_ALL }); w.ui { Now.toggle() }; w.until(8) { w.ui { Now.playing } }; w.ui { Now.seek(57.0) }; w.check("kembali ke lagu satu", w.until(14) { w.ui { Now.song?.id == songs[0].id && Now.playing } }, w.ui { "${Now.song?.title} ${Now.at}" })
        w.key(KeyEvent.VK_R); w.ui { Now.seek(57.0) }; w.check("ulangi satu lagu", w.until(12) { w.ui { Now.at < 30 && Now.song?.id == songs[0].id && Now.playing } }); w.key(KeyEvent.VK_R)
    }
    w.step("403") { w.ui { Sources.forget(); Now.close(); s.refuse = 3; Now.play(songs, 1, "Uji") }; w.check("pulih dari 403", w.until(30) { w.ui { Now.playing && Now.at > 0.5 } }, w.ui { "${Now.problem}" }) }
    w.step("simpanan") { w.ui { Now.seek(1.0) }; w.check("lagu tersimpan utuh", w.until(20) { Sources.cache.find(songs[1].id).any { it.whole } }); val n = s.asked; YouTube.forget(songs[1].id); w.ui { Now.close(); Now.play(listOf(songs[1]), 0, "Uji") }; w.check("diputar lagi tanpa internet", w.until(10) { w.ui { Now.playing } } && s.asked == n, "${s.asked - n} permintaan") }
    w.step("pemutar besar") {
        w.ui { Now.play(songs, 0, "Uji") }; w.until(10) { w.ui { Now.playing } }; w.key(KeyEvent.VK_N); Thread.sleep(1500); w.shot("pemutar"); w.check("terbuka", w.ui { Now.expanded })
        w.key(KeyEvent.VK_Y); Thread.sleep(6000); w.shot("lirik"); w.click("Terkait"); Thread.sleep(3000); w.shot("terkait"); w.click("Berikutnya"); Thread.sleep(400)
        w.ui { Now.play(listOf(songs[0].copy(title = "Never Gonna Give You Up", artists = listOf(Link("Rick Astley")))), 0, "Uji") }; w.until(10) { w.ui { Now.playing } }
        w.ui { Now.expanded = true }; Thread.sleep(700); val told = mutableListOf<String>()
        fun state() = w.ui { "tonton=${Now.watching} cari=${Now.lookingForVideo} putar=${Now.playing} posisi=${"%.1f".format(Now.at)} pesan=${Now.notice} masalah=${Now.problem}" }
        repeat(3) { n ->
            told.clear(); w.click("Video")
            val ok = w.until(20) { state().let { t -> if (told.lastOrNull()?.replace(Regex("posisi=\\S+"), "") != t.replace(Regex("posisi=\\S+"), "")) told += t }; w.ui { Now.watching && Now.playing } }
            if (!ok && told.any { "pesan=null" !in it }) println("INFO   video lagu tidak ditemukan YouTube, dan itu dikatakan: ${told.last()}") else w.check("video lagu ${n + 1}", ok, told.joinToString(" | ").take(900)); if (n == 0) { Thread.sleep(1500); w.shot("video") }
            w.ui { Now.watch(false) }; w.check("kembali ke lagu ${n + 1}", w.until(10) { w.ui { !Now.watching && Now.playing } }, state())
        }
        w.key(KeyEvent.VK_ESCAPE); Thread.sleep(600); w.check("mengecil", w.ui { !Now.expanded })
    }
    w.step("lirik mengambang") { w.key(KeyEvent.VK_P); Thread.sleep(2000); w.shot("mengambang"); w.check("jendela lirik", w.ui { Stage.floating } && java.awt.Window.getWindows().count { it.isShowing && it is java.awt.Frame } >= 2); w.key(KeyEvent.VK_P); Thread.sleep(500) }
    fun other(f: () -> Unit) { val p = ProcessBuilder("notepad.exe").start(); try { Thread.sleep(2500); f() } finally { p.destroyForcibly(); runCatching { ProcessBuilder("taskkill", "/F", "/IM", "notepad.exe").start().waitFor() }; Thread.sleep(500) } }
    fun small() = java.awt.Window.getWindows().filterIsInstance<androidx.compose.ui.awt.ComposeWindow>().filter { it.isShowing }.minByOrNull { it.width * it.height }!!
    fun hover() { Thread.sleep(400); val s = small(); val p = w.ui { s.locationOnScreen }; for (i in 0..6) w.robot.mouseMove(p.x + s.width / 2 - 12 + i * 2, p.y + s.height / 2 + 30); Thread.sleep(500) }
    fun back() { w.ui { (w.window as androidx.compose.ui.awt.ComposeWindow).rise() }; Thread.sleep(900) }
    w.step("pindah aplikasi") {
        w.check("lagu berjalan sebelum pindah", w.until(10) { w.ui { Now.playing } })
        other { w.check("lirik mengambang saat pindah aplikasi", w.until(4) { w.ui { Stage.floating } }, w.ui { "${lumi.desk.Elsewhere.out}" }); Thread.sleep(700); w.shot("pindah-aplikasi"); hover(); w.click("Putar atau jeda", w = small()); w.check("dijeda dari jendela kecil", w.until(3) { w.ui { !Now.busy } }); w.check("tetap di aplikasi lain", w.ui { lumi.desk.Elsewhere.out && Stage.floating }); w.click("Putar atau jeda", w = small()) }
        back(); w.check("hilang saat kembali", w.until(4) { w.ui { !Stage.floating && Now.playing } })
        w.click("Kecilkan"); w.check("muncul saat diminimalkan", w.until(4) { w.ui { Stage.floating } }); hover(); w.click("Buka LumiMusic", w = small()); w.check("jendela besar kembali", w.until(4) { w.ui { !Stage.floating } }); Thread.sleep(900)
    }
    w.step("pengaturan bawaan") {
        val new = Settings(); w.check("bawaan LumiMusic", new.wifi == Quality.High && !new.equalizer && !new.even && new.fade == 0 && new.radio && new.radioList && new.floating && new.closeWithPip && !new.afterClose && new.keepHistory && new.region == "ID" && w.ui { !Store.settings.even && Store.settings.floating && !Store.settings.afterClose }, "$new")
        val old = w.ui { Store.settingsOf("{\"ran\":\"1.0.5\"}") }; w.check("pilihan lama tidak berubah", old.even && old.afterClose && !old.radioList && !old.floating, "$old")
        w.ui { App.places.clear(); App.go(Place.Setup) }; Thread.sleep(900); w.at(0.5, 0.5)
        fun reach(t: String) { for (i in 1..14) { if (w.find(t)?.let { it.boundsInWindow.bottom < w.window.height - 170 } == true) break; w.wheel(4) } }
        reach("Tetap memutar saat jendela ditutup"); w.shot("pasangan-saklar"); w.click("Tetap memutar saat jendela ditutup"); w.check("yang lain ikut mati", w.until(3) { w.ui { Store.settings.afterClose && !Store.settings.closeWithPip } })
        reach("Atur ke default"); w.click("Atur ke default"); Thread.sleep(500); w.shot("atur-default"); w.check("perubahan disebut", w.find("Aktif  →  Mati") != null); w.click("Atur ke default"); w.check("kembali ke bawaan", w.until(3) { w.ui { !Store.settings.afterClose && Store.settings.closeWithPip && Store.settings.radioList } }); w.check("musik tidak terganggu", w.ui { Now.playing })
        w.ui { Store.set { it.copy(radio = false, radioList = false) }; App.open(0) }; Thread.sleep(500)
    }
    w.step("equalizer") { w.ui { App.go(Place.Tone) }; Thread.sleep(700); w.click("Rock"); Thread.sleep(700); w.shot("equalizer"); w.check("saringan suara terpasang", w.ui { "equalizer" in Now.exo.hears("af").orEmpty() }, w.ui { Now.exo.hears("af").orEmpty().take(200) }); w.check("tetap berjalan", w.ui { Now.playing }) }
    w.step("tempo") { w.ui { Now.go(1.5f, 1.2f) }; Thread.sleep(500); w.check("tempo dan nada", w.ui { Now.exo.hears("speed")!!.startsWith("1.5") && Now.exo.hears("pitch")!!.startsWith("1.2") }, w.ui { "${Now.exo.hears("speed")} ${Now.exo.hears("pitch")}" }); w.ui { Now.go(1f, 1f) } }
    w.step("cari") { w.key(KeyEvent.VK_CONTROL, KeyEvent.VK_F); w.type("bunga"); Thread.sleep(2500); w.shot("saran"); w.key(KeyEvent.VK_ENTER); w.check("halaman hasil", w.until(5) { w.ui { App.places.lastOrNull() is Place.Find } }); Thread.sleep(6000); w.shot("hasil"); w.check("musik tidak terganggu", w.ui { Now.playing }) }
    w.step("jelajah") { w.click("Jelajah", first = true); Thread.sleep(6000); w.shot("jelajah") }
    w.step("artis dan album") {
        w.ui { App.go(Place.Who("UCRI-Ds5eY70A4oeHggAFBbg", "")) }; Thread.sleep(6000); w.shot("artis")
        w.ui { App.go(Place.Pages("FEmusic_charts", null, "Tangga lagu")) }; Thread.sleep(6000); w.shot("tangga-lagu")
    }
    w.step("unduhan") {
        w.ui { Downloads.add(listOf(songs[2])) }; w.check("terunduh", w.until(30) { w.ui { Downloads.find(songs[2].id)?.done == true } }, w.ui { "${Downloads.find(songs[2].id)?.problem}" })
        w.check("salinan Ogg ada", w.until(20) { w.ui { Downloads.find(songs[2].id)?.copy?.let { it != Copies.FAILED && File(it).length() > 400_000 } == true } }, w.ui { "${Downloads.find(songs[2].id)?.copy}" })
        val f = File(w.ui { Downloads.find(songs[2].id)!!.copy!! }); w.check("tulisan di dalam Ogg", String(f.readBytes().copyOf(4000), Charsets.ISO_8859_1).let { "OpusHead" in it && "TITLE=Lagu tiga" in it && "ARTIST=Artis C" in it })
        w.click("Unduhan", first = true); Thread.sleep(900); w.shot("unduhan")
    }
    w.step("file sendiri") { w.click("File", first = true); w.check("file ketemu", w.until(10) { w.ui { Files.songs?.any { it.title == "Rekaman sendiri" } == true } }, w.ui { "${Files.songs?.map { it.title }}" }); w.click("Rekaman sendiri"); w.check("file diputar", w.until(8) { w.ui { Now.song?.local == true && Now.playing } }, w.ui { "${Now.problem}" }); w.shot("file") }
    w.step("menu lagu") { w.ui { Store.toggleLike(songs[0]) }; w.click("Disukai", first = true); Thread.sleep(700); w.click("Lagu satu", right = true, first = true); w.shot("klik-kanan"); w.check("menu klik kanan", w.find("Tambahkan ke antrean") != null); w.key(KeyEvent.VK_ESCAPE) }
    w.step("pengaturan") {
        w.click("Koleksi", first = true); Thread.sleep(600); w.shot("koleksi"); w.ui { App.places.clear(); App.go(Place.Setup) }; Thread.sleep(600); w.shot("pengaturan")
        w.click("Tema"); w.click("Permukaan (terang)"); w.check("tema terang", w.until(3) { w.ui { Store.settings.look == Look.Light } }); w.shot("terang"); w.click("Beranda", first = true); Thread.sleep(1200); w.shot("beranda-terang"); w.key(KeyEvent.VK_N); Thread.sleep(1200); w.shot("pemutar-terang"); w.key(KeyEvent.VK_N)
        w.ui { Store.set { it.copy(look = Look.Dark, mode = Mode.Performance) } }; Thread.sleep(400); w.shot("performa"); w.ui { Store.set { it.copy(mode = Mode.Balance) } }
    }
    w.step("pemutar resmi") {
        YouTube.instead = { throw org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException("uji") }; Official.instead = File(tools.parentFile.parentFile, "LumiTube/tools/pemutar-uji.js").readText(); Sources.forget(); songs.forEach { YouTube.forget(it.id) }
        val own = listOf(Song("aqz-KE-bpKQ", "Lagu empat", listOf(Link("Artis D"))), Song("jNQXAC9IVRw", "Lagu lima", listOf(Link("Artis E"))), Song("TERTUTUP123", "Lagu enam", listOf(Link("Artis F")), video = true))
        w.ui { Now.play(own, 0, "Uji") }; w.check("ditolak, lalu pemutar resmi", w.until(40) { w.ui { Now.official != null && Now.playing && Now.at > 1 } }, w.ui { "${Now.problem} ${Now.at} ${Now.official?.ready}" }); w.ui { Now.expanded = false }; Thread.sleep(1200); w.shot("resmi-kecil"); w.check("tetap diputar sambil menjelajah", w.ui { Now.playing })
        w.ui { Now.expanded = true }; Thread.sleep(1500); w.shot("resmi-besar"); w.check("tetap diputar di pemutar besar", w.ui { Now.playing })
        w.ui { Now.toggle() }; w.check("dijeda", w.until(4) { w.ui { !Now.playing && !Now.going } }); w.ui { Now.toggle() }; w.check("dilanjutkan", w.until(4) { w.ui { Now.playing } })
        w.ui { Now.seek(38.0) }; w.check("lagu berikutnya sesudah habis", w.until(14) { w.ui { Now.song?.id == own[1].id && Now.playing } }, w.ui { "${Now.song?.title} ${Now.at}" })
        w.ui { Now.forward() }; w.check("sebabnya disebut", w.until(14) { w.ui { Now.problem != null } } && w.wait("Buka di YouTube", 4), w.ui { Now.problem.orEmpty() }); w.shot("resmi-tertutup")
        w.ui { Now.expanded = false; Official.instead = null; Official.trust() }; YouTube.instead = was; songs.forEach { YouTube.forget(it.id) }; w.ui { Now.play(songs, 0, "Uji") }; w.check("pemutar LumiMusic lagi", w.until(15) { w.ui { Now.official == null && Now.playing } }); w.ui { Now.exo.pause() }
    }
    w.step("offline") { File(data, "offline").writeText("x"); w.check("tahu sedang offline", w.until(20) { w.ui { !Store.online } }); w.ui { Now.play(listOf(songs[2]), 0, "Uji") }; w.check("unduhan diputar saat offline", w.until(10) { w.ui { Now.playing } }); Thread.sleep(1300); w.shot("offline"); File(data, "offline").delete(); w.check("online lagi", w.until(15) { w.ui { Store.online } }) }
    w.step("sempit") { w.ui { w.window.setSize(790, 640); w.window.setLocation(10, 10) }; Thread.sleep(1200); w.shot("sempit"); w.key(KeyEvent.VK_N); Thread.sleep(1200); w.shot("sempit-pemutar"); w.key(KeyEvent.VK_N) }
    w.step("disk") { Thread.sleep(1200); w.check("pustaka ditulis", File(data, "data/library.json").readText().contains(songs[0].id)) }
    // for real, where YouTube answers this computer; it often doesn't answer a test server, so this only tells
    w.step("YouTube sungguhan") {
        YouTube.instead = null; Sources.forget(); songs.forEach { YouTube.forget(it.id) }
        w.ui { Now.close(); Now.play(listOf(songs[1]), 0, "Uji") }; val ok = w.until(45) { w.ui { Now.playing && Now.at > 3 } }
        println("INFO   streaming YouTube: " + (if (ok) "berjalan" else "tidak dijawab") + "  (${w.ui { "${Now.at} dari ${Now.length} ${Now.problem}" }})")
        if (ok) { w.ui { Now.seek(150.0) }; println("INFO   lompat jauh: " + w.until(20) { w.ui { Now.playing && Now.at > 153 } }) }
        w.shot("youtube")
    }
    println("catatan:\n" + File(data, "catatan.txt").takeIf { it.exists() }?.readText().orEmpty().takeLast(5000))
    w.done()
}
