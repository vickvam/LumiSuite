package com.vickvam.lumitube.tv

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vickvam.lumitube.Ahead
import com.vickvam.lumitube.OnAir
import com.vickvam.lumitube.Previews
import com.vickvam.lumitube.Ready
import com.vickvam.lumitube.Store
import com.vickvam.lumitube.about
import com.vickvam.lumitube.countWords
import com.vickvam.lumitube.ui.ChannelFace
import com.vickvam.lumitube.ui.PreviewOf
import com.vickvam.lumitube.ui.SetPicture
import com.vickvam.lumitube.ui.Still
import com.vickvam.lumitube.ui.Thumb
import com.vickvam.lumitube.ui.Type
import com.vickvam.lumitube.ui.water
import com.vickvam.lumitube.yt.Channel
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.ClipSet
import kotlinx.coroutines.delay

/** What the pages can do with what stands on them. */
class Go(val to: (Page) -> Unit, val back: () -> Unit, val menu: (Clip, String?) -> Unit, val shorts: (List<Clip>, Int) -> Unit, val play: (Clip, List<Clip>) -> Unit)

sealed interface Page {
    data class Of(val channel: String) : Page
    data class Set(val id: String, val name: String) : Page
    data class Mine(val kind: String) : Page
    data class Search(val words: String) : Page
    data object SignIn : Page
    data object Party : Page
}

val EDGE = 30.dp

/** Rests on a card: its address is looked up, and its preview starts. */
@Composable
private fun Resting(c: Clip, on: Boolean) = LaunchedEffect(on, c.id) {
    if (!on) { if (Previews.id == c.id) Previews.stop(); return@LaunchedEffect }
    delay(400); if (c.isShort) Ahead.look(listOf(c.id)) else Ready.look(c)
    delay(700); Previews.show(c)
    delay(700); OnAir.look(listOf(c))
}

@Composable
fun Card(c: Clip, go: Go, modifier: Modifier = Modifier, key: String = c.id, list: String? = null, first: Boolean = false, sub: String? = null, then: () -> List<Clip> = { emptyList() }) {
    var on by remember { mutableStateOf(false) }
    Resting(c, on)
    Column(modifier) {
        Spot(key, { go.play(c, then()) }, onLong = { go.menu(c, list) }, first = first, shape = RoundedCornerShape(16.dp), say = c.title, onFocus = { on = it }) { Still(c, Modifier.fillMaxWidth(), 16.dp, true) }
        Text(c.title, Modifier.padding(top = 10.dp, start = 2.dp), if (on) Color.White.takeIf { water.dark } ?: water.text else water.text, style = Type.action, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(sub ?: about(c), Modifier.padding(top = 2.dp, start = 2.dp), water.soft, style = Type.tiny, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun ShortTile(c: Clip, modifier: Modifier, key: String, first: Boolean = false, onLong: () -> Unit, onClick: () -> Unit) {
    var on by remember { mutableStateOf(false) }
    Resting(c, on)
    Spot(key, onClick, modifier, onLong, first, RoundedCornerShape(16.dp), say = c.title.ifEmpty { "Short" }, onFocus = { on = it }) {
        Box(Modifier.fillMaxWidth().aspectRatio(9f / 15).background(water.glass)) {
            Thumb(c.id, Modifier.fillMaxSize(), true)
            PreviewOf(c.id)
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xD902102E)))).padding(start = 10.dp, end = 10.dp, top = 30.dp, bottom = 9.dp)) {
                if (c.title.isNotEmpty()) Text(c.title, color = Color.White, style = Type.small, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (c.views.isNotEmpty()) Text(countWords(c.views) + " ditonton", color = Color(0xFFD3E8FA), style = Type.tiny, maxLines = 1)
            }
        }
    }
}

@Composable
fun Head(text: String, modifier: Modifier = Modifier) = Text(text, modifier.padding(start = EDGE, bottom = 10.dp, top = 6.dp), water.text, style = Type.title)

@Composable
fun ShortsLane(all: List<Clip>, go: Go, name: String, title: String = "Shorts") = Column(Modifier.padding(bottom = 18.dp)) {
    if (title.isNotEmpty()) Head(title)
    Lane { LazyRow(contentPadding = PaddingValues(horizontal = EDGE, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        itemsIndexed(all, key = { _, c -> c.id }) { i, c -> ShortTile(c, Modifier.width(124.dp), "$name:${c.id}", onLong = { go.menu(c, null) }) { go.shorts(all, i) } }
    } }
}

@Composable
fun ClipsLane(title: String, all: List<Clip>, go: Go, name: String, list: String? = null, plain: Boolean = false, more: (@Composable () -> Unit)? = null) = Column(Modifier.padding(bottom = 18.dp)) {
    if (title.isNotEmpty()) Head(title)
    Lane { LazyRow(contentPadding = PaddingValues(horizontal = EDGE, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        itemsIndexed(all, key = { _, c -> c.id }) { i, c -> Card(c, go, Modifier.width(196.dp), "$name:${c.id}", list, sub = if (plain) about(c, false) else null) { all.drop(i + 1).take(40) } }
        if (more != null) item("more") { Box(Modifier.height(110.dp), Alignment.Center) { more() } }
    } }
}

/** Videos four beside each other, all the way down. */
fun LazyListScope.wall(all: List<Clip>, go: Go, name: String = "", list: String? = null, first: Boolean = false, plain: Boolean = false, queue: Boolean = false, between: (@Composable (Int) -> Unit)? = null) {
    all.chunked(4).forEachIndexed { r, four ->
        item("$name:w${four[0].id}", "wall") {
            Row(Modifier.padding(start = EDGE, end = EDGE, top = 8.dp, bottom = 16.dp), Arrangement.spacedBy(16.dp)) {
                four.forEachIndexed { i, c -> Card(c, go, Modifier.weight(1f), "$name:${c.id}", list, first && r == 0 && i == 0, if (plain) about(c, false) else null) { if (queue) all.drop(r * 4 + i + 1).take(60) else emptyList() } }
                repeat(4 - four.size) { Box(Modifier.weight(1f)) }
            }
        }
        if (between != null) item("$name:b$r") { between(r) }
    }
}

fun LazyListScope.shortsWall(all: List<Clip>, go: Go, name: String, first: Boolean = false) = all.chunked(6).forEachIndexed { r, six ->
    item("$name:s${six[0].id}", "shorts") {
        Row(Modifier.padding(start = EDGE, end = EDGE, top = 8.dp, bottom = 8.dp), Arrangement.spacedBy(14.dp)) {
            six.forEachIndexed { i, c -> ShortTile(c, Modifier.weight(1f), "$name:${c.id}", first && r == 0 && i == 0, { go.menu(c, null) }) { go.shorts(all, r * 6 + i) } }
            repeat(6 - six.size) { Box(Modifier.weight(1f)) }
        }
    }
}

@Composable
fun Face(ch: Channel, go: Go, name: String, first: Boolean = false) = Column(Modifier.width(92.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Spot("$name:${ch.id}", { go.to(Page.Of(ch.id)) }, first = first, shape = CircleShape, say = ch.name, zoom = 1.1f) { ChannelFace(ch.avatar, 70.dp, ch.name, ch.id) }
    Text(ch.name, Modifier.padding(top = 9.dp), water.soft, style = Type.tiny, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
}

@Composable
fun SetTile(s: ClipSet, go: Go, name: String, modifier: Modifier = Modifier.width(196.dp), first: Boolean = false) = Column(modifier) {
    Spot("$name:${s.id}", { go.to(Page.Set(s.id, s.name)) }, first = first, shape = RoundedCornerShape(16.dp), say = s.name) { SetPicture(s, Modifier.fillMaxWidth()) }
    Text(s.name, Modifier.padding(top = 10.dp), water.text, style = Type.action, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
fun SetsLane(title: String, all: List<ClipSet>, go: Go, name: String) = Column(Modifier.padding(bottom = 18.dp)) {
    if (title.isNotEmpty()) Head(title)
    Lane { LazyRow(contentPadding = PaddingValues(horizontal = EDGE, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) { itemsIndexed(all, key = { _, s -> s.id }) { _, s -> SetTile(s, go, name) } } }
}

/** The shapes of cards, while a page loads. */
@Composable
fun Shapes() = Column(Modifier.padding(horizontal = EDGE)) { repeat(2) { Row(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(16.dp)) { repeat(4) { Column(Modifier.weight(1f)) {
    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9).clip(RoundedCornerShape(16.dp)).background(water.glass))
    listOf(0.9f, 0.5f).forEach { Box(Modifier.padding(top = 9.dp).fillMaxWidth(it).height(11.dp).clip(RoundedCornerShape(6.dp)).background(water.glass)) }
} } } } }

/** Nothing here, or it didn't load. */
@Composable
fun Nothing(title: String, text: String, action: String? = null, first: Boolean = true, onClick: () -> Unit = {}) = Column(Modifier.fillMaxWidth().padding(horizontal = 120.dp, vertical = 70.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
    com.vickvam.lumitube.ui.Logo(64.dp)
    Text(title, Modifier.padding(top = 6.dp), water.text, style = Type.title, textAlign = TextAlign.Center)
    Text(text, color = water.soft, style = Type.body, textAlign = TextAlign.Center)
    if (action != null) Button(action, strong = true, first = first, modifier = Modifier.padding(top = 10.dp), onClick = onClick)
}
