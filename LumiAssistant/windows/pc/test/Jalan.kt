package lumi.assistant.pc

import kotlinx.coroutines.runBlocking
import lumi.assistant.inti.*
import lumi.assistant.ui.App
import lumi.assistant.ui.Place
import lumi.desk.rise
import lumi.uji.Walk
import java.awt.event.KeyEvent
import java.io.File
import kotlin.concurrent.thread

private const val AI = "http://127.0.0.1:8077/ai/v1"
fun main(args: Array<String>) {
    val data = File(System.getProperty("lumi.data")); data.wipe(); val w = Walk(File(args[0]))
    val m = listOf(Model("lumi-besar", "Lumi Besar", listOf("low", "medium", "high"), true, true), Model("lumi-kecil", "Lumi Kecil"))
    val team = listOf(Member("k", "Ketua", "", "a", "lumi-besar", "high", "Utamakan rapi.", true), Member("p", "Penulis", "menulis catatan", "b", "lumi-kecil"), Member("q", "Pemeriksa", "memeriksa hasil", "c", "lumi-besar", "low"))
    // the commands first: they need no window
    w.step("PowerShell") { runBlocking {
        val d = File(data, "kerja").apply { mkdirs() }; suspend fun run(c: String, s: Int = 60) = Desk.shell.run(c, d, s)
        run("Write-Output \"dia bilang \"\"halo\"\" é → ok\"; Get-Location").let { w.check("kutip dan huruf khusus utuh", it.code == 0 && "dia bilang \"halo\" é → ok" in it.out && "kerja" in it.out, "${it.code} ${it.out.take(200)}") }
        run("cmd /c exit 3").let { w.check("kode keluar sampai", it.code == 3, "${it.code} ${it.out}") }; run("git --version; python --version").let { w.check("program lain jalan", it.code == 0 && "git version" in it.out, it.out) }
        run("# ${"x".repeat(60)}\n".repeat(700) + "Write-Output \"panjang é\"; cmd /c exit 4").let { w.check("skrip panjang jalan", it.code == 4 && "panjang é" in it.out, "${it.code} ${it.out.take(300)}") }
        val t = System.currentTimeMillis(); run("ping -n 60 127.0.0.1", 4).let { w.check("batas waktu menghentikan", it.code == null && System.currentTimeMillis() - t < 12_000) }
        w.check("kunci tidak ikut ke perintah", "rahasia-uji" !in run("Get-ChildItem env: | Out-String").out); val x = Desk.lock("isi".toByteArray()); w.check("kunci terkunci akun Windows", String(Desk.unlock(x)) == "isi" && "isi" !in String(x, Charsets.ISO_8859_1))
    } }
    thread { begin(emptyArray()) }
    w.until(40) { w.window.isShowing }; w.ui { (w.window as androidx.compose.ui.awt.ComposeWindow).rise() }; Thread.sleep(700); w.shot("pembuka"); w.at(0.5, 0.02, true)
    w.step("awal") { w.check("halaman pertama", w.wait("Mau ngobrol apa?")); w.shot("awal"); Thread.sleep(2500); w.click("Work"); w.check("halaman Work", w.wait("Mulai proyek pertama")); w.shot("work-kosong") }
    w.step("GitHub") { w.click("Hubungkan GitHub"); Thread.sleep(600); w.shot("github"); w.click("Tempel token"); w.type("uji"); w.click("Simpan dan periksa"); w.check("GitHub terhubung", w.until(15) { w.ui { App.k.key("github") == "uji" && App.k.key("github-nama") == "coba" } }); Thread.sleep(500); w.shot("github-terhubung"); w.key(KeyEvent.VK_ESCAPE) }
    w.ui { listOf(Provider("a", "Penyedia A", "messages", AI, m), Provider("b", "Penyedia B", "responses", AI, m), Provider("c", "Penyedia C", "chat", AI, m)).forEach { App.k.put(it); App.k.key(it.id, "rahasia-uji-${it.id}") }; App.k.keep(Template("t", "Tim catatan", team, "Balas dalam bahasa Indonesia")) }
    w.step("proyek baru") {
        w.click("Proyek baru"); w.wait("Tim AI"); Thread.sleep(500); w.shot("baru"); w.click("Pilih repo"); w.check("daftar repo", w.wait("coba/proyek")); w.shot("repo"); w.click("coba/proyek"); w.click("Di PC ini"); w.click("Pakai template"); w.wait("Tim catatan"); w.click("Tim catatan"); Thread.sleep(500); w.shot("baru-tim"); w.at(0.6, 0.6); w.wheel(12); Thread.sleep(400); w.shot("baru-tim2"); w.wheel(40); Thread.sleep(400); w.shot("baru-bawah")
        w.click("Buat proyek"); w.check("proyek terbuka", w.wait("Apa yang mau dikerjakan?", 20), w.all().take(30).toString()); w.shot("proyek-kosong")
    }
    fun p() = w.ui { App.projects.first { it.place != "tanya" } }
    w.step("bekerja") {
        w.click("Tulis pesan"); w.type("buatkan catatan"); w.key(KeyEvent.VK_ENTER); w.check("pesan terkirim", w.until(15) { p().msgs.any { it.from == "kamu" } }); w.until(20) { p().tasks.any { it.state == "kerja" } }; w.shot("bekerja"); w.click("Papan"); Thread.sleep(300); w.shot("papan"); w.click("Chat")
        w.check("selesai sampai rilis", w.until(90) { p().let { it.state == "selesai" && it.shipped.isNotEmpty() } }, p().let { it.state + it.note + it.msgs.takeLast(2).map { x -> x.text + x.detail.take(200) } }); Thread.sleep(1500); w.shot("selesai"); w.click("Laporan"); Thread.sleep(700); w.shot("laporan"); w.click("Jadikan stabil"); w.check("naik ke stabil", w.until(10) { p().shipped.none { it.trial } }); w.click("Perubahan"); w.check("tidak ada sisa", w.wait("Sudah di GitHub")); w.click("Chat"); Thread.sleep(400)
    }
    w.step("izin") { w.click("Tulis pesan"); w.type("izin dulu"); w.key(KeyEvent.VK_ENTER); w.check("izin ditanya", w.wait("Izinkan sekali", 20)); Thread.sleep(500); w.shot("izin"); w.click("Tolak"); w.check("ditolak dan lanjut", w.until(20) { p().state == "selesai" }, p().state) }
    w.step("perubahan") { val id = p().id; w.ui { (App.k.live(id) as Near).crew.space!!.let { it.put("README.md", "# Proyek coba\n\nBaris satu\nBaris baru\nBaris tiga\n".toByteArray()); it.put("halaman.html", "<h1>Halo</h1>".toByteArray()) } }; w.click("Perubahan"); w.check("perubahan tampil", w.wait("README.md", 10)); Thread.sleep(600); w.shot("perubahan"); w.click("Chat") }
    w.step("edit di Work") { w.click("Edit pesan"); Thread.sleep(600); w.click("Tulis pesan"); w.type("x"); w.key(KeyEvent.VK_ENTER); w.check("pilihan edit di Work", w.wait("Ganti, file proyek tetap", 6)); Thread.sleep(400); w.shot("edit-work"); w.key(KeyEvent.VK_ESCAPE); Thread.sleep(500); w.click("Batal mengedit"); Thread.sleep(400); w.shot("nama-sekali") }
    w.step("kiriman") { val id = p().id; w.ui { (App.k.live(id) as Near).crew.space!!.let { it.put("README.md", it.held(it.base["README.md"]!!)!!); it.file("halaman.html").delete() } }; w.click("Perubahan"); w.check("kiriman tampil", w.wait("Sudah di GitHub", 15)); Thread.sleep(600); w.shot("kiriman"); w.click("Lihat kiriman"); Thread.sleep(1500); w.shot("kiriman-isi"); w.click("Chat"); Thread.sleep(300) }
    w.step("titik balik") { w.click("Menu proyek"); w.wait("Titik balik"); w.shot("menu"); w.click("Titik balik"); Thread.sleep(500); w.shot("titik"); w.key(KeyEvent.VK_ESCAPE); Thread.sleep(400); w.click("Aliran tim"); Thread.sleep(700); w.shot("tim"); w.click("Ganti model Penulis"); w.wait("Pilih model"); Thread.sleep(400); w.shot("tim-model"); w.key(KeyEvent.VK_ESCAPE); Thread.sleep(300); w.key(KeyEvent.VK_ESCAPE) }
    w.step("Claude Code") {
        w.check("Claude Code ditemukan", Desk.claude != null)
        val pr = Project(newId(), "Dengan Claude Code", "sini", "", "", File(data, "folderku").apply { mkdirs(); File(this, "README.md").writeText("halo\r\nbaris\r\n") }.path, team = listOf(Member("cc", "Claude", "", "claudecode", "sonnet", "low", "", true)))
        w.ui { App.k.create(pr).say("Buatkan catatan"); App.places.clear(); App.go(Place.Work(pr.id)) }; w.check("Claude Code asli memakai alat LumiAssistant", w.until(90) { File(data, "folderku/catatan.md").exists() }, w.ui { App.projects.first { it.id == pr.id }.let { it.state + it.note + it.msgs.map { x -> x.text + x.detail.take(200) } } }); Thread.sleep(800); w.shot("claude-code"); w.ui { App.k.live(pr.id)!!.tell("henti") }; w.check("berhenti", w.until(8) { w.ui { App.projects.first { it.id == pr.id }.state in listOf("henti", "selesai", "galat") } })
    }
    w.step("tanya") {
        w.ui { App.open(0) }; w.check("Chat siap ditulisi", w.wait("Mau ngobrol apa?")); w.shot("chat-kosong"); w.click("Tulis pesan"); w.type("/ri"); w.check("menu garis miring", w.wait("/rilis", 6)); w.shot("garis-miring"); w.key(KeyEvent.VK_ENTER); w.check("skill terpilih", w.until(5) { w.ui { App.drafts["baru"] == "/rilis " } }, w.ui { App.drafts["baru"].orEmpty() }); w.ui { App.drafts["baru"] = "" }; Thread.sleep(300)
        w.type("apa itu air"); w.key(KeyEvent.VK_ENTER); fun q() = w.ui { App.projects.first { it.place == "tanya" } }
        w.check("dijawab", w.until(40) { w.ui { App.projects.any { it.place == "tanya" && it.state == "selesai" } } }, w.ui { App.said.orEmpty() }); Thread.sleep(900); w.shot("tanya"); val id = q().id
        val who = q().lead.id; w.ui { val x = App.k.provider("b")!!; App.k.live(id)!!.pick(who, x, x.models[1], "") }; Thread.sleep(500); w.click("Lumi Kecil"); w.wait("Pilih model"); w.shot("pilih-model"); w.key(KeyEvent.VK_ESCAPE); Thread.sleep(400); w.click("Tulis pesan"); w.type("lalu"); w.key(KeyEvent.VK_ENTER)
        w.check("model diganti di tengah chat", w.until(30) { q().let { it.state == "selesai" && it.msgs.last().by == "Lumi Kecil" && it.msgs.filter { m -> m.from != "kamu" }.map { m -> m.by }.distinct().size == 2 } }, q().msgs.map { it.by + it.text.take(60) }.toString()); Thread.sleep(500); w.shot("tanya-ganti")
        val n = q().msgs.size; val was = q().msgs.last().id; w.click("Ulangi jawaban"); w.check("jawaban diulang", w.until(30) { q().let { it.state == "selesai" && it.msgs.size == n && it.msgs.last().id != was } }, q().msgs.size.toString())
        Thread.sleep(500); w.ui { App.drafts[id] = "belum jadi" }; w.click("Edit pesan"); Thread.sleep(600); w.shot("edit"); w.click("Tulis pesan"); w.type("xyz"); w.key(KeyEvent.VK_ENTER); if (w.wait("Ganti pesan ini?", 3)) { w.shot("edit-tanya"); w.click("Ganti") }; w.check("pesan diedit", w.until(30) { q().let { it.state == "selesai" && it.msgs.any { m -> m.from == "kamu" && "xyz" in m.text } } }, q().msgs.map { it.text.take(40) }.toString()); w.check("tulisan yang tertunda kembali", w.ui { App.drafts[id] } == "belum jadi", w.ui { App.drafts[id].orEmpty() }); w.ui { App.drafts[id] = "" }; Thread.sleep(400); w.shot("diedit")
        w.click("Menu chat"); w.wait("Lanjutkan di Work"); w.shot("menu-chat"); w.click("Lanjutkan di Work"); w.check("obrolan dibawa", w.wait("Pilih repo") && w.all().any { "ikut dibawa" in it }); Thread.sleep(400); w.shot("dibawa"); w.key(KeyEvent.VK_ESCAPE)
    }
    w.step("cloud") {
        val pr = Project(newId(), "Di awan", "cloud", "coba/proyek", "main", team = team); w.ui { App.k.create(pr).say("Buatkan catatan"); App.places.clear(); App.tab = 1; App.go(Place.Work(pr.id)) }
        fun c() = w.ui { App.projects.first { it.id == pr.id } }
        Thread.sleep(1500); w.shot("cloud-mulai"); w.check("dikerjakan di cloud", w.until(100) { c().tasks.isNotEmpty() }, c().state + c().note); w.shot("cloud"); w.check("cloud selesai", w.until(100) { c().state == "selesai" }, c().state + c().note + c().msgs.takeLast(2).map { it.text + it.detail.take(200) })
    }
    w.step("menunggu di belakang") {
        fun lama(s: String) = java.net.http.HttpClient.newHttpClient().send(java.net.http.HttpRequest.newBuilder(java.net.URI("http://127.0.0.1:8077/uji")).POST(java.net.http.HttpRequest.BodyPublishers.ofString("{\"lama\": $s}")).build(), java.net.http.HttpResponse.BodyHandlers.ofString())
        fun c() = w.ui { App.projects.first { it.title == "Di awan" } }
        lama("100000"); val its = c().id; w.ui { App.go(Place.Work(its)) }; Thread.sleep(800); w.click("Tulis pesan"); w.type("tunggu lama"); w.key(KeyEvent.VK_ENTER)
        w.check("yang ditunggu disebut", w.until(60) { c().msgs.any { it.live && it.text.startsWith("Menunggu Build") && "0 dari 1" in it.text } }, c().msgs.takeLast(3).map { it.kind + it.text + it.detail }.toString()); Thread.sleep(500); w.shot("menunggu-build"); w.click("Tulis pesan")
        val note = File(data, "kedip.txt"); note.delete(); val front = ProcessBuilder("powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", File("test/kedip.ps1").absolutePath, note.path, "150").inheritIO().start()
        w.until(30) { note.isFile && "siap" in note.readText() }; Thread.sleep(1500); w.robot.mouseMove(200, 434); w.robot.mousePress(java.awt.event.InputEvent.BUTTON1_DOWN_MASK); w.robot.mouseRelease(java.awt.event.InputEvent.BUTTON1_DOWN_MASK); Thread.sleep(800)
        w.check("jendela lain di depan", !w.ui { w.window.isFocused }); w.shot("di-belakang"); val a = System.currentTimeMillis(); Thread.sleep(40_000); w.check("tidak berkedip saat menunggu", "kedip" !in note.readText(), note.readText())
        lama("1.5"); w.check("build selesai", w.until(40) { c().state == "selesai" && c().msgs.any { it.text == "Build GitHub lolos" } }, c().msgs.takeLast(3).map { it.text }.toString()); Thread.sleep(3000); println("   kedip sesudah selesai: " + note.readText().replace("\n", "; ")); w.shot("selesai-di-belakang"); fun sum() = note.readLines().count { it.startsWith("kedip") }
        // what would make it flash, so a silence above means something
        var n = sum(); w.ui { w.window.toFront() }; Thread.sleep(2500); println("   kedip oleh toFront: ${sum() - n}"); n = sum(); javax.swing.SwingUtilities.invokeAndWait { fun low(c: java.awt.Component): java.awt.Component = (c as? java.awt.Container)?.components?.firstOrNull()?.let(::low) ?: c
            low(w.window.contentPane).requestFocus() }; Thread.sleep(2500); println("   kedip oleh requestFocus: ${sum() - n}"); n = sum(); w.ui { App.fresh() }; Thread.sleep(1500); w.ui { App.go(Place.Work(its)) }; Thread.sleep(2500); println("   kedip oleh pindah halaman: ${sum() - n}"); n = sum(); w.ui { Desk.notify("x", "Uji", "Uji pemberitahuan") }; Thread.sleep(6000); println("   kedip oleh pemberitahuan: ${sum() - n}")
        front.destroyForcibly(); w.ui { w.window.rise() }; Thread.sleep(600)
    }
    w.step("coretan") {
        val i = java.awt.image.BufferedImage(900, 500, 1).also { val g = it.createGraphics(); g.color = java.awt.Color(0x1F7BFF); g.fillRect(0, 0, 900, 500); g.color = java.awt.Color.WHITE; g.fillRect(100, 100, 300, 60) }; val b = java.io.ByteArrayOutputStream().also { javax.imageio.ImageIO.write(i, "png", it) }.toByteArray()
        val id = App.projects.last { it.place == "sini" }.id; w.ui { App.places.clear(); App.go(Place.Work(id)); java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(object : java.awt.datatransfer.Transferable { override fun getTransferDataFlavors() = arrayOf(java.awt.datatransfer.DataFlavor.imageFlavor); override fun isDataFlavorSupported(f: java.awt.datatransfer.DataFlavor) = f == java.awt.datatransfer.DataFlavor.imageFlavor; override fun getTransferData(f: java.awt.datatransfer.DataFlavor) = i }, null) }
        w.click("Tulis pesan"); w.key(KeyEvent.VK_CONTROL, KeyEvent.VK_V); w.check("gambar ditempel", w.wait("Coret tempelan.png")); w.click("Coret tempelan.png"); w.wait("Pena"); Thread.sleep(600); w.at(0.4, 0.4, true); w.at(0.6, 0.5, true); Thread.sleep(300); w.shot("coretan"); w.click("Pakai"); w.check("coretan dipakai", w.wait("Coret tempelan-coretan.png", 8)); w.shot("lampiran"); w.click("Buang tempelan-coretan.png"); w.check("ukuran dan nomor", lumi.assistant.ui.marked(b, listOf(lumi.assistant.ui.Dab(listOf(androidx.compose.ui.geometry.Offset(0.5f, 0.5f)), 1))).size > 500)
    }
    w.step("halaman") { w.ui { App.open(1) }; Thread.sleep(700); w.shot("proyek"); w.click("Plugin"); w.wait("Pasang dari tautan"); w.shot("plugin"); w.click("Lihat daftar skill"); Thread.sleep(400); w.at(0.6, 0.6); w.wheel(40); Thread.sleep(400); w.shot("plugin-skill"); w.click("Pengaturan"); w.wait("Akun"); w.shot("atur"); w.at(0.6, 0.6); w.wheel(60); Thread.sleep(400); w.shot("atur-bawah"); w.click("Atur ke default"); Thread.sleep(500); w.shot("default"); w.key(KeyEvent.VK_ESCAPE)
        w.ui { App.k.set { it.copy(look = Look.Light) }; App.fresh() }; Thread.sleep(800); w.shot("terang-chat"); w.ui { App.open(1) }; Thread.sleep(800); w.shot("terang"); val id = p().id; w.ui { App.go(Place.Work(id)) }; Thread.sleep(1200); w.shot("terang-proyek"); w.ui { App.k.set { it.copy(mode = Mode.Performance, look = Look.Dark) } }; Thread.sleep(500); w.shot("performa") }
    w.step("perangkat") {
        val d = File(data, "../perangkat").canonicalFile.apply { mkdirs() }; File(d, "catatan-hp.txt").writeText("beli beras"); listOf("lima.rar", "empat.rar").forEach { File("../../tools/contoh/$it").canonicalFile.copyTo(File(d, it), true) }; val was = d.walk().map { it.path + it.lastModified() }.toList()
        w.ui { App.open(3); App.go(Place.Folders) }; w.check("halaman folder", w.wait("Tambah folder")); w.shot("folder-kosong"); w.ui { App.fresh() }; w.wait("Mau ngobrol apa?"); w.ui { App.drafts["baru"] = "lihat ${d.path} ya, TANYA" }; w.click("Tulis pesan"); Thread.sleep(300); w.key(KeyEvent.VK_ENTER); w.check("izin folder ditawarkan", w.wait("Izinkan dan kirim", 6)); Thread.sleep(400); w.shot("izin-folder"); w.click("Izinkan dan kirim"); w.check("folder diizinkan", w.until(5) { App.settings.folders == listOf(d.path) }, App.settings.folders.toString()); w.until(15) { w.ui { App.projects.any { it.place == "tanya" && it.state == "selesai" && "TANYA" in it.msgs[0].text } } }; w.ui { App.open(3); App.go(Place.Folders) }; Thread.sleep(500); w.shot("folder"); w.ui { App.fresh(); App.drafts["baru"] = "" }; w.wait("Mau ngobrol apa?"); w.click("Tulis pesan"); w.type("baca PERANGKAT"); w.key(KeyEvent.VK_ENTER)
        fun q() = w.ui { App.projects.first { it.place == "tanya" } }
        w.check("folder dan RAR di PC terbaca", w.until(60) { q().let { it.state == "selesai" && "Selesai membaca" in it.msgs.last().text } }, q().msgs.map { it.text.take(80) + it.detail.take(300) }.toString()); Thread.sleep(600); w.shot("perangkat"); w.check("folder PC tidak berubah", d.walk().map { it.path + it.lastModified() }.toList() == was)
        w.check("isi RAR benar", q().msgs.any { it.to == "baca_arsip" && it.kind == "alat" && it.detail.length > 20 } && q().msgs.any { it.to == "baca_perangkat" && "test1" in it.detail }, q().msgs.map { it.kind + it.detail.take(200) }.toString()); w.check("RAR terkunci ditolak", runCatching { lumi.assistant.inti.Pack.open(File("../../tools/contoh/terkunci.rar"), File(data, "x.zip"), Desk.unpack).close() }.exceptionOrNull() is lumi.assistant.inti.Trouble)
        w.ui { App.drafts["baru"] = "belum dikirim"; App.fresh() }; Thread.sleep(700); w.check("kolom pesan kosong saat dibuka", w.ui { App.drafts["baru"] } == null); w.ui { App.go(Place.Chats) }; w.wait("Pilih beberapa"); w.click("Pilih beberapa"); w.click("Pilih semua"); w.click("Hapus"); Thread.sleep(600); w.shot("hapus-semua"); w.ui { App.k.remove(*App.projects.filter { it.place == "tanya" }.map { it.id }.toTypedArray()) }; w.key(KeyEvent.VK_ESCAPE); Thread.sleep(3500); w.check("semua chat terhapus", w.ui { App.projects.none { it.place == "tanya" } } && w.wait("Belum ada chat")); w.shot("riwayat-kosong")
    }
    w.step("sempit") { w.ui { w.window.setSize(760, 640) }; Thread.sleep(900); w.shot("sempit"); w.ui { App.open(1) }; Thread.sleep(600); w.shot("sempit-daftar"); w.ui { App.open(0) }; Thread.sleep(500); w.shot("sempit-chat") }
    println("GALAT DI CATATAN: " + File(data, "catatan.txt").readText().lines().filter { "galat" in it }.take(5)); w.done()
}
