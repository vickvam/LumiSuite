package lumi.assistant.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import lumi.assistant.inti.*

val TABS: List<Pair<ImageVector, String>> = listOf(Icons.Rounded.Folder to "Proyek", Icons.Rounded.QuestionAnswer to "Tanya", Icons.Rounded.Extension to "Plugin", Icons.Rounded.Settings to "Pengaturan")

/** The pages, in a window of any width: a menu at the left where there's room, tabs below where there isn't. */
@Composable
fun Shell(ground: Boolean = true) {
    val keep = androidx.compose.runtime.saveable.rememberSaveableStateHolder(); val place = App.places.lastOrNull()
    // a page that was left opens from its top the next time
    val were = remember { mutableSetOf<String>() }; val open = App.places.map { it.toString() }; LaunchedEffect(open) { (were - open.toSet()).forEach { keep.removeState(it) }; were.clear(); were += open }
    OnBack(App.places.isNotEmpty() || App.tab != 0) { if (App.places.isNotEmpty()) App.back() else App.open(0) }
    BoxWithConstraints(Modifier.fillMaxSize().then(if (ground) Modifier.backdrop(place == null && App.tab == 0) else Modifier)) {
        val wide = maxWidth >= 720.dp; val names = maxWidth >= 1080.dp
        Row(Modifier.fillMaxSize()) {
            if (wide) Rail(names)
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Box(Modifier.weight(1f)) { keep.SaveableStateProvider(place?.toString() ?: "tab${App.tab}-${App.top}") { when (place) {
                    null -> when (App.tab) { 0 -> ProjectsPage(false); 1 -> ProjectsPage(true); 2 -> PluginsPage(); else -> SetupPage() }
                    is Place.Work -> WorkPage(place.id); is Place.New -> NewPage(place.from); Place.Setup -> SetupPage(); is Place.Keys -> KeysPage(place.provider); Place.Teams -> TeamsPage()
                } } }
                if (!App.online) Row(Modifier.fillMaxWidth().background(Color(0xFF26364F)).padding(vertical = 4.dp), Arrangement.Center, Alignment.CenterVertically) { Sym(Icons.Rounded.CloudOff, null, 14.dp, Color.White); Text("Anda sedang offline. Riwayat tetap bisa dibaca", Modifier.padding(start = 7.dp), Color.White, style = Type.tiny) }
                if (!wide && place == null) Tabs()
            }
        }
        Said(Modifier.align(Alignment.BottomCenter))
    }
}
@Composable
private fun Said(m: Modifier) {
    val s = App.said ?: return; LaunchedEffect(s) { delay(if (s.length > 60) 5200 else 2600); if (App.said == s) App.said = null }
    Text(s, m.then(if (isDesk) Modifier else Modifier.navigationBarsPadding()).padding(bottom = 86.dp, start = 24.dp, end = 24.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xF20E3C8C)).press { App.said = null }.padding(horizontal = 18.dp, vertical = 10.dp), Color.White, style = Type.action)
}
@Composable
private fun Rail(names: Boolean) = Column(Modifier.width(if (names) 208.dp else 72.dp).fillMaxHeight().then(if (isDesk) Modifier else Modifier.statusBarsPadding()).padding(horizontal = 10.dp, vertical = 12.dp), Arrangement.spacedBy(4.dp)) {
    TABS.forEachIndexed { i, (icon, name) -> val on = App.tab == i; val need = i == 0 && App.projects.any { it.state in listOf("tunggu", "rencana") }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).then(if (on) Modifier.background(water.flow) else Modifier).press { App.open(i) }.height(44.dp).semantics { contentDescription = name }.padding(horizontal = 15.dp), verticalAlignment = Alignment.CenterVertically) { Sym(icon, null, 22.dp, if (on) Color.White else water.soft); if (names) Text(name, Modifier.weight(1f).padding(start = 14.dp), if (on) Color.White else water.text, style = Type.head, maxLines = 1); if (need) Box(Modifier.size(8.dp).clip(CircleShape).background(if (on) Color.White else water.accent)) } }
    if (names) { val open = App.projects.filter { it.place != "tanya" }.take(8); if (open.isNotEmpty()) { Text("Terakhir", Modifier.padding(start = 15.dp, top = 18.dp, bottom = 4.dp), water.soft, style = Type.tiny); open.forEach { p -> val here = (App.places.lastOrNull() as? Place.Work)?.id == p.id
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).then(if (here) Modifier.background(water.glass) else Modifier).press { App.places.clear(); App.tab = 0; App.go(Place.Work(p.id)) }.padding(horizontal = 15.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Text(p.title, Modifier.weight(1f), if (here) water.text else water.soft, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis); if (p.busy) Box(Modifier.size(7.dp).clip(CircleShape).background(water.accent)) } } } }
}
@Composable
private fun Tabs() = Row(Modifier.fillMaxWidth().navigationBarsPadding().height(62.dp), Arrangement.SpaceAround, Alignment.CenterVertically) {
    TABS.forEachIndexed { i, (icon, name) -> val on = App.tab == i; Column(Modifier.weight(1f).fillMaxHeight().quiet { App.open(i) }, Arrangement.Center, Alignment.CenterHorizontally) { Box(Modifier.width(56.dp).height(30.dp).clip(CircleShape).then(if (on) Modifier.background(water.flow) else Modifier), Alignment.Center) { Sym(icon, null, 22.dp, if (on) Color.White else water.soft) }; Text(name, Modifier.padding(top = 3.dp), if (on) water.text else water.soft, style = Type.tiny, maxLines = 1) } }
}

/** All projects, or all quick questions */
@Composable
fun ProjectsPage(quick: Boolean) {
    var find by remember { mutableStateOf("") }; var menu by remember { mutableStateOf<Project?>(null) }; var naming by remember { mutableStateOf<Project?>(null) }
    val picked = remember { mutableStateListOf<String>() }; var choosing by remember { mutableStateOf(false) }; var sure by remember { mutableStateOf<List<Project>?>(null) }; var asking by remember { mutableStateOf(false) }
    val all = App.projects.filter { (it.place == "tanya") == quick }
    // in the titles, and in what was said
    val seen = remember(all, find) { if (find.isBlank()) all else all.filter { p -> p.title.contains(find, true) || p.repo.contains(find, true) || p.msgs.any { !it.kind.startsWith("alat") && it.text.contains(find, true) } } }
    OnBack(choosing) { choosing = false; picked.clear() }
    Column(Modifier.fillMaxSize()) {
        Header(if (choosing) "${picked.size} dipilih" else if (quick) "Tanya cepat" else "Proyek") {
            if (choosing) { Tap(Icons.Rounded.SelectAll, "Pilih semua") { if (picked.size == seen.size) picked.clear() else { picked.clear(); picked += seen.map { it.id } } }; Tap(Icons.Rounded.Delete, "Hapus", on = picked.isNotEmpty()) { sure = seen.filter { it.id in picked } }; Tap(Icons.Rounded.Close, "Selesai memilih") { choosing = false; picked.clear() } }
            else { if (!quick) Tap(Icons.Rounded.Groups, "Template tim") { App.go(Place.Teams) }; if (all.isNotEmpty()) Tap(Icons.Rounded.Checklist, "Pilih beberapa") { choosing = true } }
        }
        if (all.isEmpty()) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            if (quick) Empty("Tanya apa saja", "Chat biasa tanpa folder proyek. Tiap percakapan mulai dari nol, dan AI bisa mencari di web.", "Tanya sekarang") { asking = true }
            else { Empty("Mulai proyek pertama", "Pilih repo GitHub atau buat yang baru, susun tim AI, lalu tulis yang Anda mau. LumiAssistant mengerjakannya sampai push, build, dan rilis.", "Proyek baru") { App.go(Place.New()) }; First() }
        } else {
            Row(Modifier.padding(horizontal = 14.dp).padding(bottom = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Field(find, { find = it }, "Cari judul atau isi", Modifier.weight(1f), icon = Icons.Rounded.Search) { if (find.isNotEmpty()) Sym(Icons.Rounded.Close, "Kosongkan", 20.dp, water.soft, Modifier.press { find = "" }) }; Pill(if (quick) "Tanya" else "Proyek baru", Icons.Rounded.Add, true, tall = 44.dp) { if (quick) asking = true else App.go(Place.New()) } }
            if (seen.isEmpty()) Empty("Tidak ada yang cocok", "Coba kata lain.") else LazyVerticalGrid(GridCells.Adaptive(300.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(seen, { it.id }) { p -> Card(p, if (choosing) p.id in picked else null, find, { if (choosing) { if (!picked.remove(p.id)) picked += p.id } else App.go(Place.Work(p.id)) }) { menu = p } }
            }
        }
    }
    menu?.let { p -> Sheet({ menu = null }, p.title) { Line(Icons.Rounded.Edit, "Ganti nama") { menu = null; naming = p }; Line(Icons.Rounded.IosShare, "Ekspor percakapan", "Berkas Markdown (.md)") { menu = null; App.k.live(p.id)?.let { saveText(p.title.replace(Regex("[^\\w -]"), "").trim().ifEmpty { "proyek" } + ".md", it.export()) } }; Line(Icons.Rounded.Checklist, "Pilih") { menu = null; choosing = true; picked += p.id }; Line(Icons.Rounded.Delete, "Hapus", tint = alarm) { menu = null; sure = listOf(p) } } }
    naming?.let { p -> Name("Ganti nama", p.title, "Nama proyek", { naming = null }) { n -> App.k.live(p.id)?.edit { it.copy(title = n) } } }
    sure?.let { l -> Sure(if (l.size == 1) "Hapus “${l[0].title}”?" else "Hapus ${l.size} ${if (quick) "percakapan" else "proyek"}?", "Percakapan, papan tugas, dan salinan file di perangkat ini terhapus. Repo dan rilis di GitHub tidak ikut terhapus. Yang sedang berjalan dihentikan.", "Hapus", { sure = null }) { l.forEach { App.k.remove(it.id) }; choosing = false; picked.clear() } }
    if (asking) AskSheet { asking = false }
}
/** What's needed before the first project, and what's done of it */
@Composable
private fun First() = Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp).wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 560.dp)) {
    App.turn; val hub = App.k.key("github") != null; val ai = App.providers.any { App.k.ready(it) && it.kind != "claudecode" } || App.providers.any { it.kind == "claudecode" && App.k.ready(it) }
    Panel(Modifier.fillMaxWidth()) { Column(Modifier.padding(vertical = 6.dp)) {
        Line(if (hub) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, "Hubungkan GitHub", if (hub) "Terhubung" else "Untuk push, build, dan rilis", tint = if (hub) water.accent else water.text) { App.go(Place.Keys("github")) }
        Line(if (ai) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, "Hubungkan AI", if (ai) "Siap dipakai" else "Langganan ChatGPT atau Claude, atau API key", tint = if (ai) water.accent else water.text) { App.open(3) }
    } }
}
@Composable
private fun Card(p: Project, picked: Boolean?, find: String, go: () -> Unit, menu: () -> Unit) = Panel(Modifier.fillMaxWidth()) {
    Column(Modifier.fillMaxWidth().press(hold = menu, onClick = go).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (picked != null) Sym(if (picked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, if (picked) "Terpilih" else "Belum terpilih", 22.dp, if (picked) water.accent else water.soft, Modifier.padding(end = 0.dp))
            Column(Modifier.weight(1f).padding(start = if (picked != null) 10.dp else 0.dp)) { Text(p.title, color = water.text, style = Type.head, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(if (p.place == "tanya") ago(p.changed) else listOfNotNull(p.repo.ifEmpty { null } ?: p.folder.substringAfterLast('/').substringAfterLast('\\').ifEmpty { "Tanpa repo" }, ago(p.changed)).joinToString(" · "), color = water.soft, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            if (picked == null) Tap(Icons.Rounded.MoreVert, "Menu ${p.title}", water.soft, 20.dp, onClick = menu)
        }
        if (p.place != "tanya" && p.team.size > 1 && p.busy) River(p, Modifier.padding(top = 8.dp))
        val hit = if (find.isBlank()) null else p.msgs.firstOrNull { !it.kind.startsWith("alat") && it.text.contains(find, true) }?.text?.let { t -> val i = t.indexOf(find, ignoreCase = true); "…" + t.substring((i - 30).coerceAtLeast(0), (i + 70).coerceAtMost(t.length)).replace('\n', ' ') + "…" }
        (hit ?: p.msgs.lastOrNull { (it.kind == "" || it.kind == "laporan" || it.kind == "rencana") && it.text.isNotBlank() }?.text?.replace(Regex("[#*`>|]"), "")?.replace('\n', ' ')?.trim())?.let { Text(it, Modifier.padding(top = 8.dp), water.soft, style = Type.small, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            val need = p.state in listOf("tunggu", "rencana", "galat")
            Text(stateOf(p), Modifier.weight(1f), if (p.state == "galat") alarm else if (need || p.busy) water.accent else water.soft, style = Type.tiny, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (p.place != "tanya") { Tag(if (p.place == "cloud") "Cloud" else here, icon = if (p.place == "cloud") Icons.Rounded.Cloud else if (isDesk) Icons.Rounded.Computer else Icons.Rounded.PhoneAndroid); Row { p.team.forEachIndexed { i, m -> Box(Modifier.padding(start = if (i == 0) 0.dp else 1.dp)) { Drop(i, m.name, 20.dp) } } } }
        }
    }
}
/** A model, and off you go */
@Composable
private fun AskSheet(close: () -> Unit) {
    val last = App.projects.firstOrNull { it.place == "tanya" }?.team?.firstOrNull(); var m by remember { mutableStateOf(last?.let { Triple(it.provider, it.model, it.effort) } ?: firstModel()?.let { Triple(it.first.id, it.second.id, "") }) }; var picking by remember { mutableStateOf(false) }; var text by remember { mutableStateOf("") }
    Sheet(close, "Tanya cepat") { Column(Modifier.padding(horizontal = 18.dp), Arrangement.spacedBy(10.dp)) {
        Field(text, { text = it }, "Tulis pertanyaan Anda", Modifier.fillMaxWidth(), lines = 8)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Pill(m?.let { t -> App.model(t.first, t.second)?.second?.title } ?: "Pilih model", Icons.Rounded.AutoAwesome) { picking = true }
            Pill("Tanya", Icons.AutoMirrored.Rounded.Send, true, on = text.isNotBlank() && m != null) { val t = m!!; val p = Project(newId(), text.lineSequence().first().take(60), "tanya", team = listOf(Member("m" + newId(5), App.model(t.first, t.second)?.second?.title ?: "AI", "", t.first, t.second, t.third, "", true))); val words = text; close()
                App.act { App.k.trouble(p)?.let { App.say(it); return@act }; val l = App.k.create(p); App.tab = 1; App.go(Place.Work(p.id)); l.say(words) } } }
        Spacer(Modifier.height(4.dp))
    } }
    if (picking) ModelSheet(false, { picking = false }) { p, x -> m = Triple(p.id, x.id, ""); picking = false }
}
fun firstModel(): Pair<Provider, Model>? = App.providers.filter { App.k.ready(it) && (it.kind != "claudecode" || isDesk) }.firstNotNullOfOrNull { p -> p.models.firstOrNull { it.writes }?.let { p to it } }
