package lumi.assistant.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import lumi.assistant.inti.*
import lumi.assistant.inti.Look

@Composable
fun SetupPage() {
    val s = App.settings; App.turn; var look by remember { mutableStateOf(false) }; var own by remember { mutableStateOf(false) }; val pushed = App.places.isNotEmpty()
    Column(Modifier.fillMaxSize()) {
        Header("Pengaturan", if (pushed) App::back else null)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp).wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 760.dp).padding(bottom = 30.dp)) {
            Group("Akun") {
                Ask("GitHub", if (App.k.key("github") != null) "Terhubung" + (App.k.key("github-nama")?.let { " sebagai $it" } ?: "") else "Belum terhubung", Icons.Rounded.Code) { App.go(Place.Keys("github")) }
                App.providers.filter { it.kind in Kinds.subscriptions }.forEach { p -> Ask(p.name, if (p.kind == "chatgpt") (if (App.k.ready(p)) "Masuk" + (App.k.chatGptName?.ifEmpty { null }?.let { " sebagai $it" } ?: "") else "Belum masuk") else if (isDesk) "Lewat Claude Code di komputer ini, atau di cloud" else "Hanya di proyek Cloud. Ketuk untuk caranya", Icons.Rounded.CardMembership) { App.go(Place.Keys(p.id)) } }
            }
            Group("API key") {
                val l = App.providers.filter { it.kind !in Kinds.subscriptions }; l.sortedByDescending { App.k.ready(it) }.forEach { p -> Ask(p.name, if (App.k.ready(p)) "Siap, ${p.models.size} model" else "Belum diisi", if (App.k.ready(p)) Icons.Rounded.CheckCircle else Icons.Rounded.Key) { App.go(Place.Keys(p.id)) } }
                Line(Icons.Rounded.Add, "Penyedia lain", "Layanan apa pun yang memakai format OpenAI atau Anthropic") { own = true }
            }
            Group("Pencarian web") { listOf("tavily" to "Tavily", "brave" to "Brave Search").forEach { (k, n) -> Ask(n, if (App.k.key("cari-$k") != null) "Siap" else "Opsional, membuat pencarian lebih pasti", Icons.Rounded.Search) { App.go(Place.Keys("cari-$k")) } }; Text("Tanpa kunci pun AI bisa mencari: lewat pencarian bawaan modelnya, atau mesin pencari umum yang kadang menolak.", Modifier.padding(14.dp), water.soft, style = Type.small) }
            Group("Perangkat") { Ask("Folder yang boleh dibaca AI", if (s.folders.isEmpty()) "Tidak ada" else s.folders.joinToString(transform = ::folderName), Icons.Rounded.FolderOpen) { App.go(Place.Folders) } }
            Group("Tampilan") {
                Column(Modifier.padding(14.dp)) { Segments(listOf("Performa", "Seimbang"), if (App.fast) 0 else 1) { i -> App.k.set { it.copy(mode = if (i == 0) Mode.Performance else Mode.Balance) } }; Text("Performa: tanpa animasi air. Seimbang: aliran tim dan ombaknya bergerak.", Modifier.padding(top = 8.dp), water.soft, style = Type.small) }
                Ask("Tema", lookName(s.look)) { look = true }
            }
            Group("Work") {
                Column(Modifier.padding(14.dp), Arrangement.spacedBy(8.dp)) { Text("Kalau jatah satu AI habis", color = water.text, style = Type.body); Segments(listOf("Tunggu kembali", "Alihkan ke AI lain"), if (s.whenDry == "alih") 1 else 0, Modifier.fillMaxWidth(), true) { i -> App.k.set { it.copy(whenDry = if (i == 1) "alih" else "tunggu") } }; Text("Bawaan untuk proyek baru. Di tiap proyek bisa diganti kapan saja.", color = water.soft, style = Type.small) }
                Toggle("Notifikasi", "Saat selesai, dirilis, butuh izin, atau berhenti" + if (isDesk) "" else ". Untuk proyek cloud bisa terlambat beberapa menit kalau aplikasi tertutup", s.notify) { v -> App.k.set { it.copy(notify = v) } }
                Toggle(if (isDesk) "Komputer tidak tidur saat bekerja" else "HP tidak tidur saat bekerja", "Hanya selama ada proyek yang dikerjakan di perangkat ini. Layar tetap boleh mati", s.awake) { v -> App.k.set { it.copy(awake = v) } }
            }
            Group("Pembaruan") { UpdateRow(); Toggle("Cek otomatis saat dibuka", "Rilis baru di GitHub ditanyakan dulu sebelum diunduh", s.updateOnStart) { v -> App.k.set { it.copy(updateOnStart = v) } } }
            Group("Pengaturan bawaan") { Reset() }
            Group("Tentang") { Column(Modifier.padding(14.dp)) { Text("LumiAssistant $VERSION", color = water.text, style = Type.body); Text("Kunci disimpan terenkripsi di perangkat ini. Isi proyek hanya dikirim ke AI yang Anda pilih dan ke GitHub Anda.", Modifier.padding(top = 4.dp), water.soft, style = Type.small) }; Ask("Kode sumber", "github.com/vickvam/LumiSuite") { openLink("https://github.com/${Updater.REPO}") } }
        }
    }
    if (look) Sheet({ look = false }, "Tema") { listOf(Look.Dark, Look.Light, Look.System).forEach { l -> Line(null, lookName(l), on = s.look == l) { App.k.set { it.copy(look = l) }; look = false } } }
    if (own) OwnSheet { own = false }
}
private fun lookName(l: Look) = when (l) { Look.Dark -> "Laut dalam (gelap)"; Look.Light -> "Permukaan (terang)"; else -> if (isDesk) "Ikuti Windows" else "Ikuti HP" }

@Composable
private fun Reset() {
    var asking by remember { mutableStateOf(false) }; Ask("Atur ke default", "Kembalikan semua pengaturan seperti saat aplikasi baru dipasang") { asking = true }; if (!asking) return
    fun told(s: Settings) = listOf("Mode" to if ((s.mode ?: if (App.weak) Mode.Performance else Mode.Balance) == Mode.Performance) "Performa" else "Seimbang", "Tema" to lookName(s.look), "Kalau jatah habis" to if (s.whenDry == "alih") "Alihkan ke AI lain" else "Tunggu kembali", "Notifikasi" to onOff(s.notify), "Tidak tidur saat bekerja" to onOff(s.awake), "Cek pembaruan otomatis" to onOff(s.updateOnStart), "Folder yang boleh dibaca AI" to s.folders.joinToString(transform = ::folderName).ifEmpty { "Tidak ada" })
    val other = told(App.settings).zip(told(Settings())).filter { (a, b) -> a.second != b.second }
    AlertDialog({ asking = false }, title = { Text(if (other.isEmpty()) "Sudah sesuai default" else "Atur ke default?") }, text = { Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) { if (other.isEmpty()) Text("Semua pengaturan sama seperti saat aplikasi baru dipasang.", color = water.text, style = Type.body) else { Text("Yang akan berubah:", color = water.text, style = Type.body); other.forEach { (a, b) -> Column(Modifier.padding(top = 10.dp)) { Text(a.first, color = water.text, style = Type.action); Text("${a.second}  →  ${b.second}", color = water.accent, style = Type.small) } }; Text("Akun, kunci, proyek, template, dan plugin tidak berubah.", Modifier.padding(top = 14.dp), water.soft, style = Type.small) } } },
        confirmButton = { TextButton({ asking = false; if (other.isNotEmpty()) App.k.set { Settings() } }) { Text(if (other.isEmpty()) "Tutup" else "Atur ke default") } }, dismissButton = { if (other.isNotEmpty()) TextButton({ asking = false }) { Text("Batal") } }, containerColor = water.panel)
}
private fun onOff(on: Boolean) = if (on) "Aktif" else "Mati"

@Composable
private fun OwnSheet(close: () -> Unit) = Sheet(close, "Penyedia lain") { Column(Modifier.padding(horizontal = 18.dp), Arrangement.spacedBy(10.dp)) {
    var n by remember { mutableStateOf("") }; var u by remember { mutableStateOf("") }; var k by remember { mutableIntStateOf(0) }; val kinds = listOf("chat", "responses", "messages")
    Field(n, { n = it.take(40) }, "Nama, misalnya Server kantor", Modifier.fillMaxWidth()); Field(u, { u = it.trim() }, "Alamat, misalnya https://contoh.id/v1", Modifier.fillMaxWidth()); Segments(listOf("OpenAI Chat", "Responses", "Anthropic"), k, Modifier.fillMaxWidth(), true) { k = it }
    Text("Untuk Ollama atau LM Studio di komputer ini: http://localhost:11434/v1 atau http://localhost:1234/v1. Kuncinya boleh kosong.", color = water.soft, style = Type.small)
    Pill("Lanjut", strong = true, on = n.isNotBlank() && Regex("https?://.+").matches(u), modifier = Modifier.align(Alignment.End)) { val id = "p" + newId(6); App.k.put(Provider(id, n.trim(), kinds[k], u.trimEnd('/'))); close(); App.go(Place.Keys(id)) }
    Spacer(Modifier.height(4.dp))
} }

/** One account or key: how to get it, whether it works, and which models it brings */
@Composable
fun KeysPage(id: String) {
    App.turn; val p = App.providers.firstOrNull { it.id == id }; var text by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; var why by remember { mutableStateOf<String?>(null) }; var sure by remember { mutableStateOf(false) }
    val name = p?.name ?: when (id) { "github" -> "GitHub"; "cari-tavily" -> "Tavily"; else -> "Brave Search" }; val has = if (p != null) App.k.ready(p) else App.k.key(id) != null
    fun run(f: suspend () -> Unit) { busy = true; why = null; App.act { try { f() } catch (e: Trouble) { why = e.say } finally { busy = false } } }
    Column(Modifier.fillMaxSize().then(if (isDesk) Modifier else Modifier.imePadding())) {
        Header(name, App::back)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp).wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 760.dp).padding(bottom = 30.dp), Arrangement.spacedBy(12.dp)) {
            Panel(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
                when {
                    id == "github" -> { Markdown(if (has) "Terhubung sebagai **${App.k.key("github-nama") ?: "akun Anda"}**. Token tersimpan terenkripsi di perangkat ini. Untuk proyek Cloud, token ini juga dipasang terkunci di Secrets repo proyek itu." else "1. Tekan **Buat token**. Halaman GitHub terbuka dengan izin yang sudah dipilih: `repo` dan `workflow`\n2. Pilih masa berlaku, lalu tekan **Generate token**\n3. Salin tokennya dan tempel di bawah")
                        if (!has) Pill("Buat token", Icons.Rounded.OpenInNew) { openLink("https://github.com/settings/tokens/new?scopes=repo,workflow&description=LumiAssistant") } }
                    p?.kind == "claudecode" -> { Markdown(if (isDesk) "Langganan Claude dipakai lewat **Claude Code** resmi yang Anda pasang dan masuki sendiri. LumiAssistant menjalankannya tanpa melihat akun Anda.\n\n1. Pasang Claude Code dari tombol di bawah\n2. Buka terminal, ketik `claude`, lalu masuk dengan akun Claude Anda\n3. Tekan **Periksa**\n\nUntuk proyek Cloud ada langkah tersendiri, yang muncul saat membuat proyek." else "**Anda tidak masuk akun Claude di aplikasi ini.** Langganan Claude hanya boleh dipakai lewat Claude Code, program resmi Anthropic, dan program itu tidak berjalan di HP. Jadi ia dijalankan di mesin GitHub, yaitu proyek **Cloud**.\n\n1. Di laptop, buka terminal dan jalankan `claude setup-token`. Sebuah token muncul\n2. Di sini, buat proyek **Cloud** dan pilih model **Claude (langganan)**\n3. Ikuti panduan yang muncul untuk menempel token itu di GitHub. Cukup sekali untuk tiap repo\n\n**Tidak mau repot?** Untuk Chat dan proyek di HP ini, pakai **Claude API** atau API key penyedia lain. Ditagih terpisah dari langganan.")
                        if (isDesk) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill("Pasang Claude Code", Icons.Rounded.OpenInNew) { openLink("https://claude.com/product/claude-code") }; Pill(if (busy) "Memeriksa…" else "Periksa", Icons.Rounded.Check, true, on = !busy) { run { val a = askOnce(p!!, p.models[1]); why = null; App.say("Berhasil. Claude menjawab: ${a.take(60)}") } } } }
                    p?.kind == "chatgpt" -> { Markdown(if (has) "Masuk sebagai **${App.k.chatGptName?.ifEmpty { null } ?: "akun ChatGPT Anda"}**. Pemakaiannya mengurangi jatah ChatGPT Anda dan bisa dilihat atau dibatasi di pengaturan ChatGPT." else "Memakai jatah paket ChatGPT Anda lewat halaman masuk resmi OpenAI. Cara ini baru dibuka OpenAI untuk aplikasi open source, jadi untuk sebagian akun bisa ditolak." + if (isDesk) "" else " Di HP belum dijamin OpenAI; kalau gagal, pakai API key OpenAI.")
                        if (!has) Pill(if (busy) "Menunggu halaman masuk…" else "Continue with ChatGPT", Icons.Rounded.Login, true, on = !busy) { run { App.k.enterChatGpt(); back(); App.say("ChatGPT terhubung") } } }
                    else -> { Text(when (id) { "cari-tavily", "cari-brave" -> "Kunci untuk mencari di web. Keduanya punya jatah gratis; periksa ketentuannya di situsnya."; else -> if (App.k.key(id) != null) "Kunci tersimpan terenkripsi di perangkat ini." else if (p?.url?.startsWith("http://") == true) "Kunci boleh dikosongkan. Tekan Ambil daftar model." else "Tempel API key ${p?.name}. Pemakaiannya ditagih penyedianya, terpisah dari langganan." }, color = water.text, style = Type.body)
                        (p?.keyPage ?: if (id == "cari-tavily") "https://app.tavily.com" else if (id == "cari-brave") "https://api-dashboard.search.brave.com" else "").ifEmpty { null }?.let { u -> if (!has) Pill("Buat kunci", Icons.Rounded.OpenInNew) { openLink(u) } }
                        if (p != null) Text(p.url, color = water.soft, style = Type.small) }
                }
                if (p?.kind !in Kinds.subscriptions) { Field(text, { text = it.trim() }, if (has && App.k.key(id) != null) "Ganti dengan yang baru" else if (id == "github") "Tempel token" else "Tempel kunci", Modifier.fillMaxWidth(), secret = true)
                    Pill(if (busy) "Memeriksa…" else "Simpan dan periksa", Icons.Rounded.Check, true, on = !busy && text.isNotEmpty()) { run { if (id == "github") { val me = withContext(Dispatchers.IO) { Hub(App.k.net, text).me() }; if (me.scopes != null && (me.scopes!!.none { it == "repo" } || "workflow" !in me.scopes!!)) throw Trouble("Token ini belum punya izin repo dan workflow. Buat lagi lewat tombol di atas"); App.k.key("github", text); App.k.key("github-nama", me.login) }
                        else if (p != null) { val old = App.k.key(p.id); App.k.key(p.id, text); try { App.k.refresh(p) } catch (e: Trouble) { if (e.code == 401 || e.code == 403) { App.k.key(p.id, old); throw e }; App.say("Kunci disimpan. ${e.say}") } } else App.k.key(id, text)
                        text = ""; App.say("$name terhubung") } } }
                why?.let { Text(it, color = alarm, style = Type.body) }
                if (App.k.key(id) != null || p?.kind == "chatgpt" && has) Pill(if (id == "github" || p?.kind == "chatgpt") "Putuskan" else "Hapus kunci", Icons.Rounded.LinkOff) { sure = true }
                if (p != null && Kinds.known.none { it.id == p.id }) Pill("Hapus penyedia ini", Icons.Rounded.Delete) { App.back(); App.k.drop(p) }
            } }
            if (p != null && p.kind != "claudecode" && has) Models(p)
        }
    }
    if (sure) Sure("Putuskan $name?", "Kuncinya dihapus dari perangkat ini. Proyek yang memakainya berhenti sampai dihubungkan lagi. Kunci di situs penyedianya tidak ikut terhapus.", "Putuskan", { sure = false }) { App.k.key(if (p?.kind == "chatgpt") "chatgpt" else id, null); if (id == "github") App.k.key("github-nama", null) }
}
private fun back() { if (App.places.lastOrNull() is Place.Keys) App.back() }
private suspend fun askOnce(p: Provider, m: Model): String { val t = Counter({ emptyList() }) { _, _ -> Triple("", emptyList(), true) }; try { return App.k.ground.claude!!.run(m.id, "", "Jawab satu kata.", "Balas: siap", emptyList(), t, null) {}.text } finally { t.close() } }

@Composable
private fun Models(p: Provider) {
    var one by remember { mutableStateOf<Model?>(null) }; var find by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    Group("Model") {
        Row(Modifier.padding(12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Field(find, { find = it }, "Cari dari ${p.models.size} model", Modifier.weight(1f), icon = Icons.Rounded.Search); Pill(if (busy) "Memuat…" else "Muat ulang", Icons.Rounded.Refresh, on = !busy, tall = 44.dp) { busy = true; App.act { try { App.k.refresh(p) } finally { busy = false } } } }
        val l = p.models.filter { it.title.contains(find, true) || it.id.contains(find, true) }; l.take(60).forEach { m -> Line(if (m.makesImage) Icons.Rounded.Image else Icons.Rounded.AutoAwesome, m.title, "Masuk: ${m.into.joinToString(", ")} · Keluar: ${m.out.joinToString(", ")}") { one = m } }
        if (l.size > 60) Text("Dan ${l.size - 60} lagi. Cari namanya.", Modifier.padding(14.dp), water.soft, style = Type.small); if (p.models.isEmpty()) Text("Belum ada. Tekan Muat ulang.", Modifier.padding(14.dp), water.soft, style = Type.small)
    }
    one?.let { was -> val m = p.models.firstOrNull { it.id == was.id } ?: was; var trying by remember { mutableStateOf(false) }; fun set(n: Model) = App.k.model(p.id, n.copy(sure = "kamu"))
        Sheet({ one = null }, m.title) {
            Text(when (m.sure) { "penyedia" -> "Kemampuan ini dari ${p.name}."; "uji" -> "Kemampuan melihat gambar sudah diuji."; "kamu" -> "Kemampuan ini Anda yang mengatur."; else -> "${p.name} tidak menyebut kemampuannya, jadi ini perkiraan dari nama model. Uji atau betulkan di sini." }, Modifier.padding(horizontal = 20.dp).padding(bottom = 6.dp), water.soft, style = Type.small)
            Toggle("Bisa melihat gambar", null, m.seesImage) { set(m.copy(seesImage = it)) }; Toggle("Bisa membaca PDF", null, m.seesFile) { set(m.copy(seesFile = it)) }; Toggle("Bisa menulis teks", null, m.writes) { set(m.copy(writes = it)) }; Toggle("Bisa membuat gambar", null, m.makesImage) { set(m.copy(makesImage = it)) }; Toggle("Punya pilihan effort", if (m.efforts.isEmpty()) null else m.efforts.joinToString { effortName(it) }, m.efforts.isNotEmpty()) { set(m.copy(efforts = if (it) listOf("low", "medium", "high") else emptyList())) }
            Row(Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) { Pill(if (trying) "Menguji…" else "Uji penglihatan", Icons.Rounded.Visibility, on = !trying) { trying = true; App.act { try { val ok = Kinds.sees(App.k.brain, p, m, App.k.pass(p)); App.k.model(p.id, m.copy(seesImage = ok, sure = "uji")); App.say(if (ok) "Model ini bisa melihat gambar" else "Model ini hanya membaca teks") } finally { trying = false } } } }
        } }
}

// ---------- updates ----------

@Composable
private fun UpdateRow() = Column(Modifier.fillMaxWidth().padding(14.dp)) { val u = Updater.state
    Text(when (u) { is Updater.State.Idle -> "Versi terpasang $VERSION"; is Updater.State.Checking -> "Memeriksa rilis di GitHub…"; is Updater.State.Latest -> "LumiAssistant $VERSION sudah versi terbaru"; is Updater.State.Available -> "LumiAssistant ${u.r.version} tersedia"; is Updater.State.Loading -> "Mengunduh LumiAssistant ${u.r.version}  ·  ${(u.part * 100).toInt()}%"; is Updater.State.Ready -> "LumiAssistant ${u.r.version} siap dipasang"; is Updater.State.Failed -> u.why }, color = water.text, style = Type.head)
    if (u is Updater.State.Loading) Fill(u.part, Modifier.padding(top = 10.dp))
    Row(Modifier.padding(top = 12.dp)) { if (u is Updater.State.Ready) Pill("Pasang sekarang", Icons.Rounded.SystemUpdate, true) { install(u.file) } else if (u is Updater.State.Available) Pill("Unduh dan pasang", Icons.Rounded.SystemUpdate, true) { Updater.asking = true; Updater.get(u.r) } else Pill("Cek update", Icons.Rounded.SystemUpdate, true) { Updater.check() } }
}
@Composable
fun UpdateDialog() {
    val u = Updater.state; val r = when (u) { is Updater.State.Available -> u.r; is Updater.State.Loading -> u.r; is Updater.State.Ready -> u.r; else -> null }; if (!Updater.asking || r == null && u !is Updater.State.Failed) return; val later = { Updater.asking = false }
    AlertDialog(later, title = { Text(if (r == null) "Pembaruan belum terpasang" else "LumiAssistant ${r.version} tersedia") }, text = { Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) { when (u) { is Updater.State.Loading -> { Text("Mengunduh ${(u.part * 100).toInt()}%", color = water.text, style = Type.body); Fill(u.part, Modifier.padding(top = 10.dp)) }; is Updater.State.Ready -> Text(if (isDesk) "LumiAssistant menutup diri sebentar, memasang versi baru, lalu terbuka lagi." else "Sudah terunduh. Kalau Android meminta izin memasang aplikasi, izinkan LumiAssistant, lalu tekan Pasang lagi.", color = water.text, style = Type.body); is Updater.State.Failed -> Text(u.why, color = water.text, style = Type.body)
        else -> { Text("Mau dipasang sekarang? Proyek dan kunci Anda tetap ada." + if (App.k.working.isNotEmpty()) " Proyek yang sedang berjalan di perangkat ini disambung setelahnya." else "", color = water.text, style = Type.body); if (!r?.notes.isNullOrEmpty()) Markdown(r!!.notes, Modifier.padding(top = 12.dp), water.soft) } } } },
        confirmButton = { when (u) { is Updater.State.Available -> TextButton({ Updater.get(u.r) }) { Text("Unduh dan pasang") }; is Updater.State.Ready -> TextButton({ install(u.file) }) { Text("Pasang") }; is Updater.State.Failed -> TextButton({ Updater.check() }) { Text("Coba lagi") }; else -> {} } }, dismissButton = { TextButton(later) { Text(if (u is Updater.State.Loading) "Sembunyikan" else "Lain kali") } }, containerColor = water.panel)
}
