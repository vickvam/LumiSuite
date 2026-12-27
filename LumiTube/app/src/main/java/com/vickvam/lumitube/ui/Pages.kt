package com.vickvam.lumitube.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Delete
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
class Nav(val go: (Place) -> Unit, val back: () -> Unit, val menu: (Clip) -> Unit, val download: (Clip) -> Unit)

sealed interface Place {
    data class Search(val words: String = "") : Place
    data class Of(val channel: String) : Place
    data class List(val kind: String) : Place
    data object Setup : Place
}

private val BOTTOM = PaddingValues(bottom = 168.dp)
private const val FOR_YOU = "Untuk Anda"

/** The home feeds, kept while the app runs. */
object Feeds {
    private val all = mutableStateMapOf<String, Pager>()
    fun of(topic: String): Pager = all.getOrPut(topic) {
        if (topic == FOR_YOU) Pager(::forYou) else Pager { more, _ -> if (more != null) Videos.searchMore(more) else Videos.topic(topic) }
    }

    private fun forYou(more: String?, there: List<Clip>): Found {
        if (Sync.signedIn && (more == null || more != "feed")) runCatching { Videos.ownFeed(more) }.getOrNull()?.takeIf { it.clips.isNotEmpty() }?.let { return it }
        val seen = Store.lib.history.take(60).map { it.id }.toSet()
        val seeds = if (more != null) there.shuffled().take(4).map { it.id } else (Store.lib.history.take(12) + Store.lib.liked.take(20)).filter { !it.isShort }.shuffled().take(4).map { it.id }
        val f = Videos.feed(seeds, if (more == null) News.clips.take(12) else emptyList(), emptyMap())
        return Found(f.clips.filter { it.id !in seen }.ifEmpty { f.clips }, f.more)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Home(nav: Nav) {
    var topic by remember { mutableStateOf(FOR_YOU) }
    val feed = Feeds.of(topic)
    LaunchedEffect(topic) { feed.first() }
    LoadMore(feed.scroll) { feed.further() }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().height(58.dp).padding(start = 14.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Logo(34.dp)
            Text("LumiTube", Modifier.weight(1f).padding(start = 8.dp), water.text, style = Type.big)
            Tap(Icons.Rounded.Search, "Cari") { nav.go(Place.Search()) }
            val me = Store.lib.me
            if (Sync.signedIn && me != null) Box(Modifier.padding(horizontal = 8.dp).clip(CircleShape).clickable { nav.go(Place.Setup) }) { Avatar(me.picture, 32.dp, me.name) } else Tap(Icons.Rounded.Settings, "Pengaturan") { nav.go(Place.Setup) }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) { items(listOf(FOR_YOU) + TOPICS) { t -> Choice(t, t == topic) { topic = t } } }
        PullToRefreshBox(feed.busy && feed.clips.isNotEmpty() && !feed.scroll.canScrollBackward, { feed.refresh() }, Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), feed.scroll, BOTTOM) { clipsOf(feed, true, nav.menu, { nav.go(Place.Of(it)) }) { c, l -> Now.play(c, l) } }
        }
    }
}

private val searches = HashMap<Pair<String, Filter>, Pager>()

@Composable
fun SearchPage(start: String, nav: Nav) {
    var typed by remember { mutableStateOf(start) }
    var asked by remember { mutableStateOf(start) }
    var filter by remember { mutableStateOf(Filter()) }
    var narrowing by remember { mutableStateOf(false) }
    var ideas by remember { mutableStateOf<List<String>>(emptyList()) }
    val focus = remember { FocusRequester() }
    val keys = LocalFocusManager.current
    fun ask(q: String) {
        val t = q.trim()
        if (t.isEmpty()) return
        keys.clearFocus()
        videoId(t)?.let { Now.play(Clip(it)); return }
        typed = t; asked = t; Store.searched(t)
    }
    LaunchedEffect(Unit) { if (asked.isEmpty()) runCatching { focus.requestFocus() } }
    LaunchedEffect(typed) { if (typed != asked && typed.isNotBlank()) { delay(180); ideas = withContext(Dispatchers.IO) { YouTube.suggestions(typed) } } else ideas = emptyList() }
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 2.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Tap(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", onClick = nav.back)
            Row(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(23.dp)).background(water.glass).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (typed.isEmpty()) Text("Cari video atau tempel tautan", color = water.soft, style = Type.body)
                    BasicTextField(typed, { typed = it }, Modifier.fillMaxWidth().focusRequester(focus), textStyle = Type.body.copy(color = water.text), cursorBrush = SolidColor(water.accent), singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions { ask(typed) })
                }
                if (typed.isNotEmpty()) Tap(Icons.Rounded.Close, "Hapus", water.soft, 20.dp) { typed = ""; asked = ""; focus.requestFocus() }
            }
            if (asked.isNotEmpty()) Tap(Icons.Rounded.Tune, "Saring", if (filter != Filter()) water.accent else water.text) { narrowing = true }
        }
        if (asked.isEmpty() || typed != asked) LazyColumn(contentPadding = BOTTOM) {
            items(if (typed.isBlank()) Store.lib.searches else ideas) { s ->
                Row(Modifier.fillMaxWidth().clickable { ask(s) }.padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Sym(if (typed.isBlank()) Icons.Rounded.History else Icons.Rounded.Search, null, 20.dp, water.soft)
                    Text(s, Modifier.weight(1f).padding(horizontal = 14.dp), water.text, style = Type.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Tap(Icons.Rounded.NorthWest, "Pakai", water.soft, 18.dp) { typed = s }
                }
            }
            if (typed.isBlank() && Store.lib.searches.isNotEmpty()) item { TextButton({ Store.update { it.copy(searches = emptyList()) } }, Modifier.padding(start = 8.dp)) { Text("Hapus riwayat pencarian", color = water.accent, style = Type.action) } }
        } else {
            val p = searches.getOrPut(asked to filter) { val (q, f) = asked to filter; if (searches.size > 12) searches.clear(); Pager { more, _ -> if (more != null) Videos.searchMore(more, f) else Videos.search(q, f) } }
            LaunchedEffect(p) { p.first() }
            LoadMore(p.scroll) { p.further() }
            LazyColumn(Modifier.fillMaxSize(), p.scroll, BOTTOM) {
                items(p.found?.channels.orEmpty().take(2), key = { "c" + it.id }) { ch -> ChannelRow(ch) { nav.go(Place.Of(ch.id)) } }
                clipsOf(p, true, nav.menu, { nav.go(Place.Of(it)) }) { c, l -> Now.play(c, l) }
            }
        }
    }
    if (narrowing) Sheet({ narrowing = false }, "Saring hasil") {
        Column(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(10.dp)) {
            Options(listOf("Relevan", "Terpopuler"), if (filter.popular) 1 else 0) { filter = filter.copy(popular = it == 1) }
            Options(listOf("Kapan saja", "Hari ini", "Minggu ini", "Bulan ini", "Tahun ini"), filter.date) { filter = filter.copy(date = it) }
            Options(listOf("Semua durasi", "< 3 menit", "3–20 menit", "> 20 menit", "> 1 jam"), filter.length) { filter = filter.copy(length = it) }
        }
    }
}

@Composable
private fun Options(all: List<String>, on: Int, pick: (Int) -> Unit) = LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(all.size) { Choice(all[it], it == on) { pick(it) } } }

@Composable
fun ChannelRow(ch: Channel, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
    Avatar(ch.avatar, 48.dp, ch.name)
    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
        Text(ch.name, color = water.text, style = Type.head, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (ch.subscribers.isNotEmpty()) Text(countWords(ch.subscribers) + " subscriber", color = water.soft, style = Type.small)
    }
    Pill(if (Store.follows(ch.id)) "Diikuti" else "Ikuti", strong = !Store.follows(ch.id)) { Store.toggleFollow(ch) }
}

private val channels = HashMap<String, Result<ChannelPage>>()
private val uploads = HashMap<String, Pager>()

@Composable
fun ChannelView(id: String, nav: Nav) {
    var page by remember(id) { mutableStateOf(channels[id]) }
    var tries by remember { mutableStateOf(0) }
    LaunchedEffect(id, tries) { if (page?.isSuccess != true) { page = null; page = withContext(Dispatchers.IO) { runCatching { Videos.channel(id) } }.also { channels[id] = it } } }
    val p = uploads.getOrPut(id) { Pager { more, there -> val of = channels[id]?.getOrNull()?.channel ?: Channel(id, there.firstOrNull()?.channel.orEmpty()); if (more != null) Videos.channelMore(more, of) else Videos.videosOf(id) } }
    LaunchedEffect(p) { p.first() }
    LoadMore(p.scroll) { p.further() }
    val ch = page?.getOrNull()
    Column(Modifier.fillMaxSize()) {
        Header(ch?.channel?.name.orEmpty(), nav.back) { Tap(Icons.Rounded.Search, "Cari") { nav.go(Place.Search()) } }
        LazyColumn(Modifier.fillMaxSize(), p.scroll, BOTTOM) {
            item {
                Column(Modifier.padding(horizontal = 14.dp)) {
                    ch?.banner?.let { AsyncImage(it, null, Modifier.fillMaxWidth().aspectRatio(5.2f).clip(RoundedCornerShape(18.dp)), contentScale = ContentScale.Crop) }
                    if (ch != null) Row(Modifier.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(ch.channel.avatar, 68.dp, ch.channel.name)
                        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                            Text(ch.channel.name, color = water.text, style = Type.title)
                            Text(listOf(ch.channel.handle, if (ch.channel.subscribers.isEmpty()) "" else countWords(ch.channel.subscribers) + " subscriber").filter { it.isNotEmpty() }.joinToString("  ·  "), color = water.soft, style = Type.small)
                        }
                        Pill(if (Store.follows(id)) "Diikuti" else "Ikuti", strong = !Store.follows(id)) { Store.toggleFollow(ch.channel) }
                    } else if (page?.isFailure == true) Empty("Channel belum dimuat", whyNot(page?.exceptionOrNull()), "Coba lagi") { tries++ }
                    if (ch?.about?.isNotEmpty() == true) Text(ch.about, Modifier.padding(bottom = 12.dp), water.soft, style = Type.small, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            clipsOf(p, false, nav.menu, {}) { c, l -> Now.play(c, l) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Following(nav: Nav) {
    val all = Store.lib.channels
    LaunchedEffect(all.size) { News.load() }
    Column(Modifier.fillMaxSize()) {
        Header("Langganan") { Tap(Icons.Rounded.Search, "Cari") { nav.go(Place.Search()) } }
        PullToRefreshBox(News.busy && News.clips.isNotEmpty(), { News.load(true) }, Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = BOTTOM) {
                if (all.isEmpty()) item { Empty("Belum ada langganan", if (Sync.signedIn) "Sinkronkan akun YouTube Anda, atau ikuti channel dari halaman video." else "Masuk ke YouTube supaya semua langganan muncul otomatis, atau ikuti channel langsung.", if (Sync.signedIn) "Sinkronkan" else "Masuk ke YouTube") { if (Sync.signedIn) Sync.run() else nav.go(Place.Setup) } }
                else item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                        items(all.take(60), key = { it.id }) { ch -> Column(Modifier.width(64.dp).clip(RoundedCornerShape(14.dp)).clickable { nav.go(Place.Of(ch.id)) }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) { Avatar(ch.avatar, 54.dp, ch.name); Text(ch.name, Modifier.padding(top = 5.dp), water.soft, style = Type.tiny, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) } }
                        item { Box(Modifier.height(62.dp), Alignment.Center) { Pill("Semua") { nav.go(Place.List("channels")) } } }
                    }
                }
                if (all.isNotEmpty() && News.clips.isEmpty()) item { if (News.busy) Ghosts() else Empty("Belum ada video baru", "Tarik ke bawah untuk memuat ulang.") }
                items(News.clips, key = { it.id }, contentType = { "clip" }) { c -> BigCard(c, nav.menu, { nav.go(Place.Of(it)) }) { Now.play(c) } }
            }
        }
    }
}

@Composable
fun Collection(nav: Nav) {
    val l = Store.lib
    Column(Modifier.fillMaxSize()) {
        Header("Koleksi") { Tap(Icons.Rounded.Settings, "Pengaturan") { nav.go(Place.Setup) } }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = BOTTOM) {
            item { AccountCard(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) }
            item {
                Column(Modifier.padding(top = 8.dp)) {
                    val busy = Downloads.all.count { !it.done }
                    Entry(Icons.Rounded.Download, "Unduhan", if (busy > 0) "$busy sedang diproses" else "${Downloads.all.size} video  ·  ${bytes(Downloads.used).ifEmpty { "0 MB" }}") { nav.go(Place.List("downloads")) }
                    Entry(Icons.Rounded.History, "Riwayat", "${l.history.size} video") { nav.go(Place.List("history")) }
                    Entry(Icons.Rounded.WatchLater, "Tonton Nanti", "${l.later.size} video") { nav.go(Place.List("later")) }
                    Entry(Icons.Rounded.ThumbUp, "Disukai", "${l.liked.size} video") { nav.go(Place.List("liked")) }
                    Entry(Icons.Rounded.Subscriptions, "Channel yang diikuti", "${l.channels.size} channel") { nav.go(Place.List("channels")) }
                }
            }
            if (l.playlists.isNotEmpty()) item { Text("Playlist", Modifier.padding(start = 18.dp, top = 18.dp, bottom = 4.dp), water.text, style = Type.head) }
            items(l.playlists, key = { it.id }) { p -> Entry(Icons.AutoMirrored.Rounded.PlaylistPlay, p.name, "${p.clips.size} video") { nav.go(Place.List("p:" + p.id)) } }
            if (l.history.isNotEmpty()) {
                item { Text("Terakhir ditonton", Modifier.padding(start = 18.dp, top = 18.dp, bottom = 8.dp), water.text, style = Type.head) }
                item { LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(l.history.take(15), key = { it.id }) { c -> Column(Modifier.width(170.dp).clickable { Now.play(c) }) { Still(c, Modifier.fillMaxWidth()); Text(c.title, Modifier.padding(top = 6.dp), water.text, style = Type.small, maxLines = 2, overflow = TextOverflow.Ellipsis) } } } }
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
                Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
                    Pill("Sinkronkan", Icons.Rounded.Sync, true) { Sync.run() }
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
    val title = when (kind) { "downloads" -> "Unduhan"; "history" -> "Riwayat"; "later" -> "Tonton Nanti"; "liked" -> "Disukai"; "channels" -> "Channel yang diikuti"; else -> playlist?.name.orEmpty() }
    var clearing by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Header(title, nav.back) { if (kind == "history" && l.history.isNotEmpty()) Tap(Icons.Rounded.Delete, "Hapus semua riwayat") { clearing = true } }
        when (kind) {
            "downloads" -> DownloadsList(nav)
            "channels" -> LazyColumn(contentPadding = BOTTOM) { if (l.channels.isEmpty()) item { Empty("Belum ada channel", "Channel yang Anda ikuti muncul di sini.") }; items(l.channels, key = { it.id }) { ch -> ChannelRow(ch) { nav.go(Place.Of(ch.id)) } } }
            else -> {
                val clips = when (kind) { "history" -> l.history; "later" -> l.later; "liked" -> l.liked; else -> playlist?.clips.orEmpty() }
                LazyColumn(contentPadding = BOTTOM) {
                    if (clips.isEmpty()) item { Empty("Masih kosong", "Video yang masuk ke daftar ini akan muncul di sini.") }
                    else if (kind != "history") item { Pill("Putar semua", Icons.Rounded.PlayArrow, true, Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) { Now.play(clips.first(), clips.drop(1)) } }
                    items(clips, key = { it.id }, contentType = { "clip" }) { c -> SmallCard(c, nav.menu) { Now.play(c, if (kind == "history") emptyList() else clips.dropWhile { it.id != c.id }.drop(1)) } }
                }
            }
        }
    }
    if (clearing) AlertDialog({ clearing = false }, title = { Text("Hapus semua riwayat?") }, text = { Text("Riwayat di HP ini terhapus dan tidak bisa dikembalikan. Riwayat di YouTube tidak berubah, dan bisa masuk lagi saat sinkronisasi berikutnya.") },
        confirmButton = { TextButton({ clearing = false; Store.update { it.copy(history = emptyList()) } }) { Text("Hapus") } }, dismissButton = { TextButton({ clearing = false }) { Text("Batal") } }, containerColor = water.panel)
}

@Composable
private fun DownloadsList(nav: Nav) {
    val all = Downloads.all
    val ready = all.filter { it.done }
    LazyColumn(contentPadding = BOTTOM) {
        if (all.isEmpty()) item { Empty("Belum ada unduhan", "Unduh video untuk menontonnya tanpa internet.") }
        else item { Text("${ready.size} siap ditonton  ·  ${bytes(Downloads.used).ifEmpty { "0 MB" }} terpakai", Modifier.padding(horizontal = 16.dp, vertical = 6.dp), water.soft, style = Type.small) }
        items(all, key = { it.clip.id }) { d ->
            if (d.done) SmallCard(d.clip, nav.menu, d.clip.channel + "\n" + (if (d.height == 0) "Suara" else "${d.height}p") + "  ·  " + bytes(d.bytes)) { Now.play(d.clip, ready.map { it.clip }.dropWhile { it.id != d.clip.id }.drop(1)) }
            else Waiting(d)
        }
    }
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
            Group("Pembaruan") { UpdateRow() ; Toggle("Cek otomatis saat dibuka", "Pembaruan langsung diunduh, lalu Anda tinggal memasangnya", s.updateOnStart) { v -> Store.set { it.copy(updateOnStart = v) } } }
            Group("Tampilan") { Pick("Tema", when (s.look) { Look.Dark -> "Laut dalam (gelap)"; Look.Light -> "Permukaan (terang)"; Look.System -> "Ikuti sistem" }) { pick = Triple("Tema", listOf("Laut dalam (gelap)" to s.copy(look = Look.Dark), "Permukaan (terang)" to s.copy(look = Look.Light), "Ikuti sistem" to s.copy(look = Look.System)), s) } }
            Group("Pemutaran") {
                Pick("Kualitas di Wi-Fi", "${s.wifiQuality}p") { pick = Triple("Kualitas di Wi-Fi", heights.map { "${it}p" to s.copy(wifiQuality = it) }, s) }
                Pick("Kualitas di data seluler", "${s.mobileQuality}p") { pick = Triple("Kualitas di data seluler", heights.map { "${it}p" to s.copy(mobileQuality = it) }, s) }
                Pick("Ketuk dua kali untuk melompat", "${s.skip} detik") { pick = Triple("Lompat berapa detik?", listOf(5, 10, 15, 20, 30, 60).map { "$it detik" to s.copy(skip = it) }, s) }
                Toggle("Putar otomatis", "Lanjut ke video berikutnya", s.autoplay) { v -> Store.set { it.copy(autoplay = v) } }
                Toggle("Putar di latar belakang", "Suara tetap jalan saat layar mati", s.background) { v -> Store.set { it.copy(background = v) } }
                Toggle("Gambar dalam gambar", "Video mengecil saat Anda membuka aplikasi lain", s.pip) { v -> Store.set { it.copy(pip = v) } }
            }
            Group("Unduhan") {
                Pick("Kualitas yang disarankan", "${s.downloadQuality}p") { pick = Triple("Kualitas unduhan", heights.map { "${it}p" to s.copy(downloadQuality = it) }, s) }
                Toggle("Hanya lewat Wi-Fi", null, s.downloadWifiOnly) { v -> Store.set { it.copy(downloadWifiOnly = v) }; Downloads.go() }
            }
            Group("Privasi dan wilayah") {
                Toggle("Simpan riwayat tontonan", "Hanya di HP ini", s.keepHistory) { v -> Store.set { it.copy(keepHistory = v) } }
                val regions = listOf("ID" to "Indonesia", "MY" to "Malaysia", "SG" to "Singapura", "US" to "Amerika Serikat", "GB" to "Inggris", "JP" to "Jepang", "KR" to "Korea Selatan", "IN" to "India")
                Pick("Wilayah konten", regions.firstOrNull { it.first == s.region }?.second ?: s.region) { pick = Triple("Wilayah konten", regions.map { it.second to s.copy(region = it.first) }, s) }
            }
            Group("Tentang") {
                Pick("LumiTube ${BuildConfig.VERSION_NAME}", "Mengalir seperti air. Aplikasi tidak resmi, tidak terkait dengan YouTube atau Google") {}
                Pick("Kode sumber dan lisensi", "GPL-3.0  ·  github.com/${Updater.REPO}") { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/${Updater.REPO}/tree/main/LumiTube"))) } }
            }
            Spacer(Modifier.height(168.dp))
        }
    }
    pick?.let { (title, all, now) -> Sheet({ pick = null }, title) { all.forEach { (name, new) -> Line(null, name, on = new == now) { Store.set { new }; pick = null } } } }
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
            is Updater.State.Loading -> "Mengunduh LumiTube ${u.release.version}  ·  ${(u.progress * 100).toInt()}%"
            is Updater.State.Ready -> "LumiTube ${u.release.version} siap dipasang"
            is Updater.State.Failed -> u.why
        }, color = water.text, style = Type.head)
        if (u is Updater.State.Loading) Fill(u.progress, Modifier.padding(top = 10.dp))
        if (u is Updater.State.Ready && u.release.notes.isNotEmpty()) Text(u.release.notes, Modifier.padding(top = 6.dp), water.soft, style = Type.small, maxLines = 8, overflow = TextOverflow.Ellipsis)
        Row(Modifier.padding(top = 12.dp)) { if (u is Updater.State.Ready) Pill("Pasang sekarang", Icons.Rounded.SystemUpdate, true) { Updater.install(ctx, u.file) } else Pill("Cek update", Icons.Rounded.SystemUpdate, true) { Updater.check() } }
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
