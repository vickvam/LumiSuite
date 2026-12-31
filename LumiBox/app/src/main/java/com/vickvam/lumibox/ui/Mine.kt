package com.vickvam.lumibox.ui

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vickvam.lumibox.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val here = LazyListState()
fun mineTop() = here.requestScrollToItem(0)

/** Opens a video of the phone, and keeps it in "Film di HP". */
@Composable
fun rememberOpener(): () -> Unit {
    val ctx = LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) { runCatching { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }; openFile(ctx, u, true) } }
    return { runCatching { pick.launch(arrayOf("video/*")) }.onFailure { Now.say("HP ini tidak punya pemilih berkas") } }
}
fun nameOf(ctx: android.content.Context, u: Uri): String = runCatching { ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull() ?: "Video"
fun openFile(ctx: android.content.Context, u: Uri, keep: Boolean) { val l = Local(u.toString(), nameOf(ctx, u).substringBeforeLast('.').ifEmpty { "Video" }); if (keep) Store.files { all -> (listOf(l) + all.filter { it.uri != l.uri }).take(100) }; Now.file(l) }

@Composable
fun MinePage(nav: Nav) {
    val m = Store.mine
    val open = rememberOpener()
    var who by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Header("Saya") { Tap(Icons.Rounded.Search, "Cari") { nav.go(Place.Find) }; Tap(Icons.Rounded.Settings, "Pengaturan") { nav.go(Place.Setup) } }
        LazyColumn(Modifier.fillMaxSize(), here, PaddingValues(bottom = BELOW)) {
            item("me") { Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Ganti profil") { who = true }.padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) { Face(Store.me, 78.dp); Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) { Text(Store.me.name, color = water.text, style = Type.big); Sym(Icons.Rounded.ExpandMore, "Ganti profil", 24.dp) } } }
            item("own") {
                Panel(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) { Column {
                    val got = Downloads.all.count { it.done }; val coming = Downloads.all.size - got
                    Entry(Icons.Rounded.Download, "Unduhan", if (Downloads.all.isEmpty()) "Untuk ditonton tanpa internet" else listOfNotNull(if (got > 0) "$got siap ditonton" else null, if (coming > 0) "$coming berjalan" else null).joinToString("  ·  ")) { nav.go(Place.Own("downloads")) }
                    Entry(Icons.Rounded.FolderOpen, "Film di HP", if (Store.people.files.isEmpty()) "Buka video dari penyimpanan" else "${Store.people.files.size} video") { if (Store.people.files.isEmpty()) open() else nav.go(Place.Own("files")) }
                    Entry(Icons.Rounded.History, "Riwayat", if (m.seen.isEmpty()) "Belum ada yang ditonton" else "${m.seen.size} judul") { nav.go(Place.Own("history")) }
                } }
            }
            val liked = m.liked.seen(); val list = m.list.seen()
            if (liked.isNotEmpty()) item("liked") { ShelfRow(Shelf("Yang Anda sukai", liked), nav) { nav.go(Place.Own("liked")) } }
            if (list.isNotEmpty()) item("list") { ShelfRow(Shelf("Daftar Saya", list), nav) { nav.go(Place.Own("list")) } }
            val going = Store.going.map { it.film }.seen()
            if (going.isNotEmpty()) item("going") { ShelfRow(Shelf("Lanjutkan Menonton", going), nav) }
            if (list.isEmpty()) item("none") { Text("Ketuk + di film mana pun untuk menyimpannya di Daftar Saya.", Modifier.padding(horizontal = 30.dp, vertical = 26.dp).fillMaxWidth(), water.soft, style = Type.body, textAlign = TextAlign.Center) }
        }
    }
    if (who) Sheet({ who = false }, "Ganti profil") { Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(16.dp)) { Store.people.all.forEach { p -> Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable { who = false; if (p.id != Store.me.id) People.enter(p) }.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) { Face(p, 66.dp); Text(p.name, Modifier.padding(top = 7.dp), if (p.id == Store.me.id) water.accent else water.text, style = Type.action) } } }; Line(Icons.Rounded.Edit, "Kelola profil") { who = false; nav.go(Place.People) } }
}
@Composable private fun Entry(icon: ImageVector, name: String, sub: String, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(38.dp).clip(CircleShape).background(water.flow), Alignment.Center) { Sym(icon, null, 20.dp, Color.White) }; Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text(name, color = water.text, style = Type.head); Text(sub, color = water.soft, style = Type.small) }; Sym(Icons.Rounded.ChevronRight, null, 22.dp, water.soft) }

@Composable
fun OwnPage(which: String, nav: Nav) = when (which) {
    "downloads" -> DownloadsPage(nav)
    "list" -> Column(Modifier.fillMaxSize()) { Header("Daftar Saya", nav.back); Grid(Store.mine.list.seen(), nav) { Empty("Daftar masih kosong", "Ketuk + di film atau serial yang ingin Anda tonton nanti.") } }
    "liked" -> Column(Modifier.fillMaxSize()) { Header("Yang Anda sukai", nav.back); Grid(Store.mine.liked.seen(), nav) { Empty("Belum ada", "Film yang Anda beri jempol muncul di sini.") } }
    "files" -> FilesPage(nav)
    else -> HistoryPage(nav)
}

@Composable
private fun FilesPage(nav: Nav) {
    val open = rememberOpener()
    Column(Modifier.fillMaxSize()) {
        Header("Film di HP", nav.back) { Tap(Icons.Rounded.Add, "Buka video", onClick = open) }
        if (Store.people.files.isEmpty()) Empty("Belum ada video", "Video yang Anda buka dari penyimpanan HP muncul di sini.", "Buka video", open)
        else LazyColumn(contentPadding = PaddingValues(bottom = BELOW)) { items(Store.people.files, { it.uri }) { l -> Row(Modifier.fillMaxWidth().clickable { Now.file(l) }.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.width(96.dp).aspectRatio(16f / 9).clip(RoundedCornerShape(10.dp)).background(water.flow), Alignment.Center) { Sym(Icons.Rounded.Movie, null, 26.dp, Color.White) }; Text(l.name, Modifier.weight(1f).padding(horizontal = 12.dp), water.text, style = Type.head, maxLines = 2, overflow = TextOverflow.Ellipsis); Tap(Icons.Rounded.Close, "Hapus dari daftar", water.soft, 20.dp) { Store.files { all -> all.filter { it.uri != l.uri } } } } }
            item { Text("Menghapus di sini tidak menghapus berkasnya.", Modifier.padding(20.dp).fillMaxWidth(), water.soft, style = Type.small, textAlign = TextAlign.Center) } }
    }
}

@Composable
private fun HistoryPage(nav: Nav) {
    val seen = Store.mine.seen
    Column(Modifier.fillMaxSize()) {
        Header("Riwayat", nav.back)
        if (seen.isEmpty()) Empty("Belum ada yang ditonton", "Film yang Anda putar tercatat di sini, hanya di HP ini.")
        else LazyColumn(contentPadding = PaddingValues(bottom = BELOW)) { items(seen, { it.film.id }) { s -> Row(Modifier.fillMaxWidth().clickable { nav.open(s.film) }.padding(start = 16.dp, end = 4.dp, top = 7.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(118.dp).aspectRatio(16f / 9).clip(RoundedCornerShape(10.dp))) { Cover(s.film.wide ?: s.film.poster, Modifier.fillMaxSize(), RoundedCornerShape(0.dp), s.film.title); Fill(if (s.done) 1f else s.part, Modifier.align(Alignment.BottomCenter)) }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text(s.film.title, color = water.text, style = Type.head, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(listOfNotNull(s.episode?.let { mark(s.season, it) }, if (s.done) "Selesai" else left(s)).joinToString("  ·  "), color = water.soft, style = Type.small); Text(java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.forLanguageTag("id")).format(java.util.Date(s.on)), color = water.soft, style = Type.small) }
            Tap(Icons.Rounded.Close, "Hapus dari riwayat", water.soft, 20.dp) { Store.forget(s.film.id) }
        } } }
    }
}

// ---------- downloads ----------

@Composable
private fun DownloadsPage(nav: Nav) {
    val all = Downloads.all
    var picked by remember { mutableStateOf<Set<String>?>(null) }
    BackHandler(picked != null) { picked = null }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        Header(if (picked == null) "Unduhan" else "${picked!!.size} dipilih", { if (picked != null) picked = null else nav.back() }) {
            if (picked != null) { Tap(Icons.Rounded.DoneAll, "Pilih semua") { picked = all.map { it.key }.toSet() }; Tap(Icons.Rounded.Delete, "Hapus yang dipilih") { Downloads.remove(picked!!); picked = null } }
            else if (all.isNotEmpty()) Tap(Icons.Rounded.Edit, "Pilih unduhan") { picked = emptySet() }
        }
        if (all.isEmpty()) { Empty("Belum ada unduhan", "Ketuk Download di film atau episode. Setelah itu bisa ditonton tanpa internet.", "Cari film") { nav.go(Place.Find) }; return@Column }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = BELOW)) {
            item("room") { Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Text(if (Downloads.waiting && all.any { !it.done }) "Menunggu Wi-Fi  ·  bisa diubah di Pengaturan" else "Memakai ${bytes(Downloads.used)}", color = water.soft, style = Type.small); Row(Modifier.clip(CircleShape).clickable { Store.set { it.copy(smart = !it.smart) } }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) { Sym(Icons.Rounded.AutoAwesome, null, 15.dp, if (Store.settings.smart) water.accent else water.soft); Text("Unduhan pintar: ${if (Store.settings.smart) "Aktif" else "Mati"}", Modifier.padding(start = 6.dp), if (Store.settings.smart) water.accent else water.soft, style = Type.action) } } }
            all.groupBy { it.film.id }.forEach { (_, group) ->
                val f = group.first().film
                if (f.series) item("s ${f.id}") { Text(f.title, Modifier.fillMaxWidth().clickable { nav.open(f) }.padding(start = 16.dp, top = 16.dp, bottom = 4.dp), water.text, style = Type.title) }
                items(group.sortedWith(compareBy({ it.season }, { it.episode?.number ?: 0 })), { it.key }) { s -> DownloadRow(s, picked, { k -> picked = picked.orEmpty().let { if (k in it) it - k else it + k } }, nav) { scope.launch { Now.say("Menyalin ke galeri…"); Now.say(if (Gallery.copy(s)) "Ada di galeri, folder LumiBox" else "Gagal menyalin ke galeri") } } }
            }
        }
    }
}
@Composable
private fun DownloadRow(s: Saved, picked: Set<String>?, pick: (String) -> Unit, nav: Nav, copy: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val now = Downloads.busy == s.key
    val seen = Store.seen(s.film.id, s.episode?.id)
    Row(Modifier.fillMaxWidth().combinedClickable(onLongClick = { pick(s.key) }) { if (picked != null) pick(s.key) else if (s.done) nav.play(s.film, s.episode, s.season) else if (s.paused || s.problem != null) Downloads.resume(s.key) else Downloads.pause(s.key) }.padding(start = 16.dp, end = 4.dp, top = 7.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        if (picked != null) Sym(if (s.key in picked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, if (s.key in picked) "Dipilih" else "Belum dipilih", 24.dp, if (s.key in picked) water.accent else water.soft, Modifier.padding(end = 0.dp))
        Box(Modifier.padding(start = if (picked != null) 12.dp else 0.dp).width(118.dp).aspectRatio(16f / 9).clip(RoundedCornerShape(10.dp)), Alignment.Center) { Cover(s.episode?.picture ?: s.film.wide ?: s.film.poster, Modifier.fillMaxSize(), RoundedCornerShape(0.dp), s.film.title); if (s.done) Box(Modifier.size(32.dp).clip(CircleShape).background(Color(0x99041A45)), Alignment.Center) { Sym(Icons.Rounded.PlayArrow, null, 20.dp, Color.White) }; if (seen != null && s.done) Fill(if (seen.done) 1f else seen.part, Modifier.align(Alignment.BottomCenter)) }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(s.episode?.let { "${it.number}. ${it.title}" } ?: s.film.title, color = water.text, style = Type.head, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(when { s.done -> listOf(if (s.episode != null) s.season else "", bytes(s.size), if (s.height > 0) "${s.height}p" else "").filter { it.isNotEmpty() }.joinToString("  ·  "); s.problem != null -> s.problem; s.paused -> "Dijeda"; now -> "${(Downloads.progress * 100).toInt()}% dari ${bytes(s.size)}"; Downloads.waiting -> "Menunggu Wi-Fi"; !Store.online -> "Menunggu internet"; else -> "Menunggu giliran" }, color = if (s.problem != null) alarm else water.soft, style = Type.small)
            if (now) Fill(Downloads.progress, Modifier.padding(top = 6.dp))
        }
        if (picked == null) Tap(Icons.Rounded.MoreVert, "Menu", water.soft, 20.dp) { menu = true }
    }
    if (menu) Sheet({ menu = false }, s.episode?.title ?: s.film.title) {
        Line(Icons.Rounded.Movie, "Halaman ${if (s.film.series) "serial" else "film"}") { menu = false; nav.open(s.film) }
        if (s.done && Gallery.can && s.copy == null) Line(Icons.Rounded.PhotoLibrary, "Salin ke galeri", "Supaya bisa dibuka aplikasi lain. Memakai ruang ${bytes(s.size)} lagi") { menu = false; copy() }
        if (!s.done) Line(if (s.paused || s.problem != null) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, if (s.paused || s.problem != null) "Lanjutkan" else "Jeda") { menu = false; if (s.paused || s.problem != null) Downloads.resume(s.key) else Downloads.pause(s.key) }
        Line(Icons.Rounded.Delete, if (s.done) "Hapus unduhan" else "Batalkan") { menu = false; Downloads.remove(listOf(s.key)) }
    }
}

// ---------- search ----------

@Composable
fun FindPage(nav: Nav) {
    var words by rememberSaveable { mutableStateOf("") }
    var found by remember { mutableStateOf<List<Film>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var again by remember { mutableIntStateOf(0) }
    val popular = remember { Load.of("popular") { Catalog.source.popular() } }.wake()
    val focus = remember { FocusRequester() }
    val keys = LocalSoftwareKeyboardController.current
    var fresh by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(Unit) { if (fresh) { fresh = false; delay(120); runCatching { focus.requestFocus() } } }
    LaunchedEffect(words, again, Store.online) {
        val q = words.trim(); problem = null
        if (q.isEmpty()) { found = null; return@LaunchedEffect }
        delay(320)
        runCatching { kotlinx.coroutines.withTimeout(20_000) { Catalog.source.search(q) } }.onSuccess { found = it }.onFailure { if (it is kotlinx.coroutines.CancellationException && it !is kotlinx.coroutines.TimeoutCancellationException) throw it; found = null; problem = whyNot(it) }
    }
    val keep = Nav({ if (words.isNotBlank()) Store.searched(words.trim()); keys?.hide(); nav.go(it) }, nav.back, nav.menu, { a, b, c -> if (words.isNotBlank()) Store.searched(words.trim()); keys?.hide(); nav.play(a, b, c) }, nav.download, nav.rate)
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.statusBarsPadding().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Tap(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", onClick = nav.back)
            Row(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(23.dp)).background(water.glass).border(1.dp, water.line, RoundedCornerShape(23.dp)).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Sym(Icons.Rounded.Search, null, 20.dp, water.soft)
                Box(Modifier.weight(1f).padding(horizontal = 10.dp)) { if (words.isEmpty()) Text("Film, serial, genre, pemeran", color = water.soft, style = Type.body); BasicTextField(words, { words = it.take(80) }, Modifier.fillMaxWidth().focusRequester(focus), textStyle = Type.body.copy(color = water.text), singleLine = true, cursorBrush = SolidColor(water.accent), keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { keys?.hide(); if (words.isNotBlank()) Store.searched(words.trim()) })) }
                if (words.isNotEmpty()) Tap(Icons.Rounded.Close, "Hapus pencarian", water.soft, 18.dp) { words = ""; runCatching { focus.requestFocus() } }
            }
        }
        Box(Modifier.fillMaxSize().imePadding()) {
            if (problem != null) Box(Modifier.verticalScroll(rememberScrollState())) { Trouble(problem!!) { again++ } }
            else if (words.isNotBlank() && found == null) Wait()
            else if (words.isNotBlank()) Grid(found!!.seen(), keep) { Empty("Tidak ada yang cocok", "Coba judul lain, atau cari genre seperti Komedi.") }
            else LazyColumn(contentPadding = PaddingValues(bottom = BELOW)) {
                val past = Store.mine.searches
                if (past.isNotEmpty()) item("past") { Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { past.forEach { q -> Pill(q, Icons.Rounded.History) { words = q; keys?.hide() } }; Pill("Bersihkan", Icons.Rounded.Close) { Store.update { it.copy(searches = emptyList()) } } } }
                item("t") { Title("Paling banyak dicari") }
                if (popular.value == null) item("w") { if (popular.problem != null) Trouble(popular.problem!!) { popular.go(true) } else Wait() }
                items(popular.value.orEmpty().seen(), { it.id }) { f -> Row(Modifier.fillMaxWidth().combinedClickable(onLongClick = { nav.menu(f, false) }) { keep.open(f) }.padding(start = 16.dp, end = 6.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) { Cover(f.wide ?: f.poster, Modifier.width(132.dp).aspectRatio(16f / 9), RoundedCornerShape(10.dp), f.title); Text(f.title, Modifier.weight(1f).padding(horizontal = 12.dp), water.text, style = Type.head, maxLines = 2, overflow = TextOverflow.Ellipsis); Tap(Icons.Rounded.PlayCircleOutline, "Putar ${f.title}", water.text, 30.dp) { keep.play(f, null, "") } } }
            }
        }
    }
}
