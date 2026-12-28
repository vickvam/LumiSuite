package com.vickvam.lumitube.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.vickvam.lumitube.Now
import com.vickvam.lumitube.Store
import com.vickvam.lumitube.ageWords
import com.vickvam.lumitube.clock
import com.vickvam.lumitube.countWords
import com.vickvam.lumitube.dateWords
import com.vickvam.lumitube.yt.Caption
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.Comment
import com.vickvam.lumitube.yt.Comments
import com.vickvam.lumitube.yt.Cue
import com.vickvam.lumitube.yt.Link
import com.vickvam.lumitube.yt.VideoPage
import com.vickvam.lumitube.yt.Videos
import androidx.compose.runtime.SideEffect
import androidx.compose.material.icons.rounded.ExpandMore
import com.vickvam.lumitube.yt.loadSubtitles
import com.vickvam.lumitube.yt.whyNot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What a list of comments can be ordered by, for a button outside the list. */
class Order {
    var names by mutableStateOf<List<String>>(emptyList())
    var at by mutableStateOf(0)
    var pick: (Int) -> Unit = {}
}

/** Slides in under the video, which goes on playing; pulled down or closed it goes again. */
@Composable
fun UnderPanel(title: String, close: () -> Unit, content: @Composable () -> Unit) {
    val down = remember { Animatable(if (Store.fast) 0f else 900f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { down.animateTo(0f, tween(240)) }
    BackHandler { close() }
    Column(Modifier.fillMaxSize().offset { IntOffset(0, down.value.toInt()) }.clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(water.panel).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}) {
        Column(Modifier.fillMaxWidth().pointerInput(Unit) {
            detectVerticalDragGestures(onDragEnd = { scope.launch { if (down.value > size.height * 1.6f) close() else down.animateTo(0f, tween(160)) } }) { _, by -> scope.launch { down.snapTo((down.value + by).coerceAtLeast(0f)) } }
        }) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 9.dp).size(38.dp, 4.dp).clip(CircleShape).background(water.soft.copy(alpha = 0.5f)))
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) { Text(title, Modifier.weight(1f), water.text, style = Type.title, maxLines = 1); Tap(Icons.Rounded.Close, "Tutup", onClick = close) }
        }
        content()
    }
}

/** What a video says about itself: numbers, text, its segments and what's said in it. */
@Composable
fun AboutVideo(c: Clip, page: VideoPage?, nav: Nav?, captions: List<Caption>, at: Double, seek: (Double) -> Unit) {
    var reading by remember(c.id) { mutableStateOf(false) }
    var said by remember(c.id) { mutableStateOf<Result<List<Cue>>?>(null) }
    LaunchedEffect(reading) { if (reading && said == null) { val from = captions.firstOrNull { it.lang.startsWith("id") } ?: captions.firstOrNull { !it.auto } ?: captions.firstOrNull(); if (from != null) said = withContext(Dispatchers.IO) { runCatching { loadSubtitles(from) } } } }
    LazyColumn(contentPadding = PaddingValues(bottom = 60.dp)) {
        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Linked(c.title, remember(c.title) { com.vickvam.lumitube.yt.tags(c.title) }, nav, style = Type.title)
                Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), Arrangement.SpaceAround) {
                    val date = (page?.date ?: c.age).let(::dateWords)
                    listOf((page?.likes?.takeIf { it.isNotEmpty() }?.let(::countWords) ?: "–") to "Suka", (page?.views ?: c.views).let { if (it.isEmpty()) "–" else countWords(it) } to if (Now.onAir && Now.clip?.id == c.id) "Menonton" else "Ditonton", date.ifEmpty { "–" } to "Tanggal").forEach { (n, l) -> Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(n, color = water.text, style = Type.head); Text(l, color = water.soft, style = Type.small) } }
                }
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(water.glass).padding(14.dp)) { if (page != null) Description(page.description.ifEmpty { "Tidak ada deskripsi." }, page.links, nav, seek) else Wait() }
            }
        }
        if (page != null && page.chapters.isNotEmpty()) item { Text("Segmen", Modifier.padding(start = 20.dp, top = 22.dp, bottom = 12.dp), water.text, style = Type.title); SegmentRow(page.chapters, at, c.id) { seek(it.start) } }
        if (captions.isNotEmpty()) {
            item { Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp)) { Text("Transkrip", color = water.text, style = Type.title); Text("Ikuti isi video lewat teks. Ketuk satu baris untuk melompat ke sana.", Modifier.padding(top = 4.dp, bottom = 12.dp), water.soft, style = Type.small); Pill(if (reading) "Sembunyikan transkrip" else "Tampilkan transkrip", modifier = Modifier.fillMaxWidth()) { reading = !reading } } }
            if (reading) {
                val cues = said?.getOrNull()
                if (said == null) item { Wait() } else if (cues.isNullOrEmpty()) item { Text("Transkrip tidak bisa dimuat.", Modifier.padding(20.dp), water.soft, style = Type.body) }
                else items(cues) { q -> Row(Modifier.fillMaxWidth().clickable { seek(q.from) }.padding(horizontal = 20.dp, vertical = 8.dp)) { Text(clock(q.from), Modifier.width(62.dp), water.accent, style = Type.action); Text(q.text.replace("\n", " "), color = if (at in q.from..q.to) water.accent else water.text, style = Type.body) } }
            }
        }
    }
}

/** A description: lines that start with a time stand in two columns, the times under each other and the words too. */
@Composable
private fun Description(text: String, links: List<Pair<IntRange, Link>>, nav: Nav?, seek: (Double) -> Unit) {
    class Part(val from: Int, val to: Int, val time: Double?, val label: String)
    val parts = remember(text, links) {
        val all = mutableListOf<Part>()
        var at = 0
        for (line in text.split('\n')) {
            val end = at + line.length
            val first = at + line.takeWhile { it.isWhitespace() || it in "-–•*▶►([" }.length
            val hit = links.firstOrNull { (r, l) -> l is Link.Time && r.first <= first && r.last + 1 in (first + 3)..end && r.first >= at }
            if (hit != null) {
                var words = hit.first.last + 1
                while (words < end && (text[words].isWhitespace() || text[words] in "-–—:|)].")) words++
                all += Part(words, end, (hit.second as Link.Time).at, text.substring(first, hit.first.last + 1).trim())
            } else { val last = all.lastOrNull(); if (last != null && last.time == null) all[all.lastIndex] = Part(last.from, end, null, "") else all += Part(at, end, null, "") }
            at = end + 1
        }
        all
    }
    fun within(p: Part) = links.filter { it.first.first >= p.from && it.first.last < p.to }.map { (r, l) -> (r.first - p.from..r.last - p.from) to l }
    val even = Type.body.copy(fontFeatureSettings = "tnum", fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
    val ruler = androidx.compose.ui.text.rememberTextMeasurer()
    val wide = with(androidx.compose.ui.platform.LocalDensity.current) { remember(parts) { parts.filter { it.time != null }.maxOfOrNull { ruler.measure(it.label, even).size.width } ?: 0 }.toDp() }
    Column {
        for (p in parts) if (p.time == null) { if (p.to > p.from) Linked(text.substring(p.from, p.to), within(p), nav) else Box(Modifier.height(8.dp)) }
        else Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { seek(p.time) }.padding(vertical = 4.dp)) {
            Text(p.label, Modifier.width(wide), water.accent, style = even, maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.End)
            Box(Modifier.weight(1f).padding(start = 14.dp)) { Linked(text.substring(p.from, p.to), within(p), nav) }
        }
    }
}

@Composable
fun Linked(text: String, links: List<Pair<IntRange, Link>>, nav: Nav? = null, ink: androidx.compose.ui.graphics.Color = water.text, style: androidx.compose.ui.text.TextStyle = Type.body, lines: Int = Int.MAX_VALUE, color: androidx.compose.ui.graphics.Color = water.accent) {
    val uri = LocalUriHandler.current
    val said = remember(text, links, color) {
        buildAnnotatedString {
            append(text)
            for ((r, l) in links) if (r.last < text.length) addLink(LinkAnnotation.Clickable("l", TextLinkStyles(SpanStyle(color = color))) {
                when (l) {
                    is Link.Time -> Now.seek(l.at); is Link.Video -> Now.play(Clip(l.id))
                    is Link.Channel -> nav?.go(Place.Of(l.id))
                    is Link.Tag -> nav?.go(Place.Search(l.words))
                    is Link.Web -> if (nav != null && com.vickvam.lumitube.yt.target(l.url) != null) openTarget(l.url, nav) else runCatching { uri.openUri(l.url) }
                }
            }, r.first, r.last + 1)
        }
    }
    Text(said, color = ink, style = style, maxLines = lines, overflow = TextOverflow.Ellipsis)
}

/** The comments, with lines from each to its replies. */
@Composable
fun CommentList(token: String, id: String, nav: Nav?, by: Order? = null, onCount: (String) -> Unit = {}) {
    var all by remember { mutableStateOf<Comments?>(null) }
    var why by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var order by remember { mutableStateOf(0) }
    val replies = remember { mutableStateMapOf<String, Comments>() }
    val asking = remember { mutableStateMapOf<String, Boolean>() }
    val scope = rememberCoroutineScope()
    val scroll = rememberLazyListState()
    fun load(t: String, new: Boolean) {
        if (busy) return
        busy = true; why = null
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { Videos.comments(t, id) } }.onSuccess { r -> val old = all; all = if (new || old == null) Comments(r.count.ifEmpty { old?.count.orEmpty() }, r.list, r.more, r.orders.ifEmpty { old?.orders.orEmpty() }) else Comments(old.count, (old.list + r.list).distinctBy { it.id }, r.more, old.orders); onCount(all?.count.orEmpty()) }.onFailure { why = whyNot(it) }
            busy = false
        }
    }
    fun answers(c: Comment, t: String) {
        if (asking[c.id] == true) return
        asking[c.id] = true
        scope.launch { runCatching { withContext(Dispatchers.IO) { Videos.comments(t, id) } }.onSuccess { r -> replies[c.id] = Comments("", (replies[c.id]?.list.orEmpty() + r.list).distinctBy { it.id }, r.more) }; asking.remove(c.id) }
    }
    LaunchedEffect(token) { load(token, true) }
    fun word(name: String) = if (name.startsWith("Top")) "Teratas" else "Terbaru"
    val orders = all?.orders.orEmpty()
    val now = order
    if (by != null) SideEffect { by.names = orders.map { word(it.first) }; by.at = now; by.pick = { i -> all?.orders?.getOrNull(i)?.let { if (!busy) { order = i; load(it.second, true); scope.launch { scroll.scrollToItem(0) } } } } }
    LoadMore(scroll) { all?.more?.let { load(it, false) } }
    LazyColumn(Modifier.fillMaxSize(), scroll, contentPadding = PaddingValues(bottom = 60.dp)) {
        all?.orders?.takeIf { by == null && it.size > 1 }?.let { o -> item { Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp)) { o.forEachIndexed { i, (name, t) -> Choice(word(name), i == order) { order = i; load(t, true) } } } } }
        all?.list.orEmpty().forEach { c ->
            val open = replies[c.id]
            val has = c.replies != null
            item(c.id) { CommentRow(c, false, has, nav) }
            if (open != null) items(open.list, key = { it.id }) { CommentRow(it, true, true, nav) }
            if (has) item(c.id + "r") {
                val color = water.accent
                Row(Modifier.fillMaxWidth().thread(water.line, elbow = 18f, below = false).padding(start = 66.dp, bottom = 10.dp, top = 4.dp), Arrangement.spacedBy(16.dp)) {
                    val n = Regex("[\\d.,KM]+").find(c.replies!!.first)?.value?.let(::countWords)
                    if (open == null) Word(if (asking[c.id] == true) "Memuat…" else "${n ?: ""} balasan".trim(), color, true) { answers(c, c.replies.second) }
                    else { open.more?.let { m -> Word(if (asking[c.id] == true) "Memuat…" else "Balasan lainnya", color, true) { answers(c, m) } }; Word("Sembunyikan", color) { replies.remove(c.id) } }
                }
            }
        }
        if (busy) item { Wait() }
        why?.let { item { Empty("Komentar belum dimuat", it, "Coba lagi") { load(token, true) } } }
    }
}

@Composable
private fun Word(text: String, color: androidx.compose.ui.graphics.Color, opens: Boolean = false, onClick: () -> Unit) = Row(Modifier.clip(CircleShape).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) { Text(text, color = color, style = Type.action); if (opens) Sym(Icons.Rounded.ExpandMore, null, 18.dp, color, Modifier.padding(start = 2.dp)) }

/** The line of a thread: down the left, with a bend to what stands at `elbow`; `from` where it begins. All in dp. */
private fun Modifier.thread(color: androidx.compose.ui.graphics.Color, elbow: Float? = null, below: Boolean, from: Float = 0f) = drawBehind {
    val x = 37.dp.toPx()
    val s = Stroke(1.6.dp.toPx())
    if (below) drawLine(color, Offset(x, from.dp.toPx()), Offset(x, size.height), s.width)
    if (elbow != null) {
        val r = 14.dp.toPx()
        val y = elbow.dp.toPx()
        drawPath(Path().apply { moveTo(x, 0f); lineTo(x, y - r); quadraticTo(x, y, x + r, y); lineTo(58.dp.toPx(), y) }, color, style = s)
    }
}

@Composable
private fun CommentRow(c: Comment, reply: Boolean, line: Boolean, nav: Nav?) {
    val color = water.line
    val dark = if (water.dark) color.copy(alpha = 0.34f) else color
    Row(Modifier.fillMaxWidth().then(if (reply) Modifier.thread(dark, 22f, true) else if (line) Modifier.thread(dark, null, true, 48f) else Modifier).padding(start = if (reply) 60.dp else 20.dp, end = 18.dp, top = 9.dp, bottom = 7.dp)) {
        Box(Modifier.clip(CircleShape).clickable(enabled = nav != null && c.channelId.isNotEmpty()) { nav?.go(Place.Of(c.channelId)) }) { Avatar(c.avatar, if (reply) 26.dp else 34.dp, c.author.removePrefix("@")) }
        Column(Modifier.padding(start = 12.dp)) {
            if (c.pinned) Row(Modifier.padding(bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) { Sym(Icons.Rounded.PushPin, null, 12.dp, water.soft); Text("Disematkan", Modifier.padding(start = 4.dp), water.soft, style = Type.tiny) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.author, Modifier.weight(1f, false).then(if (c.creator) Modifier.clip(CircleShape).background(water.accent).padding(horizontal = 8.dp, vertical = 1.dp) else Modifier), if (c.creator) (if (water.dark) androidx.compose.ui.graphics.Color(0xFF00233F) else androidx.compose.ui.graphics.Color.White) else water.soft, style = if (c.creator) Type.tiny else Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("  ·  " + ageWords(c.age.removeSuffix(" (edited)")), color = water.soft, style = Type.small, maxLines = 1)
            }
            Box(Modifier.padding(top = 2.dp)) { Linked(c.text, c.links, nav) }
            Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                Sym(Icons.Rounded.ThumbUp, null, 14.dp, water.soft); Text(c.likes.ifEmpty { "0" }.let(::countWords), color = water.soft, style = Type.small)
                if (c.heart) Sym(Icons.Rounded.Favorite, "Disukai pembuat", 14.dp, LIVE, Modifier.padding(start = 0.dp))
            }
        }
    }
}
