package com.vickvam.lumitube.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.vickvam.lumitube.BuildConfig
import com.vickvam.lumitube.Download
import com.vickvam.lumitube.Downloads
import com.vickvam.lumitube.LoginActivity
import com.vickvam.lumitube.Look
import com.vickvam.lumitube.Mode
import com.vickvam.lumitube.News
import com.vickvam.lumitube.Now
import com.vickvam.lumitube.Settings
import com.vickvam.lumitube.Store
import com.vickvam.lumitube.Sync
import com.vickvam.lumitube.Updater
import com.vickvam.lumitube.bytes
import com.vickvam.lumitube.countWords
import com.vickvam.lumitube.yt.Channel
import com.vickvam.lumitube.yt.ChannelPage
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.Filter
import com.vickvam.lumitube.yt.Found
import com.vickvam.lumitube.yt.TOPICS
import com.vickvam.lumitube.yt.Videos
import com.vickvam.lumitube.yt.YouTube
import com.vickvam.lumitube.yt.videoId
import com.vickvam.lumitube.yt.whyNot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Where the app can go, handed to every page. */
class Nav(val go: (Place) -> Unit, val back: () -> Unit, val menu: (Clip) -> Unit, val download: (Clip) -> Unit, val reels: (List<Clip>, Int) -> Unit, val save: (Clip) -> Unit,
    /** The menu of a video in one of your own lists, which it can be taken out of */
    val menuIn: (Clip, String) -> Unit)

sealed interface Place {
    data class Search(val words: String = "") : Place
    data class Of(val channel: String) : Place
    data class Set(val id: String, val name: String) : Place
    data object Party : Place
    data class List(val kind: String) : Place
    data object Setup : Place
}

val BOTTOM = PaddingValues(bottom = 190.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Following(nav: Nav) {
    val all = Store.lib.channels
    LaunchedEffect(all.size, Sync.signedIn) { News.load() }
    Column(Modifier.fillMaxSize()) {
        Header("Langganan") { Tap(Icons.Rounded.Search, "Cari") { nav.go(Place.Search()) } }
        PullToRefreshBox(News.busy && News.clips.isNotEmpty(), { News.load(true) }, Modifier.fillMaxSize()) {
            val scroll = rememberLazyListState()
            LoadMore(scroll) { News.further() }
            LazyColumn(Modifier.fillMaxSize(), scroll, contentPadding = BOTTOM) {
                if (all.isEmpty()) item { Empty("Belum ada langganan", if (Sync.signedIn) "Sinkronkan akun YouTube Anda, atau ikuti channel dari halaman video." else "Masuk ke YouTube supaya semua langganan muncul otomatis, atau ikuti channel langsung.", if (Sync.signedIn) "Sinkronkan" else "Masuk ke YouTube") { if (Sync.signedIn) Sync.run() else nav.go(Place.Setup) } }
                else item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                        items(all.take(60), key = { it.id }) { ch -> Column(Modifier.width(64.dp).clip(RoundedCornerShape(14.dp)).clickable { nav.go(Place.Of(ch.id)) }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) { Avatar(ch.avatar, 54.dp, ch.name); Text(ch.name, Modifier.padding(top = 5.dp), water.soft, style = Type.tiny, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) } }
                        item { Box(Modifier.height(62.dp), Alignment.Center) { Pill("Semua") { nav.go(Place.List("channels")) } } }
                    }
                }
                if (all.isNotEmpty() && News.clips.isEmpty()) item { if (News.busy) Ghosts() else Empty("Belum ada video baru", News.problem ?: "Tarik ke bawah untuk memuat ulang.", "Muat ulang") { News.load(true) } }
                if (News.shorts.isNotEmpty()) item("shorts") { ShortsRow(News.shorts, nav.reels) }
                items(News.clips.filter { !Store.isHidden(it) }, key = { it.id }, contentType = { "clip" }) { c -> BigCard(c, nav.menu, { nav.go(Place.Of(it)) }) { Now.play(c) } }
            }
        }
    }
}

@Composable
fun Collection(nav: Nav) {
    val l = Store.lib
    var naming by remember { mutableStateOf(false) }
    if (naming) NameDialog("Playlist baru", "", { naming = false }) { Store.newPlaylist(it); naming = false }
    Column(Modifier.fillMaxSize()) {
        Header("Koleksi") { Tap(Icons.Rounded.Settings, "Pengaturan") { nav.go(Place.Setup) } }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = BOTTOM) {
            item { AccountCard(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) }
            item {
                Column(Modifier.padding(top = 8.dp)) {
                    val busy = Downloads.all.count { !it.done }
                    Entry(Icons.Rounded.Download, "Unduhan", if (busy > 0) "$busy sedang diproses" else "${Downloads.all.size} video  ·  ${bytes(Downloads.used).ifEmpty { "0 MB" }}") { nav.go(Place.List("downloads")) }
                    Entry(Icons.Rounded.History, "Histori", "${l.history.size} video") { nav.go(Place.List("history")) }
                    Entry(Icons.Rounded.WatchLater, "Tonton Nanti", "${l.later.size} video") { nav.go(Place.List("later")) }
                    Entry(Icons.Rounded.ThumbUp, "Disukai", "${l.liked.size} video") { nav.go(Place.List("liked")) }
                    Entry(Icons.Rounded.Subscriptions, "Channel yang diikuti", "${l.channels.size} channel") { nav.go(Place.List("channels")) }
                }
            }
            item { Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 14.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) { Text("Playlist", Modifier.weight(1f), water.text, style = Type.head); Pill("Buat baru", Icons.Rounded.Add) { naming = true } } }
            items(l.playlists, key = { it.id }) { p -> Entry(Icons.AutoMirrored.Rounded.PlaylistPlay, p.name, "${p.clips.size} video") { nav.go(Place.List("p:" + p.id)) } }
            if (l.history.isNotEmpty()) {
                item { Text("Terakhir ditonton", Modifier.padding(start = 18.dp, top = 18.dp, bottom = 8.dp), water.text, style = Type.head) }
                item { LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(l.history.filter { !it.isShort }.take(15), key = { it.id }) { c -> Column(Modifier.width(170.dp).clickable { Now.play(c) }) { Still(c, Modifier.fillMaxWidth()); Text(c.title, Modifier.padding(top = 6.dp), water.text, style = Type.small, maxLines = 2, overflow = TextOverflow.Ellipsis) } } } }
            }
        }
    }
}

@Composable
private fun Entry(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(water.glass), Alignment.Center) { Sym(icon, null, 22.dp, water.accent) }
    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { Text(title, color = water.text, style = Type.head, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(sub, color = water.soft, style = Type.small) }
    Sym(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, 20.dp, water.soft)
}

/** The YouTube account: signing in, and how the sync goes. */
@Composable
fun AccountCard(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var leaving by remember { mutableStateOf(false) }
    var onTv by remember { mutableStateOf(false) }
    if (onTv) TvSheet { onTv = false }
    Panel(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            val me = Store.lib.me
            if (!Sync.signedIn) {
                Text("Bawa YouTube Anda ke sini", color = water.text, style = Type.title)
                Text("Masuk sekali di halaman Google. Langganan, riwayat, video disukai, Tonton Nanti, dan playlist tersinkron otomatis.", Modifier.padding(top = 4.dp, bottom = 12.dp), water.soft, style = Type.body)
                Pill("Masuk ke YouTube", Icons.AutoMirrored.Rounded.Login, true) { ctx.startActivity(Intent(ctx, LoginActivity::class.java)) }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(me?.picture, 46.dp, me?.name.orEmpty())
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(me?.name?.ifEmpty { null } ?: "Akun YouTube", color = water.text, style = Type.head)
                        val at = me?.syncedAt ?: 0
                        Text(Sync.step ?: if (at == 0L) "Belum disinkronkan" else "Tersinkron " + ((System.currentTimeMillis() - at) / 60_000).let { if (it < 1) "baru saja" else if (it < 60) "$it menit lalu" else "${it / 60} jam lalu" }, color = water.soft, style = Type.small)
                    }
                }
                if (Sync.step != null) Wait()
                Sync.problem?.let { Text(it, Modifier.padding(top = 10.dp), if (water.dark) Color(0xFFFFC9A3) else Color(0xFF9A3B00), style = Type.small) }
                Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    Pill("Sinkronkan", Icons.Rounded.Sync, true) { Sync.run() }
                    Pill("Masuk di TV", androidx.compose.material.icons.Icons.Rounded.Tv) { onTv = true }
                    Pill("Keluar", Icons.AutoMirrored.Rounded.Logout) { leaving = true }
                }
            }
        }
    }
    if (leaving) AlertDialog({ leaving = false }, title = { Text("Keluar dari YouTube?") }, text = { Text("Sesi masuk akan dihapus dari HP ini. Data yang sudah tersinkron bisa tetap disimpan. Unduhan tidak ikut terhapus.") },
        confirmButton = { TextButton({ leaving = false; Sync.signOut(false) }) { Text("Keluar, simpan data") } }, dismissButton = { TextButton({ leaving = false; Sync.signOut(true) }) { Text("Keluar, hapus data") } }, containerColor = water.panel)
}

@Composable
fun ListPage(kind: String, nav: Nav) {
    val l = Store.lib
    val playlist = if (kind.startsWith("p:")) l.playlists.firstOrNull { "p:" + it.id == kind } else null
    val title = when (kind) { "downloads" -> "Unduhan"; "history" -> "Histori"; "later" -> "Tonton Nanti"; "liked" -> "Disukai"; "channels" -> "Channel yang diikuti"; else -> playlist?.name.orEmpty() }
    var clearing by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    var gone by remember { mutableStateOf(false) }
    if (naming && playlist != null) NameDialog("Ubah nama", playlist.name, { naming = false }) { n -> Store.update { s -> s.copy(playlists = s.playlists.map { if (it.id == playlist.id) it.copy(name = n.trim()) else it }) }; naming = false }
    if (gone && playlist != null) AlertDialog({ gone = false }, title = { Text("Hapus playlist ini?") }, text = { Text("\"${playlist.name}\" hilang dari Koleksi. Videonya dan unduhannya tidak ikut terhapus.") },
        confirmButton = { TextButton({ gone = false; nav.back(); Store.update { s -> s.copy(playlists = s.playlists.filter { it.id != playlist.id }) } }) { Text("Hapus") } }, dismissButton = { TextButton({ gone = false }) { Text("Batal") } }, containerColor = water.panel)
    Column(Modifier.fillMaxSize()) {
        Header(title, nav.back) { if (kind == "history" && l.history.isNotEmpty()) Tap(Icons.Rounded.Delete, "Hapus semua riwayat") { clearing = true }; if (playlist != null && !playlist.fromYouTube) { Tap(Icons.Rounded.Edit, "Ubah nama") { naming = true }; Tap(Icons.Rounded.Delete, "Hapus playlist") { gone = true } } }
        when (kind) {
            "downloads" -> DownloadsList(nav)
            "history" -> HistoryList(nav)
            "channels" -> LazyColumn(contentPadding = BOTTOM) { if (l.channels.isEmpty()) item { Empty("Belum ada channel", "Channel yang Anda ikuti muncul di sini.") }; items(l.channels, key = { it.id }) { ch -> ChannelRow(ch) { nav.go(Place.Of(ch.id)) } } }
            else -> {
                val clips = when (kind) { "history" -> l.history; "later" -> l.later; "liked" -> l.liked; else -> playlist?.clips.orEmpty() }
                val pick = remember(kind) { Picking() }
                var asking by remember { mutableStateOf<List<Clip>?>(null) }
                var taking by remember { mutableStateOf(false) }
                val beside = playlist?.let { Beside.of(it.id, it.name) }
                if (beside != null) LoadBeside(beside, clips)
                val scroll = rememberLazyListState()
                val order = rememberArranging(clips, scroll)
                val sorted = playlist != null || kind == "later"
                LazyColumn(Modifier.fillMaxSize(), scroll, BOTTOM) {
                    if (clips.isEmpty()) item { Empty("Masih kosong", "Video yang masuk ke daftar ini akan muncul di sini.") }
                    else if (pick.on) item("tools") { PickBar(pick, clips.map { it.id }) {
                        val some = clips.filter { it.id in pick.ids }
                        if (some.any { Downloads.find(it.id) == null }) Pill("Unduh", Icons.Rounded.Download, true) { asking = some }
                        if (some.any { Downloads.find(it.id)?.done == false }) Pill("Batalkan unduhan", Icons.Rounded.Close) { Downloads.cancel(pick.ids) }
                        if (some.any { Downloads.find(it.id)?.done == true }) Pill("Hapus unduhan", Icons.Rounded.Delete) { Downloads.remove(some.filter { Downloads.find(it.id)?.done == true }.map { it.id }.toSet()); pick.stop() }
                        if (some.isNotEmpty()) Pill("Keluarkan dari daftar", Icons.Rounded.Delete) { taking = true }
                        if (some.isEmpty()) Text("Centang video yang ingin diatur", Modifier.padding(vertical = 9.dp), water.soft, style = Type.small)
                    } }
                    else item("tools") { ListTools(clips, title) { pick.start() } }
                    if (sorted && !pick.on) items(order.clips, key = { it.id }, contentType = { "clip" }) { c -> ArrangeCard(c, order, { nav.menuIn(it, kind) }, { Store.arrange(kind, it) }) { Now.playList(title, clips, c) } }
                    else items(clips, key = { it.id }, contentType = { "clip" }) { c -> PickCard(c, pick, { nav.menuIn(it, kind) }) { Now.playList(title, clips, c) } }
                    if (beside != null && !pick.on) beside(beside, clips, nav) { c -> Store.togglePlaylist(playlist!!.id, c) }
                }
                asking?.let { l -> QualitySheet(l) { asking = null; pick.stop() } }
                if (taking) AlertDialog({ taking = false }, title = { Text("Keluarkan ${pick.ids.size} video?") }, text = { Text(if (playlist?.fromYouTube == true || kind != "later" && kind != "liked" && playlist == null) "Video hilang dari daftar ini di LumiTube. Playlist di akun YouTube Anda tidak berubah, karena LumiTube hanya membaca akun." else "Video hilang dari daftar ini. Unduhannya tidak ikut terhapus.") },
                    confirmButton = { TextButton({ Store.takeOut(kind, pick.ids); taking = false; pick.stop() }) { Text("Keluarkan") } }, dismissButton = { TextButton({ taking = false }) { Text("Batal") } }, containerColor = water.panel)
            }
        }
    }
    if (clearing) AlertDialog({ clearing = false }, title = { Text("Hapus semua riwayat?") }, text = { Text("Riwayat di HP ini terhapus dan tidak bisa dikembalikan. Riwayat di YouTube tidak berubah.") },
        confirmButton = { TextButton({ clearing = false; Store.edit { it.copy(history = emptyList()) } }) { Text("Hapus") } }, dismissButton = { TextButton({ clearing = false }) { Text("Batal") } }, containerColor = water.panel)
}

@Composable
private fun DownloadsList(nav: Nav) {
    val all = Downloads.all
    val ready = all.filter { it.done }
    val open = all.filter { !it.done && !it.live }
    val pick = remember { Picking() }
    var deleting by remember { mutableStateOf<Set<String>?>(null) }
    LazyColumn(contentPadding = BOTTOM) {
        if (all.isEmpty()) item { Empty("Belum ada unduhan", "Unduh video untuk menontonnya tanpa internet.") }
        else if (pick.on) item("tools") { PickBar(pick, ready.map { it.clip.id }) { if (pick.ids.isEmpty()) Text("Centang video yang ingin dihapus", Modifier.padding(vertical = 9.dp), water.soft, style = Type.small) else Pill("Hapus ${pick.ids.size} unduhan", Icons.Rounded.Delete, true) { deleting = pick.ids } } }
        else item("tools") {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    if (ready.isNotEmpty()) { Pill("Putar semua", Icons.Rounded.PlayArrow, true) { Now.playList("Unduhan", ready.map { it.clip }) }; Pill("Pilih", Icons.Rounded.Checklist) { pick.start() }; Pill("Hapus semua", Icons.Rounded.Delete) { deleting = ready.map { it.clip.id }.toSet() } }
                    if (open.size > 1) Pill("Batalkan ${open.size} unduhan", Icons.Rounded.Close) { Downloads.cancel(open.map { it.clip.id }) }
                }
                Text("${ready.size} siap ditonton  ·  ${bytes(Downloads.used).ifEmpty { "0 MB" }} terpakai" + (if (com.vickvam.lumitube.Gallery.busy != null) "  ·  menyalin ke galeri…" else ""), Modifier.padding(top = 8.dp), water.soft, style = Type.small)
            }
        }
        items(all, key = { it.clip.id }) { d ->
            if (d.done) PickCard(d.clip, pick, nav.menu, d.clip.channel + "\n" + (if (d.height == 0) "Suara" else "${d.height}p") + (if (d.live) "  ·  rekaman live" else "") + "  ·  " + bytes(d.bytes) + (if (d.gallery != null && d.gallery != "-") "  ·  di galeri" else "")) { Now.play(d.clip, ready.map { it.clip }.dropWhile { it.id != d.clip.id }.drop(1)) }
            else if (d.live) Recording(d) else Waiting(d)
        }
    }
    deleting?.let { ids -> AlertDialog({ deleting = null }, title = { Text(if (ids.size == ready.size && ids.size > 1) "Hapus semua unduhan?" else "Hapus ${ids.size} unduhan?") }, text = { Text("File videonya dihapus dari LumiTube dan dari galeri, dan tidak bisa dikembalikan. Videonya bisa diunduh lagi kapan saja.") },
        confirmButton = { TextButton({ Downloads.remove(ids); deleting = null; pick.stop() }) { Text("Hapus") } }, dismissButton = { TextButton({ deleting = null }) { Text("Batal") } }, containerColor = water.panel) }
}

@Composable
private fun Recording(d: Download) = Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
    Still(d.clip, Modifier.width(120.dp), 12.dp)
    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
        Text(d.clip.title, color = water.text, style = Type.action, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(d.problem ?: ("Merekam  ·  " + com.vickvam.lumitube.clock(Downloads.recorded[d.clip.id] ?: 0.0)), Modifier.padding(top = 5.dp), if (d.problem == null) LIVE else water.soft, style = Type.small)
    }
    if (d.problem == null) Pill("Selesai", strong = true) { Downloads.stop(d.clip.id) } else Tap(Icons.Rounded.Close, "Hapus") { Downloads.remove(d.clip.id) }
}

@Composable
private fun Waiting(d: Download) = Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
    Still(d.clip, Modifier.width(120.dp), 12.dp)
    val part = Downloads.progress[d.clip.id] ?: 0f
    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
        Text(d.clip.title, color = water.text, style = Type.action, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(d.problem ?: if (d.paused) "Dijeda  ·  ${(part * 100).toInt()}%" else if (part > 0) "${(part * 100).toInt()}%  ·  ${bytes(Downloads.speed).ifEmpty { "0 MB" }}/dtk" else "Menunggu giliran", Modifier.padding(vertical = 5.dp), water.soft, style = Type.small)
        Fill(part)
    }
    if (d.paused || d.problem != null) Tap(if (d.problem != null) Icons.Rounded.Refresh else Icons.Rounded.PlayArrow, "Lanjutkan") { Downloads.resume(d.clip.id) } else Tap(Icons.Rounded.Pause, "Jeda") { Downloads.pause(d.clip.id) }
    Tap(Icons.Rounded.Close, "Batalkan") { Downloads.remove(d.clip.id) }
}

@Composable
fun SettingsPage(nav: Nav) {
    val s = Store.settings
    val ctx = LocalContext.current
    var pick by remember { mutableStateOf<Triple<String, List<Pair<String, Settings>>, Settings>?>(null) }
    val heights = listOf(144, 240, 360, 480, 720, 1080, 1440)
    Column(Modifier.fillMaxSize()) {
        Header("Pengaturan", nav.back)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            AccountCard()
            Group("Mode tampilan dan kinerja") {
                Column(Modifier.padding(14.dp)) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(water.glass).padding(4.dp)) {
                        for ((m, name) in listOf(Mode.Performance to "Performa", Mode.Balance to "Seimbang")) {
                            val on = Store.fast == (m == Mode.Performance)
                            Box(Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(13.dp)).then(if (on) Modifier.background(water.flow) else Modifier).clickable { Store.set { it.copy(mode = m) } }, Alignment.Center) { Text(name, color = if (on) Color.White else water.soft, style = Type.action) }
                        }
                    }
                    Text(if (Store.fast) "Paling ringan untuk HP low-end: animasi mati, gambar lebih kecil, video streaming maksimal 480p dengan codec yang ramah chip lama, dan buffer hemat memori." else "Animasi air aktif, gambar lebih tajam, dan kualitas video mengikuti pilihan Anda.", Modifier.padding(top = 10.dp), water.soft, style = Type.small)
                }
            }
            Group("Pembaruan") { UpdateRow() ; Toggle("Cek otomatis saat dibuka", "Anda ditanya dulu kalau ada versi baru: pasang sekarang atau lain kali", s.updateOnStart) { v -> Store.set { it.copy(updateOnStart = v) } } }
            Group("Tampilan") { Pick("Tema", when (s.look) { Look.Dark -> "Laut dalam (gelap)"; Look.Light -> "Permukaan (terang)"; Look.System -> "Ikuti sistem" }) { pick = Triple("Tema", listOf("Laut dalam (gelap)" to s.copy(look = Look.Dark), "Permukaan (terang)" to s.copy(look = Look.Light), "Ikuti sistem" to s.copy(look = Look.System)), s) } }
            Group("Pemutaran") {
                Pick("Kualitas di Wi-Fi", "${s.wifiQuality}p") { pick = Triple("Kualitas di Wi-Fi", heights.map { "${it}p" to s.copy(wifiQuality = it) }, s) }
                Pick("Kualitas di data seluler", "${s.mobileQuality}p") { pick = Triple("Kualitas di data seluler", heights.map { "${it}p" to s.copy(mobileQuality = it) }, s) }
                Pick("Ketuk dua kali untuk melompat", "${s.skip} detik") { pick = Triple("Lompat berapa detik?", listOf(5, 10, 15, 20, 30, 60).map { "$it detik" to s.copy(skip = it) }, s) }
                Toggle("Putar otomatis", "Lanjut ke video berikutnya", s.autoplay) { v -> Store.set { it.copy(autoplay = v) } }
                Toggle("Layar tetap menyala", "Selama video diputar di layar atau di jendela kecil, HP tidak meredup dan tidak terkunci sendiri", s.awake) { v -> Store.set { it.copy(awake = v) } }
                Toggle("Putar di latar belakang", "Suara tetap jalan saat layar mati", s.background) { v -> Store.set { it.copy(background = v) } }
                Toggle("Gambar dalam gambar", "Video mengecil saat Anda membuka aplikasi lain", s.pip) { v -> Store.set { it.copy(pip = v) } }
                if (s.pip) Toggle("Tutup aplikasi bersama jendela kecil", "Menutup gambar dalam gambar juga menutup LumiTube", s.closeWithPip) { v -> Store.set { it.copy(closeWithPip = v) } }
            }
            Group("Beranda dan tautan") {
                Toggle("Putar otomatis di beranda", "Video tampil tanpa suara saat Anda berhenti menggulir", Store.previews) { v -> Store.set { it.copy(previews = v) }; if (!v) com.vickvam.lumitube.Previews.stop() }
                LinksRow()
            }
            Group("Unduhan") {
                Pick("Kualitas yang disarankan", "${s.downloadQuality}p") { pick = Triple("Kualitas unduhan", heights.map { "${it}p" to s.copy(downloadQuality = it) }, s) }
                Toggle("Hanya lewat Wi-Fi", null, s.downloadWifiOnly) { v -> Store.set { it.copy(downloadWifiOnly = v) }; Downloads.go() }
                Toggle("Simpan juga ke galeri", "Salinannya ada di folder Movies/LumiTube, jadi memakai ruang dua kali", s.toGallery) { v -> Store.set { it.copy(toGallery = v) }; com.vickvam.lumitube.Gallery.go() }
            }
            Group("Privasi dan wilayah") {
                Toggle("Simpan riwayat tontonan", "Hanya di HP ini", s.keepHistory) { v -> Store.set { it.copy(keepHistory = v) } }
                if (Store.lib.hidden.isNotEmpty()) Pick("Yang disembunyikan", "${Store.lib.hidden.size} video dan channel. Ketuk untuk menampilkan semua lagi") { Store.update { it.copy(hidden = emptyList()) } }
                val regions = listOf("ID" to "Indonesia", "MY" to "Malaysia", "SG" to "Singapura", "US" to "Amerika Serikat", "GB" to "Inggris", "JP" to "Jepang", "KR" to "Korea Selatan", "IN" to "India")
                Pick("Wilayah konten", regions.firstOrNull { it.first == s.region }?.second ?: s.region) { pick = Triple("Wilayah konten", regions.map { it.second to s.copy(region = it.first) }, s) }
            }
            Group("Pengaturan bawaan") {
                fun told(s: Settings) = listOf("Mode" to if ((s.mode ?: Store.usual) == Mode.Performance) "Performa" else "Seimbang", "Cek pembaruan otomatis" to onOff(s.updateOnStart), "Tema" to when (s.look) { Look.Dark -> "Laut dalam (gelap)"; Look.Light -> "Permukaan (terang)"; Look.System -> "Ikuti sistem" },
                    "Kualitas di Wi-Fi" to "${s.wifiQuality}p", "Kualitas di data seluler" to "${s.mobileQuality}p", "Ketuk dua kali untuk melompat" to "${s.skip} detik", "Putar otomatis" to onOff(s.autoplay), "Layar tetap menyala" to onOff(s.awake), "Putar di latar belakang" to onOff(s.background), "Gambar dalam gambar" to onOff(s.pip), "Tutup aplikasi bersama jendela kecil" to onOff(s.closeWithPip),
                    "Putar otomatis di beranda" to onOff(s.previews ?: ((s.mode ?: Store.usual) != Mode.Performance)), "Kualitas unduhan" to "${s.downloadQuality}p", "Unduh hanya lewat Wi-Fi" to onOff(s.downloadWifiOnly), "Simpan juga ke galeri" to onOff(s.toGallery), "Simpan riwayat tontonan" to onOff(s.keepHistory), "Wilayah konten" to s.region)
                ResetRow(told(s), told(Settings()), null) { Store.reset(); if (!Store.previews) com.vickvam.lumitube.Previews.stop(); Downloads.go(); com.vickvam.lumitube.Gallery.go() }
            }
            Group("Tentang") {
                Pick("LumiTube ${BuildConfig.VERSION_NAME}", "Mengalir seperti air. Aplikasi tidak resmi, tidak terkait dengan YouTube atau Google") {}
                Pick("Catatan PiP", "Kalau jendela kecil tidak muncul di HP Anda: ketuk untuk menyalin, lalu kirim. Isinya hanya tanda dari sistem HP") { ctx.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("PiP", com.vickvam.lumitube.Notes.text())); android.widget.Toast.makeText(ctx, "Tersalin", android.widget.Toast.LENGTH_SHORT).show() }
                Pick("Kode sumber dan lisensi", "GPL-3.0  ·  github.com/${Updater.REPO}") { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/${Updater.REPO}/tree/main/LumiTube"))) } }
            }
            Spacer(Modifier.height(168.dp))
        }
    }
    pick?.let { (title, all, now) -> Sheet({ pick = null }, title) { all.forEach { (name, new) -> Line(null, name, on = new == now) { Store.set { new }; pick = null } } } }
}

/** Whether YouTube links open here, and the way to Android's own switch for it: only its owner can claim a website by itself. */
@Composable
private fun LinksRow() {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(opensLinks(ctx)) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { on = opensLinks(ctx); onPauseOrDispose {} }
    Pick("Buka tautan YouTube di LumiTube", if (on) "Aktif. Tautan YouTube langsung terbuka di sini" else "Ketuk, aktifkan \"Buka tautan yang didukung\", lalu centang semua alamat youtube.com dan youtu.be") {
        val uri = android.net.Uri.parse("package:${ctx.packageName}")
        val i = if (android.os.Build.VERSION.SDK_INT >= 31) Intent(android.provider.Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, uri) else Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)
        runCatching { ctx.startActivity(i) }.onFailure { runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)) } }
    }
}

private fun opensLinks(ctx: android.content.Context): Boolean = if (android.os.Build.VERSION.SDK_INT >= 31) runCatching {
    val s = ctx.getSystemService(android.content.pm.verify.domain.DomainVerificationManager::class.java).getDomainVerificationUserState(ctx.packageName)
    s?.isLinkHandlingAllowed == true && s.hostToStateMap["www.youtube.com"].let { it == android.content.pm.verify.domain.DomainVerificationUserState.DOMAIN_STATE_SELECTED || it == android.content.pm.verify.domain.DomainVerificationUserState.DOMAIN_STATE_VERIFIED }
}.getOrDefault(false) else ctx.packageManager.resolveActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.youtube.com/watch?v=aqz-KE-bpKQ")), 0)?.activityInfo?.packageName == ctx.packageName

/** Asks about a new version, and shows how far its download is. */
@Composable
fun UpdateDialog() {
    val ctx = LocalContext.current
    val u = Updater.state
    val r = when (u) { is Updater.State.Available -> u.release; is Updater.State.Loading -> u.release; is Updater.State.Ready -> u.release; else -> null }
    if (!Updater.asking || r == null && u !is Updater.State.Failed) return
    val later = { Updater.asking = false }
    AlertDialog(later, title = { Text(if (r == null) "Pembaruan belum terpasang" else "LumiTube ${r.version} tersedia") }, text = {
        Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
            when (u) {
                is Updater.State.Loading -> { Text("Mengunduh ${(u.progress * 100).toInt()}%", color = water.text, style = Type.body); Fill(u.progress, Modifier.padding(top = 10.dp)) }
                is Updater.State.Ready -> Text("Sudah terunduh. Kalau Android meminta izin memasang aplikasi, izinkan LumiTube, lalu tekan Pasang lagi.", color = water.text, style = Type.body)
                is Updater.State.Failed -> Text(u.why, color = water.text, style = Type.body)
                else -> { Text("Data dan unduhan Anda tetap ada." + (if ((r?.size ?: 0) > 0) "  Ukuran ${bytes(r!!.size)}." else ""), color = water.text, style = Type.body); if (!r?.notes.isNullOrEmpty()) Text(r!!.notes.replace("**", ""), Modifier.padding(top = 12.dp), water.soft, style = Type.small) }
            }
        }
    }, confirmButton = { when (u) {
        is Updater.State.Available -> TextButton({ Updater.get(u.release, ctx) }) { Text("Unduh dan pasang") }
        is Updater.State.Ready -> TextButton({ Updater.install(ctx, u.file) }) { Text("Pasang") }
        is Updater.State.Failed -> TextButton({ Updater.check() }) { Text("Coba lagi") }
        else -> {}
    } }, dismissButton = { TextButton(later) { Text(if (u is Updater.State.Loading) "Sembunyikan" else "Lain kali") } }, containerColor = water.panel)
}

@Composable
private fun UpdateRow() {
    val ctx = LocalContext.current
    val u = Updater.state
    Column(Modifier.fillMaxWidth().padding(14.dp)) {
        Text(when (u) {
            is Updater.State.Idle -> "Versi terpasang ${BuildConfig.VERSION_NAME}"
            is Updater.State.Checking -> "Memeriksa rilis di GitHub…"
            is Updater.State.Latest -> "LumiTube ${BuildConfig.VERSION_NAME} sudah versi terbaru"
            is Updater.State.Available -> "LumiTube ${u.release.version} tersedia"
            is Updater.State.Loading -> "Mengunduh LumiTube ${u.release.version}  ·  ${(u.progress * 100).toInt()}%"
            is Updater.State.Ready -> "LumiTube ${u.release.version} siap dipasang"
            is Updater.State.Failed -> u.why
        }, color = water.text, style = Type.head)
        if (u is Updater.State.Loading) Fill(u.progress, Modifier.padding(top = 10.dp))
        if (u is Updater.State.Ready && u.release.notes.isNotEmpty()) Text(u.release.notes, Modifier.padding(top = 6.dp), water.soft, style = Type.small, maxLines = 8, overflow = TextOverflow.Ellipsis)
        Row(Modifier.padding(top = 12.dp)) { if (u is Updater.State.Ready) Pill("Pasang sekarang", Icons.Rounded.SystemUpdate, true) { Updater.install(ctx, u.file) } else if (u is Updater.State.Available) Pill("Unduh dan pasang", Icons.Rounded.SystemUpdate, true) { Updater.asking = true; Updater.get(u.release, ctx) } else Pill("Cek update", Icons.Rounded.SystemUpdate, true) { Updater.check() } }
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) = Column(Modifier.padding(top = 20.dp)) { Text(title, Modifier.padding(start = 6.dp, bottom = 8.dp), water.accent, style = Type.action); Panel(Modifier.fillMaxWidth()) { Column { content() } } }

@Composable
private fun Pick(title: String, value: String, onClick: () -> Unit) = Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp)) { Text(title, color = water.text, style = Type.head); Text(value, color = water.soft, style = Type.small) }

@Composable
private fun Toggle(title: String, sub: String?, on: Boolean, change: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().clickable { change(!on) }.padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f).padding(end = 12.dp)) { Text(title, color = water.text, style = Type.head); if (sub != null) Text(sub, color = water.soft, style = Type.small) }
    Switch(on, change)
}

/** Every setting back to how a new installation has it, after showing which ones that changes. */
@Composable
internal fun ResetRow(now: List<Pair<String, String>>, then: List<Pair<String, String>>, note: String?, reset: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    Pick("Atur ke default", "Kembalikan semua pengaturan seperti saat aplikasi baru dipasang") { asking = true }
    if (!asking) return
    val other = now.zip(then).filter { (a, b) -> a.second != b.second }
    AlertDialog({ asking = false }, title = { Text(if (other.isEmpty()) "Sudah sesuai default" else "Atur ke default?") }, text = {
        Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
            if (other.isEmpty()) Text("Semua pengaturan sama seperti saat aplikasi baru dipasang.", color = water.text, style = Type.body)
            else {
                Text("Yang akan berubah:", color = water.text, style = Type.body)
                other.forEach { (a, b) -> Column(Modifier.padding(top = 10.dp)) { Text(a.first, color = water.text, style = Type.action); Text("${a.second}  →  ${b.second}", color = water.accent, style = Type.small) } }
                Text("Akun, koleksi, histori, dan unduhan tidak berubah." + note?.let { " $it" }.orEmpty(), Modifier.padding(top = 14.dp), water.soft, style = Type.small)
            }
        }
    }, confirmButton = { TextButton({ asking = false; if (other.isNotEmpty()) reset() }) { Text(if (other.isEmpty()) "Tutup" else "Atur ke default") } },
        dismissButton = { if (other.isNotEmpty()) TextButton({ asking = false }) { Text("Batal") } }, containerColor = water.panel)
}
internal fun onOff(on: Boolean) = if (on) "Aktif" else "Mati"
