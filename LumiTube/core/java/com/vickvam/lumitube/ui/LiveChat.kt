package com.vickvam.lumitube.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.vickvam.lumitube.yt.Said
import com.vickvam.lumitube.yt.Videos
import com.vickvam.lumitube.yt.whyNot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The live chat of one broadcast while someone looks at it. */
@Stable
class LiveTalk(private val token: String) {
    private var orders: List<String> = emptyList()
    var both by mutableStateOf(false); private set
    var list by mutableStateOf<List<Said>>(emptyList()); private set
    var why by mutableStateOf<String?>(null); private set
    /** 0: the top messages, 1: all of them */
    var kind by mutableIntStateOf(0)

    private var followed = -1

    suspend fun follow() {
        // from the page to the full screen and back: what was read stays
        if (followed != kind) list = emptyList()
        followed = kind; why = null
        var more = orders.getOrNull(kind) ?: token
        var first = true
        var bad = 0
        while (kotlinx.coroutines.currentCoroutineContext().isActive) {
            val t = withContext(Dispatchers.IO) { runCatching { Videos.talk(more) } }.getOrElse { e -> if (e is kotlinx.coroutines.CancellationException) throw e; if (++bad > 3) why = whyNot(e); delay(3000L * bad.coerceAtMost(5)); null } ?: continue
            bad = 0; why = null
            if (orders.isEmpty() && t.orders.size > 1) { orders = t.orders; both = true }
            val wait = t.waitMs.coerceIn(1500, 5000)
            val new = t.list.filter { n -> list.none { it.id == n.id } }
            if (first || new.isEmpty()) { list = (list + new).takeLast(250); if (t.more != null) delay(if (first) 1500 else wait) }
            // not all at once, but as they were written
            else for (m in new) { list = (list + m).takeLast(250); delay((wait / new.size).coerceAtMost(700)) }
            first = false
            more = t.more ?: run { why = "Obrolan sudah selesai"; return }
        }
    }
}

@Composable
fun TalkPanel(talk: LiveTalk, small: Boolean = false) {
    LaunchedEffect(talk, talk.kind) { talk.follow() }
    val scroll = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val down by remember { derivedStateOf { scroll.firstVisibleItemIndex < 2 } }
    val list = talk.list
    LaunchedEffect(list.lastOrNull()?.id) { if (down) scroll.scrollToItem(0) }
    Column(Modifier.fillMaxSize()) {
        if (talk.both) Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp)) { Choice("Pesan teratas", talk.kind == 0) { talk.kind = 0 }; Choice("Semua pesan", talk.kind == 1) { talk.kind = 1 } }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (list.isEmpty()) { if (talk.why != null) Empty("Obrolan belum muncul", talk.why.orEmpty()) else Wait() }
            LazyColumn(Modifier.fillMaxSize(), scroll, PaddingValues(vertical = 8.dp), reverseLayout = true) { items(list.asReversed(), key = { it.id }) { TalkLine(it) } }
            if (!down) Box(Modifier.align(Alignment.BottomCenter).padding(10.dp)) { Pill("Ke pesan terbaru", Icons.Rounded.KeyboardArrowDown, true) { scope.launch { scroll.animateScrollToItem(0) } } }
        }
        if (!small) Text("Obrolan hanya bisa dibaca. LumiTube tidak mengirim apa pun atas nama akun Anda.", Modifier.fillMaxWidth().background(water.glass).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp), water.soft, style = Type.small)
    }
}

/** The chat beside a broadcast that fills the screen. */
@Composable
fun TalkBeside(talk: LiveTalk, watching: String, modifier: Modifier, close: () -> Unit) = Column(modifier) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Obrolan live", color = water.text, style = Type.head)
        Text(watching, Modifier.weight(1f).padding(start = 10.dp), water.soft, style = Type.small, maxLines = 1)
        Tap(Icons.Rounded.Close, "Tutup obrolan", onClick = close)
    }
    Box(Modifier.weight(1f)) { TalkPanel(talk, true) }
}

@Composable
private fun TalkLine(m: Said) {
    val paid = m.paid.isNotEmpty()
    val name = when (m.role) { "owner" -> Color(0xFFFFC94D); "mod" -> water.accent; "member" -> if (water.dark) Color(0xFF6FE0A4) else Color(0xFF14713F); else -> water.soft }
    Row(Modifier.fillMaxWidth().then(if (paid) Modifier.padding(horizontal = 12.dp, vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(Color(m.color or 0xFF000000)) else Modifier).padding(horizontal = if (paid) 10.dp else 20.dp, vertical = 5.dp), Arrangement.spacedBy(12.dp)) {
        Avatar(m.avatar, 26.dp, m.name.removePrefix("@"))
        val pictures = m.parts.mapNotNull { (n, url) -> url?.let { n to it } }.distinct()
        val ink = if (paid) Color.White else water.text
        Text(buildAnnotatedString {
            withStyle(SpanStyle(color = if (paid) Color.White else name, fontWeight = FontWeight.SemiBold)) { append(m.name.removePrefix("@")); if (paid) append("  ${m.paid}") }
            append("  ")
            for ((t, url) in m.parts) if (url == null) append(t) else appendInlineContent(t, t)
        }, Modifier.weight(1f), ink, style = Type.body, inlineContent = pictures.associate { (n, url) -> n to InlineTextContent(Placeholder(20.sp, 20.sp, PlaceholderVerticalAlign.TextCenter)) { AsyncImage(url, n, Modifier.fillMaxSize()) } })
    }
}
