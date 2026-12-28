package com.vickvam.lumimusic.ui

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vickvam.lumimusic.Now
import com.vickvam.lumimusic.Store
import com.vickvam.lumimusic.yt.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The answer to a search, which grows as you scroll. */
class Hunt(val words: String, val kind: Search) {
    var found by mutableStateOf<Found?>(null); private set
    var problem by mutableStateOf<String?>(null); private set
    var busy by mutableStateOf(false); private set
    private var more: String? = null
    val scroll = LazyListState()
    fun first() { if (found == null) ask(null) }
    fun again() = ask(null)
    fun further() { if (kind != Search.All) more?.let(::ask) }
    private fun ask(token: String?) {
        if (busy) return
        busy = true; problem = null
        Store.scope.launch {
            withContext(Dispatchers.IO) { runCatching { if (token == null) Music.search(words, kind) else Music.searchMore(token) } }.onSuccess { f ->
                more = f.more?.takeIf { it != token }
                val was = found
                found = if (token == null || was == null) f else { val a = was.shelves.firstOrNull() ?: Shelf(); Found(null, null, listOf(Shelf("", songs = (a.songs + f.shelves.flatMap { it.songs }).distinctBy { it.id }, cards = (a.cards + f.shelves.flatMap { it.cards }).distinctBy { it.id })), null) }
            }.onFailure { problem = whyNot(it) }
            busy = false
        }
    }
    companion object { private val all = LinkedHashMap<Pair<String, Search>, Hunt>(); fun of(w: String, k: Search) = all.getOrPut(w to k) { if (all.size > 20) all.remove(all.keys.first()); Hunt(w, k) } }
}

@Composable
fun SearchPage(start: String, nav: Nav) {
    var typed by rememberSaveable { mutableStateOf(start) }
    var asked by rememberSaveable { mutableStateOf(start) }
    var kind by rememberSaveable { mutableStateOf(Search.All) }
    var ideas by remember { mutableStateOf<Ideas?>(null) }
    val focus = remember { FocusRequester() }
    val keys = LocalFocusManager.current
    val ctx = LocalContext.current
    fun ask(q: String) {
        val t = q.trim(); if (t.isEmpty()) return
        keys.clearFocus()
        // a link of YouTube goes where it leads
        if ("youtu" in t && openLink(t, nav)) return
        if (t != asked) kind = Search.All
        typed = t; asked = t; Store.searched(t)
    }
    val listen = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> if (r.resultCode == Activity.RESULT_OK) r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(::ask) }
    val speak = remember { Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_PROMPT, "Lagu apa yang dicari?") }
    LaunchedEffect(Unit) { if (asked.isEmpty()) runCatching { focus.requestFocus() } }
    LaunchedEffect(typed) { if (typed != asked && typed.isNotBlank()) { delay(220); withContext(Dispatchers.IO) { runCatching { Music.ideas(typed) } }.onSuccess { ideas = it } } else ideas = null }
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 2.dp, end = 10.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Tap(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", onClick = nav.back)
            Row(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(23.dp)).background(water.glass).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (typed.isEmpty()) Text("Cari lagu, artis, atau tempel tautan", color = water.soft, style = Type.body, maxLines = 1)
                    BasicTextField(typed, { typed = it }, Modifier.fillMaxWidth().focusRequester(focus), textStyle = Type.body.copy(color = water.text), cursorBrush = SolidColor(water.accent), singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions { ask(typed) })
                }
                if (typed.isNotEmpty()) Tap(Icons.Rounded.Close, "Hapus", water.soft, 20.dp) { typed = ""; asked = ""; runCatching { focus.requestFocus() } }
                else if (speak.resolveActivity(ctx.packageManager) != null) Tap(Icons.Rounded.Mic, "Cari dengan suara", water.accent, 22.dp) { runCatching { listen.launch(speak) } }
            }
        }
        if (asked.isEmpty() || typed != asked) LazyColumn(contentPadding = PaddingValues(bottom = BELOW)) {
            val now = ideas
            items(if (typed.isBlank()) Store.lib.searches else now?.words.orEmpty()) { s ->
                Row(Modifier.fillMaxWidth().clickable { ask(s) }.padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Sym(if (typed.isBlank()) Icons.Rounded.History else Icons.Rounded.Search, null, 20.dp, water.soft)
                    Text(s, Modifier.weight(1f).padding(horizontal = 14.dp), water.text, style = Type.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (typed.isBlank()) Tap(Icons.Rounded.Close, "Hapus $s", water.soft, 18.dp) { Store.update { l -> l.copy(searches = l.searches - s) } } else Tap(Icons.Rounded.NorthWest, "Pakai", water.soft, 18.dp) { typed = s }
                }
            }
            if (typed.isNotBlank() && now != null) {
                items(now.cards) { CardRow(it, nav) }
                items(now.songs) { s -> SongRow(s, nav, swipe = false) { keys.clearFocus(); Now.radio(s) } }
            }
        } else {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(Search.entries) { k -> Choice(k.label, k == kind) { kind = k } } }
            val h = Hunt.of(asked, kind)
            LaunchedEffect(h) { h.first() }
            LoadMore(h.scroll) { h.further() }
            LazyColumn(Modifier.fillMaxSize(), h.scroll, contentPadding = PaddingValues(bottom = BELOW)) {
                val f = h.found
                if (f == null) item { if (h.problem != null) Trouble(h.problem.orEmpty()) { h.again() } else Ghosts() }
                else {
                    if (f.top != null || f.topSong != null) item { Top(f, nav) }
                    f.shelves.forEachIndexed { n, s ->
                        if (s.title.isNotEmpty() && f.shelves.size > 1 && n > 0) item { Text(s.title, Modifier.padding(start = 16.dp, top = 14.dp, bottom = 6.dp), water.text, style = Type.title) }
                        if (kind == Search.Videos) items(s.songs.chunked(2)) { two -> Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp)) { two.forEach { v -> BoxWithConstraints(Modifier.weight(1f)) { VideoTile(v, nav, maxWidth) { Now.radio(v) } } }; if (two.size == 1) Spacer(Modifier.weight(1f)) } }
                        else items(s.songs) { x -> SongRow(x, nav, sub = about(x, true)) { Now.radio(x) } }
                        items(s.cards) { CardRow(it, nav) }
                    }
                    if (h.busy) item { Wait() } else if (f.top == null && f.topSong == null && f.shelves.isEmpty()) item { Empty("Tidak ada hasil", "Coba kata lain.") }
                }
            }
        }
    }
}

/** The best find, larger than the rest. */
@Composable
private fun Top(f: Found, nav: Nav) = Panel(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
    val c = f.top; val s = f.topSong
    Column(Modifier.clickable { if (c != null) nav.open(c) else s?.let(Now::radio) }.padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Cover(c?.cover ?: s?.cover, Modifier.size(84.dp), if (c?.kind == Kind.Artist) CircleShape else RoundedCornerShape(16.dp), 300)
            Column(Modifier.weight(1f).padding(start = 14.dp)) { Text(c?.title ?: s?.title.orEmpty(), color = water.text, style = Type.big, maxLines = 2, overflow = TextOverflow.Ellipsis); Text(c?.sub ?: s?.let { about(it, true) }.orEmpty(), color = water.soft, style = Type.small, maxLines = 2) }
        }
        Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp)) {
            if (s != null) { Pill("Putar", Icons.Rounded.PlayArrow, true, Modifier.weight(1f)) { Now.radio(s) }; Pill("Simpan", Icons.AutoMirrored.Rounded.PlaylistAdd, modifier = Modifier.weight(1f)) { nav.save(listOf(s)) } }
            else if (c != null) { c.play?.let { id -> Pill(if (c.kind == Kind.Artist) "Acak" else "Putar", if (c.kind == Kind.Artist) Icons.Rounded.Shuffle else Icons.Rounded.PlayArrow, true, Modifier.weight(1f)) { Now.list(id, c.title, shuffle = c.kind == Kind.Artist) } }; Pill("Buka", modifier = Modifier.weight(1f)) { nav.open(c) } }
        }
    }
}

/** Goes where a link of YouTube or YouTube Music leads; false when it leads nowhere here. */
fun openLink(link: String, nav: Nav): Boolean {
    val u = runCatching { android.net.Uri.parse(Regex("https?://\\S+").find(link)?.value ?: "https://${link.trim()}") }.getOrNull() ?: return false
    val host = u.host.orEmpty()
    if (!(host == "youtu.be" || host == "youtube.com" || host.endsWith(".youtube.com"))) return false
    val seg = u.pathSegments.orEmpty()
    val list = u.getQueryParameter("list")
    val song = u.getQueryParameter("v") ?: seg.firstOrNull()?.takeIf { host == "youtu.be" } ?: seg.getOrNull(1)?.takeIf { seg[0] == "shorts" || seg[0] == "live" }
    when {
        song != null && Regex("[\\w-]{11}").matches(song) -> { if (list != null) Now.list(list, "Tautan", song) else Now.radio(com.vickvam.lumimusic.Downloads.find(song)?.song ?: com.vickvam.lumimusic.Store.lib.history.firstOrNull { it.id == song } ?: Song(song, "Memuat…")); Now.expanded = true }
        list != null -> nav.go(Place.Of(if (list.startsWith("VL")) list else "VL$list"))
        seg.firstOrNull() == "channel" && seg.size > 1 -> nav.go(Place.Who(seg[1]))
        seg.firstOrNull() == "browse" && seg.size > 1 -> nav.go(if (seg[1].startsWith("UC")) Place.Who(seg[1]) else Place.Of(seg[1]))
        seg.firstOrNull() == "search" -> nav.go(Place.Find(u.getQueryParameter("q").orEmpty()))
        else -> return false
    }
    return true
}
