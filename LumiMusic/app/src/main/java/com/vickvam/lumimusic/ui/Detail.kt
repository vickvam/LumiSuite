package com.vickvam.lumimusic.ui

import androidx.compose.ui.graphics.RectangleShape
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.vickvam.lumimusic.*
import com.vickvam.lumimusic.yt.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The head of any list: its cover, what it is, and what to do with all of it. */
@Composable
private fun Head(title: String, sub: String, cover: @Composable (Modifier) -> Unit, about: String = "", by: List<Link> = emptyList(), nav: Nav, songs: List<Song>, name: String, extra: @Composable RowScope.() -> Unit = {}, shuffle: () -> Unit = { Now.play(songs, 0, name, true) }, play: () -> Unit) = Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    var all by remember { mutableStateOf(false) }
    cover(Modifier.padding(top = 4.dp).size(212.dp))
    Text(title, Modifier.padding(top = 16.dp), water.text, style = Type.big, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
    if (by.isNotEmpty()) Text(by.joinToString(", ") { it.name }, Modifier.padding(top = 4.dp).clip(RoundedCornerShape(8.dp)).clickable(enabled = by[0].id.isNotEmpty()) { nav.go(Place.Who(by[0].id, by[0].name)) }.padding(horizontal = 6.dp, vertical = 2.dp), water.accent, style = Type.head, textAlign = TextAlign.Center)
    if (sub.isNotEmpty()) Text(sub, Modifier.padding(top = 3.dp), water.soft, style = Type.small, textAlign = TextAlign.Center)
    if (about.isNotEmpty()) Text(about, Modifier.padding(top = 10.dp).clickable { all = !all }, water.soft, style = Type.body, textAlign = TextAlign.Center, maxLines = if (all) 40 else 2, overflow = TextOverflow.Ellipsis)
    Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.spacedBy(10.dp)) { Pill("Putar", Icons.Rounded.PlayArrow, true, Modifier.weight(1f), 46.dp, play); Pill("Acak", Icons.Rounded.Shuffle, modifier = Modifier.weight(1f), tall = 46.dp, onClick = shuffle) }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 6.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) { extra() }
}

/** An icon with its name under it. */
@Composable
fun Deed(icon: ImageVector, name: String, on: Boolean = false, onClick: () -> Unit) = Column(Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) { Sym(icon, name, 24.dp, if (on) water.accent else water.text); Text(name, Modifier.padding(top = 3.dp), if (on) water.accent else water.soft, style = Type.tiny, maxLines = 1) }

/** How much of a list is on the phone. */
@Composable
private fun DownloadDeed(songs: List<Song>, nav: Nav) {
    val there = songs.filter { !it.local }
    val done = there.count { Downloads.find(it.id)?.done == true }
    var asking by remember { mutableStateOf(false) }
    val going = there.count { Downloads.find(it.id)?.let { d -> !d.done && d.problem == null } == true }
    Deed(if (there.isNotEmpty() && done == there.size) Icons.Rounded.DownloadDone else Icons.Rounded.Download, if (going > 0) "$done/${there.size}" else if (there.isNotEmpty() && done == there.size) "Terunduh" else "Unduh", done == there.size && done > 0) { if (done == there.size) asking = true else nav.download(there) }
    if (asking) DeleteDownloads(there, { asking = false })
}

@Composable
fun TracksPage(at: Place.Of, nav: Nav) {
    val l = Load.of("set:${at.id}") { Music.set(at.id) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(l) { l.go() }
    val s = l.value
    val pick = remember { Picking() }
    val scroll = rememberLazyListState()
    LoadMore(scroll) { val m = l.value; val token = m?.more; if (token != null && !busy) { busy = true; scope.launch { withContext(Dispatchers.IO) { runCatching { Music.songsMore(token) } }.onSuccess { (more, next) -> l.value = Tracks(m.card, m.by, m.about, m.counts, (m.songs + more).distinctBy { it.id }, next?.takeIf { it != token }, m.others) }; busy = false } } }
    Column(Modifier.fillMaxSize()) {
        Header(if (remember { derivedStateOf { scroll.firstVisibleItemIndex > 0 } }.value) s?.card?.title.orEmpty() else "", nav.back) { Tap(Icons.Rounded.Search, "Cari") { nav.go(Place.Find()) } }
        if (pick.on && s != null) PickBar(pick, s.songs, nav)
        LazyColumn(Modifier.fillMaxSize(), scroll, contentPadding = PaddingValues(bottom = BELOW)) {
            if (s == null) item { if (l.problem != null) Trouble(l.problem.orEmpty()) { l.go(true) } else Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { Cover(at.cover, Modifier.size(212.dp), RoundedCornerShape(24.dp), 544); Text(at.name, Modifier.padding(top = 16.dp), water.text, style = Type.big, textAlign = TextAlign.Center); Wait() } }
            else {
                val c = s.card
                val album = c.kind == Kind.Album
                // while choosing there are only the songs
                if (!pick.on) item("head") {
                    Head(c.title, listOf(c.sub.substringBefore(" • ${s.by.joinToString(", ") { it.name }}"), s.counts).filter { it.isNotEmpty() }.joinToString("  ·  "), { Cover(c.cover ?: at.cover, it, RoundedCornerShape(24.dp), 544) }, s.about, s.by, nav, s.songs, c.title, {
                        Deed(if (Store.has(c)) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd, if (Store.has(c)) "Tersimpan" else "Simpan", Store.has(c)) { Store.toggle(c) }
                        DownloadDeed(s.songs, nav)
                        if (s.songs.isNotEmpty()) Deed(Icons.Rounded.Checklist, "Pilih", pick.on) { if (pick.on) pick.stop() else pick.start() }
                        Deed(Icons.AutoMirrored.Rounded.QueueMusic, "Antrean") { Now.later(s.songs) }
                        Deed(Icons.Rounded.Share, "Bagikan") { share(ctx, "${c.title}\nhttps://music.youtube.com/" + if (album) "browse/${c.id}" else "playlist?list=${c.id.removePrefix("VL")}") }
                    }, { Now.play(s.songs, 0, c.title, true, s.more) }) { Now.play(s.songs, 0, c.title, rest = s.more) }
                }
                itemsIndexed(s.songs, key = { _, x -> x.id }) { i, x -> SongRow(x, nav, number = if (album) i + 1 else null, sub = if (album) listOf(x.by, x.plays).filter { it.isNotEmpty() }.joinToString("  ·  ") else about(x), pick = pick) { Now.play(s.songs, i, c.title, rest = s.more) } }
                if (busy) item { Wait() } else if (s.songs.isEmpty()) item { Empty("Masih kosong", "Daftar ini belum punya lagu.") }
                items(s.others) { ShelfView(it, nav) }
            }
        }
    }
}

@Composable
fun ArtistPage(at: Place.Who, nav: Nav) {
    val l = Load.of("artist:${at.id}") { Music.artist(at.id) }
    val ctx = LocalContext.current
    var all by remember { mutableStateOf(false) }
    LaunchedEffect(l) { l.go() }
    val a = l.value
    val scroll = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), scroll, contentPadding = PaddingValues(bottom = BELOW)) {
            if (a == null) item { Column(Modifier.statusBarsPadding().padding(top = 60.dp)) { if (l.problem != null) Trouble(l.problem.orEmpty()) { l.go(true) } else Ghosts() } }
            else {
                item("head") {
                    val w = water
                    Box(Modifier.fillMaxWidth().aspectRatio(1.02f).clip(RectangleShape)) {
                        Cover(a.picture, Modifier.fillMaxSize().graphicsLayer { translationY = if (scroll.firstVisibleItemIndex == 0) scroll.firstVisibleItemScrollOffset * 0.4f else 0f }, RoundedCornerShape(0.dp), 800)
                        // the picture sinks into the water below it
                        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color(0x66020A1E), 0.3f to Color.Transparent, 0.55f to Color.Transparent, 1f to if (w.dark) Color(0xFF08275F) else Color(0xFFD5EEFF))))
                        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) { Text(a.name, color = w.text, style = Type.big.copy(fontSize = Type.big.fontSize * 1.4f, lineHeight = Type.big.lineHeight * 1.4f), maxLines = 2); if (a.fans.isNotEmpty()) Text(a.fans, color = w.soft, style = Type.action) }
                    }
                    val c = Card(Kind.Artist, a.id, a.name, a.fans, a.picture, a.shuffle)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp)) {
                        a.shuffle?.let { id -> Pill("Acak", Icons.Rounded.Shuffle, true, Modifier.weight(1f), 46.dp) { Now.list(id, a.name, shuffle = true) } }
                        a.radio?.let { id -> Pill("Radio", Icons.Rounded.Sensors, modifier = Modifier.weight(1f), tall = 46.dp) { Now.list(id, "Radio ${a.name}") } }
                        Pill(if (Store.has(c)) "Diikuti" else "Ikuti", modifier = Modifier.weight(1f), tall = 46.dp) { Store.toggle(c) }
                    }
                    if (a.about.isNotEmpty()) Text(a.about, Modifier.fillMaxWidth().clickable { all = !all }.padding(horizontal = 16.dp, vertical = 6.dp), water.soft, style = Type.body, maxLines = if (all) 60 else 2, overflow = TextOverflow.Ellipsis)
                }
                itemsIndexed(a.shelves) { n, s ->
                    // their best songs stand under each other
                    if (n == 0 && s.songs.isNotEmpty() && !s.wide) Column {
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) { Text(s.title, Modifier.weight(1f), water.text, style = Type.title); s.more?.let { m -> Pill("Semua", tall = 34.dp) { nav.open(m) } } }
                        s.songs.forEachIndexed { i, x -> SongRow(x, nav, sub = listOf(x.album?.name.orEmpty(), x.plays).filter { it.isNotEmpty() }.joinToString("  ·  ")) { Now.play(s.songs, i, a.name) } }
                    } else ShelfView(s, nav)
                }
            }
        }
        val gone = remember { derivedStateOf { scroll.firstVisibleItemIndex > 0 || a == null } }.value
        Box(if (gone) Modifier.backdropHere() else Modifier) { Header(if (gone) a?.name ?: at.name else "", nav.back) { Tap(Icons.Rounded.Share, "Bagikan") { share(ctx, "${a?.name.orEmpty()}\nhttps://music.youtube.com/channel/${at.id}") } } }
    }
}

/** One of your own lists: liked, downloaded, most played, from the phone, or a playlist. */
@Composable
fun OwnPage(list: String, nav: Nav) {
    val lib = Store.lib
    val p = lib.playlists.firstOrNull { it.id == list }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { Files.load() }
    LaunchedEffect(list) { if (list == "files") Files.load() }
    var naming by remember { mutableStateOf(false) }
    var dropping by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val pick = remember { Picking() }
    var words by rememberSaveable { mutableStateOf("") }
    var finding by rememberSaveable { mutableStateOf(false) }
    val (name, songs) = when (list) {
        "liked" -> "Lagu disukai" to lib.liked; "downloads" -> "Unduhan" to Downloads.all.map { it.song }; "most" -> "Paling sering diputar" to Store.most
        "files" -> "File di HP" to Files.songs.orEmpty(); "history" -> "Histori" to lib.history; else -> (p?.name ?: "Playlist") to p?.songs.orEmpty()
    }
    val shown = if (words.isBlank()) songs else songs.filter { words.lowercase() in (it.title + " " + it.by).lowercase() }
    val scroll = rememberLazyListState()
    val held = remember { mutableStateOf<String?>(null) }
    var pulled by remember { mutableFloatStateOf(0f) }
    var order by remember(songs) { mutableStateOf(songs) }
    val mayMove = p != null && words.isBlank() && !pick.on
    val rows = if (mayMove) order else shown
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().imePadding()) {
        Header(if (remember { derivedStateOf { scroll.firstVisibleItemIndex > 0 } }.value) name else "", nav.back) {
            if (songs.size > 5) Tap(if (finding) Icons.Rounded.SearchOff else Icons.Rounded.Search, "Cari di daftar ini") { finding = !finding; words = "" }
            if (p != null) { Tap(Icons.Rounded.Edit, "Ganti nama") { naming = true }; Tap(Icons.Rounded.Delete, "Hapus playlist") { dropping = true } }
            if (list == "history" && songs.isNotEmpty()) Tap(Icons.Rounded.DeleteSweep, "Hapus histori") { dropping = true }
        }
        if (finding) Field(words, "Cari di $name", Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { words = it }
        if (pick.on) PickBar(pick, shown, nav, if (p != null || list == "liked" || list == "history") ({ takeOut(list, it) }) else null)
        LazyColumn(Modifier.fillMaxSize(), scroll, contentPadding = PaddingValues(bottom = BELOW)) {
            if (!pick.on) item("head") {
                Head(name, listOf("${songs.size} lagu", long(songs), if (list == "downloads") bytes(Downloads.used) else "", if (p?.fromYouTube == true) "dari YouTube Music" else "").filter { it.isNotEmpty() }.joinToString("  ·  "), { m -> ListCover(list, songs, m) }, nav = nav, songs = songs, name = name, extra = {
                    if (list != "downloads" && list != "files") DownloadDeed(songs, nav)
                    if (list != "files" && songs.isNotEmpty()) Deed(Icons.Rounded.Checklist, "Pilih", pick.on) { if (pick.on) pick.stop() else pick.start() }
                    Deed(Icons.AutoMirrored.Rounded.QueueMusic, "Antrean") { Now.later(songs) }
                    if (list != "files") Deed(Icons.AutoMirrored.Rounded.PlaylistAdd, "Simpan ke…") { nav.save(songs) }
                    if (list == "downloads" && songs.isNotEmpty()) Deed(Icons.Rounded.Delete, "Hapus semua") { deleting = true }
                    if (p?.fromYouTube == true) Deed(Icons.Rounded.Share, "Bagikan") { share(ctx, "$name\nhttps://music.youtube.com/playlist?list=${list.removePrefix("VL")}") }
                }) { Now.play(songs.filter { list != "downloads" || Downloads.find(it.id)?.done == true }, 0, name) }
            }
            if (list == "files" && !Files.allowed) item { Empty("Izin dibutuhkan", "Izinkan LumiMusic membaca musik di HP ini. Tidak ada yang dikirim ke mana pun.", "Izinkan") { ask.launch(Files.permission) } }
            else if (songs.isEmpty()) item { when (list) {
                "liked" -> Empty("Belum ada lagu disukai", "Ketuk hati di pemutar, lagunya terkumpul di sini."); "downloads" -> Empty("Belum ada unduhan", "Lagu yang diunduh bisa diputar tanpa internet."); "most" -> Empty("Belum cukup data", "Lagu yang Anda putar berulang muncul di sini.")
                "files" -> if (Files.songs == null) Wait() else Empty("Tidak ada musik di HP", "File musik yang Anda simpan di HP muncul di sini."); "history" -> Empty("Histori kosong", "Lagu yang Anda dengarkan muncul di sini."); else -> Empty("Playlist masih kosong", "Cari lagu, lalu pilih Simpan ke playlist.", "Cari lagu") { nav.go(Place.Find()) }
            } }
            else if (rows.isEmpty()) item { Empty("Tidak ketemu", "Coba kata lain.") }
            itemsIndexed(rows, key = { _, x -> x.id }) { i, x ->
                val d = if (list == "downloads") Downloads.find(x.id) else null
                val mine = held.value == x.id
                SongRow(x, nav, list, sub = when { d == null || d.done -> about(x); d.problem != null -> d.problem; else -> "Mengunduh ${((Downloads.progress[x.id] ?: 0f) * 100).toInt()}%" }, swipe = !mayMove || held.value == null,
                    modifier = if (mine) Modifier.zIndex(1f).graphicsLayer { translationY = pulled; shadowElevation = 12f }.background(water.panel) else Modifier.animateItem(),
                    trail = if (!mayMove) null else ({ Box(Modifier.size(40.dp).pull(androidx.compose.foundation.gestures.Orientation.Vertical, x.id, onStart = { held.value = x.id; pulled = 0f }, onStop = { held.value = null; Store.arrange(list, order) }) { by ->
                            pulled += by.y
                            val tall = scroll.layoutInfo.visibleItemsInfo.firstOrNull { it.key == x.id }?.size ?: return@pull
                            val at = order.indexOfFirst { it.id == x.id }
                            val to = at + if (pulled > tall * 0.6f) 1 else if (pulled < -tall * 0.6f) -1 else 0
                            if (to != at && to in order.indices) { scroll.requestScrollToItem(scroll.firstVisibleItemIndex, scroll.firstVisibleItemScrollOffset); order = order.toMutableList().apply { add(to, removeAt(at)) }; pulled -= (to - at) * tall }
                    }, Alignment.Center) { Sym(Icons.Rounded.DragHandle, "Geser untuk mengubah urutan", 22.dp, water.soft) } }), pick = pick) {
                    if (d != null && !d.done) { if (d.problem != null) Downloads.add(listOf(x)) } else Now.play(rows.filter { list != "downloads" || Downloads.find(it.id)?.done == true }.let { it }, rows.filter { list != "downloads" || Downloads.find(it.id)?.done == true }.indexOf(x).coerceAtLeast(0), name)
                }
            }
        }
    }
    if (deleting) DeleteDownloads(songs, { deleting = false }) { pick.stop() }
    if (naming && p != null) NameDialog("Ganti nama playlist", p.name, { naming = false }) { Store.rename(p.id, it); naming = false }
    if (dropping) Sure(if (p != null) "Hapus playlist ${p.name}?" else "Hapus semua histori?", if (p?.fromYouTube == true) "Hanya dari LumiMusic. Di YouTube Music tetap ada dan muncul lagi saat sinkronisasi." else if (p != null) "Lagu yang diunduh tetap ada." else "Lagu yang sering diputar ikut dilupakan.", "Hapus", { dropping = false }) { if (p != null) { nav.back(); Store.delete(p.id) } else Store.update { l -> l.copy(dropped = l.dropped + l.history.map { "history:${it.id}" }, history = emptyList(), counts = emptyMap()) } }
}

@Composable
fun Sure(title: String, text: String, yes: String, onClose: () -> Unit, go: () -> Unit) = androidx.compose.material3.AlertDialog(onClose, title = { Text(title) }, text = { Text(text) }, confirmButton = { androidx.compose.material3.TextButton({ onClose(); go() }) { Text(yes) } }, dismissButton = { androidx.compose.material3.TextButton(onClose) { Text("Batal") } }, containerColor = water.panel)

@Composable
fun Field(value: String, hint: String, modifier: Modifier = Modifier, change: (String) -> Unit) = Box(modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(22.dp)).background(water.glass).padding(horizontal = 16.dp), Alignment.CenterStart) {
    if (value.isEmpty()) Text(hint, color = water.soft, style = Type.body, maxLines = 1)
    androidx.compose.foundation.text.BasicTextField(value, change, Modifier.fillMaxWidth(), textStyle = Type.body.copy(color = water.text), cursorBrush = androidx.compose.ui.graphics.SolidColor(water.accent), singleLine = true)
}

/** Four covers together, or the sign of a list that has none of its own. */
@Composable
fun ListCover(list: String, songs: List<Song>, modifier: Modifier) {
    val sign = when (list) { "liked" -> Icons.Rounded.Favorite; "downloads" -> Icons.Rounded.DownloadDone; "most" -> Icons.AutoMirrored.Rounded.TrendingUp; "files" -> Icons.Rounded.PhoneAndroid; "history" -> Icons.Rounded.History; else -> null }
    val four = songs.mapNotNull { it.cover }.distinct().take(4)
    val shape = RoundedCornerShape(24.dp)
    if (sign != null) Box(modifier.clip(shape).background(water.flow), Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) { val y = size.height * 0.62f; for (k in 0..1) { val path = androidx.compose.ui.graphics.Path().apply { moveTo(0f, y + k * size.height * 0.14f); cubicTo(size.width * 0.3f, y - size.height * 0.14f + k * size.height * 0.14f, size.width * 0.6f, y + size.height * 0.16f + k * size.height * 0.14f, size.width, y + k * size.height * 0.1f); lineTo(size.width, size.height); lineTo(0f, size.height); close() }; drawPath(path, Color.White.copy(alpha = 0.16f)) } }
        Sym(sign, null, 24.dp, Color.White, Modifier.fillMaxSize(0.4f))
    }
    else if (four.size < 4) Cover(four.firstOrNull(), modifier, shape, 400)
    else Column(modifier.clip(shape)) { four.chunked(2).forEach { two -> Row(Modifier.weight(1f)) { two.forEach { Cover(it, Modifier.weight(1f).fillMaxHeight(), RoundedCornerShape(0.dp)) } } } }
}
