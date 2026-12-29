package com.vickvam.lumimusic.ui

import android.content.Intent
import androidx.compose.foundation.*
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vickvam.lumimusic.*
import com.vickvam.lumimusic.yt.*

private val PARTS = listOf("Semua", "Playlist", "Lagu", "Album", "Artis")

@Composable
fun LibraryPage(nav: Nav) {
    val ctx = LocalContext.current
    var part by rememberSaveable { mutableIntStateOf(0) }
    var naming by remember { mutableStateOf(false) }
    var byName by rememberSaveable { mutableStateOf(false) }
    val lib = Store.lib
    val songs = remember(lib.liked, Downloads.all, lib.playlists) { (lib.liked + Downloads.done.map { it.song } + lib.playlists.flatMap { it.songs }).distinctBy { it.id } }
    fun <T> List<T>.sorted1(name: (T) -> String) = if (byName) sortedBy { name(it).lowercase() } else this
    Column(Modifier.fillMaxSize()) {
        Header("Koleksi") { Tap(Icons.Rounded.SortByAlpha, "Urutkan menurut nama", if (byName) water.accent else water.text) { byName = !byName }; Tap(Icons.Rounded.Add, "Playlist baru") { naming = true }; Tap(Icons.Rounded.Settings, "Pengaturan") { nav.go(Place.Setup) } }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { itemsIndexed(PARTS) { i, n -> Choice(n, i == part) { part = i } } }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = BELOW)) {
            if (part == 0) {
                if (!Sync.signedIn) item { Panel(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) { Column(Modifier.padding(16.dp)) {
                    Text("Bawa koleksi YouTube Music Anda", color = water.text, style = Type.title)
                    Text("Lagu disukai, playlist, album, artis, dan histori dibaca setelah Anda masuk. Tidak ada yang diubah di akun Anda.", Modifier.padding(top = 4.dp, bottom = 12.dp), water.soft, style = Type.body)
                    Pill("Masuk ke YouTube Music", Icons.AutoMirrored.Rounded.Login, true) { ctx.startActivity(Intent(ctx, LoginActivity::class.java)) }
                } } } else Sync.step?.let { item { Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { androidx.compose.material3.CircularProgressIndicator(Modifier.size(16.dp), water.accent, 2.dp); Text(it, Modifier.padding(start = 10.dp), water.soft, style = Type.small) } } }
                item { Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), Arrangement.spacedBy(10.dp)) {
                    listOf(listOf("liked" to ("Disukai" to lib.liked.size), "downloads" to ("Unduhan" to Downloads.all.size)), listOf("most" to ("Sering diputar" to Store.most.size), "files" to ("File di HP" to (Files.songs?.size ?: -1)))).forEach { two -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { two.forEach { (id, what) ->
                        Row(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(water.glass).border(1.dp, water.line, RoundedCornerShape(18.dp)).clickable { nav.go(Place.Own(id)) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            ListCover(id, emptyList(), Modifier.size(48.dp))
                            Column(Modifier.padding(start = 10.dp)) { Text(what.first, color = water.text, style = Type.action, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(if (what.second < 0) "Buka" else "${what.second} lagu", color = water.soft, style = Type.small) }
                        }
                    } } }
                } }
            }
            if (part == 0 || part == 1) {
                items(lib.playlists.sorted1 { it.name }, key = { it.id }) { p -> Row(Modifier.fillMaxWidth().clickable { nav.go(Place.Own(p.id)) }.padding(start = 16.dp, end = 16.dp, top = 7.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    ListCover(p.id, p.songs, Modifier.size(58.dp))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) { Text(p.name, color = water.text, style = Type.head, maxLines = 1, overflow = TextOverflow.Ellipsis); Text("Playlist  ·  ${p.songs.size} lagu" + if (p.fromYouTube) "  ·  YouTube Music" else "", color = water.soft, style = Type.small) }
                    Tap(Icons.Rounded.PlayArrow, "Putar ${p.name}", water.accent) { Now.play(p.songs, 0, p.name) }
                } }
                items(lib.lists.sorted1 { it.title }, key = { it.id }) { CardRow(it, nav) }
                if (part == 1 && lib.playlists.isEmpty() && lib.lists.isEmpty()) item { Empty("Belum ada playlist", "Kumpulkan lagu yang cocok didengar bersama.", "Buat playlist") { naming = true } }
            }
            if (part == 2) {
                if (songs.isEmpty()) item { Empty("Belum ada lagu", "Lagu yang Anda sukai, unduh, atau simpan ke playlist muncul di sini.") }
                val l = songs.sorted1 { it.title }
                itemsIndexed(l, key = { _, x -> x.id }) { i, x -> SongRow(x, nav) { Now.play(l, i, "Koleksi") } }
            }
            if (part == 0 || part == 3) { items(lib.albums.sorted1 { it.title }, key = { it.id }) { CardRow(it, nav) }; if (part == 3 && lib.albums.isEmpty()) item { Empty("Belum ada album", "Buka album, lalu ketuk Simpan.") } }
            if (part == 0 || part == 4) { items(lib.artists.sorted1 { it.title }, key = { it.id }) { CardRow(it, nav) }; if (part == 4 && lib.artists.isEmpty()) item { Empty("Belum ada artis", "Buka halaman artis, lalu ketuk Ikuti.") } }
        }
    }
    if (naming) NameDialog("Playlist baru", "", { naming = false }) { Store.newPlaylist(it); naming = false }
}

/** What can be done with a song. `player`: asked for from the player, which has more to it. */
@Composable
fun SongMenu(s: Song, within: String?, nav: Nav, player: Boolean = false, onClose: () -> Unit, more: (String) -> Unit = {}) {
    val ctx = LocalContext.current
    Sheet(onClose) {
        Row(Modifier.padding(start = 20.dp, end = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(s.cover, Modifier.size(52.dp))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text(s.title, color = water.text, style = Type.head, maxLines = 2, overflow = TextOverflow.Ellipsis); Text(about(s, true), color = water.soft, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            val on = Store.isLiked(s.id)
            Tap(if (on) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (on) "Batal suka" else "Suka", if (on) water.accent else water.text) { Store.toggleLike(s) }
        }
        LazyColumn { item {
            if (!s.local && !player) Line(Icons.Rounded.Sensors, "Mulai radio", "Lagu lain yang cocok menyusul") { Now.radio(s); onClose() }
            if (!player) { Line(Icons.AutoMirrored.Rounded.PlaylistPlay, "Putar setelah ini") { Now.next(listOf(s)); onClose() }; Line(Icons.AutoMirrored.Rounded.QueueMusic, "Tambahkan ke antrean") { Now.later(listOf(s)); onClose() } }
            if (player) { Line(Icons.Rounded.Bedtime, "Timer tidur", when { Now.sleepAt > 0 -> "${((Now.sleepAt - System.currentTimeMillis()) / 60_000 + 1)} menit lagi"; Now.sleepAt == -1L -> "Setelah lagu ini"; else -> null }) { more("sleep") }; Line(Icons.Rounded.Speed, "Tempo dan nada", if (Now.speed != 1f || Now.pitch != 1f) "${Now.speed}×  ·  nada ${Now.pitch}×" else null) { more("speed") }; Line(Icons.Rounded.GraphicEq, "Equalizer", if (Store.settings.equalizer) Store.settings.preset else "Mati") { more("tone") } }
            if (!s.local) Line(Icons.AutoMirrored.Rounded.PlaylistAdd, "Simpan ke playlist") { onClose(); nav.save(listOf(s)) }
            val own = Store.lib.playlists.firstOrNull { it.id == within }
            if (own != null) Line(Icons.Rounded.PlaylistRemove, "Hapus dari ${own.name}") { Store.takeOut(own.id, setOf(s.id)); onClose() }
            if (within == "history") Line(Icons.Rounded.Block, "Hapus dari histori") { Store.update { l -> l.copy(history = l.history.filter { it.id != s.id }, counts = l.counts - s.id, dropped = l.dropped + "history:${s.id}") }; onClose() }
            if (!s.local) { val d = Downloads.find(s.id); if (d == null || d.problem != null) Line(Icons.Rounded.Download, "Unduh") { nav.download(listOf(s)); onClose() } else Line(if (d.done) Icons.Rounded.DownloadDone else Icons.Rounded.Download, if (d.done) "Hapus unduhan" else "Batalkan unduhan", if (d.done) null else "Sudah ${((Downloads.progress[s.id] ?: 0f) * 100).toInt()}%") { Downloads.remove(setOf(s.id)); onClose() } }
            s.album?.takeIf { it.id.isNotEmpty() }?.let { a -> Line(Icons.Rounded.Album, "Buka album", a.name) { onClose(); nav.go(Place.Of(a.id, a.name, s.cover)) } }
            s.artists.filter { it.id.isNotEmpty() }.forEach { a -> Line(Icons.Rounded.Person, "Buka artis", a.name) { onClose(); nav.go(Place.Who(a.id, a.name)) } }
            if (!s.local) Line(Icons.Rounded.Share, "Bagikan") { share(ctx, "${s.title} – ${s.by}\nhttps://music.youtube.com/watch?v=${s.id}"); onClose() }
        } }
    }
}

@Composable
fun CardMenu(c: Card, nav: Nav, onClose: () -> Unit) {
    val ctx = LocalContext.current
    Sheet(onClose, c.title) {
        c.play?.let { id -> Line(Icons.Rounded.PlayArrow, "Putar") { Now.list(id, c.title); onClose() }; Line(Icons.Rounded.Shuffle, "Putar acak") { Now.list(id, c.title, shuffle = true); onClose() } }
        Line(if (Store.has(c)) Icons.Rounded.BookmarkRemove else Icons.Rounded.BookmarkAdd, if (Store.has(c)) (if (c.kind == Kind.Artist) "Berhenti mengikuti" else "Hapus dari koleksi") else if (c.kind == Kind.Artist) "Ikuti" else "Simpan ke koleksi") { Store.toggle(c); onClose() }
        Line(Icons.AutoMirrored.Rounded.OpenInNew, "Buka") { onClose(); nav.open(c) }
        Line(Icons.Rounded.Share, "Bagikan") { share(ctx, "${c.title}\nhttps://music.youtube.com/" + when (c.kind) { Kind.Artist -> "channel/${c.id}"; Kind.Album -> "browse/${c.id}"; else -> "playlist?list=${c.id.removePrefix("VL")}" }); onClose() }
    }
}

/** Which playlist songs go to. */
@Composable
fun SaveSheet(songs: List<Song>, onClose: () -> Unit) {
    var naming by remember { mutableStateOf(false) }
    Sheet(onClose, "Simpan ke playlist") { LazyColumn(Modifier.heightIn(max = 460.dp)) {
        item { Line(Icons.Rounded.Add, "Buat playlist baru") { naming = true } }
        items(Store.lib.playlists, key = { it.id }) { p ->
            val has = songs.all { s -> p.songs.any { it.id == s.id } }
            Line(Icons.AutoMirrored.Rounded.QueueMusic, p.name, "${p.songs.size} lagu" + if (p.fromYouTube) "  ·  perubahan hanya di LumiMusic" else "", has) { if (has) Store.takeOut(p.id, songs.map { it.id }.toSet()) else { Store.putIn(p.id, songs); Now.say("Disimpan ke ${p.name}"); onClose() } }
        }
    } }
    if (naming) NameDialog("Playlist baru", "", { naming = false }) { Store.newPlaylist(it, songs); Now.say("Disimpan ke $it"); naming = false; onClose() }
}
