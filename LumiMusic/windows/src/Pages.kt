package com.vickvam.lumimusic.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import lumi.desk.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Sync
import lumi.desk.AlertDialog
import androidx.compose.material3.Text
import lumi.desk.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vickvam.lumimusic.BuildConfig
import com.vickvam.lumimusic.Copies
import com.vickvam.lumimusic.Downloads
import com.vickvam.lumimusic.LoginActivity
import com.vickvam.lumimusic.Look
import com.vickvam.lumimusic.Mode
import com.vickvam.lumimusic.Now
import com.vickvam.lumimusic.Quality
import com.vickvam.lumimusic.Settings
import com.vickvam.lumimusic.Sources
import com.vickvam.lumimusic.Store
import com.vickvam.lumimusic.Sync
import com.vickvam.lumimusic.Updater
import com.vickvam.lumimusic.bytes
import com.vickvam.lumimusic.yt.Mood
import com.vickvam.lumimusic.yt.Search
import lumi.desk.LazyRow
import lumi.desk.LocalConfiguration
import lumi.desk.openWeb
import lumi.desk.showFile

/** How many covers stand beside each other */
@Composable fun dial() = (LocalConfiguration.current.screenWidthDp / 150).coerceIn(3, 9)
@Composable fun tiles() = Grid.tiles
object Grid { var tiles by mutableIntStateOf(4) }

/** What F5 does on the page that's open */
object Fresh { var go: (() -> Unit)? = null }

@Composable
fun Home(nav: Nav) {
    val first = home()
    LaunchedEffect(first) { first.first() }
    val moods = listOf<Mood?>(null) + first.chips.distinctBy { it.name }
    var at by rememberSaveable { mutableIntStateOf(0) }
    val mood = moods.getOrNull(at)
    val p = home(mood)
    LaunchedEffect(p) { Fresh.go = { p.refresh() } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            LazyRow(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { itemsIndexed(moods) { i, m -> Choice(m?.name ?: "Untuk Anda", i == at) { if (i == at) p.scroll.requestScrollToItem(0) else at = i } } }
            Tap(Icons.Rounded.Refresh, "Muat ulang (F5)", if (p.busy) water.accent else water.soft, 22.dp) { p.refresh() }
        }
        androidx.compose.runtime.key(at) { Feed(mood, nav) }
    }
}

/** What a search found. The words themselves are typed in the title bar. */
@Composable
fun FoundPage(asked: String, nav: Nav) {
    var kind by rememberSaveable { mutableStateOf(Search.All) }
    val h = Hunt.of(asked, kind)
    LaunchedEffect(h) { h.first(); Fresh.go = { h.again() } }
    LoadMore(h.scroll) { h.further() }
    Column(Modifier.fillMaxSize()) {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(Search.entries) { k -> Choice(k.label, k == kind) { kind = k } } }
        LazyColumn(Modifier.fillMaxSize(), h.scroll, contentPadding = PaddingValues(bottom = BELOW)) {
            val f = h.found
            if (f == null) item { if (h.problem != null) Trouble(h.problem.orEmpty()) { h.again() } else Ghosts() }
            else {
                if (f.top != null || f.topSong != null) item { Box(Modifier.widthIn(max = 620.dp)) { Top(f, nav) } }
                f.shelves.forEachIndexed { n, s ->
                    if (s.title.isNotEmpty() && f.shelves.size > 1 && n > 0) item { Text(s.title, Modifier.padding(start = 16.dp, top = 14.dp, bottom = 6.dp), water.text, style = Type.title) }
                    if (kind == Search.Videos) items(s.songs.chunked(Grid.tiles)) { few -> Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp)) { few.forEach { v -> BoxWithConstraints(Modifier.weight(1f)) { VideoTile(v, nav, maxWidth) { Now.one(v) } } }; repeat(Grid.tiles - few.size) { Spacer(Modifier.weight(1f)) } } }
                    else items(s.songs) { x -> SongRow(x, nav, sub = about(x, true)) { Now.one(x) } }
                    items(s.cards) { CardRow(it, nav) }
                }
                if (h.busy) item { Wait() } else if (f.top == null && f.topSong == null && f.shelves.isEmpty()) item { Empty("Tidak ada hasil", "Coba kata lain.") }
            }
        }
    }
}

val KEYS = listOf("Spasi" to "Putar atau jeda", "Ctrl + →  /  ←" to "Lagu berikutnya atau sebelumnya", "→  /  ←" to "Maju atau mundur 5 detik", "↑  /  ↓" to "Volume", "M" to "Bisukan", "S" to "Acak", "R" to "Ulangi", "L" to "Suka", "N" to "Buka atau tutup pemutar besar", "Y" to "Lirik", "P" to "Lirik mengambang",
    "/  atau Ctrl + F" to "Cari", "Ctrl + V" to "Buka tautan YouTube Music yang disalin", "Esc atau Alt + ←" to "Kembali", "F5" to "Muat ulang halaman")

@Composable
fun SetupPage(nav: Nav) {
    val s = Store.settings
    var choosing by remember { mutableStateOf<String?>(null) }
    var leaving by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) { Column(Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
        Header("Pengaturan", nav.back)
        Panel(Modifier.fillMaxWidth()) { Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            val me = Store.lib.me
            Cover(me?.picture, Modifier.size(52.dp), CircleShape)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(if (Sync.signedIn) me?.name?.ifEmpty { null } ?: "Akun YouTube Music" else "Belum masuk", color = water.text, style = Type.head)
                Text(Sync.step ?: Sync.problem ?: if (Sync.signedIn) "Disinkronkan otomatis setiap aplikasi dibuka" else "Masuk untuk membawa koleksi Anda. Akun hanya dibaca.", color = water.soft, style = Type.small)
            }
            if (Sync.signedIn) { Tap(Icons.Rounded.Sync, "Sinkronkan sekarang", water.accent) { Sync.run() }; Tap(Icons.AutoMirrored.Rounded.Logout, "Keluar") { leaving = true } } else Pill("Masuk", strong = true) { LoginActivity.open() }
        } }
        Group("Tampilan") {
            Column(Modifier.padding(14.dp)) {
                Segments(listOf("Performa", "Seimbang"), if (Store.fast) 0 else 1) { i -> Store.set { it.copy(mode = if (i == 0) Mode.Performance else Mode.Balance) } }
                Text("Performa: gambar ringan dan tanpa animasi air. Seimbang: ombak bergerak mengikuti lagu.", Modifier.padding(top = 8.dp), water.soft, style = Type.small)
            }
            Ask("Tema", when (s.look) { Look.Dark -> "Laut dalam (gelap)"; Look.Light -> "Permukaan (terang)"; else -> "Ikuti Windows" }) { choosing = "look" }
        }
        Group("Suara") {
            Ask("Kualitas suara", s.wifi.label) { choosing = "wifi" }
            Ask("Equalizer", if (s.equalizer) s.preset else "Mati") { nav.go(Place.Tone) }
            Toggle("Samakan volume", "Lagu keras dan pelan terdengar kurang lebih sama", s.even) { v -> Store.set { it.copy(even = v) } }
            Ask("Transisi halus", if (s.fade == 0) "Mati" else "${s.fade} detik di awal dan akhir lagu") { choosing = "fade" }
        }
        Group("Pemutaran") {
            Toggle("Radio setelah satu lagu", "Lagu serupa menyusul setelah lagu yang Anda pilih. Kalau mati, musik berhenti", s.radio) { v -> Store.set { it.copy(radio = v) }; Now.retune() }
            Toggle("Radio setelah playlist", "Lagu serupa menyusul setelah lagu terakhir di playlist atau album. Kalau mati, musik berhenti", s.radioList) { v -> Store.set { it.copy(radioList = v) }; Now.retune() }
            Toggle("Lirik mengambang saat berpindah aplikasi", "Lirik berjalan di jendela kecil saat Anda membuka aplikasi lain atau mengecilkan LumiMusic", s.floating) { v -> Store.set { it.copy(floating = v) } }
            Toggle("Tutup aplikasi bersama jendela kecil", "Tanda silang di jendela lirik menghentikan musik dan menutup LumiMusic. Bergantian dengan pilihan di bawah: salah satu selalu aktif", s.closeWithPip) { v -> Store.set { it.copy(closeWithPip = v, afterClose = !v) } }
            Toggle("Tetap memutar saat jendela ditutup", "Musik berlanjut, dan LumiMusic ada di sebelah jam. Kalau dijeda, menutup jendela mengakhiri semuanya. Bergantian dengan pilihan di atas", s.afterClose) { v -> Store.set { it.copy(afterClose = v, closeWithPip = !v) } }
            Toggle("Simpan histori", "Hanya di komputer ini, untuk Sering diputar dan beranda", s.keepHistory) { v -> Store.set { it.copy(keepHistory = v) } }
            Ask("Wilayah musik", REGIONS.firstOrNull { it.first == s.region }?.second ?: s.region) { choosing = "region" }
        }
        Group("Unduhan") {
            Ask("Kualitas unduhan", s.download.label) { choosing = "download" }
            val done = Downloads.done
            Toggle("Simpan juga sebagai file biasa", if (!s.copyToMusic) "Salinannya ada di ${Copies.FOLDER} untuk aplikasi lain, jadi memakai ruang dua kali" else "${done.count { it.copy != null && it.copy != Copies.FAILED }} dari ${done.size} lagu ada di ${Copies.FOLDER}", s.copyToMusic) { v -> Store.set { it.copy(copyToMusic = v) }; if (v) Downloads.copyAgain() }
            Ask("Buka folder musik", Copies.FOLDER) { showFile(com.vickvam.lumimusic.folder.apply { mkdirs() }) }
        }
        Group("Penyimpanan") {
            var kept by remember { mutableLongStateOf(Sources.kept) }
            Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Lagu yang baru didengar", color = water.text, style = Type.body); Text("${bytes(kept)} dari ${room(s.cache)}, diputar lagi tanpa kuota", color = water.soft, style = Type.small); Fill(kept / (s.cache * 1e6f), Modifier.padding(top = 8.dp, end = 10.dp)) }
                TextButton({ Sources.forget(); kept = Sources.kept }) { Text("Hapus") }
            }
            Ask("Batas simpanan", "${room(s.cache)}. Kalau penuh, lagu yang paling lama tidak didengar terhapus sendiri. Unduhan tidak ikut terhapus") { choosing = "cache" }
            Text("Unduhan memakai ${bytes(Downloads.used)}", Modifier.padding(start = 14.dp, bottom = 12.dp), water.soft, style = Type.small)
        }
        Group("Pembaruan") { UpdateRow(); Toggle("Cek otomatis saat dibuka", "Rilis baru di GitHub ditanyakan dulu sebelum diunduh", s.updateOnStart) { v -> Store.set { it.copy(updateOnStart = v) } } }
        Group("Pengaturan bawaan") {
                fun told(s: Settings) = listOf("Mode" to if ((s.mode ?: Store.usual) == Mode.Performance) "Performa" else "Seimbang", "Tema" to when (s.look) { Look.Dark -> "Laut dalam (gelap)"; Look.Light -> "Permukaan (terang)"; else -> "Ikuti Windows" },
                    "Kualitas suara" to s.wifi.label, "Equalizer" to if (s.equalizer) s.preset else "Mati", "Samakan volume" to onOff(s.even), "Transisi halus" to if (s.fade == 0) "Mati" else "${s.fade} detik", "Radio setelah satu lagu" to onOff(s.radio), "Radio setelah playlist" to onOff(s.radioList), "Lirik mengambang saat berpindah aplikasi" to onOff(s.floating), "Tutup aplikasi bersama jendela kecil" to onOff(s.closeWithPip), "Tetap memutar saat jendela ditutup" to onOff(s.afterClose), "Simpan histori" to onOff(s.keepHistory),
                    "Wilayah musik" to (REGIONS.firstOrNull { it.first == s.region }?.second ?: s.region), "Kualitas unduhan" to s.download.label, "Simpan juga sebagai file biasa" to onOff(s.copyToMusic), "Batas simpanan" to room(s.cache), "Cek pembaruan otomatis" to onOff(s.updateOnStart))
                ResetRow(told(s), told(Settings()), lets(s)) { afresh() }
        }
        Group("Pintasan keyboard") { Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.spacedBy(7.dp)) { KEYS.forEach { (k, what) -> Row { Text(k, Modifier.weight(0.4f), water.accent, style = Type.action); Text(what, Modifier.weight(0.6f), water.text, style = Type.body) } } } }
        Group("Tentang") {
            Ask("LumiMusic ${BuildConfig.VERSION_NAME} untuk Windows", "Kode sumber: github.com/${Updater.REPO}") { openWeb("https://github.com/${Updater.REPO}/tree/main/LumiMusic/windows") }
            Text("LumiMusic tidak dibuat atau didukung oleh Google. Lirik bertempo dari BetterLyrics dan LRCLIB.", Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp), water.soft, style = Type.small)
        }
        Spacer(Modifier.height(40.dp))
    } }
    val close = { choosing = null }
    when (val c = choosing) {
        "look" -> Sheet(close, "Tema") { listOf(Look.Dark to "Laut dalam (gelap)", Look.Light to "Permukaan (terang)", Look.System to "Ikuti Windows").forEach { (l, n) -> Line(null, n, on = s.look == l) { Store.set { it.copy(look = l) }; close() } } }
        "wifi", "download" -> Sheet(close, if (c == "wifi") "Kualitas suara" else "Kualitas unduhan") { Quality.entries.forEach { q -> Line(null, q.label, q.sub, (if (c == "wifi") s.wifi else s.download) == q) { Store.set { if (c == "wifi") it.copy(wifi = q) else it.copy(download = q) }; close() } } }
        "fade" -> Sheet(close, "Transisi halus") { listOf(0, 2, 4, 6, 8, 12).forEach { n -> Line(null, if (n == 0) "Mati" else "$n detik", on = s.fade == n) { Store.set { it.copy(fade = n) }; close() } } }
        "cache" -> Sheet(close, "Batas simpanan lagu yang didengar") { listOf(256, 512, 1024, 2048, 5120, 10240, 20480).forEach { n -> Line(null, room(n), "Sekitar ${n / 4} lagu kualitas tinggi", s.cache == n) { Store.set { it.copy(cache = n) }; Sources.resized(); close() } } }
        "region" -> Sheet(close, "Wilayah musik") { REGIONS.forEach { (k, n) -> Line(null, n, on = s.region == k) { if (s.region != k) { Store.set { it.copy(region = k) }; Pages.forget(); Load.forget() }; close() } } }
    }
    if (leaving) AlertDialog({ leaving = false }, title = { Text("Keluar dari YouTube Music?") }, text = { Text("Koleksi yang sudah dibaca bisa tetap disimpan di komputer ini.") }, confirmButton = { TextButton({ leaving = false; Sync.signOut(false); Pages.forget() }) { Text("Keluar, simpan koleksi") } }, dismissButton = { TextButton({ leaving = false; Sync.signOut(true); Pages.forget() }) { Text("Keluar dan hapus") } }, containerColor = water.panel)
}

/** The head of any list: its cover at the left, and beside it what it is and what to do with all of it. */
@Composable
internal fun Head(title: String, sub: String, cover: @Composable (Modifier) -> Unit, about: String = "", by: List<com.vickvam.lumimusic.yt.Link> = emptyList(), nav: Nav, songs: List<com.vickvam.lumimusic.yt.Song>, name: String, extra: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {}, shuffle: () -> Unit = { Now.play(songs, 0, name, true) }, play: () -> Unit) {
    var all by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(26.dp), Alignment.CenterVertically) {
        cover(Modifier.size(196.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = water.text, style = Type.big.copy(fontSize = Type.big.fontSize * 1.2f, lineHeight = Type.big.lineHeight * 1.2f), maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (by.isNotEmpty()) Text(by.joinToString(", ") { it.name }, Modifier.padding(top = 4.dp).clip(RoundedCornerShape(8.dp)).clickable(enabled = by[0].id.isNotEmpty()) { nav.go(Place.Who(by[0].id, by[0].name)) }, water.accent, style = Type.head)
            if (sub.isNotEmpty()) Text(sub, Modifier.padding(top = 4.dp), water.soft, style = Type.small)
            if (about.isNotEmpty()) Text(about, Modifier.padding(top = 8.dp).clickable { all = !all }, water.soft, style = Type.body, maxLines = if (all) 40 else 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Pill("Putar", Icons.Rounded.PlayArrow, true, Modifier.widthIn(min = 120.dp), 42.dp, play); Pill("Acak", Icons.Rounded.Shuffle, modifier = Modifier.widthIn(min = 110.dp), tall = 42.dp, onClick = shuffle); extra() }
        }
    }
}
