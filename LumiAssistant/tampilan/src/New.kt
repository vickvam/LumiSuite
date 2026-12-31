package lumi.assistant.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import lumi.assistant.inti.*

val here get() = if (isDesk) "Di PC ini" else "Di HP ini"
private fun blank(n: Int): Member { val m = firstModel(); return Member("m" + newId(5), if (n == 0) "Ketua" else "Rekan $n", "", m?.first?.id.orEmpty(), m?.second?.id.orEmpty(), "", "", n == 0) }

/** A new project: where, with whom, and with which instructions. What's filled in stays while you look elsewhere. */
private class Plan { var title by mutableStateOf(""); var from by mutableIntStateOf(0); var repo by mutableStateOf<Hub.Repo?>(null); var name by mutableStateOf(""); var private by mutableStateOf(true); var folder by mutableStateOf(""); var cloud by mutableStateOf(true); val team = mutableStateListOf<Member>(); var common by mutableStateOf(""); var plan by mutableStateOf(false); var dry by mutableStateOf("tunggu"); val secrets = mutableStateMapOf<String, String>(); val id = newId(); var gpt by mutableStateOf(false); var chat by mutableStateOf("") }
private var kept by mutableStateOf<Plan?>(null)

@Composable
fun NewPage(from: String) {
    val p = remember { (kept ?: Plan().also { it.team += blank(0); it.dry = App.settings.whenDry }).also { kept = it } }
    var repos by remember { mutableStateOf<List<Hub.Repo>?>(null) }; var why by remember { mutableStateOf<String?>(null) }; var choosing by remember { mutableStateOf(false) }; var going by remember { mutableStateOf(false) }
    var teams by remember { mutableStateOf(false) }; var naming by remember { mutableStateOf(false) }; var claude by remember { mutableStateOf<String?>(null) }; var adding by remember { mutableStateOf(false) }
    // a chat that goes on as a project
    LaunchedEffect(from) { if (from.isNotEmpty() && p.chat != from) App.projects.firstOrNull { it.id == from }?.let { c -> p.chat = from; p.title = c.title; if (p.team.size == 1) p.team[0] = p.team[0].copy(provider = c.lead.provider, model = c.lead.model, effort = c.lead.effort) } }
    val chat = App.projects.firstOrNull { it.id == p.chat }
    App.turn; val hub = App.k.key("github") != null
    val modes = listOf("Repo yang ada", "Repo baru") + (if (isDesk) listOf("Folder") else listOf("Tanpa GitHub"))
    fun begin() { going = true; App.act { try {
        val repo = if (p.from == 0) p.repo ?: throw Trouble("Pilih repo dulu") else if (p.from == 1) { val n = p.name.trim().replace(Regex("[^\\w.-]+"), "-").trim('-'); if (n.isEmpty()) throw Trouble("Isi nama repo dulu"); withContext(Dispatchers.IO) { App.k.hub().create(n, p.private) }.also { p.repo = it; p.from = 0 } } else null
        if (p.from == 2 && isDesk && p.folder.isEmpty()) throw Trouble("Pilih folder dulu")
        val pr = Project(p.id, p.title.trim().ifEmpty { repo?.name?.substringAfter('/') ?: p.folder.replace('\\', '/').substringAfterLast('/').ifEmpty { "Proyek" } }, if (p.cloud && repo != null) "cloud" else "sini", repo?.name.orEmpty(), repo?.branch.orEmpty(), if (p.from == 2) p.folder else "", p.common.trim(), p.team.toList(), p.plan, p.dry, secrets = p.secrets.keys.sorted(), plugins = emptyList(), brought = chat?.msgs.orEmpty().filter { !it.kind.startsWith("alat") && it.from != "sistem" && it.text.isNotBlank() }.joinToString("\n\n") { (if (it.from == "kamu") "Pengguna: " else "AI: ") + it.text }.takeLast(60_000))
        when (val t = App.k.trouble(pr)) { null -> {}; "chatgpt" -> { p.gpt = true; return@act }; "claude" -> { claude = pr.repo; return@act }; else -> throw Trouble(t) }
        p.secrets.forEach { (n, v) -> App.k.key("rahasia:${p.id}:$n", v) }; App.k.create(pr); kept = null; App.places.clear(); App.tab = 1; App.go(Place.Work(pr.id))
    } finally { going = false } } }
    Column(Modifier.fillMaxSize().then(if (isDesk) Modifier else Modifier.imePadding())) {
        Header("Proyek baru", App::back) { Tap(Icons.Rounded.Groups, "Pakai template") { teams = true } }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp).wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 760.dp).padding(bottom = 20.dp)) {
            if (chat != null) Panel(Modifier.fillMaxWidth()) { Row(Modifier.padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) { Sym(Icons.Rounded.QuestionAnswer, null, 20.dp, water.accent); Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp)) { Text("Obrolan “${chat.title}” ikut dibawa", color = water.text, style = Type.body, maxLines = 2, overflow = TextOverflow.Ellipsis); Text("Teksnya saja. Foto dan file lampirkan lagi kalau perlu.", color = water.soft, style = Type.small) }; Tap(Icons.Rounded.Close, "Jangan bawa obrolan", water.soft, 18.dp) { p.chat = "" } } }
            Group("Sumber") { Column(Modifier.padding(14.dp), Arrangement.spacedBy(10.dp)) {
                Segments(modes, p.from, Modifier.fillMaxWidth(), true) { p.from = it }
                if (p.from < 2 && !hub) Row(verticalAlignment = Alignment.CenterVertically) { Text("GitHub belum terhubung.", Modifier.weight(1f), water.soft, style = Type.body); Pill("Hubungkan", strong = true) { App.go(Place.Keys("github")) } }
                else when (p.from) {
                    0 -> Pill(p.repo?.name ?: "Pilih repo", Icons.Rounded.FolderOpen, modifier = Modifier.fillMaxWidth(), tall = 44.dp) { choosing = true; if (repos == null) App.act { why = null; try { repos = withContext(Dispatchers.IO) { App.k.hub().repos() } } catch (e: Trouble) { why = e.say } } }
                    1 -> { Field(p.name, { p.name = it }, "Nama repo, misalnya LumiNote", Modifier.fillMaxWidth()); Segments(listOf("Privat", "Publik"), if (p.private) 0 else 1) { p.private = it == 0 }; Text(if (p.private) "Hanya Anda yang bisa melihatnya. Mode Cloud memakai jatah menit GitHub Actions akun Anda." else "Semua orang bisa melihat kodenya. Mode Cloud memakai mesin GitHub tanpa jatah menit.", color = water.soft, style = Type.small) }
                    else -> if (isDesk) { val pick = folderPicker { p.folder = it }; Pill(p.folder.ifEmpty { "Pilih folder" }, Icons.Rounded.FolderOpen, modifier = Modifier.fillMaxWidth(), tall = 44.dp) { pick() }; Text("AI membaca dan mengubah file langsung di folder ini. Ada titik balik sebelum setiap permintaan.", color = water.soft, style = Type.small) } else Text("File disimpan di dalam aplikasi. Bisa dihubungkan ke GitHub dengan membuat proyek dari repo.", color = water.soft, style = Type.small)
                }
                Field(p.title, { p.title = it }, "Nama proyek (boleh kosong)", Modifier.fillMaxWidth())
            } }
            if (p.from < 2) Group("Tempat bekerja") { Column(Modifier.padding(14.dp), Arrangement.spacedBy(8.dp)) {
                Segments(listOf("Cloud", here), if (p.cloud) 0 else 1, Modifier.fillMaxWidth(), true) { p.cloud = it == 0 }
                Text(if (p.cloud) "Dikerjakan mesin GitHub Actions di repo ini, jadi tetap jalan saat perangkat mati. Percakapannya terkunci. LumiAssistant menambahkan satu workflow dan beberapa Secrets ke repo." else if (isDesk) "Dikerjakan di komputer ini, dengan program dan plugin yang terpasang. Berhenti kalau komputer mati." else "File diubah di HP, build dan uji di GitHub Actions. Tidak ada terminal, dan berhenti kalau HP mati.", color = water.soft, style = Type.small)
            } }
            Text("Tim AI", Modifier.padding(start = 6.dp, top = 20.dp, bottom = 8.dp), water.accent, style = Type.action)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { TeamEditor(p.team, p.cloud && p.from < 2); Pill("Tambah AI (${p.team.size} dari 5)", Icons.Rounded.Add, modifier = Modifier.fillMaxWidth(), tall = 44.dp, on = p.team.size < 5) { p.team += blank(p.team.size) } }
            Group("Instruksi untuk semua (opsional)") { Mark(p.common, { p.common = it }, "Berlaku untuk seluruh tim, misalnya: Balas dalam bahasa Indonesia") }
            Group("Cara kerja") {
                Toggle("Mode rencana", "Ketua menulis rencana dulu, dan mulai mengerjakan setelah Anda setuju", p.plan) { p.plan = it }
                Column(Modifier.padding(14.dp), Arrangement.spacedBy(8.dp)) { Text("Kalau jatah satu AI habis", color = water.text, style = Type.body); Segments(listOf("Tunggu kembali", "Alihkan ke AI lain"), if (p.dry == "alih") 1 else 0, Modifier.fillMaxWidth(), true) { p.dry = if (it == 1) "alih" else "tunggu" } }
            }
            if (p.from < 2) Group("Rahasia proyek (opsional)") { Column(Modifier.padding(vertical = 6.dp)) {
                Text("Dikirim terkunci ke GitHub Secrets, misalnya kunci tanda tangan APK. AI hanya tahu namanya, tidak isinya.", Modifier.padding(horizontal = 14.dp, vertical = 6.dp), water.soft, style = Type.small)
                p.secrets.keys.sorted().forEach { n -> Row(Modifier.padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) { Sym(Icons.Rounded.Key, null, 18.dp, water.soft); Text(n, Modifier.weight(1f).padding(horizontal = 10.dp), water.text, style = Type.body); Tap(Icons.Rounded.Close, "Hapus $n", water.soft, 18.dp) { p.secrets.remove(n) } } }
                Line(Icons.Rounded.Add, "Tambah rahasia") { adding = true }
            } }
        }
        Row(Modifier.fillMaxWidth().then(if (isDesk) Modifier else Modifier.navigationBarsPadding()).padding(14.dp), Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) { Pill("Simpan template", Icons.Rounded.BookmarkAdd, tall = 46.dp) { naming = true }; Pill(if (going) "Menyiapkan…" else "Buat proyek", if (going) null else Icons.Rounded.Waves, true, Modifier.weight(1f, false).widthIn(min = 180.dp), 46.dp, !going) { begin() } }
    }
    if (choosing) RepoSheet(repos, why, { choosing = false }) { r -> p.repo = r; if (p.title.isEmpty()) p.title = r.name.substringAfter('/'); choosing = false }
    if (teams) Sheet({ teams = false }, "Pakai template tim") { if (App.templates.isEmpty()) Text("Belum ada template. Susun tim di sini, lalu tekan Simpan template.", Modifier.padding(horizontal = 20.dp, vertical = 8.dp), water.soft, style = Type.body); App.templates.forEach { t -> Line(Icons.Rounded.Groups, t.name, t.team.joinToString { it.name }) { p.team.clear(); p.team += t.team.map { it.copy(id = "m" + newId(5)) }; p.common = t.common; p.plan = t.plan; p.dry = t.whenDry; teams = false } } }
    if (naming) Name("Simpan sebagai template", p.title.ifEmpty { "Tim saya" }, "Nama template", { naming = false }) { n -> App.k.keep(Template(newId(), n, p.team.toList(), p.common, p.plan, p.dry)); App.say("Template disimpan") }
    if (adding) SecretSheet({ adding = false }) { n, v -> p.secrets[n] = v; adding = false }
    if (p.gpt) Sure("Masuk ChatGPT untuk proyek ini", "Mesin cloud memakai sesi ChatGPT tersendiri supaya tidak berebut dengan perangkat ini. Halaman masuk OpenAI akan terbuka sekali untuk proyek ini. Cara ini masih baru dari OpenAI, jadi bisa saja ditolak; kalau begitu, pakai API key.", "Masuk", { p.gpt = false }) { App.act { App.k.enterChatGpt("chatgpt:${p.id}"); begin() } }
    claude?.let { r -> ClaudeSheet(r) { claude = null } }
}

@Composable
private fun RepoSheet(all: List<Hub.Repo>?, why: String?, close: () -> Unit, pick: (Hub.Repo) -> Unit) = Sheet(close, "Pilih repo") {
    var find by remember { mutableStateOf("") }
    Field(find, { find = it }, "Cari repo", Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 8.dp), icon = Icons.Rounded.Search)
    if (why != null) Text(why, Modifier.padding(20.dp), alarm, style = Type.body) else if (all == null) Wait() else Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) { val l = all.filter { it.name.contains(find, true) }; if (l.isEmpty()) Text("Tidak ada yang cocok.", Modifier.padding(20.dp), water.soft, style = Type.body); l.take(80).forEach { r -> Line(if (r.private) Icons.Rounded.Lock else Icons.Rounded.Public, r.name, r.about.ifEmpty { null }) { pick(r) } } }
}
/** How the cloud gets the use of your Claude plan: you hand it to GitHub yourself, this app never sees it. */
@Composable
fun ClaudeSheet(repo: String, close: () -> Unit) = Sheet(close, "Langganan Claude di cloud") { Column(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(10.dp)) {
    Markdown("Claude tidak dimasuki di aplikasi ini. Yang memakai langganan Anda adalah **Claude Code**, program resmi Anthropic, di mesin GitHub. Supaya bisa, mesin itu perlu token dari akun Anda. Cukup sekali untuk tiap repo.\n\n1. **Di laptop:** buka terminal, jalankan `claude setup-token`, lalu masuk. Sebuah token muncul\n2. **Di sini:** tekan Salin nama, lalu Buka Secrets\n3. **Di GitHub:** tempel nama tadi di kolom Name, tempel token di kolom Secret, lalu simpan\n4. **Kembali ke sini** dan ulangi langkah terakhir Anda\n\nSetelah itu laptop boleh mati. LumiAssistant tidak meminta dan tidak melihat tokennya.")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill("Buka Secrets", Icons.Rounded.OpenInNew, true) { openLink("https://github.com/$repo/settings/secrets/actions/new") }; Pill("Salin nama", Icons.Rounded.ContentCopy) { copyWords("CLAUDE_CODE_OAUTH_TOKEN"); App.say("Tersalin") } }
    Spacer(Modifier.height(6.dp))
} }
@Composable
fun SecretSheet(close: () -> Unit, done: (String, String) -> Unit) = Sheet(close, "Tambah rahasia") { Column(Modifier.padding(horizontal = 18.dp), Arrangement.spacedBy(10.dp)) {
    var n by remember { mutableStateOf("") }; var v by remember { mutableStateOf("") }; var file by remember { mutableStateOf<String?>(null) }; val pick = filePicker("*/*") { name, _, b -> file = name; v = b64(b) }
    Field(n, { t -> n = t.uppercase().replace(Regex("[^A-Z0-9_]"), "_").take(60) }, "Nama, misalnya KEYSTORE_PASSWORD", Modifier.fillMaxWidth())
    if (file == null) Field(v, { v = it }, "Isi", Modifier.fillMaxWidth(), secret = true) else Text("$file, dikirim sebagai Base64", color = water.text, style = Type.body)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Pill("Dari file", Icons.Rounded.AttachFile) { pick() }; Pill("Simpan", strong = true, on = v.isNotEmpty() && Regex("(?!GITHUB_)(?!LUMI_)[A-Z_][A-Z0-9_]*").matches(n)) { done(n, v) } }
    Spacer(Modifier.height(6.dp))
} }
@Composable
fun Mark(text: String, set: (String) -> Unit, hint: String) = Column(Modifier.padding(12.dp)) { val pick = filePicker("text/*") { _, _, b -> if (b.size < 400_000 && !Space.binary(b)) set(String(b)) else App.say("Itu bukan file teks") }; Field(text, set, hint, Modifier.fillMaxWidth(), lines = 10); Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) { Pill("Ambil dari file .md", Icons.Rounded.AttachFile, tall = 34.dp) { pick() }; if (text.isNotEmpty()) Pill("Kosongkan", tall = 34.dp) { set("") } } }

/** Each with its name, part, model, effort and its own instructions */
@Composable
fun TeamEditor(team: MutableList<Member>, cloud: Boolean) = team.forEachIndexed { i, m -> key(m.id) {
    var open by remember { mutableStateOf(m.md.isNotEmpty()) }; var picking by remember { mutableStateOf(false) }; fun set(n: Member) { val at = team.indexOfFirst { it.id == m.id }; if (at >= 0) team[at] = n }
    val x = App.model(m.provider, m.model)
    Panel(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp), Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Drop(i, m.name, 30.dp); Field(m.name, { t -> set(m.copy(name = t.take(24))) }, "Nama", Modifier.weight(1f).padding(horizontal = 10.dp), style = Type.head); if (m.lead) Tag("Ketua, wajib", water.accent, Icons.Rounded.Star) else Tap(Icons.Rounded.MoreVert, "Menu ${m.name}", water.soft, 20.dp) { open = !open } }
        if (!m.lead) Field(m.role, { t -> set(m.copy(role = t.take(300))) }, "Peran, bebas Anda tentukan. Misalnya: mengerjakan tampilan", Modifier.fillMaxWidth())
        Pill(x?.second?.title?.ifEmpty { null } ?: "Pilih model", Icons.Rounded.AutoAwesome, modifier = Modifier.fillMaxWidth(), tall = 42.dp) { picking = true }
        x?.takeIf { it.second.id.isNotEmpty() }?.let { (p, k) -> Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) { Tag(p.name); Tag("masuk: " + k.into.joinToString(", "), icon = Icons.Rounded.Login); Tag("keluar: " + k.out.joinToString(", "), icon = Icons.Rounded.Logout) }
            if (k.efforts.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Text("Effort", color = water.soft, style = Type.tiny); Row(Modifier.horizontalScroll(rememberScrollState())) { val all = listOf("") + k.efforts; Segments(all.map(::effortName), all.indexOf(m.effort).coerceAtLeast(0)) { set(m.copy(effort = all[it])) } } } }
        if (open || m.lead) { Mark(m.md, { set(m.copy(md = it)) }, "Instruksi khusus ${m.name} untuk proyek ini (opsional)") }
        if (!m.lead) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { if (!open) Pill("Instruksi .md", Icons.Rounded.Description, tall = 34.dp) { open = true }; Pill(if (m.looks) "Hanya membaca" else "Boleh mengubah", if (m.looks) Icons.Rounded.Visibility else Icons.Rounded.Edit, tall = 34.dp) { set(m.copy(looks = !m.looks)) }; Spacer(Modifier.weight(1f)); Tap(Icons.Rounded.Delete, "Keluarkan ${m.name}", water.soft, 20.dp) { team.removeAll { it.id == m.id } } }
    } }
    if (picking) ModelSheet(cloud, { picking = false }) { p, k -> val old = m.name; set(m.copy(provider = p.id, model = k.id, effort = m.effort.takeIf { it in k.efforts }.orEmpty(), name = old)); picking = false }
} }

/** The models that can be used, and what goes in and comes out of each */
@Composable
fun ModelSheet(cloud: Boolean, close: () -> Unit, now: Member? = null, effort: (String) -> Unit = {}, pick: (Provider, Model) -> Unit) = Sheet(close, "Pilih model") {
    now?.let { m -> App.model(m.provider, m.model)?.second?.efforts?.ifEmpty { null }?.let { e -> val all = listOf("") + e; Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 10.dp), Arrangement.spacedBy(6.dp)) { Text("Effort", color = water.soft, style = Type.small); Row(Modifier.horizontalScroll(rememberScrollState())) { Segments(all.map(::effortName), all.indexOf(m.effort).coerceAtLeast(0)) { effort(all[it]) } } } } }
    var find by remember { mutableStateOf("") }; App.turn
    val all = App.providers.filter { App.k.ready(it) || cloud && it.kind == "claudecode" }
    if (all.isEmpty()) { Text("Belum ada AI yang terhubung.", Modifier.padding(horizontal = 20.dp), water.soft, style = Type.body); Line(Icons.Rounded.Key, "Buka Pengaturan") { close(); App.go(Place.Setup) } }
    else {
        Field(find, { find = it }, "Cari model", Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 6.dp), icon = Icons.Rounded.Search)
        Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) { all.forEach { p -> val l = p.models.filter { it.title.contains(find, true) || it.id.contains(find, true) }
            if (l.isNotEmpty() || find.isEmpty()) Text(p.name, Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp), water.accent, style = Type.action)
            if (p.models.isEmpty() && find.isEmpty()) Line(Icons.Rounded.Refresh, "Ambil daftar model") { App.act { App.k.refresh(p) } }
            l.take(if (find.isEmpty()) 40 else 80).forEach { k -> Line(if (k.makesImage) Icons.Rounded.Image else Icons.Rounded.AutoAwesome, k.title, "Masuk: ${k.into.joinToString(", ")} · Keluar: ${k.out.joinToString(", ")}" + if (k.efforts.isEmpty()) "" else " · Effort: ${k.efforts.joinToString(", ") { effortName(it) }}", now?.provider == p.id && now.model == k.id) { pick(p, k) } }
            if (find.isNotBlank() && p.models.none { it.id == find.trim() } && p.kind != "claudecode" && Regex("[\\w./:-]{3,}").matches(find.trim())) Line(Icons.Rounded.Add, "Pakai “${find.trim()}”", "Nama model ditulis sendiri untuk ${p.name}") { val k = Kinds.guess(find.trim(), p.id); App.k.model(p.id, k.copy(sure = "kamu")); pick(p, k) }
        } }
    }
}

@Composable
fun TeamsPage() {
    var edit by remember { mutableStateOf<Template?>(null) }; var sure by remember { mutableStateOf<Template?>(null) }; val e = edit
    if (e != null) { val team = remember(e.id) { mutableStateListOf<Member>().also { it += e.team } }; var name by remember(e.id) { mutableStateOf(e.name) }; var common by remember(e.id) { mutableStateOf(e.common) }
        fun done() { App.k.keep(e.copy(name = name.ifBlank { "Tim" }, team = team.toList(), common = common)); edit = null }
        OnBack(true) { done() }
        Column(Modifier.fillMaxSize()) { Header("Template tim", ::done); Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp).wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 760.dp), Arrangement.spacedBy(10.dp)) { Field(name, { name = it }, "Nama template", Modifier.fillMaxWidth()); TeamEditor(team, true); Pill("Tambah AI (${team.size} dari 5)", Icons.Rounded.Add, modifier = Modifier.fillMaxWidth(), tall = 44.dp, on = team.size < 5) { team += blank(team.size) }; Group("Instruksi untuk semua") { Mark(common, { common = it }, "Berlaku untuk seluruh tim") } } }
    } else Column(Modifier.fillMaxSize()) { Header("Template tim", App::back) { Tap(Icons.Rounded.Add, "Template baru") { edit = Template(newId(), "Tim baru", listOf(blank(0))) } }
        if (App.templates.isEmpty()) Empty("Belum ada template", "Simpan susunan tim, peran, effort, dan instruksinya untuk dipakai lagi di proyek berikutnya.", "Buat template") { edit = Template(newId(), "Tim baru", listOf(blank(0))) }
        else Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp), Arrangement.spacedBy(10.dp)) { App.templates.forEach { t -> Panel(Modifier.fillMaxWidth()) { Row(Modifier.press { edit = t }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(t.name, color = water.text, style = Type.head); Text(t.team.joinToString { it.name }, color = water.soft, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis) }; Tap(Icons.Rounded.Delete, "Hapus ${t.name}", water.soft, 20.dp) { sure = t } } } } } }
    sure?.let { t -> Sure("Hapus template “${t.name}”?", "Proyek yang sudah memakainya tidak berubah.", "Hapus", { sure = null }) { App.k.forget(t) } }
}
