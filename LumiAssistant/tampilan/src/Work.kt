package lumi.assistant.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import lumi.assistant.inti.*

@Composable
fun WorkPage(id: String) {
    val live = remember(id) { App.k.live(id) }; if (live == null) { LaunchedEffect(Unit) { App.back() }; return }
    val p by live.state.collectAsState(); val quick = p.place == "tanya"
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }; var menu by remember { mutableStateOf(false) }; var points by remember { mutableStateOf(false) }; var team by remember { mutableStateOf(false) }; var back by remember { mutableStateOf<Point?>(null) }; var secret by remember { mutableStateOf(false) }; var since by remember { mutableStateOf<Point?>(null) }; var naming by remember { mutableStateOf(false) }
    DisposableEffect(live) { (live as? Afar)?.let { it.watched = true; it.wake() }; onDispose { (live as? Afar)?.watched = false } }
    Column(Modifier.fillMaxSize().then(if (isDesk) Modifier else Modifier.imePadding())) {
        Header(p.title, App::back, if (quick) p.lead.let { App.model(it.provider, it.model)?.second?.title } else stateOf(p), quick) {
            if (p.busy) Tap(Icons.Rounded.Stop, "Berhenti", alarm) { live.tell("henti") }
            if (quick) Tap(Icons.Rounded.AddComment, "Chat baru") { App.open(0) }
            Tap(Icons.Rounded.MoreVert, if (quick) "Menu chat" else "Menu proyek") { menu = true }
        }
        if (!quick) { River(p, Modifier.press { team = true }.padding(horizontal = 14.dp)); Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.Center) { Segments(listOf("Chat", if (p.tasks.isEmpty()) "Papan" else "Papan ${p.tasks.count { it.state == "selesai" }}/${p.tasks.size}", "Perubahan", "Laporan"), tab, Modifier.widthIn(max = 620.dp).fillMaxWidth(), true) { tab = it; since = null } } }
        Box(Modifier.weight(1f)) { when (if (quick) 0 else tab) { 0 -> Talk(p, live); 1 -> Board(p, live); 2 -> Changes(p, live, since) { since = null }; else -> Results(p, live) } }
    }
    if (menu) Sheet({ menu = false }, p.title) {
        if (!quick) { Line(Icons.Rounded.History, "Titik balik", if (p.points.isEmpty()) "Belum ada" else "${p.points.size} titik") { menu = false; points = true }; Line(Icons.Rounded.Groups, "Tim dan pemakaian", p.team.joinToString { it.name }) { menu = false; team = true } }
        else Line(Icons.Rounded.Folder, "Lanjutkan di Work", "Jadikan proyek, dengan isi obrolan ini ikut dibawa") { menu = false; App.go(Place.New(p.id)) }
        if ((p.state in listOf("henti", "galat") || !quick && p.state == "selesai") && p.msgs.isNotEmpty()) Line(Icons.Rounded.PlayArrow, if (quick) "Lanjutkan jawaban" else "Lanjutkan pekerjaan", if (quick) null else "Dari titik terakhir") { menu = false; live.tell("lanjut") }
        if (p.repo.isNotEmpty()) { Line(Icons.Rounded.OpenInNew, "Buka di GitHub", p.repo) { menu = false; openLink("https://github.com/${p.repo}") }; Line(Icons.Rounded.Key, "Tambah rahasia proyek", "Dikirim terkunci ke GitHub Secrets") { menu = false; secret = true } }
        if (!quick && p.place == "sini" && isDesk) Line(Icons.Rounded.FolderOpen, "Buka folder") { menu = false; showFolder(((live as Near).crew.space!!).dir) }
        Line(Icons.Rounded.Edit, "Ganti nama", p.title) { menu = false; naming = true }
        if (quick) p.used.values.fold(Used()) { a, b -> a + b }.let { u -> Line(Icons.Rounded.DataUsage, "Pemakaian chat ini", if (u.calls == 0) "Belum ada" else "${count(u.into)} token masuk, ${count(u.out)} keluar, ${u.calls} panggilan" + if (u.cost > 0) ", $%.3f".format(u.cost) else "") {} }
        Line(Icons.Rounded.IosShare, "Ekspor percakapan", "Berkas Markdown (.md)") { menu = false; saveText(p.title.replace(Regex("[^\\w -]"), "").trim().ifEmpty { "proyek" } + ".md", live.export()) }
        if (!quick) Line(Icons.Rounded.BookmarkAdd, "Simpan tim sebagai template") { menu = false; App.k.keep(Template(newId(), p.title, p.team, p.common, p.plan, p.whenDry)); App.say("Template disimpan") }
    }
    if (naming) Name("Ganti nama", p.title, if (quick) "Nama chat" else "Nama proyek", { naming = false }) { n -> live.edit { it.copy(title = n) } }
    if (points) Sheet({ points = false }, "Titik balik") { if (p.points.isEmpty()) Text("Titik dibuat otomatis sebelum setiap permintaan Anda.", Modifier.padding(horizontal = 20.dp, vertical = 8.dp), water.soft, style = Type.body); Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) { p.points.asReversed().forEach { x -> Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("Sebelum: ${x.label}", color = water.text, style = Type.body, maxLines = 2, overflow = TextOverflow.Ellipsis); Text(ago(x.at), color = water.soft, style = Type.small) }; Tap(Icons.Rounded.Difference, "Lihat bedanya", water.soft, 20.dp) { points = false; since = x; tab = 2 }; Pill("Kembali") { points = false; back = x } } } } }
    back?.let { x -> Sure("Kembali ke sebelum “${x.label}”?", "File dan percakapan setelah titik ini dibuang, dan pekerjaan yang berjalan dihentikan. Yang sudah di-push atau dirilis di GitHub tidak ikut berubah.", "Kembali", { back = null }) { live.tell("titik", ref = x.id) } }
    if (team) TeamSheet(p, live) { team = false }
    if (secret) SecretSheet({ secret = false }) { n, v -> secret = false; App.act { App.k.key("rahasia:${p.id}:$n", v); withContext(Dispatchers.IO) { App.k.hub().secret(p.repo, n, v) }; live.edit { it.copy(secrets = (it.secrets + n).distinct().sorted()) }; App.say("$n terpasang di GitHub") } }
}

/** Another model for one of the team; what it needs first is asked for here too */
private fun change(p: Project, live: Live, m: Member, x: Provider, k: Model, e: String, then: () -> Unit = {}, claude: (String) -> Unit) = App.act {
    if (m.provider == x.id && m.model == k.id && m.effort == e) { then(); return@act }
    val quick = p.place == "tanya"; val n = m.copy(provider = x.id, model = k.id, effort = e)
    when (val t = App.k.trouble(p.copy(team = listOf(n)))) { null -> {}; "chatgpt" -> { App.say("Halaman masuk ChatGPT dibuka sekali untuk proyek ini"); App.k.enterChatGpt("chatgpt:${p.id}") }; "claude" -> { claude(p.repo); return@act }; else -> { App.say(t); return@act } }
    live.pick(m.id, x, k, e); if (quick) App.k.lastChat = Pick(x.id, k.id, e, k.title)
    val told = listOfNotNull(if (x.id != m.provider && p.msgs.isNotEmpty()) "Mulai sekarang isi ${if (quick) "obrolan" else "proyek"} ini juga dikirim ke ${x.name}." else null, if (!k.seesImage && p.msgs.any { q -> q.files.any { it.isImage } }) "${k.title} hanya membaca teks, jadi foto sebelumnya tidak terbaca." else null, if (p.busy) "Berlaku mulai langkah berikutnya." else null)
    if (told.isNotEmpty()) App.say(told.joinToString(" "))
    then()
}
@Composable
private fun TeamSheet(p: Project, live: Live, close: () -> Unit) { var picking by remember { mutableStateOf<String?>(null) }; var claude by remember { mutableStateOf<String?>(null) }
  Sheet(close, "Tim dan pemakaian") { Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(14.dp)) {
    val most = p.used.values.maxOfOrNull { it.into + it.out } ?: 1L
    p.team.forEachIndexed { i, m -> val x = App.model(m.provider, m.model); val u = p.used[m.id]
        Row { Drop(i, m.name, 32.dp); Column(Modifier.padding(start = 12.dp).weight(1f), Arrangement.spacedBy(4.dp)) { Text(m.name + if (m.lead) (if (m.name.equals("Ketua", true)) "" else " · Ketua") else if (m.role.isNotEmpty()) " · ${m.role}" else "", color = water.text, style = Type.head, maxLines = 2, overflow = TextOverflow.Ellipsis); Text("${x?.second?.title ?: m.model}${if (m.effort.isEmpty()) "" else ", effort ${effortName(m.effort)}"} · ${x?.first?.name ?: m.provider}", color = water.soft, style = Type.small)
            if (u != null) { Fill((u.into + u.out).toFloat() / most.coerceAtLeast(1), Modifier.padding(top = 2.dp)); Text("${count(u.into)} token masuk, ${count(u.out)} keluar, ${u.calls} panggilan" + if (u.cost > 0) ", $%.3f".format(u.cost) else "", color = water.soft, style = Type.small) } else Text("Belum dipakai", color = water.soft, style = Type.small)
            if (m.md.isNotBlank()) Text("Instruksi: " + m.md.replace('\n', ' '), color = water.soft, style = Type.small, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Pill("Ganti model ${m.name}", Icons.Rounded.SwapHoriz, tall = 34.dp, modifier = Modifier.padding(top = 2.dp)) { picking = m.id } } } }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Text("Kalau jatah satu AI habis", color = water.text, style = Type.body); Segments(listOf("Tunggu kembali", "Alihkan ke AI lain"), if (p.whenDry == "alih") 1 else 0, Modifier.fillMaxWidth(), true) { live.tell("habis", if (it == 1) "alih" else "tunggu") } }
    Spacer(Modifier.height(4.dp))
  } }
  p.member(picking.orEmpty())?.let { m -> ModelSheet(p.place == "cloud", { picking = null }, m, { e -> App.model(m.provider, m.model)?.let { (x, k) -> change(p, live, m, x, k, e) { claude = it } } }) { x, k -> change(p, live, m, x, k, m.effort.takeIf { it in k.efforts }.orEmpty()) { claude = it }; picking = null } }
  claude?.let { r -> ClaudeSheet(r) { claude = null } }
}

// ---------- talk ----------

/** What the tools did between two texts, in one line that opens */
private sealed interface Row1 { val key: String; class One(val m: Msg, val head: Boolean) : Row1 { override val key get() = m.id }; class Deeds(val l: List<Msg>, val head: Boolean) : Row1 { override val key get() = "d" + l.first().id } }
@Composable
private fun Talk(p: Project, live: Live) {
    var changing by remember(p.id) { mutableStateOf<Msg?>(null) }; var other by remember { mutableStateOf(false) }
    val asked = p.msgs.lastOrNull { it.from == "kamu" }; val told = p.msgs.lastOrNull { !it.kind.startsWith("alat") }?.takeIf { p.place == "tanya" && !p.busy && it.from == p.lead.id && asked != null }
    val lacks = poor(p)
    fun once() { asked?.let { live.again(it, it.text, it.files) } }
    val rows = remember(p.msgs) { val out = ArrayList<Row1>(); var who = ""; val of = { m: Msg -> "${m.from}|${m.task}" }; p.msgs.forEach { m -> if (m.kind.startsWith("alat")) { val l = out.lastOrNull(); if (l is Row1.Deeds && l.l[0].from == m.from && l.l[0].task == m.task) out[out.lastIndex] = Row1.Deeds(l.l + m, l.head) else { out += Row1.Deeds(listOf(m), !who.startsWith(of(m) + "|")); if (!who.startsWith(of(m) + "|")) who = of(m) + "|${m.by}" } } else if (m.text.isNotBlank() || m.files.isNotEmpty() || m.live) { val k = of(m) + "|${m.by}"; out += Row1.One(m, k != who); who = k } }; out }
    val list = rememberLazyListState(); val end by remember { derivedStateOf { val i = list.layoutInfo; (i.visibleItemsInfo.lastOrNull()?.index ?: 0) >= i.totalItemsCount - 2 } }; var stick by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { snapshotFlow { list.isScrollInProgress to end }.collect { (s, e) -> if (s || e) stick = e } }
    val last = rows.lastOrNull(); LaunchedEffect(rows.size, (last as? Row1.One)?.m?.text?.length, p.asks.size, p.state) { if (stick && rows.isNotEmpty()) list.scrollToItem(list.layoutInfo.totalItemsCount.coerceAtLeast(rows.size + 1) - 1, 100_000) }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            if (p.msgs.isEmpty()) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { Empty(if (p.place == "tanya") "Mau ngobrol apa?" else "Apa yang mau dikerjakan?", if (p.place == "tanya") "AI bisa mencari di web dan membaca lampiran Anda." else if (p.brought.isNotEmpty()) "Isi obrolan Anda sudah dibawa ke sini. Tulis apa yang mau dibuat, dan Ketua langsung mengerjakannya." else if (p.repo.isEmpty()) "Tulis permintaan Anda. Ketua membaginya ke tim." else "Tulis permintaan Anda. Ketua membaginya ke tim, lalu mengerjakannya sampai build lolos dan versinya rilis.") }
            else LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(rows, { it.key }) { r -> Box(Modifier.fillMaxWidth(), Alignment.TopCenter) { Box(Modifier.widthIn(max = 820.dp).fillMaxWidth()) { when (r) { is Row1.One -> Column { Said(r.m, p, live, r.head, if (r.m.from == "kamu") ({ changing = r.m }) else null)
                    if (r.m.id == told?.id) Row(Modifier.padding(start = 24.dp, top = 4.dp)) { Small(Icons.Rounded.Refresh, "Ulangi", "Ulangi jawaban") { once() }; Small(Icons.Rounded.SwapHoriz, "Model lain", "Jawab dengan model lain") { other = true } } }; is Row1.Deeds -> if (r.head) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Name(r.l.last(), p); Deeds(r.l, p, live) } else Deeds(r.l, p, live) } } } }
                if (lacks) item("cari") { Box(Modifier.fillMaxWidth(), Alignment.TopCenter) { Row(Modifier.widthIn(max = 820.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(water.glass).press { App.go(Place.Keys("cari-tavily")) }.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) { Sym(Icons.Rounded.Search, null, 18.dp, water.accent); Text("Pencarian umum sedang tidak menjawab. Pasang kunci Tavily supaya lebih pasti; ada jatah gratisnya.", Modifier.weight(1f).padding(start = 10.dp, top = 9.dp, bottom = 9.dp), water.soft, style = Type.small); Tap(Icons.Rounded.Close, "Tutup saran", water.soft, 17.dp) { App.quietSearch = true } } } }
                item("bawah") { Box(Modifier.fillMaxWidth(), Alignment.TopCenter) { Column(Modifier.widthIn(max = 820.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp)) { Waiting(p, live) } } }
            }
        }
        // beside what you write, so it never covers an answer
        if (other) ModelSheet(false, { other = false }, p.lead, { e -> App.model(p.lead.provider, p.lead.model)?.let { (x, k) -> change(p, live, p.lead, x, k, e) {} } }) { x, k -> other = false; change(p, live, p.lead, x, k, p.lead.effort.takeIf { it in k.efforts }.orEmpty(), ::once) {} }
        Composer(p, live, edit = changing, edited = { changing = null }, down = if (stick || p.msgs.isEmpty()) null else ({ stick = true; App.act { list.scrollToItem(list.layoutInfo.totalItemsCount - 1, 100_000) } }))
    }
}
/** The last search found no engine that would answer, and there's no key of your own */
@Composable private fun poor(p: Project): Boolean { App.turn; if (App.quietSearch || App.k.key("cari-tavily") != null || App.k.key("cari-brave") != null) return false
    return remember(p.msgs.size, p.busy) { !p.busy && p.msgs.drop(p.msgs.indexOfLast { it.from == "kamu" } + 1).any { it.to == "cari_web" && (Web.FAILED in it.detail || it.detail.startsWith(Web.OLD.take(40))) } } }
@Composable private fun Small(icon: ImageVector, text: String, say: String, onClick: () -> Unit) = Row(Modifier.clip(RoundedCornerShape(12.dp)).press(onClick = onClick).semantics { contentDescription = say }.heightIn(min = 34.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) { Sym(icon, null, 16.dp, water.soft); Text(text, Modifier.padding(start = 5.dp), water.soft, style = Type.small) }
@Composable
private fun Waiting(p: Project, live: Live) {
    p.asks.filter { it.answer == 0 && !it.id.startsWith("!") }.forEach { q -> Panel(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp), Arrangement.spacedBy(10.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { Sym(Icons.Rounded.Shield, null, 20.dp, water.accent); Text("${p.nameOf(q.member)} meminta izin", Modifier.padding(start = 10.dp), water.text, style = Type.head) }; Text(q.title, color = water.text, style = Type.body); if (q.detail.isNotBlank()) CodeBox(q.detail, "perintah", 180, true); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill("Izinkan sekali", strong = true) { live.tell("jawab", "ya", q.id) }; Pill("Tolak") { live.tell("jawab", "tidak", q.id) } } } } }
    if (p.state == "rencana") Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill("Setuju, kerjakan", Icons.Rounded.Check, true) { live.tell("setuju") }; Text("Atau tulis perubahannya di bawah.", Modifier.align(Alignment.CenterVertically), water.soft, style = Type.small) }
    p.dry.forEach { d -> Panel(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp), Arrangement.spacedBy(10.dp)) { Text("${d.why} (${p.nameOf(d.member)})", color = water.text, style = Type.head); Text(if (p.whenDry == "alih") "Dilanjutkan AI lain yang masih punya jatah." else if (d.until > now()) "Dilanjutkan sendiri sekitar ${Crew.clock(d.until)}." else "Dicoba lagi berkala sampai jatahnya kembali.", color = water.soft, style = Type.small); if (p.whenDry != "alih") Pill("Alihkan ke AI lain", Icons.Rounded.CallSplit) { live.tell("habis", "alih") } } } }
    if (p.state == "jalan" && p.msgs.none { it.live }) Row(verticalAlignment = Alignment.CenterVertically) { Drop(p.team.indexOf(p.lead), p.lead.name, 22.dp, true); Text(p.note.ifEmpty { "Berpikir…" }, Modifier.padding(start = 10.dp), water.soft, style = Type.small) }
    if (p.state == "galat") Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { if (p.note.isNotEmpty() && p.msgs.lastOrNull()?.text != p.note) Text(p.note, color = alarm, style = Type.body); Pill("Coba lagi", Icons.Rounded.Refresh, true) { live.tell("lanjut") } }
}
@Composable
private fun Said(m: Msg, p: Project, live: Live, head: Boolean = true, edit: (() -> Unit)? = null) {
    val mine = m.from == "kamu"
    if (mine) Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        if (m.to.isNotEmpty()) Text("untuk ${if (m.to == "semua") "semua" else p.nameOf(m.to)}", Modifier.padding(end = 10.dp, bottom = 3.dp), water.soft, style = Type.tiny)
        Column(Modifier.widthIn(max = 620.dp).padding(start = 36.dp).clip(RoundedCornerShape(18.dp, 18.dp, 5.dp, 18.dp)).background(water.flow).press(hold = { copyWords(m.text); App.say("Tersalin") }, quiet = true) {}.padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp)) { Files(m.files, live, Color.White); if (m.text.isNotEmpty()) Text(m.text, color = Color.White, style = Type.body) }
        if (edit != null) Small(Icons.Rounded.Edit, "Edit", "Edit pesan", edit)
    } else if (m.from == "sistem") {
        val bad = m.kind == "galat"
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(water.glass).press(m.detail.startsWith("http")) { openLink(m.detail) }.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) { Sym(if (m.kind == "rilis") Icons.Rounded.RocketLaunch else if (bad) Icons.Rounded.WarningAmber else Icons.Rounded.WaterDrop, null, 18.dp, if (bad) alarm else water.accent); Text(m.text, Modifier.padding(start = 10.dp).weight(1f), if (bad) alarm else water.soft, style = Type.small) }
    } else Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        val copy = @Composable { if (!m.live && m.text.isNotBlank()) Box(Modifier.clip(CircleShape).press { copyWords(m.text); App.say("Tersalin") }.padding(6.dp)) { Sym(Icons.Rounded.ContentCopy, "Salin jawaban", 15.dp, water.soft) } }
        if (head) Name(m, p, copy)
        val body = @Composable { if (m.text.isBlank() && m.live) Text("Berpikir…", color = water.soft, style = Type.small) else Markdown(m.text.ifBlank { "…" }); Files(m.files, live, water.text) }
        if (m.kind == "rencana" || m.kind == "laporan") Panel(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp), Arrangement.spacedBy(8.dp)) { Tag(if (m.kind == "rencana") "Rencana" else "Laporan akhir", water.accent, if (m.kind == "rencana") Icons.Rounded.Map else Icons.Rounded.Flag); body() } } else Row(Modifier.fillMaxWidth().padding(start = 30.dp)) { Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) { body() }; if (!head) copy() }
    }
}
/** Who is speaking or at work */
@Composable private fun Name(m: Msg, p: Project, more: @Composable () -> Unit = {}) = Row(verticalAlignment = Alignment.CenterVertically) { val quick = p.place == "tanya"; Drop(p.team.indexOfFirst { it.id == m.from }.coerceAtLeast(0), if (quick) m.by.ifEmpty { p.nameOf(m.from) } else p.nameOf(m.from), 22.dp, m.live); Text((if (quick) m.by.ifEmpty { p.nameOf(m.from) } else p.nameOf(m.from) + (if (m.by.isEmpty()) "" else " · ${m.by}")) + if (m.task > 0) " · tugas #${m.task}" else "", Modifier.padding(start = 8.dp).weight(1f), water.soft, style = Type.action); more() }
private fun deed(name: String) = when { name in listOf("cari_web", "buka_web") -> Icons.Rounded.Public; name.contains("tugas") || name == "lihat_papan" -> Icons.Rounded.Checklist; name in listOf("tulis_file", "ganti_teks", "pindah_file", "hapus_file") -> Icons.Rounded.Edit; name in listOf("perintah", "lihat_latar") -> Icons.Rounded.Terminal; name in listOf("kirim", "tunggu_build", "lihat_build", "jalankan_workflow", "ambil_hasil") -> Icons.Rounded.CloudUpload; name.contains("rilis") -> Icons.Rounded.RocketLaunch; name.contains("gambar") || name.contains("foto") -> Icons.Rounded.Image; name == "buka_skill" -> Icons.Rounded.MenuBook; "__" in name -> Icons.Rounded.Extension; else -> Icons.Rounded.Description }
@Composable
private fun Deeds(l: List<Msg>, p: Project, live: Live) {
    var open by androidx.compose.runtime.saveable.rememberSaveable(l.first().id) { mutableStateOf(false) }; var one by androidx.compose.runtime.saveable.rememberSaveable(l.first().id + "x") { mutableStateOf<String?>(null) }; val now = l.lastOrNull { it.live }; val bad = l.count { it.kind == "alat!" }
    Column(Modifier.fillMaxWidth().padding(start = 30.dp).clip(RoundedCornerShape(14.dp)).background(water.glass)) {
        Row(Modifier.fillMaxWidth().press { open = !open }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { val m = now ?: l.last(); Sym(deed(m.to), null, 17.dp, if (now != null) water.accent else water.soft); Text(if (now != null) m.text else if (l.size == 1) m.text else "${l.size} langkah" + (if (bad > 0) ", $bad belum berhasil" else ""), Modifier.padding(horizontal = 10.dp).weight(1f), if (now != null) water.text else water.soft, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis); Sym(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, if (open) "Tutup langkah" else "Lihat langkah", 18.dp, water.soft) }
        if (now != null && now.detail.isNotBlank() && !open) Text(now.detail.trimEnd().lines().takeLast(3).joinToString("\n"), Modifier.padding(start = 12.dp, end = 12.dp, bottom = 9.dp), water.soft, style = Type.code.copy(fontSize = Type.tiny.fontSize, lineHeight = Type.tiny.lineHeight), maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (open) l.forEach { m -> Column(Modifier.fillMaxWidth().press { one = if (one == m.id) null else m.id }.padding(horizontal = 12.dp, vertical = 6.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { Sym(deed(m.to), null, 15.dp, if (m.kind == "alat!") alarm else water.soft); Text(m.text.ifEmpty { m.to } + if (m.kind == "alat~" && m.detail.startsWith("Kode ")) " · ${m.detail.lineSequence().first().lowercase()}" else "", Modifier.padding(start = 10.dp).weight(1f), if (m.kind == "alat!") alarm else water.text, style = Type.small, maxLines = 2, overflow = TextOverflow.Ellipsis) }; if (one == m.id && m.detail.isNotBlank()) Box(Modifier.padding(top = 6.dp)) { CodeBox(m.detail, "hasil", 280, true) }; if (m.files.isNotEmpty()) Box(Modifier.padding(top = 6.dp)) { Files(m.files, live, water.text) } } }
    }
}
@Composable fun picture(live: Live, a: Attach): State<ImageBitmap?> = produceState<ImageBitmap?>(null, a.id) { value = withContext(Dispatchers.IO) { runCatching { live.fetch(a)?.readBytes()?.let(::bitmap) }.getOrNull() } }
@Composable
private fun Files(l: List<Attach>, live: Live, tint: Color) { if (l.isEmpty()) return; var big by remember { mutableStateOf<Attach?>(null) }
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { l.forEach { a -> if (a.isImage) { val b by picture(live, a); Box(Modifier.size(150.dp, 110.dp).clip(RoundedCornerShape(12.dp)).background(water.line).press { big = a }) { b?.let { Image(it, a.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } } } else Row(Modifier.clip(RoundedCornerShape(12.dp)).border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Sym(Icons.Rounded.Description, null, 18.dp, tint); Text(a.name, Modifier.padding(start = 8.dp).widthIn(max = 180.dp), tint, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis) } } }
    big?.let { a -> Look(a, live) { big = null } }
}

/** Where you write: to whom, with what, and off. */
@Composable
fun Composer(p: Project, live: Live, slot: String = p.id, foot: Boolean = true, edit: Msg? = null, edited: () -> Unit = {}, down: (() -> Unit)? = null) {
    val quick = p.place == "tanya"; var picking by remember { mutableStateOf(false) }; var calling by remember { mutableStateOf(false) }
    val text = App.drafts[slot].orEmpty(); fun set(t: String) { App.drafts[slot] = t }
    // what's put in from outside leaves you at its end
    var field by remember(slot) { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }; if (field.text != text) field = TextFieldValue(text, TextRange(text.length))
    val typed = Regex("^(?:/\\S+\\s+)*/(\\S*)$").find(text)?.groupValues?.get(1); val every = remember(typed != null || calling) { if (typed != null || calling) App.k.plugins.commands() else emptyList() }
    val fits = if (typed == null) emptyList() else every.filter { it.call.contains(typed, true) }.sortedBy { !it.call.startsWith(typed, true) }.filter { !it.call.equals(typed, true) }
    fun put(c: Plugins.Command) = set(text.dropLast(typed!!.length + 1) + "/${c.call} ")
    val files = remember(p.id) { mutableStateListOf<Attach>() }; var to by remember(p.id) { mutableStateOf("") }; var adding by remember { mutableStateOf(false) }; var whom by remember { mutableStateOf(false) }; var draw by remember { mutableStateOf<Attach?>(null) }
    var copying by remember(p.id) { mutableStateOf<String?>(null) }
    fun take(n: String, k: String, b: ByteArray) { files += live.attach(n, k, b) }
    fun take(l: List<Picked>) { if (copying != null) { App.say("Tunggu file sebelumnya selesai"); return }; App.act { try { l.forEach { x -> copying = x.name; var told = 0L; files += withContext(Dispatchers.IO) { live.attach(x) { n -> if (n - told > 8_000_000) { told = n; copying = "${x.name} · " + if (x.size > 0) "${n * 100 / x.size}%" else Pack.bytes(n) } } } } } finally { copying = null } } }
    val file = attachPicker("*/*", ::take); val photo = attachPicker("image/*", ::take); val camera = cameraPicker(::take)
    // changing a message: what was being written waits
    var aside by remember { mutableStateOf("") }; var sure by remember { mutableStateOf(false) }
    LaunchedEffect(edit?.id) { if (edit != null) { aside = text; set(edit.text); files.clear(); files += edit.files } }
    fun leave() { set(aside); aside = ""; files.clear(); edited() }
    // a keyboard may hand in once more what it was still spelling when it was sent
    // after the first message of a new chat this field is finished, however late the keyboard is
    val off = App.sent; val over = remember(p.id) { booleanArrayOf(false) }
    fun late(t: String) = over[0] || text.isEmpty() && t.isNotBlank() && t.trim() == off[0] && now() - (off[1] as Long) < 3000
    // a folder of this computer that you call by its path: one tap opens it to the AI
    var offer by remember(p.id) { mutableStateOf<java.io.File?>(null) }
    fun send(way: Int = 0) { if (text.isBlank() && files.isEmpty()) return
        if (copying != null) { App.say("Tunggu sampai file selesai disalin"); return }
        if (isDesk) Peek.named(text)?.let { d -> if (d.path !in App.declined && App.k.peek?.covers(d) != true) { offer = d; return } }
        val t = text.trim(); val l = files.toList(); off[0] = t; off[1] = now()
        if (edit != null) { if (!sure && (!quick || p.msgs.dropWhile { it.id != edit.id }.count { it.from == "kamu" } > 1)) sure = true else { sure = false; live.again(edit, t, l, way == 1); leave() }; return }
        if (slot == p.id) { live.say(t, to, l); set(""); files.clear() }
        else App.act { if (p.lead.model.isEmpty()) { App.say("Hubungkan AI dulu di Pengaturan"); return@act }; App.k.trouble(p)?.let { App.say(it); return@act }; if (App.drafts[slot].orEmpty().isBlank() && files.isEmpty()) return@act
            over[0] = true; off[1] = now(); set(""); files.clear(); App.begun(); live.edit { it.copy(title = t.replace(Regex("^(/\\S+\\s+)+"), "").lineSequence().first().trim().take(60).ifEmpty { "Chat" }, made = now()) }; live.say(t, "", l); App.go(Place.Work(p.id)) } }
    val on = (text.isNotBlank() || files.isNotEmpty()) && copying == null; val w = water
    // somebody of the team who can't see gets a picture: say so now, not later
    val blind = files.any { it.isImage } && (p.member(to) ?: p.lead).let { m -> App.model(m.provider, m.model)?.second?.seesImage == false }
    Column(Modifier.fillMaxWidth().then(if (isDesk || !foot) Modifier else Modifier.navigationBarsPadding()).padding(horizontal = 12.dp, vertical = 8.dp).wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 844.dp)) {
        if (edit != null) Row(Modifier.padding(bottom = 6.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(w.glass).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) { Sym(Icons.Rounded.Edit, null, 17.dp, w.accent); Text(if (quick) "Mengedit pesan. Jawaban sesudahnya diganti." else "Mengedit pesan. Pekerjaan sesudahnya diulang.", Modifier.weight(1f).padding(start = 10.dp), w.text, style = Type.small); Tap(Icons.Rounded.Close, "Batal mengedit", w.soft, 18.dp) { leave() } }
        if (fits.isNotEmpty()) Column(Modifier.padding(bottom = 6.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(w.panel).border(1.dp, w.line, RoundedCornerShape(18.dp)).heightIn(max = 236.dp).verticalScroll(rememberScrollState())) { Calls(fits, p) { put(it) } }
        if (blind) Text("${(p.member(to) ?: p.lead).name} hanya membaca teks. " + (p.team.firstOrNull { m -> App.model(m.provider, m.model)?.second?.seesImage == true }?.let { "Kirim ke ${it.name}, yang bisa melihat gambar." } ?: "Tidak ada AI di tim ini yang bisa melihat gambar."), Modifier.padding(start = 8.dp, bottom = 6.dp).press { p.team.firstOrNull { m -> App.model(m.provider, m.model)?.second?.seesImage == true }?.let { to = if (it.lead) "" else it.id } }, w.accent, style = Type.small)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(w.panel).border(1.dp, w.line, RoundedCornerShape(24.dp)).padding(6.dp)) {
            copying?.let { Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { Sym(Icons.Rounded.AttachFile, null, 16.dp, w.accent); Text("Menyalin $it", Modifier.padding(start = 8.dp), w.soft, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
            if (files.isNotEmpty()) LazyRow(Modifier.padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(files.toList(), { it.id }) { a -> Box { if (a.isImage) { val b by picture(live, a); Box(Modifier.size(84.dp, 64.dp).clip(RoundedCornerShape(12.dp)).background(w.line).press { draw = a }) { b?.let { Image(it, a.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }; Sym(Icons.Rounded.Draw, "Coret ${a.name}", 16.dp, Color.White, Modifier.align(Alignment.BottomStart).padding(4.dp)) } } else Row(Modifier.height(64.dp).clip(RoundedCornerShape(12.dp)).background(w.glass).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) { Sym(Icons.Rounded.Description, null, 18.dp, w.soft); Column(Modifier.padding(start = 8.dp, end = 14.dp).widthIn(max = 150.dp)) { Text(a.name, color = w.text, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(Pack.bytes(a.size), color = w.soft, style = Type.tiny) } }
                Box(Modifier.align(Alignment.TopEnd).padding(3.dp).size(22.dp).clip(CircleShape).background(Color(0xB3030F2C)).press { files.remove(a); if (edit == null) live.attached(a).delete() }, Alignment.Center) { Sym(Icons.Rounded.Close, "Buang ${a.name}", 14.dp, Color.White) } } } }
            BasicTextField(field, { if (!late(it.text)) { field = it; set(it.text) } }, Modifier.fillMaxWidth().heightIn(min = 40.dp, max = 190.dp).padding(horizontal = 12.dp, vertical = 9.dp).semantics { contentDescription = "Tulis pesan" }.onPreviewKeyEvent { e ->
                if (isDesk && e.type == KeyEventType.KeyDown && e.key == Key.Enter && !e.isShiftPressed && !e.isCtrlPressed) { if (fits.isNotEmpty() && every.none { it.call.equals(typed, true) }) put(fits[0]) else send(); true }
                else if (isDesk && e.type == KeyEventType.KeyDown && e.key == Key.Tab && fits.isNotEmpty()) { put(fits[0]); true }
                else if (isDesk && e.type == KeyEventType.KeyDown && e.key == Key.V && e.isCtrlPressed) pastedImage()?.let { take("tempelan.png", "image/png", it); true } ?: false else false }, textStyle = Type.body.copy(color = w.text), cursorBrush = SolidColor(w.accent),
                decorationBox = { inner -> Box { if (text.isEmpty()) Text(if (p.busy) "Sela atau tambahkan sesuatu" else if (p.state == "rencana") "Ubah rencananya" else "Tulis pesan", color = w.soft, style = Type.body); inner() } })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Tap(Icons.Rounded.Add, "Lampirkan", w.soft) { adding = true }
                Row(Modifier.weight(1f).padding(start = 2.dp, end = 10.dp), Arrangement.spacedBy(8.dp)) { if (quick) Pill(App.model(p.lead.provider, p.lead.model)?.second?.title?.ifEmpty { null }?.let { it + if (p.lead.effort.isEmpty()) "" else " · ${effortName(p.lead.effort)}" } ?: "Pilih model", tall = 36.dp, ends = true) { picking = true }
                if (p.team.size > 1) Pill("@" + (if (to.isEmpty()) p.lead.name else if (to == "semua") "Semua" else p.nameOf(to)), tall = 34.dp, modifier = Modifier.widthIn(max = 190.dp)) { whom = true } }
                if (down != null) Tap(Icons.Rounded.ArrowDownward, "Ke bawah", w.soft, onClick = down)
                if (p.busy && !on) Tap(Icons.Rounded.Stop, "Berhenti", alarm) { live.tell("henti") } else Box(Modifier.size(42.dp).clip(CircleShape).then(if (on) Modifier.background(w.flow) else Modifier.background(w.glass)).press(on) { send() }, Alignment.Center) { Sym(Icons.Rounded.ArrowUpward, "Kirim", 22.dp, if (on) Color.White else w.soft) }
            }
        }
    }
    offer?.let { d -> Sheet({ offer = null }, "Izinkan AI membaca folder ini?") { Column(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(10.dp)) { Text(d.path, color = w.text, style = Type.head); Text("Anda menyebut folder ini, tetapi AI belum boleh melihatnya. AI hanya bisa membaca. Yang dibaca ikut terkirim ke penyedia modelnya" + (if (p.place == "cloud") ", dan lewat repo GitHub Anda dalam keadaan terkunci." else "."), color = w.soft, style = Type.body)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill("Izinkan dan kirim", Icons.Rounded.FolderOpen, true) { App.open(d.path); offer = null; send() }; Pill("Kirim saja") { App.declined += d.path; offer = null; send() } } } } }
    if (sure && !quick) Sheet({ sure = false }, "Ganti pesan ini?") { val had = p.points.any { it.msg == edit?.id }
        Text("Percakapan sesudahnya terhapus, lalu dikerjakan ulang dari sini. Yang sudah di-push atau dirilis di GitHub tidak ikut berubah.", Modifier.padding(horizontal = 20.dp, vertical = 4.dp), w.soft, style = Type.body)
        Line(Icons.Rounded.Edit, "Ganti, file proyek tetap", "AI melanjutkan dari hasil terakhir") { sure = true; send() }
        if (had) Line(Icons.Rounded.History, "Ganti, file ikut kembali", "Seperti sebelum pesan ini dikirim") { sure = true; send(1) } }
    else if (sure) Sure("Ganti pesan ini?", "Semua pesan dan jawaban sesudahnya terhapus, lalu AI menjawab ulang dari sini.", "Ganti", { sure = false }) { sure = true; send() }
    if (adding) Sheet({ adding = false }, "Lampirkan") { Line(Icons.Rounded.Image, "Foto atau gambar") { adding = false; photo() }; if (camera != null) Line(Icons.Rounded.PhotoCamera, "Kamera") { adding = false; camera() }; Line(Icons.Rounded.AttachFile, "File") { adding = false; file() }; Line(Icons.Rounded.FolderOpen, "Folder perangkat", if (App.settings.folders.isEmpty()) "Beri AI izin membaca isi ${if (isDesk) "PC" else "HP"}, tanpa mengubah" else "${App.settings.folders.size} folder boleh dibaca") { adding = false; App.go(Place.Folders) }; Line(Icons.Rounded.Extension, "Plugin atau skill", "Bisa juga dengan mengetik / di kolom pesan") { adding = false; calling = true } }
    if (calling) Sheet({ calling = false }, "Panggil plugin atau skill") { Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) { Calls(every, p) { set("/${it.call} " + text); calling = false } } }
    if (picking) ModelSheet(false, { picking = false }, p.lead, { e -> App.model(p.lead.provider, p.lead.model)?.let { (x, k) -> change(p, live, p.lead, x, k, e) {} } }) { x, k -> change(p, live, p.lead, x, k, p.lead.effort.takeIf { it in k.efforts }.orEmpty()) {}; picking = false }
    if (whom) Sheet({ whom = false }, "Kirim ke") { p.team.forEach { m -> Line(null, m.name + if (m.lead && !m.name.equals("Ketua", true)) " (Ketua)" else "", (m.role.ifEmpty { null } ?: "").let { r -> listOfNotNull(r.ifEmpty { null }, App.model(m.provider, m.model)?.second?.title).joinToString(" · ") }, on = to == m.id || to.isEmpty() && m.lead) { to = if (m.lead) "" else m.id; whom = false } }; Line(null, "Semua", "Ketua dan yang sedang bekerja", on = to == "semua") { to = "semua"; whom = false } }
    draw?.let { a -> Scribble(live, a, { draw = null }) { b, notes -> val i = files.indexOfFirst { it.id == a.id }; if (i >= 0) files[i] = live.attach(a.name.substringBeforeLast('.') + "-coretan.png", "image/png", b); if (notes.isNotEmpty()) set((text + "\n" + notes).trim()); draw = null } }
}

/** What can be called by its name */
@Composable
private fun Calls(l: List<Plugins.Command>, p: Project, pick: (Plugins.Command) -> Unit) = l.forEach { c ->
    val far = !isDesk && p.place != "cloud" && c.plugin?.servers?.let { s -> s.isNotEmpty() && s.all { it.command.isNotEmpty() } } == true
    Row(Modifier.fillMaxWidth().press { pick(c) }.heightIn(min = 46.dp).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { Sym(if (c.plugin != null) Icons.Rounded.Extension else Icons.Rounded.AutoStories, null, 19.dp, water.accent); Column(Modifier.padding(start = 12.dp)) { Text("/${c.call}", color = water.text, style = Type.action); Text(if (far) "Hanya di PC atau proyek Cloud" else c.about.ifEmpty { "Plugin" }, color = water.soft, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
}

// ---------- the board, the changes, the report ----------

@Composable
private fun Board(p: Project, live: Live) {
    if (p.tasks.isEmpty()) { Column(Modifier.verticalScroll(rememberScrollState())) { Empty("Papan masih kosong", if (p.team.size > 1) "Ketua membuat dan membagi tugas di sini setelah Anda mengirim permintaan." else "Papan dipakai kalau tim berisi lebih dari satu AI.") }; return }
    var one by remember { mutableStateOf<Int?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { items(p.tasks.sortedBy { listOf("kerja", "gabung", "antre", "gagal", "selesai", "batal").indexOf(it.state) }, { it.no }) { t -> Box(Modifier.fillMaxWidth(), Alignment.TopCenter) { Panel(Modifier.widthIn(max = 820.dp).fillMaxWidth()) { Row(Modifier.press { one = t.no }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        val i = p.team.indexOfFirst { it.id == t.member }; Drop(i.coerceAtLeast(0), p.nameOf(t.member), 30.dp, t.state in listOf("kerja", "gabung"))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text("#${t.no} ${t.title}", color = water.text, style = Type.head, maxLines = 2, overflow = TextOverflow.Ellipsis); Text(p.nameOf(t.member) + " · " + when (t.state) { "antre" -> if (t.after.isEmpty()) "Antre" else "Menunggu #${t.after.joinToString(", #")}"; "kerja" -> "Dikerjakan"; "gabung" -> "Digabungkan"; "selesai" -> "Selesai dalam ${length(t.until - t.at)}"; "gagal" -> "Gagal"; else -> "Dibatalkan" }, color = if (t.state == "gagal") alarm else water.soft, style = Type.small) }
        if (t.state in Crew.OPEN) Tap(Icons.Rounded.Close, "Batalkan tugas ${t.no}", water.soft, 20.dp) { live.tell("batal", ref = "${t.no}") } else Sym(if (t.state == "selesai") Icons.Rounded.CheckCircle else Icons.Rounded.Cancel, t.state, 22.dp, if (t.state == "selesai") water.accent else water.soft)
    } } } } }
    p.tasks.firstOrNull { it.no == one }?.let { t -> Sheet({ one = null }, "#${t.no} ${t.title}") { Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(10.dp)) { Text("Tugas", color = water.accent, style = Type.action); Markdown(t.detail); if (t.result.isNotBlank()) { Text("Hasil", color = water.accent, style = Type.action); Markdown(t.result) }; Spacer(Modifier.height(4.dp)) } } }
}
private fun length(ms: Long) = if (ms < 60_000) "${(ms / 1000).coerceAtLeast(1)} detik" else "${ms / 60_000} menit"

@Composable
private fun Changes(p: Project, live: Live, since: Point?, all: () -> Unit) {
    val whole = since == null
    var l by remember(p.id, since?.id) { mutableStateOf(if (whole) live.open else null) }; var why by remember { mutableStateOf<String?>(null) }; val open = remember(p.id) { mutableStateMapOf<String, Boolean>() }; var again by remember { mutableIntStateOf(0) }
    var sent by remember(p.id) { mutableStateOf(if (p.repo.isEmpty()) emptyList() else live.gone) }; var lost by remember { mutableStateOf<String?>(null) }
    // anew when something was done, not with each word
    val mark = p.msgs.count { !it.live && it.kind.startsWith("alat") } to p.base
    LaunchedEffect(p.id, since?.id, mark, again) { try { l = live.changes(since).also { if (whole) live.open = it }; why = null } catch (e: Trouble) { why = e.say } }
    if (whole && p.repo.isNotEmpty()) LaunchedEffect(p.id, p.base, again) { try { sent = live.sent(); lost = null } catch (e: Trouble) { lost = e.say } }
    val x = l; val g = sent
    if (whole && x?.isEmpty() == true && g?.isEmpty() == true) { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { Empty("Belum ada perubahan", "File yang dibuat atau diubah AI muncul di sini, lengkap dengan isinya.") }; return }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        fun mid(key: String, c: @Composable () -> Unit) = item(key) { Box(Modifier.fillMaxWidth(), Alignment.TopCenter) { Box(Modifier.widthIn(max = 820.dp).fillMaxWidth()) { c() } } }
        fun title(key: String, t: String, more: String) = mid(key) { Column(Modifier.padding(start = 4.dp, top = 4.dp)) { Text(t, color = water.accent, style = Type.action); Text(more, color = water.soft, style = Type.small) } }
        if (!whole) mid("sejak") { Row(verticalAlignment = Alignment.CenterVertically) { Text("Sejak sebelum “${since!!.label}”", Modifier.weight(1f), water.soft, style = Type.small, maxLines = 2); Pill("Lihat semua", onClick = all) } }
        if (why != null) mid("galat") { Empty("Belum bisa dimuat", why!!, "Coba lagi") { again++ } }
        else if (x == null) mid("muat") { Loading("Memeriksa file yang sedang dikerjakan…") }
        else if (x.isEmpty()) { if (!whole) mid("kosong") { Empty("Tidak ada perubahan", "Isinya sama dengan titik itu.") } }
        else title("jumlah", if (whole) (if (p.repo.isEmpty()) "File yang berubah" else "Belum dikirim ke GitHub") else "Yang berbeda", "${x.size} file")
        if (why == null) x?.forEach { c -> mid("f:" + c.path) { Panel(Modifier.fillMaxWidth()) { Column { val rows = remember(c) { Lines.diff(c.old, c.new) }; val shown = open[c.path] ?: (x.size <= 2)
            Row(Modifier.fillMaxWidth().press { open[c.path] = !shown }.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(c.path, color = water.text, style = Type.action, maxLines = 2); Text(c.kind + rows.count { it?.sign == '+' }.let { a -> " · +$a −${rows.count { it?.sign == '-' }}" }, color = water.soft, style = Type.small) }; if (c.path.endsWith(".html") && c.new.isNotEmpty()) Tap(Icons.Rounded.Preview, "Pratinjau ${c.path}", water.soft, 20.dp) { preview(c.path.substringAfterLast('/'), c.new) }; Sym(if (shown) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, 20.dp, water.soft) }
            if (shown) { c.image?.let { b -> remember(b) { bitmap(b) }?.let { Image(it, c.path, Modifier.fillMaxWidth().heightIn(max = 320.dp).padding(12.dp)) } }; Diff(rows.map { r -> if (r == null) ' ' to "  ⋯" else r.sign to "${(if (r.b > 0) r.b else r.a).toString().padStart(4)} ${r.sign} ${r.text}" }) } } } } }
        if (whole && p.repo.isNotEmpty()) {
            if (lost != null) mid("galat2") { Empty("Kiriman belum bisa dimuat", lost!!, "Coba lagi") { again++ } }
            else if (g == null) mid("muat2") { Loading("Memuat yang sudah dikirim…") }
            else if (g.isNotEmpty()) title("dikirim", "Sudah di GitHub", "${if (g.size >= 40) "40 kiriman terakhir" else "${g.size} kiriman"} sejak proyek ini dimulai. Ketuk untuk melihat isinya.")
            if (lost == null) g?.forEach { c -> mid("c:" + c.sha) { Panel(Modifier.fillMaxWidth()) { Column { val shown = open[c.sha] == true
                Row(Modifier.fillMaxWidth().press { open[c.sha] = !shown }.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(c.says.lineSequence().first(), color = water.text, style = Type.action, maxLines = 3, overflow = TextOverflow.Ellipsis); Text("${ago(c.at)} · ${c.sha.take(7)}", color = water.soft, style = Type.small) }; if (c.url.startsWith("https://")) Tap(Icons.Rounded.OpenInNew, "Buka ${c.sha.take(7)} di GitHub", water.soft, 18.dp) { openLink(c.url) }; Sym(if (shown) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, if (shown) "Tutup kiriman" else "Lihat kiriman", 20.dp, water.soft) }
                if (shown) Parts(c.sha, live) } } } }
        }
    }
}
@Composable private fun Loading(text: String) = Row(Modifier.padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(16.dp), water.accent, 2.dp); Text(text, Modifier.padding(start = 10.dp), water.soft, style = Type.small) }
/** The files of one commit, each opening by itself */
@Composable private fun Parts(sha: String, live: Live) {
    var l by remember(sha) { mutableStateOf<List<Hub.Piece>?>(null) }; var why by remember(sha) { mutableStateOf<String?>(null) }; var one by remember(sha) { mutableStateOf<String?>(null) }
    LaunchedEffect(sha) { try { l = live.sent(sha); if (l!!.size == 1) one = l!![0].path } catch (e: Trouble) { why = e.say } }
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) { if (why != null) Text(why!!, Modifier.padding(horizontal = 14.dp, vertical = 6.dp), alarm, style = Type.small) else if (l == null) Box(Modifier.padding(horizontal = 10.dp)) { Loading("Memuat isinya…") }
        l?.take(150)?.forEach { f -> Row(Modifier.fillMaxWidth().press { one = if (one == f.path) null else f.path }.padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) { Text(f.path, Modifier.weight(1f), water.text, style = Type.small, maxLines = 2); Text("${f.kind} · +${f.more} −${f.less}", Modifier.padding(start = 10.dp), water.soft, style = Type.small) }
            if (one == f.path) { if (f.patch.isBlank()) Text("Isinya tidak bisa ditampilkan (bukan teks atau terlalu panjang).", Modifier.padding(horizontal = 14.dp, vertical = 4.dp), water.soft, style = Type.small) else Diff(remember(f) { f.patch.lines().map { t -> if (t.startsWith("@@")) ' ' to "  ⋯" else (t.firstOrNull() ?: ' ') to t } }) } }
        l?.let { if (it.size > 150) Text("dan ${it.size - 150} file lagi", Modifier.padding(horizontal = 14.dp, vertical = 4.dp), water.soft, style = Type.small) } }
}
@Composable private fun Diff(rows: List<Pair<Char, String>>) { if (rows.isEmpty()) return
    Column(Modifier.fillMaxWidth().background(if (water.dark) Color(0x66020A1E) else Color(0x80FFFFFF)).horizontalScroll(rememberScrollState()).padding(vertical = 8.dp)) { rows.take(400).forEach { (c, t) -> Text(t, Modifier.background(when (c) { '+' -> Color(0x3316C6FF); '-' -> Color(0x26FF7A8A); else -> Color.Transparent }).padding(horizontal = 10.dp), if (c == '+' || c == '-') water.text else water.soft, style = Type.code, softWrap = false) }; if (rows.size > 400) Text("  …dan ${rows.size - 400} baris lagi", color = water.soft, style = Type.code) } }
@Composable
private fun Results(p: Project, live: Live) {
    var big by remember { mutableStateOf<Attach?>(null) }; var pull by remember { mutableStateOf<Shipped?>(null) }; val last = p.msgs.lastOrNull { it.kind == "laporan" }
    if (last == null && p.shipped.isEmpty() && p.shots.isEmpty()) { Column(Modifier.verticalScroll(rememberScrollState())) { Empty("Belum ada laporan", "Setelah pekerjaan selesai, Ketua menulis di sini siapa mengerjakan apa, yang sudah diuji, foto layarnya, dan versi yang dirilis.") }; return }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp).wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 820.dp)) {
        if (p.shipped.isNotEmpty()) Group("Rilis") { p.shipped.asReversed().forEach { s -> Column(Modifier.padding(14.dp), Arrangement.spacedBy(8.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(s.tag, color = water.text, style = Type.head); Text(ago(s.at) + if (s.files.isEmpty()) "" else " · " + s.files.joinToString(), color = water.soft, style = Type.small, maxLines = 2) }; Tag(if (s.pulled) "Ditarik" else if (s.trial) "Coba" else "Stabil", if (s.trial || s.pulled) water.soft else water.accent) }
            if (!s.pulled) Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { if (s.trial) Pill("Jadikan stabil", Icons.Rounded.Verified, true) { App.act { live.settle(s.tag); App.say("${s.tag} sekarang stabil") } }; Pill("Buka dan unduh", Icons.Rounded.Download) { openLink(s.url) }; Pill("Tarik", Icons.Rounded.Undo) { pull = s } } } } }
        if (p.shots.isNotEmpty()) Group("Foto hasil uji") { Row(Modifier.horizontalScroll(rememberScrollState()).padding(14.dp), Arrangement.spacedBy(10.dp)) { p.shots.asReversed().forEach { a -> val b by picture(live, a); Column(Modifier.width(150.dp).press { big = a }) { Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(12.dp)).background(water.line), Alignment.Center) { b?.let { Image(it, a.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } }; Text(a.name, Modifier.padding(top = 6.dp), water.soft, style = Type.small, maxLines = 2, overflow = TextOverflow.Ellipsis) } } } }
        if (last != null) Group("Laporan terakhir") { Column(Modifier.padding(14.dp), Arrangement.spacedBy(8.dp)) { Text(ago(last.at), color = water.soft, style = Type.small); Markdown(last.text) } }
        if (p.tasks.isNotEmpty()) Group("Siapa mengerjakan apa") { Column(Modifier.padding(14.dp), Arrangement.spacedBy(8.dp)) { p.team.forEachIndexed { i, m -> val t = p.tasks.filter { it.member == m.id }; if (t.isNotEmpty()) Row { Drop(i, m.name, 24.dp); Column(Modifier.padding(start = 10.dp)) { Text(m.name, color = water.text, style = Type.action); t.forEach { Text("#${it.no} ${it.title} · ${it.state}", color = water.soft, style = Type.small) } } } } } }
    }
    big?.let { Look(it, live) { big = null } }
    pull?.let { s -> Sure("Tarik ${s.tag}?", "Rilis ini hilang dari halaman publik dan tidak bisa diunduh lagi. Rilisnya tersimpan sebagai draf di GitHub, jadi masih bisa dikembalikan dari sana.", "Tarik", { pull = null }) { App.act { live.pull(s.tag); App.say("${s.tag} ditarik") } } }
}
/** A picture as large as the window */
@Composable
fun Look(a: Attach, live: Live, close: () -> Unit) { OnBack(true, close); val b by picture(live, a); Over { Box(Modifier.fillMaxSize().background(Color(0xE6030F2C)).quiet(close), Alignment.Center) { b?.let { Image(it, a.name, Modifier.fillMaxSize().padding(24.dp), contentScale = ContentScale.Fit) } ?: Wait(); Text(a.name, Modifier.align(Alignment.BottomCenter).then(if (isDesk) Modifier else Modifier.navigationBarsPadding()).padding(16.dp), Color.White, style = Type.small) } } }
