package com.vickvam.lumitube.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NotInterested
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistRemove
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vickvam.lumitube.BuildConfig
import com.vickvam.lumitube.Downloads
import com.vickvam.lumitube.Look
import com.vickvam.lumitube.Mode
import com.vickvam.lumitube.Now
import com.vickvam.lumitube.PairTv
import com.vickvam.lumitube.Party
import com.vickvam.lumitube.Playlist
import com.vickvam.lumitube.Previews
import com.vickvam.lumitube.Settings
import com.vickvam.lumitube.Store
import com.vickvam.lumitube.Sync
import com.vickvam.lumitube.Updater
import com.vickvam.lumitube.about
import com.vickvam.lumitube.bytes
import com.vickvam.lumitube.ui.Fill
import com.vickvam.lumitube.ui.Sym
import com.vickvam.lumitube.ui.Type
import com.vickvam.lumitube.ui.water
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.YouTube
import kotlinx.coroutines.flow.drop

@Composable
private fun Part2(title: String, content: @Composable () -> Unit) = Column(Modifier.padding(start = EDGE, end = EDGE, bottom = 16.dp)) { Text(title, Modifier.padding(start = 14.dp, bottom = 6.dp), water.accent, style = Type.action); Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(water.glass).padding(5.dp)) { content() } }

@Composable
private fun Switch(title: String, sub: String?, on: Boolean, change: (Boolean) -> Unit) = Spot("set:$title", { change(!on) }, Modifier.fillMaxWidth(), zoom = 1f, rim = 0.dp, shape = RoundedCornerShape(16.dp)) { f ->
    Row(Modifier.fillMaxWidth().background(if (f) lit else Color.Transparent).heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, color = if (f) onLit else water.text, style = Type.head); if (sub != null) Text(sub, color = if (f) onLitSoft else water.soft, style = Type.small) }
        Box(Modifier.width(44.dp).height(24.dp).clip(CircleShape).then(if (on) Modifier.background(water.flow) else Modifier.background(Color(0x668FB0D8))).padding(3.dp), if (on) Alignment.CenterEnd else Alignment.CenterStart) { Box(Modifier.size(18.dp).clip(CircleShape).background(Color.White)) }
    }
}

@Composable
fun SettingsPage(go: Go) {
    val s = Store.settings
    var pick by remember { mutableStateOf<Triple<String, List<Pair<String, Settings>>, Settings>?>(null) }
    Pages {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 22.dp, bottom = 60.dp)) {
            item { Text("Pengaturan", Modifier.padding(start = EDGE, bottom = 12.dp), water.text, style = Type.big) }
            item { Account(go, true) }
            item { Part2("Tampilan dan kinerja") {
                Row1(null, "Mode", if (Store.fast) "Performa: animasi mati, gambar dan buffer lebih ringan untuk TV lama" else "Seimbang: animasi air aktif dan gambar lebih tajam") { pick = Triple("Mode", listOf("Performa" to s.copy(mode = Mode.Performance), "Seimbang" to s.copy(mode = Mode.Balance)), s) }
                Row1(null, "Tema", if (s.look == Look.Light) "Permukaan (terang)" else "Laut dalam (gelap)") { pick = Triple("Tema", listOf("Laut dalam (gelap)" to s.copy(look = Look.Dark), "Permukaan (terang)" to s.copy(look = Look.Light)), s) }
                Switch("Pratinjau di beranda", "Video tampil tanpa suara saat remote berhenti di atasnya", Store.previews) { v -> Store.set { it.copy(previews = v) }; if (!v) Previews.stop() }
            } }
            item { Part2("Pemutaran") {
                Row1(null, "Kualitas video", "Sampai ${s.wifiQuality}p. Turun sendiri kalau jaringan atau TV tidak kuat") { pick = Triple("Kualitas video", listOf(360, 480, 720, 1080, 1440, 2160).map { "${it}p" to s.copy(wifiQuality = it) }, s) }
                Row1(null, "Lompatan tombol kiri dan kanan", "${s.skip} detik") { pick = Triple("Lompat berapa detik?", listOf(5, 10, 15, 20, 30, 60).map { "$it detik" to s.copy(skip = it) }, s) }
                Switch("Putar otomatis", "Lanjut ke video berikutnya", s.autoplay) { v -> Store.set { it.copy(autoplay = v) } }
            } }
            item { Part2("Pembaruan") { UpdateRow(); Switch("Cek otomatis saat dibuka", "Anda ditanya dulu kalau ada versi baru", s.updateOnStart) { v -> Store.set { it.copy(updateOnStart = v) } } } }
            item { Part2("Unduhan, privasi, dan wilayah") {
                Row1(null, "Kualitas unduhan", "${s.downloadQuality}p") { pick = Triple("Kualitas unduhan", listOf(360, 480, 720, 1080).map { "${it}p" to s.copy(downloadQuality = it) }, s) }
                Switch("Simpan riwayat tontonan", "Hanya di TV ini", s.keepHistory) { v -> Store.set { it.copy(keepHistory = v) } }
                if (Store.lib.hidden.isNotEmpty()) Row1(null, "Yang disembunyikan", "${Store.lib.hidden.size} video dan channel. Tekan OK untuk menampilkan semua lagi") { Store.update { it.copy(hidden = emptyList()) } }
                val regions = listOf("ID" to "Indonesia", "MY" to "Malaysia", "SG" to "Singapura", "US" to "Amerika Serikat", "GB" to "Inggris", "JP" to "Jepang", "KR" to "Korea Selatan", "IN" to "India")
                Row1(null, "Wilayah konten", regions.firstOrNull { it.first == s.region }?.second ?: s.region) { pick = Triple("Wilayah konten", regions.map { it.second to s.copy(region = it.first) }, s) }
            } }
            item { Part2("Tentang") { Row1(null, "LumiTube TV ${BuildConfig.VERSION_NAME}", "Aplikasi tidak resmi, tidak terkait dengan YouTube atau Google. Kode sumber GPL-3.0 di github.com/${Updater.REPO}") {} } }
        }
    }
    pick?.let { (title, all, now) -> Over { SidePanel(title, { pick = null }) { val on = all.indexOfFirst { it.second == now }.coerceAtLeast(0); itemsIndexed(all) { i, (name, new) -> Row1(null, name, on = i == on, first = i == on) { Store.set { new }; pick = null } } } } }
}

@Composable
private fun UpdateRow() {
    val ctx = LocalContext.current
    val u = Updater.state
    val (title, sub) = when (u) {
        is Updater.State.Idle -> "Cek update" to "Versi terpasang ${BuildConfig.VERSION_NAME}"
        is Updater.State.Checking -> "Cek update" to "Memeriksa rilis di GitHub…"
        is Updater.State.Latest -> "Cek update" to "LumiTube TV ${BuildConfig.VERSION_NAME} sudah versi terbaru"
        is Updater.State.Available -> "Unduh dan pasang ${u.release.version}" to "Versi baru tersedia"
        is Updater.State.Loading -> "Mengunduh ${u.release.version}" to "${(u.progress * 100).toInt()}%"
        is Updater.State.Ready -> "Pasang ${u.release.version}" to "Sudah terunduh"
        is Updater.State.Failed -> "Cek update" to u.why
    }
    Row1(Icons.Rounded.SystemUpdate, title, sub, key = "update") { when (u) { is Updater.State.Ready -> Updater.install(ctx, u.file); is Updater.State.Available -> { Updater.asking = true; Updater.get(u.release, ctx) }; is Updater.State.Loading, is Updater.State.Checking -> {}; else -> Updater.check() } }
}

/** Asks about a new version, and shows how far its download is. */
@Composable
fun UpdateAsk() {
    val ctx = LocalContext.current
    val u = Updater.state
    val r = when (u) { is Updater.State.Available -> u.release; is Updater.State.Loading -> u.release; is Updater.State.Ready -> u.release; else -> null }
    if (!Updater.asking || r == null && u !is Updater.State.Failed) return
    val later = { Updater.asking = false }
    Trap(later, Modifier.fillMaxSize().background(Color(0xB3020A1E))) {
        Column(Modifier.align(Alignment.Center).width(480.dp).clip(RoundedCornerShape(26.dp)).background(water.panel).padding(28.dp), Arrangement.spacedBy(12.dp)) {
            Text(if (r == null) "Pembaruan belum terpasang" else "LumiTube TV ${r.version} tersedia", color = water.text, style = Type.title)
            when (u) {
                is Updater.State.Loading -> { Text("Mengunduh ${(u.progress * 100).toInt()}%", color = water.text, style = Type.body); Fill(u.progress) }
                is Updater.State.Ready -> Text("Sudah terunduh. Kalau TV meminta izin memasang aplikasi, izinkan LumiTube, lalu tekan Pasang lagi.", color = water.text, style = Type.body)
                is Updater.State.Failed -> Text(u.why, color = water.text, style = Type.body)
                else -> { Text("Data dan unduhan Anda tetap ada." + (if ((r?.size ?: 0) > 0) "  Ukuran ${bytes(r!!.size)}." else ""), color = water.text, style = Type.body); if (!r?.notes.isNullOrEmpty()) Text(r!!.notes.replace("**", ""), color = water.soft, style = Type.small, maxLines = 9, overflow = TextOverflow.Ellipsis) }
            }
            Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(12.dp)) {
                when (u) {
                    is Updater.State.Available -> Button("Unduh dan pasang", Icons.Rounded.SystemUpdate, true, true) { Updater.get(u.release, ctx) }
                    is Updater.State.Ready -> Button("Pasang", Icons.Rounded.SystemUpdate, true, true) { Updater.install(ctx, u.file) }
                    is Updater.State.Failed -> Button("Coba lagi", strong = true, first = true) { Updater.check() }
                    else -> {}
                }
                Button(if (u is Updater.State.Loading) "Sembunyikan" else "Lain kali", first = u is Updater.State.Loading, key = "later", onClick = later)
            }
        }
    }
}

/** Signing in: from the phone, or on Google's own page with a pointer the remote moves. */
@Composable
fun SignInPage(go: Go) {
    var web by rememberSaveable { mutableStateOf(false) }
    if (web) { WebSignIn({ web = false }) { Sync.run(); go.back() }; return }
    DisposableEffect(Unit) { PairTv.open { Sync.run(); go.back() }; onDispose { PairTv.close() } }
    val d = PairTv.digits
    Column(Modifier.fillMaxSize().padding(horizontal = 60.dp), Arrangement.spacedBy(18.dp), Alignment.CenterHorizontally) {
        Spacer(Modifier.height(44.dp))
        Text("Masuk ke YouTube", color = water.text, style = Type.big)
        if (d != null) {
            Text("Cocokkan angka ini dengan yang tampil di HP. Kalau sama, tekan Kirim di HP.", color = water.soft, style = Type.body)
            Text("${d.take(3)} ${d.drop(3)}", color = water.accent, style = Type.big.copy(fontSize = 64.sp, lineHeight = 76.sp, letterSpacing = 4.sp))
            Text("Kalau berbeda, tekan Batal di HP.", color = water.soft, style = Type.body)
        } else Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.spacedBy(20.dp)) {
            Column(Modifier.weight(1f).height(250.dp).clip(RoundedCornerShape(24.dp)).background(water.glass).border(1.dp, water.line, RoundedCornerShape(24.dp)).padding(24.dp), Arrangement.spacedBy(9.dp)) {
                Row(Modifier, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Sym(Icons.Rounded.PhoneAndroid, null, 28.dp, water.accent); Text("Lewat HP, tanpa mengetik", color = water.text, style = Type.title) }
                listOf("1.  Buka LumiTube di HP yang sudah masuk ke YouTube (versi 1.3.0 ke atas).", "2.  Buka Pengaturan, lalu tekan Masuk di TV.", "3.  Pilih ${PairTv.name}. HP dan TV harus memakai Wi-Fi yang sama.").forEach { Text(it, color = water.soft, style = Type.body) }
                Spacer(Modifier.weight(1f))
                if (PairTv.problem != null) Text(PairTv.problem.orEmpty(), color = Color(0xFFFFC9A3), style = Type.small) else Row(Modifier, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(16.dp), water.accent, 2.dp); Text("Menunggu HP Anda…", color = water.text, style = Type.action) }
            }
            Column(Modifier.weight(1f).height(250.dp).clip(RoundedCornerShape(24.dp)).background(water.glass).border(1.dp, water.line, RoundedCornerShape(24.dp)).padding(24.dp), Arrangement.spacedBy(9.dp)) {
                Row(Modifier, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Sym(Icons.Rounded.Language, null, 28.dp, water.accent); Text("Langsung di TV", color = water.text, style = Type.title) }
                Text("Halaman Google terbuka di TV. Gerakkan penunjuk dengan tombol arah, tekan OK untuk mengetuk, dan ketik dengan keyboard TV.", color = water.soft, style = Type.body)
                Text("LumiTube tidak pernah membaca yang Anda ketik di sana.", color = water.soft, style = Type.small)
                Spacer(Modifier.weight(1f))
                Button("Buka halaman Google", Icons.AutoMirrored.Rounded.Login, true, true) { web = true }
            }
        }
    }
}

@Composable
fun PartyPage(go: Go) {
    var typed by remember { mutableStateOf("") }
    val code = Party.code
    Column(Modifier.fillMaxSize().padding(horizontal = 60.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        Spacer(Modifier.height(44.dp))
        Text("Nonton bersama", color = water.text, style = Type.big)
        if (code == null) {
            Text("Video di semua layar berjalan bersamaan, di TV maupun HP.", color = water.soft, style = Type.body)
            Party.note?.let { Text(it, color = Color(0xFFFFC9A3), style = Type.body) }
            Button("Buat ruang baru", Icons.Rounded.Groups, true, true) { Party.create() }
            Text("atau gabung dengan kode dari teman", Modifier.padding(top = 14.dp), water.soft, style = Type.small)
            Row(Modifier.width(460.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Field(typed, "Kode ruang", Modifier.weight(1f), caps = true, onDone = { Party.join(typed) }) { typed = it.uppercase().take(9) }; Button("Gabung", strong = true) { Party.join(typed) } }
        } else {
            Text("Kode ruang", color = water.soft, style = Type.body)
            Text(code.chunked(4).joinToString(" "), color = water.accent, style = Type.big.copy(fontSize = 56.sp, lineHeight = 68.sp, letterSpacing = 4.sp))
            Text((if (Party.connected) "Tersambung" else "Menyambung…") + "  ·  ${Party.members.size + 1} orang" + if (Party.host) "  ·  Anda tuan rumah" else "", color = water.text, style = Type.head)
            Text(Party.members.joinToString("   ") { it.name }, color = water.soft, style = Type.body, maxLines = 2)
            Text(if (Party.host) "Pilih video apa saja. Semua yang ada di ruang ini ikut menonton." else "Video mengikuti tuan rumah.", color = water.soft, style = Type.body)
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(12.dp)) {
                Button("Pilih video", Icons.Rounded.PlayArrow, true, true) { go.back() }
                if (Party.host) Button(if (Party.shared) "Semua boleh mengatur" else "Hanya saya yang mengatur", key = "share") { Party.share(!Party.shared) }
                Button("Keluar dari ruang", Icons.AutoMirrored.Rounded.Logout) { Party.leave() }
            }
        }
    }
}

/** What can be done with a video from a list. */
@Composable
fun ClipPanel(c: Clip, list: String?, go: Go, onSave: () -> Unit, onClose: () -> Unit) = SidePanel(c.title.ifEmpty { "Video" }, onClose, c.channel) {
    val d = Downloads.find(c.id)
    val own = list?.removePrefix("p:")?.let { id -> Store.lib.playlists.firstOrNull { it.id == id } }
    item { Row1(Icons.Rounded.PlayArrow, "Putar", first = true) { onClose(); go.play(c, emptyList()) } }
    item { Row1(Icons.AutoMirrored.Rounded.QueueMusic, "Putar berikutnya") { Now.add(c, true); onClose() } }
    if (own != null) item { Row1(Icons.Rounded.PlaylistRemove, "Hapus dari playlist", own.name + (if (own.fromYouTube) "  ·  di YouTube tetap ada" else "")) { Store.takeOut(list, setOf(c.id)); onClose() } }
    if (list == "liked") item { Row1(Icons.Rounded.PlaylistRemove, "Hapus dari Disukai") { Store.takeOut("liked", setOf(c.id)); onClose() } }
    item { Row1(Icons.Rounded.WatchLater, if (Store.isLater(c.id)) "Hapus dari Tonton Nanti" else "Simpan ke Tonton Nanti") { Store.toggleLater(c); onClose() } }
    item { Row1(Icons.AutoMirrored.Rounded.PlaylistAdd, if (own != null) "Simpan ke playlist lain" else "Simpan ke playlist") { onSave() } }
    if (c.channelId.isNotEmpty()) item { Row1(Icons.Rounded.AccountCircle, "Buka channel", c.channel) { onClose(); go.to(Page.Of(c.channelId)) } }
    if (!c.members && !c.live) item { if (d == null) Row1(Icons.Rounded.Download, "Unduh", "Kualitas ${Store.settings.downloadQuality}p") { Downloads.add(c, Store.settings.downloadQuality); onClose() } else Row1(Icons.Rounded.DownloadDone, "Hapus unduhan") { Downloads.remove(c.id); onClose() } }
    if (list == null) item { Row1(Icons.Rounded.NotInterested, "Tidak tertarik") { Store.hide(c.id); onClose() } }
    if (list == null && (c.channelId.isNotEmpty() || c.channel.isNotEmpty())) item { Row1(Icons.Rounded.RemoveCircleOutline, "Jangan rekomendasikan channel ini") { Store.hide(c.channelId.ifEmpty { "@" + c.channel }); onClose() } }
    if (Store.seen(c.id) != null) item { Row1(Icons.Rounded.Block, "Hapus dari riwayat") { Store.edit { l -> l.copy(history = l.history.filter { it.id != c.id }) }; onClose() } }
}

@Composable
fun SavePanel(c: Clip, onClose: () -> Unit) {
    var name by remember { mutableStateOf("") }
    SidePanel("Simpan ke playlist", onClose, c.title) {
        item { Row1(Icons.Rounded.WatchLater, "Tonton Nanti", on = Store.isLater(c.id), first = true) { Store.toggleLater(c) } }
        items(Store.lib.playlists, key = { it.id }) { p -> Row1(Icons.AutoMirrored.Rounded.PlaylistPlay, p.name, "${p.clips.size} video", p.clips.any { it.id == c.id }, key = "save:" + p.id) { Store.togglePlaylist(p.id, c) } }
        item { Column(Modifier.padding(top = 14.dp, start = 4.dp, end = 4.dp), Arrangement.spacedBy(8.dp)) { Text("Playlist baru", color = water.soft, style = Type.small); Field(name, "Nama playlist", Modifier.fillMaxWidth(), onDone = { if (name.isNotBlank()) { Store.newPlaylist(name, c); name = "" } }) { name = it.take(80) } } }
    }
}
