package com.vickvam.lumitube.tv

import androidx.compose.runtime.rememberUpdatedState
import com.vickvam.lumitube.ui.orderWords
import com.vickvam.lumitube.ui.Inside
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.focus.FocusDirection
import android.view.KeyEvent
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.vickvam.lumitube.Downloads
import com.vickvam.lumitube.News
import com.vickvam.lumitube.Playlist
import com.vickvam.lumitube.Store
import com.vickvam.lumitube.Sync
import com.vickvam.lumitube.about
import com.vickvam.lumitube.ageWords
import com.vickvam.lumitube.bytes
import com.vickvam.lumitube.clock
import com.vickvam.lumitube.countWords
import com.vickvam.lumitube.ui.Asked
import com.vickvam.lumitube.ui.Avatar
import com.vickvam.lumitube.ui.FOR_YOU
import com.vickvam.lumitube.ui.Feeds
import com.vickvam.lumitube.ui.Fill
import com.vickvam.lumitube.ui.Kind
import com.vickvam.lumitube.ui.LoadMore
import com.vickvam.lumitube.ui.Logo
import com.vickvam.lumitube.ui.Pager
import com.vickvam.lumitube.ui.Part
import com.vickvam.lumitube.ui.Still
import com.vickvam.lumitube.ui.Sym
import com.vickvam.lumitube.ui.Type
import com.vickvam.lumitube.ui.Wait
import com.vickvam.lumitube.ui.searchOf
import com.vickvam.lumitube.ui.shelfWords
import com.vickvam.lumitube.ui.water
import com.vickvam.lumitube.ui.words
import com.vickvam.lumitube.yt.Channel
import com.vickvam.lumitube.yt.ChannelPage
import com.vickvam.lumitube.yt.ChannelTab
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.Filter
import com.vickvam.lumitube.yt.TOPICS
import com.vickvam.lumitube.yt.Videos
import com.vickvam.lumitube.yt.YouTube
import com.vickvam.lumitube.yt.whyNot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Loads again by itself once the network is back. */
@Composable
private fun Again(key: Any?, load: () -> Unit) = LaunchedEffect(key) { snapshotFlow { Store.online }.drop(1).collect { if (it) load() } }

private fun LazyListScope.trouble(p: Pager) = item("trouble") { Again(p) { p.refresh() }; Nothing(if (Store.online) "Belum bisa dimuat" else "TV sedang offline", if (Store.online) p.problem.orEmpty() else "Dimuat sendiri begitu internet kembali. Unduhan tetap bisa ditonton di Koleksi.", "Coba lagi") { p.refresh() } }

@Composable
private fun Chips(names: List<String>, on: Int, name: String, modifier: Modifier = Modifier, pick: (Int) -> Unit) = Lane {
    LazyRow(modifier, contentPadding = PaddingValues(horizontal = EDGE, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) { itemsIndexed(names) { i, n -> Button(n, strong = i == on, key = "$name:$n") { pick(i) } } }
}

@Composable
fun HomePage(go: Go) {
    val topics = remember { listOf(FOR_YOU) + TOPICS }
    var at by rememberSaveable { mutableIntStateOf(0) }
    /** Another topic starts at its top left, whatever was scrolled before */
    var turn by rememberSaveable { mutableIntStateOf(0) }
    val feed = Feeds.of(topics[at])
    LaunchedEffect(at) { Feeds.shown = topics[at]; feed.first() }
    LoadMore(feed.scroll) { feed.further() }
    val shown = feed.clips.filter { !Store.isHidden(it) && !it.isShort }
    val shorts = feed.shorts.filter { !Store.isHidden(it) }.chunked(12).filter { it.size >= 4 }
    val going = if (at == 0) Store.lib.history.filter { !it.isShort && Store.stoppedAt(it.id) > 0 }.take(12) else emptyList()
    Pages {
        LazyColumn(Modifier.fillMaxSize(), feed.scroll, PaddingValues(top = 22.dp, bottom = 60.dp)) {
            item("top") {
                Row(Modifier.fillMaxWidth().padding(start = EDGE, end = EDGE, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) { Logo(32.dp); Text("LumiTube", Modifier.weight(1f).padding(start = 9.dp), water.text, style = Type.big); if (!Store.online) Offline() }
                Chips(topics, at, "topic", Modifier.padding(bottom = 8.dp)) { if (it != at) turn++; at = it; Feeds.of(topics[it]).scroll.requestScrollToItem(0) }
            }
            if (shown.isEmpty()) { if (feed.busy || feed.found == null && feed.problem == null) item { Shapes() } else if (feed.problem != null) trouble(feed) else item { Nothing("Belum ada video", "Coba topik lain.", "Muat ulang") { feed.refresh() } } }
            else {
                wall(shown.take(4), go, "home$turn", first = true)
                if (going.isNotEmpty()) item("going$turn") { ClipsLane("Lanjutkan menonton", going, go, "going") }
                shorts.firstOrNull()?.let { item("shorts$turn") { ShortsLane(it, go, "hs") } }
                wall(shown.drop(4), go, "home$turn") { r -> if (r % 4 == 3) shorts.getOrNull(r / 4 + 1)?.let { ShortsLane(it, go, "hs${r / 4}") } }
                if (feed.busy) item("wait") { Wait() }
            }
        }
    }
}

@Composable
private fun Offline() = Row(Modifier.clip(CircleShape).background(Color(0xD926364F)).padding(horizontal = 12.dp, vertical = 5.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Sym(Icons.Rounded.CloudOff, null, 15.dp, Color.White); Text("Offline", color = Color.White, style = Type.action) }

@Composable
fun NewsPage(go: Go) {
    val all = Store.lib.channels
    LaunchedEffect(all.size, Sync.signedIn) { News.load() }
    val scroll = rememberLazyListState()
    LoadMore(scroll) { News.further() }
    Pages {
        LazyColumn(Modifier.fillMaxSize(), scroll, PaddingValues(top = 22.dp, bottom = 60.dp)) {
            item("head") { Text("Langganan", Modifier.padding(start = EDGE, bottom = 12.dp), water.text, style = Type.big) }
            if (all.isEmpty()) item("none") { Nothing("Belum ada langganan", "Masuk ke YouTube supaya semua langganan muncul otomatis, atau ikuti channel dari halamannya.", if (Sync.signedIn) "Sinkronkan" else "Masuk ke YouTube") { if (Sync.signedIn) Sync.run() else go.to(Page.SignIn) } }
            else {
                item("faces") { Lane { LazyRow(contentPadding = PaddingValues(horizontal = EDGE - 10.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { itemsIndexed(all.take(80), key = { _, c -> c.id }) { i, ch -> Face(ch, go, "face", i == 0) } } } }
                if (News.clips.isEmpty()) item { if (News.busy) Shapes() else Nothing("Belum ada video baru", News.problem ?: "Coba lagi sebentar lagi.", "Muat ulang", false) { News.load(true) } }
                val shown = News.clips.filter { !Store.isHidden(it) && !it.isShort }
                wall(shown.take(8), go, "news")
                if (News.shorts.isNotEmpty()) item("shorts") { ShortsLane(News.shorts, go, "ns") }
                wall(shown.drop(8), go, "news")
                if (News.busy && shown.isNotEmpty()) item { Wait() }
            }
        }
    }
}

@Composable
fun MinePage(go: Go) {
    val l = Store.lib
    Pages {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 22.dp, bottom = 60.dp)) {
            item("head") { Text("Koleksi", Modifier.padding(start = EDGE, bottom = 12.dp), water.text, style = Type.big) }
            item("me") { Account(go, true) }
            fun lane(title: String, clips: List<Clip>, kind: String, list: String? = kind) { if (clips.isNotEmpty()) item(kind) { ClipsLane(title, clips.take(20), go, kind, list, more = if (clips.size > 4) ({ Button("Semua ${clips.size} video", Icons.AutoMirrored.Rounded.ArrowForward, key = "$kind:all") { go.to(Page.Mine(kind)) } }) else null) } }
            val busy = Downloads.all.count { !it.done }
            lane("Riwayat", l.history.filter { !it.isShort }, "history", null)
            lane("Unduhan" + if (busy > 0) "  ·  $busy sedang diproses" else "", Downloads.all.map { it.clip }, "downloads", null)
            lane("Tonton Nanti", l.later, "later"); lane("Disukai", l.liked, "liked")
            l.playlists.forEach { p -> lane(p.name, p.clips, "p:" + p.id) }
            if (l.history.isEmpty() && l.later.isEmpty() && l.liked.isEmpty() && l.playlists.isEmpty() && Downloads.all.isEmpty()) item { Nothing("Koleksi masih kosong", "Riwayat, playlist, dan unduhan Anda muncul di sini.") }
        }
    }
}

/** The YouTube account: signing in, and how the sync goes. */
@Composable
fun Account(go: Go, first: Boolean) {
    var leaving by remember { mutableStateOf(false) }
    val me = Store.lib.me
    Row(Modifier.padding(start = EDGE, end = EDGE, bottom = 20.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(water.glass).border(1.dp, water.line, RoundedCornerShape(22.dp)).padding(20.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
        if (!Sync.signedIn) {
            Logo(46.dp)
            Column(Modifier.weight(1f)) { Text("Bawa YouTube Anda ke sini", color = water.text, style = Type.title); Text("Langganan, riwayat, video disukai, Tonton Nanti, dan playlist tersinkron otomatis.", Modifier.padding(top = 3.dp), water.soft, style = Type.body) }
            Button("Masuk ke YouTube", Icons.AutoMirrored.Rounded.Login, true, first) { go.to(Page.SignIn) }
        } else {
            Avatar(me?.picture, 52.dp, me?.name.orEmpty())
            Column(Modifier.weight(1f)) {
                Text(me?.name?.ifEmpty { null } ?: "Akun YouTube", color = water.text, style = Type.title)
                val at = me?.syncedAt ?: 0
                Text(Sync.step ?: Sync.problem ?: if (at == 0L) "Belum disinkronkan" else "Tersinkron " + ((System.currentTimeMillis() - at) / 60_000).let { if (it < 1) "baru saja" else if (it < 60) "$it menit lalu" else "${it / 60} jam lalu" }, Modifier.padding(top = 2.dp), water.soft, style = Type.small)
            }
            Button("Sinkronkan", Icons.Rounded.Sync, true, first) { Sync.run() }
            Button("Keluar", Icons.AutoMirrored.Rounded.Logout) { leaving = true }
        }
    }
    if (leaving) Over { SidePanel("Keluar dari YouTube?", { leaving = false }, "Sesi masuk dihapus dari TV ini. Unduhan tidak ikut terhapus.") {
        item { Row1(null, "Batal", first = true) { leaving = false } }
        item { Row1(null, "Keluar, simpan data yang sudah tersinkron") { leaving = false; Sync.signOut(false) } }
        item { Row1(null, "Keluar, hapus data") { leaving = false; Sync.signOut(true) } }
    } }
}

@Composable
fun ListPage(kind: String, go: Go) {
    val l = Store.lib
    val playlist = if (kind.startsWith("p:")) l.playlists.firstOrNull { "p:" + it.id == kind } else null
    val title = when (kind) { "downloads" -> "Unduhan"; "history" -> "Riwayat"; "later" -> "Tonton Nanti"; "liked" -> "Disukai"; else -> playlist?.name.orEmpty() }
    val all = when (kind) { "downloads" -> Downloads.all.map { it.clip }; "history" -> l.history; "later" -> l.later; "liked" -> l.liked; else -> playlist?.clips.orEmpty() }
    var clearing by remember { mutableStateOf(false) }
    Pages {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 22.dp, bottom = 60.dp)) {
            item("head") {
                Text(title, Modifier.padding(horizontal = EDGE), water.text, style = Type.big, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${all.size} video" + if (kind == "downloads") "  ·  ${bytes(Downloads.used).ifEmpty { "0 MB" }} terpakai" else "", Modifier.padding(start = EDGE, top = 2.dp, bottom = 12.dp), water.soft, style = Type.small)
                if (all.isNotEmpty()) Row(Modifier.padding(start = EDGE, bottom = 10.dp), Arrangement.spacedBy(10.dp)) {
                    val ready = if (kind == "downloads") Downloads.all.filter { it.done }.map { it.clip } else all
                    if (ready.isNotEmpty()) Button("Putar semua", Icons.Rounded.PlayArrow, true, true) { go.play(ready.first(), ready.drop(1)) }
                    if (kind == "history") Button("Hapus riwayat", Icons.Rounded.Delete) { clearing = true }
                    if (kind == "downloads") Button("Hapus semua", Icons.Rounded.Delete) { clearing = true }
                }
            }
            if (all.isEmpty()) item { Nothing("Masih kosong", "Video yang masuk ke daftar ini akan muncul di sini.") }
            if (kind == "downloads") Downloads.all.filter { !it.done }.forEach { d -> item("d" + d.clip.id) {
                Spot("wait:" + d.clip.id, { if (d.live) Downloads.stop(d.clip.id) else if (d.paused || d.problem != null) Downloads.resume(d.clip.id) else Downloads.pause(d.clip.id) }, Modifier.padding(horizontal = EDGE, vertical = 5.dp).fillMaxWidth(), { Downloads.remove(d.clip.id) }, zoom = 1.01f) {
                    Row(Modifier.fillMaxWidth().background(water.glass).padding(10.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                        Still(d.clip, Modifier.width(120.dp), 10.dp)
                        val part = Downloads.progress[d.clip.id] ?: 0f
                        Column(Modifier.weight(1f)) {
                            Text(d.clip.title, color = water.text, style = Type.head, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(d.problem ?: if (d.live) "Merekam  ·  ${clock(Downloads.recorded[d.clip.id] ?: 0.0)}  ·  OK untuk selesai" else (if (d.paused) "Dijeda  ·  ${(part * 100).toInt()}%  ·  OK untuk lanjut" else if (part > 0) "${(part * 100).toInt()}%  ·  ${bytes(Downloads.speed).ifEmpty { "0 MB" }}/dtk" else "Menunggu giliran") + "  ·  Tahan OK untuk membatalkan", Modifier.padding(vertical = 6.dp), water.soft, style = Type.small)
                            if (!d.live) Fill(part)
                        }
                    }
                }
            } }
            wall(if (kind == "downloads") Downloads.all.filter { it.done }.map { it.clip } else all.filter { !it.isShort || kind != "history" }, go, "list", kind.takeIf { it != "history" && it != "downloads" }, queue = true)
        }
    }
    if (clearing) Over { SidePanel(if (kind == "history") "Hapus semua riwayat?" else "Hapus semua unduhan?", { clearing = false }, if (kind == "history") "Riwayat di TV ini terhapus dan tidak bisa dikembalikan. Riwayat di YouTube tidak berubah." else "File videonya dihapus dari TV ini. Videonya bisa diunduh lagi kapan saja.") {
        item { Row1(null, "Batal", first = true) { clearing = false } }
        item { Row1(Icons.Rounded.Delete, "Hapus") { clearing = false; if (kind == "history") Store.edit { it.copy(history = emptyList()) } else Downloads.remove(Downloads.all.filter { it.done }.map { it.clip.id }.toSet()) } }
    } }
}

private val sets = HashMap<String, Pair<String, List<Clip>>>()

@Composable
fun SetPage(id: String, name: String, go: Go) {
    var got by remember(id) { mutableStateOf(sets[id]?.let { Result.success(it) }) }
    var tries by remember { mutableIntStateOf(0) }
    LaunchedEffect(id, tries) { if (got?.isSuccess != true) { got = null; got = withContext(Dispatchers.IO) { runCatching { Videos.playlist(id) }.recoverCatching { if (Sync.signedIn) Videos.playlist(id, true) else throw it } }.onSuccess { sets[id] = it } } }
    val l = got?.getOrNull()
    Pages {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 22.dp, bottom = 60.dp)) {
            item("head") {
                Text(l?.first ?: name, Modifier.padding(horizontal = EDGE), water.text, style = Type.big, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (l != null) {
                    Text("${l.second.size} video", Modifier.padding(start = EDGE, top = 2.dp, bottom = 12.dp), water.soft, style = Type.small)
                    val kept = Store.lib.playlists.any { it.id == id }
                    Row(Modifier.padding(start = EDGE, bottom = 10.dp), Arrangement.spacedBy(10.dp)) {
                        if (l.second.isNotEmpty()) Button("Putar semua", Icons.Rounded.PlayArrow, true, true) { go.play(l.second.first(), l.second.drop(1)) }
                        Button(if (kept) "Tersimpan di Koleksi" else "Simpan ke Koleksi", Icons.Rounded.Bookmarks, key = "keep") { Store.update { s -> s.copy(playlists = if (kept) s.playlists.filter { it.id != id } else listOf(Playlist(id, l.first, l.second)) + s.playlists) } }
                    }
                }
            }
            if (l == null) item { if (got == null) Shapes() else Nothing("Playlist belum dimuat", whyNot(got?.exceptionOrNull()), "Coba lagi") { tries++ } }
            else wall(l.second, go, "set", queue = true)
        }
    }
}

private val pages = HashMap<String, Result<ChannelPage>>()
private val parts = HashMap<Pair<String, ChannelTab>, Part>()

@Composable
fun ChannelView(given: String, go: Go) {
    var page by remember(given) { mutableStateOf(pages[given]) }
    var tries by remember { mutableIntStateOf(0) }
    var more by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(ChannelTab.Home) }
    var turn by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(given, tries) { if (page?.isSuccess != true) { page = null; page = withContext(Dispatchers.IO) { runCatching { Videos.channel(if (given.startsWith("http")) Videos.channelAt(given) else given) } }.also { pages[given] = it } } }
    val scroll = rememberLazyListState()
    val ch = page?.getOrNull()
    val id = ch?.channel?.id ?: given
    val all = listOf(ChannelTab.Home) + ch?.tabs.orEmpty().map { it.first }
    val part = if (ch == null || tab == ChannelTab.Home) null else ch.tabs.firstOrNull { it.first == tab }?.second?.let { of -> parts.getOrPut(id to tab) { Part({ Videos.partOf(ch.channel, of, false) }) { Videos.partOf(ch.channel, it, true) } } }
    LaunchedEffect(part) { part?.ask(false) }
    val inside = Inside.open[given]
    val part1 by rememberUpdatedState(part)
    val inside1 by rememberUpdatedState(inside)
    LoadMore(scroll) { inside1.let { if (it != null) it.further() else part1?.ask(true) } }
    BackHandler(inside != null) { Focus.wanted = "inside"; Inside.open.remove(given) }
    Pages {
        LazyColumn(Modifier.fillMaxSize(), scroll, PaddingValues(top = 22.dp, bottom = 60.dp)) {
            if (ch == null) item { if (page == null) Shapes() else Nothing("Channel belum dimuat", whyNot(page?.exceptionOrNull()), "Coba lagi") { tries++ } }
            else if (inside != null) {
                item("inside") {
                    Row(Modifier.fillMaxWidth().padding(start = EDGE, end = EDGE, bottom = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        com.vickvam.lumitube.ui.ChannelFace(ch.channel.avatar, 44.dp, ch.channel.name, ch.channel.id)
                        Field(inside.typed, "Cari di ${ch.channel.name}", Modifier.weight(1f), false, inside.asked.isEmpty(), ImeAction.Search, onDone = { inside.ask(inside.typed); Focus.wanted = FIRST }) { inside.typed = it }
                    }
                    Chips(Inside.KINDS, inside.kind, "in", Modifier.padding(bottom = 6.dp)) { inside.pick(it) }
                }
                val (clips, shorts, sets) = inside.shown
                if (inside.kind == 2) shortsWall(shorts, go, "is", true)
                else {
                    wall(clips.take(4), go, "iv", first = true, plain = true)
                    if (shorts.isNotEmpty()) item("ishorts") { ShortsLane(shorts, go, "is") }
                    if (sets.isNotEmpty()) item("isets") { SetsLane("Playlist", sets, go, "ip") }
                    wall(clips.drop(4), go, "iv", plain = true)
                }
                if (inside.busy) item { Wait() }
                else if (inside.problem != null) item { Nothing("Belum bisa dicari", inside.problem.orEmpty(), "Coba lagi") { inside.ask(inside.asked) } }
                else if (inside.asked.isNotEmpty() && clips.isEmpty() && shorts.isEmpty() && sets.isEmpty()) item { Nothing("Tidak ada hasil", if (inside.kind == 0) "Coba kata lain." else "Coba kata lain atau pilih Semua.") }
            } else {
                item("head") {
                    ch.banner?.let { AsyncImage(it, null, Modifier.padding(horizontal = EDGE).fillMaxWidth().aspectRatio(7.4f).clip(RoundedCornerShape(20.dp)), contentScale = ContentScale.Crop) }
                    Row(Modifier.fillMaxWidth().padding(start = EDGE, end = EDGE, top = 16.dp, bottom = 14.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
                        com.vickvam.lumitube.ui.ChannelFace(ch.channel.avatar, 78.dp, ch.channel.name, ch.channel.id)
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) { Text(ch.channel.name, Modifier.weight(1f, false), water.text, style = Type.big, maxLines = 1, overflow = TextOverflow.Ellipsis); if (ch.verified) Sym(Icons.Rounded.Verified, "Terverifikasi", 20.dp, water.accent, Modifier.padding(start = 7.dp)) }
                            Text(listOf(ch.channel.handle, if (ch.channel.subscribers.isEmpty()) "" else countWords(ch.channel.subscribers) + " subscriber", if (ch.count.isEmpty()) "" else countWords(ch.count) + " video").filter { it.isNotEmpty() }.joinToString("  ·  "), Modifier.padding(top = 2.dp), water.soft, style = Type.small)
                            if (ch.about.isNotEmpty()) Text(ch.about, Modifier.padding(top = 4.dp), water.soft, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        val on = Store.follows(id)
                        Button(if (on) "Diikuti" else "Ikuti", if (on) Icons.Rounded.Subscriptions else null, !on, true, "follow") { Store.toggleFollow(ch.channel) }
                        Button("Cari", Icons.Rounded.Search, key = "inside") { Inside.open[given] = Inside(ch.channel); scroll.requestScrollToItem(0) }
                        if (ch.about.isNotEmpty()) Button("Tentang", Icons.Rounded.Info) { more = true }
                    }
                    Chips(all.map(::words), all.indexOf(tab), "tab", Modifier.padding(bottom = 6.dp)) { if (tab != all[it]) turn++; tab = all[it] }
                }
                if (part != null && part.orders.size > 1) item("order") { Chips(part.orders.map(::orderWords), part.at, "order", Modifier.padding(bottom = 4.dp)) { part.pick(it) } }
                if (tab == ChannelTab.Home) {
                    if (ch.shelves.isEmpty()) item { Nothing("Beranda channel kosong", "Lihat bagian Video atau Shorts.") }
                    ch.shelves.forEachIndexed { i, s -> item("s$turn-$i") {
                        val t = shelfWords(s.title)
                        if (s.clips.isNotEmpty()) ClipsLane(t, s.clips, go, "sh$i", plain = true)
                        if (s.shorts.isNotEmpty()) ShortsLane(s.shorts, go, "sh$i", t.ifEmpty { "Shorts" })
                        if (s.sets.isNotEmpty()) SetsLane(t, s.sets, go, "sh$i")
                        s.posts.take(2).forEach { Written(it, go) }
                    } }
                }
                val s = part?.shelf
                if (part != null) {
                    if (s == null) item { if (part.problem != null) Nothing("Belum bisa dimuat", part.problem.orEmpty(), "Coba lagi", false) { part.ask(false) } else Shapes() }
                    else {
                        if (tab == ChannelTab.Shorts) shortsWall(s.shorts, go, "ts")
                        wall(s.clips, go, "tv", plain = true, queue = true)
                        s.sets.chunked(4).forEach { four -> item("set" + four[0].id) { Row(Modifier.padding(horizontal = EDGE, vertical = 8.dp), Arrangement.spacedBy(16.dp)) { four.forEach { SetTile(it, go, "tp", Modifier.weight(1f)) }; repeat(4 - four.size) { Box(Modifier.weight(1f)) } } } }
                        items(s.posts, key = { it.id }) { Written(it, go) }
                        if (part.busy) item { Wait() } else if (s.clips.isEmpty() && s.sets.isEmpty() && s.posts.isEmpty() && s.shorts.isEmpty()) item { Nothing("Masih kosong", "Channel ini belum punya isi di bagian ini.") }
                    }
                }
            }
        }
    }
    if (more && ch != null) Over { SidePanel(ch.channel.name, { more = false }, wide = 480.dp) { reading(ch.about) } }
}

/** A long text, in pieces the remote can walk down. */
fun LazyListScope.reading(text: String) {
    val pieces = text.trim().split('\n').fold(mutableListOf<String>()) { all, line -> if (all.isEmpty() || all.last().length > 160) all += line else all[all.lastIndex] = all.last() + "\n" + line; all }
    itemsIndexed(pieces) { i, p -> Spot("text$i", {}, Modifier.fillMaxWidth(), first = i == 0, zoom = 1f, rim = 0.dp) { on -> Text(p, Modifier.fillMaxWidth().background(if (on) water.glass else Color.Transparent).padding(horizontal = 12.dp, vertical = 7.dp), water.text, style = Type.body) } }
}

@Composable
private fun Written(p: com.vickvam.lumitube.yt.Post, go: Go) = Spot("post:" + p.id, { p.clip?.let { go.play(it, emptyList()) } }, Modifier.padding(horizontal = EDGE, vertical = 6.dp).fillMaxWidth(), zoom = 1.01f, shape = RoundedCornerShape(18.dp)) {
    Row(Modifier.fillMaxWidth().background(water.glass).padding(18.dp), Arrangement.spacedBy(18.dp)) {
        p.pictures.firstOrNull()?.let { (url, _) -> AsyncImage(url, null, Modifier.size(150.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop) }
        Column(Modifier.weight(1f)) {
            Text(ageWords(p.age.removeSuffix(" (edited)")) + if (p.likes.isNotEmpty()) "  ·  ${countWords(p.likes)} suka" else "", color = water.soft, style = Type.small)
            if (p.text.isNotEmpty()) Text(p.text, Modifier.padding(top = 5.dp), water.text, style = Type.body, maxLines = 7, overflow = TextOverflow.Ellipsis)
            p.choices.take(5).forEach { Text("•  $it", Modifier.padding(top = 4.dp), water.soft, style = Type.body, maxLines = 1) }
            p.clip?.let { Text("Tekan OK untuk memutar: ${it.title}", Modifier.padding(top = 8.dp), water.accent, style = Type.action, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** A place to write; the keyboard comes when it's pressed, not when the remote walks over it. */
@Composable
fun Field(value: String, hint: String, modifier: Modifier = Modifier, first: Boolean = false, open: Boolean = false, action: ImeAction = ImeAction.Done, caps: Boolean = false, onDone: () -> Unit, change: (String) -> Unit) {
    var writing by remember { mutableStateOf(open) }
    val keys = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    if (!writing) Spot("field:$hint", { writing = true }, modifier, first = first, zoom = 1.01f, shape = RoundedCornerShape(24.dp)) {
        Row(Modifier.fillMaxWidth().background(water.glass).height(48.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) { Text(value.ifEmpty { hint }, color = if (value.isEmpty()) water.soft else water.text, style = Type.head, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    } else {
        val me = remember { FocusRequester() }
        var had by remember { mutableStateOf(false) }
        BackHandler { Focus.wanted = "field:$hint"; writing = false }
        LaunchedEffect(Unit) { for (n in 0..5) { delay(90); if (had) break; runCatching { me.requestFocus() } }; keys?.show() }
        BasicTextField(value, change, modifier.onPreviewKeyEvent { val e = it.nativeKeyEvent; if (e.keyCode == KeyEvent.KEYCODE_DPAD_DOWN && e.action == KeyEvent.ACTION_DOWN) focus.moveFocus(FocusDirection.Down) else false }.focusRequester(me).onFocusChanged { if (it.isFocused) { had = true; Focus.wanted = null } else if (had) writing = false }.clip(RoundedCornerShape(24.dp)).background(water.glass).border(2.5.dp, Color(0xFFDDF6FF), RoundedCornerShape(24.dp)).height(48.dp).padding(horizontal = 20.dp),
            textStyle = Type.head.copy(color = water.text), cursorBrush = SolidColor(water.accent), singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = action, capitalization = if (caps) KeyboardCapitalization.Characters else KeyboardCapitalization.None), keyboardActions = KeyboardActions { Focus.wanted = "field:$hint"; writing = false; onDone() },
            decorationBox = { inner -> Box(Modifier.fillMaxWidth(), Alignment.CenterStart) { if (value.isEmpty()) Text(hint, color = water.soft, style = Type.head); inner() } })
    }
}

@Composable
fun SearchPage(start: String, go: Go, write: Boolean = false) {
    var typed by rememberSaveable { mutableStateOf(start) }
    var asked by rememberSaveable { mutableStateOf(start) }
    var at by rememberSaveable { mutableIntStateOf(0) }
    var ideas by remember { mutableStateOf<List<String>>(emptyList()) }
    val ctx = LocalContext.current
    fun ask(q: String) { val t = q.trim(); if (t.isEmpty()) return; if (t != asked) at = 0; typed = t; asked = t; Store.searched(t); Focus.wanted = FIRST }
    val listen = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> if (r.resultCode == Activity.RESULT_OK) r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(::ask) }
    val speak = remember { Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_PROMPT, "Mau menonton apa?") }
    val hears = remember { speak.resolveActivity(ctx.packageManager) != null }
    LaunchedEffect(typed) { if (typed != asked && typed.isNotBlank()) { delay(200); ideas = withContext(Dispatchers.IO) { YouTube.suggestions(typed) } } else ideas = emptyList() }
    val kind = Kind.entries[at]
    val p = if (asked.isEmpty()) null else searchOf(Asked(asked, kind, Filter()))
    LaunchedEffect(p) { p?.first() }
    val own = rememberLazyListState()
    if (p != null) LoadMore(p.scroll) { p.further() }
    Column(Modifier.fillMaxSize().padding(top = 22.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = EDGE, end = EDGE, bottom = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Field(typed, "Cari video, channel, atau playlist", Modifier.weight(1f), p == null, write && asked.isEmpty(), ImeAction.Search, onDone = { ask(typed) }) { typed = it }
            if (hears) Button("Suara", Icons.Rounded.Mic) { runCatching { listen.launch(speak) } }
        }
        val showIdeas = p == null || typed != asked
        Pages { LazyColumn(Modifier.fillMaxSize(), if (showIdeas) own else p!!.scroll, PaddingValues(top = 2.dp, bottom = 60.dp)) {
            if (showIdeas) {
                items(if (typed.isBlank()) Store.lib.searches.take(12) else ideas, key = { it }) { s -> Box(Modifier.padding(horizontal = EDGE - 6.dp)) { Row1(if (typed.isBlank()) Icons.Rounded.History else Icons.Rounded.Search, s, key = "idea:$s") { ask(s) } } }
                if (typed.isBlank() && Store.lib.searches.isNotEmpty()) item { Box(Modifier.padding(start = EDGE, top = 10.dp)) { Button("Hapus riwayat pencarian", Icons.Rounded.Delete) { Store.update { it.copy(searches = emptyList()) } } } }
            } else if (p != null) {
                item("kinds") { Chips(Kind.entries.map { it.label }, at, "kind", Modifier.padding(bottom = 6.dp)) { at = it } }
                val f = p.found
                if (f == null) { if (p.problem != null) trouble(p) else item { Shapes() } }
                else {
                    val channels = if (kind == Kind.Channel) f.channels else f.channels.take(1)
                    channels.forEachIndexed { i, ch -> item("c" + ch.id) { Spot("found:" + ch.id, { go.to(Page.Of(ch.id)) }, Modifier.padding(horizontal = EDGE, vertical = 5.dp).fillMaxWidth(), first = i == 0, zoom = 1.01f, shape = RoundedCornerShape(20.dp)) {
                        Row(Modifier.fillMaxWidth().background(water.glass).padding(14.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { Avatar(ch.avatar, 56.dp, ch.name); Column(Modifier.weight(1f)) { Text(ch.name, color = water.text, style = Type.title, maxLines = 1); Text(if (ch.subscribers.isEmpty()) "Channel" else countWords(ch.subscribers) + " subscriber", color = water.soft, style = Type.small) }; Text("Buka channel", color = water.accent, style = Type.action) }
                    } } }
                    val clips = p.clips.filter { !it.isShort || kind == Kind.Live }
                    if (kind == Kind.Shorts) shortsWall((p.shorts + p.clips.filter { it.isShort }).distinctBy { it.id }, go, "fs", channels.isEmpty())
                    else {
                        wall(clips.take(4), go, "found", first = channels.isEmpty())
                        if (p.shorts.size >= 3 && kind == Kind.All) item("shorts$asked") { ShortsLane(p.shorts, go, "fs") }
                        if (f.sets.isNotEmpty() && kind != Kind.Set) item("sets$asked") { SetsLane("Playlist", f.sets, go, "fp") }
                        if (kind == Kind.Set) f.sets.chunked(4).forEachIndexed { r, four -> item("set" + four[0].id) { Row(Modifier.padding(horizontal = EDGE, vertical = 8.dp), Arrangement.spacedBy(16.dp)) { four.forEachIndexed { i, s -> SetTile(s, go, "fp", Modifier.weight(1f), r == 0 && i == 0) }; repeat(4 - four.size) { Box(Modifier.weight(1f)) } } } }
                        wall(clips.drop(4), go, "found")
                    }
                    if (p.busy) item { Wait() } else if (p.clips.isEmpty() && p.shorts.isEmpty() && f.channels.isEmpty() && f.sets.isEmpty()) item { Nothing("Tidak ada hasil", "Coba kata lain.") }
                }
            }
        } }
    }
}
