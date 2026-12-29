package com.vickvam.lumitube.ui

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vickvam.lumitube.Now
import com.vickvam.lumitube.Store
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.ClipSet
import com.vickvam.lumitube.yt.Videos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Which videos of a list are ticked. */
@Stable
class Picking {
    var on by mutableStateOf(false); private set
    var ids by mutableStateOf<Set<String>>(emptySet()); private set
    fun start(first: String? = null) { on = true; ids = setOfNotNull(first) }
    fun stop() { on = false; ids = emptySet() }
    fun turn(id: String) { ids = if (id in ids) ids - id else ids + id }
    fun all(of: List<String>) { ids = if (ids.containsAll(of)) emptySet() else of.toSet() }
}

/** The head of a list while choosing: how many, all or none, and what to do with them. */
@Composable
fun PickBar(p: Picking, of: List<String>, actions: @Composable () -> Unit) {
    BackHandler { p.stop() }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            val every = of.isNotEmpty() && p.ids.containsAll(of)
            Row(Modifier.weight(1f).clickable { p.all(of) }.padding(vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Tick(every); Text("Pilih semua", color = water.text, style = Type.head); Text("${p.ids.size} dipilih", color = water.soft, style = Type.small) }
            Tap(Icons.Rounded.Close, "Selesai memilih") { p.stop() }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp)) { actions() }
    }
}

@Composable
private fun Tick(on: Boolean) = Sym(if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, if (on) "Dicentang" else "Tidak dicentang", 24.dp, if (on) water.accent else water.soft)

/** A video as a row, with a tick before it while choosing. */
@Composable
fun PickCard(c: Clip, p: Picking, onMenu: (Clip) -> Unit, sub: String? = null, onClick: () -> Unit) {
    if (!p.on) SmallCard(c, onMenu, sub, onClick)
    else Row(Modifier.fillMaxWidth().clickable { p.turn(c.id) }.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) { Tick(c.id in p.ids); Box(Modifier.weight(1f)) { SmallCard(c, { p.turn(c.id) }, sub) { p.turn(c.id) } } }
}

/** What goes with a playlist: videos to add and playlists like it, apart from its own videos. */
@Stable
class Beside(private val id: String, private val name: String) {
    var clips by mutableStateOf<List<Clip>?>(null); private set
    var sets by mutableStateOf<List<ClipSet>>(emptyList()); private set
    var busy by mutableStateOf(false); private set
    fun load(of: List<Clip>, anew: Boolean = false) {
        if (busy || !anew && clips != null || of.isEmpty()) return
        busy = true
        Store.scope.launch {
            clips = withContext(Dispatchers.IO) { runCatching { Videos.fitting(of) }.getOrDefault(emptyList()) }
            busy = false
            if (sets.isEmpty()) sets = withContext(Dispatchers.IO) { runCatching { Videos.setsLike(name, id) }.getOrDefault(emptyList()) }
        }
    }
    fun taken(c: Clip) { clips = clips?.filter { it.id != c.id } }
    companion object { private val all = HashMap<String, Beside>(); fun of(id: String, name: String) = all.getOrPut(id) { Beside(id, name) } }
}

fun LazyListScope.beside(b: Beside, of: List<Clip>, nav: Nav, onAdd: ((Clip) -> Unit)?) {
    val clips = b.clips
    if (!clips.isNullOrEmpty()) {
        item("saran") { Text("Saran", Modifier.padding(start = 16.dp, top = 26.dp, bottom = 6.dp), water.text, style = Type.big) }
        items(clips, key = { "s" + it.id }) { c -> Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { SmallCard(c, nav.menu) { Now.play(c) } }; if (onAdd != null) Tap(Icons.Rounded.Add, "Tambahkan ke playlist", size = 28.dp) { onAdd(c); b.taken(c) } } }
        item("lain") { Pill(if (b.busy) "Memuat…" else "Saran lainnya", Icons.Rounded.Refresh, modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) { b.load(of, true) } }
    } else if (b.busy) item { Wait() }
    if (b.sets.isNotEmpty()) {
        item("terkait") { Text("Playlist terkait", Modifier.padding(start = 16.dp, top = 22.dp, bottom = 10.dp), water.text, style = Type.big) }
        item("rak") {
            LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(b.sets, key = { it.id }) { s -> Column(Modifier.width(170.dp).clickable { nav.go(Place.Set(s.id, s.name)) }) { SetPicture(s, Modifier.fillMaxWidth()); Text(s.name, Modifier.padding(top = 7.dp), water.text, style = Type.action, maxLines = 2, overflow = TextOverflow.Ellipsis); Text("Playlist", color = water.soft, style = Type.small) } }
            }
        }
    }
}

@Composable
fun LoadBeside(b: Beside, of: List<Clip>) = LaunchedEffect(b, of.isEmpty()) { b.load(of) }

/** Swiping sideways over a page goes to the part beside this one. Rows that scroll sideways themselves come first. */
@Composable
fun Modifier.swiped(go: (Int) -> Unit): Modifier {
    val to by rememberUpdatedState(go)
    return pointerInput(Unit) { var sum = 0f; detectHorizontalDragGestures({ sum = 0f }, { if (abs(sum) > size.width * 0.2f) to(if (sum < 0) 1 else -1) }) { _, by -> sum += by } }
}

/** Moving a video of a list up or down by its handle. */
@Stable
class Arranging(val scroll: LazyListState) {
    var clips by mutableStateOf<List<Clip>>(emptyList())
    var id by mutableStateOf<String?>(null)
    var shift by mutableFloatStateOf(0f)

    fun drag(by: Float) { shift += by; settle() }
    /** Changes places with the one it has been pulled over. */
    fun settle() {
        val me = scroll.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id } ?: return
        val middle = me.offset + shift + me.size / 2
        val to = scroll.layoutInfo.visibleItemsInfo.firstOrNull { v -> v.key != id && middle >= v.offset && middle < v.offset + v.size && clips.any { it.id == v.key } } ?: return
        val (a, b) = clips.indexOfFirst { it.id == id } to clips.indexOfFirst { it.id == to.key }
        if (a < 0 || b < 0) return
        // the list would follow its first item: it has to stay where it is
        if (me.index == scroll.firstVisibleItemIndex || to.index == scroll.firstVisibleItemIndex) scroll.requestScrollToItem(scroll.firstVisibleItemIndex, scroll.firstVisibleItemScrollOffset)
        shift += me.offset - (if (b > a) to.offset + to.size - me.size else to.offset)
        clips = clips.toMutableList().apply { add(b, removeAt(a)) }
    }
}

@Composable
fun rememberArranging(clips: List<Clip>, scroll: LazyListState): Arranging {
    val a = remember(scroll) { Arranging(scroll) }
    if (a.id == null) a.clips = clips
    // held near an edge, the list moves on under it
    LaunchedEffect(a.id) {
        while (a.id != null) {
            val i = scroll.layoutInfo
            val me = i.visibleItemsInfo.firstOrNull { it.key == a.id }
            if (me != null) {
                val top = me.offset + a.shift
                val by = if (top < i.viewportStartOffset + 20) -14f else if (top + me.size > i.viewportEndOffset - i.afterContentPadding - 20) 14f else 0f
                if (by != 0f) { a.shift += scroll.scrollBy(by); a.settle() }
            }
            delay(16)
        }
    }
    return a
}

@Composable
fun LazyItemScope.ArrangeCard(c: Clip, a: Arranging, onMenu: (Clip) -> Unit, onDone: (List<Clip>) -> Unit, playing: Boolean = false, onClick: () -> Unit) {
    val held = a.id == c.id
    val done by rememberUpdatedState(onDone)
    val view = LocalView.current
    Row(
        (if (held || Store.fast) Modifier else Modifier.animateItem(null, null)).zIndex(if (held) 1f else 0f).graphicsLayer { if (a.id == c.id) { translationY = a.shift; scaleX = 1.02f; scaleY = 1.02f } }
            .then(if (held) Modifier.padding(horizontal = 4.dp).clip(RoundedCornerShape(16.dp)).background(water.panel) else if (playing) Modifier.background(water.accent.copy(alpha = 0.16f)) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(38.dp).height(84.dp).pointerInput(c.id) {
            detectDragGestures({ a.shift = 0f; a.id = c.id; view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }, { val l = a.clips; a.id = null; done(l) }, { a.id = null }) { e, by -> e.consume(); a.drag(by.y) }
        }.semantics { contentDescription = "Geser untuk mengubah urutan" }, Alignment.Center) { Sym(Icons.Rounded.DragHandle, null, 24.dp, if (held) water.accent else water.soft) }
        Box(Modifier.weight(1f).layout { m, k -> val p = m.measure(k.copy(maxWidth = k.maxWidth + 12.dp.roundToPx(), minWidth = 0)); layout(k.maxWidth, p.height) { p.place(-12.dp.roundToPx(), 0) } }) { SmallCard(c, onMenu, if (playing) "Sedang diputar\n" + c.channel else null, onClick) }
    }
}
