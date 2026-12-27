package com.vickvam.lumitube.ui

import android.view.HapticFeedbackConstants
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Feedback
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotInterested
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.vickvam.lumitube.Deck
import com.vickvam.lumitube.Now
import com.vickvam.lumitube.ReelSide
import com.vickvam.lumitube.Reels
import com.vickvam.lumitube.Store
import com.vickvam.lumitube.Updater
import com.vickvam.lumitube.countWords
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.cuesAt
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Shorts, one above the other. `bar`: how much the tabs cover below. */
@Composable
fun Ripples(deck: Deck, active: Boolean, nav: Nav, bar: Boolean, back: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val reels = remember { Reels(ctx) }
    val pager = rememberPagerState(deck.first) { deck.clips.size }
    val scope = rememberCoroutineScope()
    var fast by remember { mutableStateOf(false) }
    var clear by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<String?>(null) }
    val index = pager.currentPage
    val base = deck.clips.getOrNull(index)
    val side = remember(base?.id) { base?.let { ReelSide(it.id) } }
    /** What the list says of it, with what the player knows. */
    fun full(c: Clip): Clip {
        val k = reels.known[c.id]?.about
        val p = side?.takeIf { it.id == c.id }?.page
        return c.copy(title = c.title.ifEmpty { k?.title.orEmpty() }.ifEmpty { p?.title.orEmpty() }, channel = c.channel.ifEmpty { k?.channel.orEmpty() }.ifEmpty { p?.channel.orEmpty() }, channelId = c.channelId.ifEmpty { k?.channelId.orEmpty() }.ifEmpty { p?.channelId.orEmpty() },
            views = c.views.ifEmpty { k?.views.orEmpty() }.ifEmpty { p?.views.orEmpty() }, length = k?.length ?: c.length, avatar = c.avatar ?: p?.avatar, short = true)
    }
    DisposableEffect(Unit) { onDispose { reels.release() } }
    LaunchedEffect(index, deck.clips.size) { if (index >= deck.clips.size - 5) deck.further() }
    LaunchedEffect(base?.id, active) {
        if (base == null) return@LaunchedEffect
        if (active) Now.exo.pause()
        reels.settle(deck.clips, index, active)
        if (!active) return@LaunchedEffect
        delay(500); side?.load()
        delay(2500); Store.watched(full(base), 0.0)
    }
    val low = if (bar) 62.dp else 0.dp

    Box(Modifier.fillMaxSize().background(Color(0xFF020A1E))) {
        if (deck.clips.isEmpty()) Box(Modifier.fillMaxSize(), Alignment.Center) { if (deck.problem != null) LumiTheme(true) { Empty("Shorts belum muncul", deck.problem.orEmpty(), "Coba lagi") { deck.further() } } else CircularProgressIndicator(color = Color(0xFF6BD6FF)) }
        VerticalPager(pager, Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = low), beyondViewportPageCount = 1, key = { deck.clips.getOrNull(it)?.id ?: it }) { i ->
            val raw = deck.clips.getOrNull(i) ?: return@VerticalPager
            val c = full(raw)
            val slot = reels.slot(i)
            val mine = slot.id == raw.id
            val view = LocalView.current
            val here = i == index
            val on by rememberUpdatedState(here)
            Box(Modifier.fillMaxSize().pointerInput(raw.id) {
                detectTapGestures(onTap = { if (on) { if (clear) clear = false else slot.exo.playWhenReady = !slot.exo.playWhenReady } }, onDoubleTap = { if (!Store.isLiked(raw.id)) Store.toggleLike(full(raw)); view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) },
                    onLongPress = { if (on) { fast = true; slot.exo.setPlaybackSpeed(2f); view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) } }, onPress = { tryAwaitRelease(); if (fast) { fast = false; slot.exo.setPlaybackSpeed(1f) } })
            }, Alignment.Center) {
                if (mine) AndroidView({ TextureView(it).also(slot.exo::setVideoTextureView) }, if (slot.ratio < 0.8f) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(slot.ratio), onRelease = { slot.exo.clearVideoTextureView(it) })
                if (!mine || !slot.begun) Thumb(raw.id, Modifier.fillMaxSize(), true)
                if (mine && slot.why != null) Text(slot.why.orEmpty(), Modifier.padding(30.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xCC041A45)).padding(horizontal = 16.dp, vertical = 10.dp), Color.White, style = Type.action, textAlign = TextAlign.Center)
                else if (here && mine && slot.begun && !slot.playing && !slot.exo.playWhenReady) Box(Modifier.clip(CircleShape).background(Color(0x66041A45)).padding(16.dp)) { Sym(Icons.Rounded.PlayArrow, null, 44.dp, Color.White) }
                if (here && mine) Spoken(side) { slot.exo.currentPosition / 1000.0 }
                if (!clear) Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xD9020A1E)))).padding(start = 16.dp, end = 6.dp, top = 80.dp, bottom = 16.dp), verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        if (c.channel.isNotEmpty()) Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.weight(1f, false).clip(CircleShape).clickable(enabled = c.channelId.isNotEmpty()) { nav.go(Place.Of(c.channelId)) }, verticalAlignment = Alignment.CenterVertically) { Avatar(c.avatar, 34.dp, c.channel); Text(c.channel, Modifier.padding(horizontal = 9.dp), Color.White, style = Type.head, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            if (c.channelId.isNotEmpty()) LumiTheme(true) { Pill(if (Store.follows(c.channelId)) "Diikuti" else "Ikuti", strong = !Store.follows(c.channelId)) { Store.toggleFollow(com.vickvam.lumitube.yt.Channel(c.channelId, c.channel, c.avatar)) } }
                        }
                        Text(c.title, color = Color.White, style = Type.body, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (c.views.isNotEmpty()) Text(countWords(c.views) + " ditonton", Modifier.padding(top = 2.dp), Color(0xFFB9D9F5), style = Type.small)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        val page = side?.takeIf { it.id == raw.id }?.page
                        Side(Icons.Rounded.Favorite, page?.likes?.takeIf { it.isNotEmpty() }?.let(::countWords) ?: "Suka", if (Store.isLiked(c.id)) Color(0xFF52CDFF) else Color.White) { Store.toggleLike(c) }
                        Side(Icons.AutoMirrored.Rounded.Comment, "Komentar", Color.White) { if (page?.comments != null) sheet = "comments" }
                        Side(Icons.Rounded.WatchLater, "Simpan", if (Store.isLater(c.id)) Color(0xFF52CDFF) else Color.White) { Store.toggleLater(c) }
                        Side(Icons.Rounded.Share, "Bagikan", Color.White) { share(ctx, c) }
                        Side(Icons.Rounded.MoreVert, "Lainnya", Color.White) { sheet = "menu" }
                    }
                }
                if (here && mine && !clear) Progress(Modifier.align(Alignment.BottomStart)) { slot.exo.duration.takeIf { it > 0 }?.let { slot.exo.currentPosition.toFloat() / it } ?: 0f }
            }
        }
        if (!clear) Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0x80020A1E), Color.Transparent))).statusBarsPadding().height(56.dp).padding(start = if (back == null) 16.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) { if (back != null) Tap(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", Color.White, onClick = back); Text("Shorts", color = Color.White, style = Type.big) }
        if (fast) Text("2×", Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 14.dp).clip(CircleShape).background(Color(0xB3041A45)).padding(horizontal = 14.dp, vertical = 6.dp), Color.White, style = Type.action)
    }
    if (base != null) ReelSheet(sheet, full(base), reels, side, nav, { sheet = it }, { clear = true }, { h -> reels.choose(h, deck.clips, index) }) {
        // hidden: on to the next one
        scope.launch { if (index + 1 < deck.clips.size) pager.animateScrollToPage(index + 1) }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.Spoken(side: ReelSide?, at: () -> Double) {
    if (side?.caption == null) return
    var text by remember { mutableStateOf("") }
    LaunchedEffect(side) { while (isActive) { text = cuesAt(side.cues, at()).joinToString("\n") { it.text }; delay(150) } }
    if (text.isNotEmpty()) Text(text, Modifier.align(Alignment.Center).padding(top = 260.dp, start = 24.dp, end = 80.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xB3000A20)).padding(horizontal = 10.dp, vertical = 5.dp), Color.White, style = Type.head, textAlign = TextAlign.Center)
}

@Composable
private fun Progress(modifier: Modifier, part: () -> Float) {
    var p by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { while (isActive) { p = part(); delay(if (Store.fast) 300 else 100) } }
    val w = water
    Box(modifier.fillMaxWidth().height(3.dp).drawBehind { drawRect(Color(0x40FFFFFF)); drawRect(w.flow, size = size.copy(width = size.width * p.coerceIn(0f, 1f))) })
}

/** Everything behind the three dots of a Short, and its comments. */
@Composable
private fun ReelSheet(which: String?, c: Clip, reels: Reels, side: ReelSide?, nav: Nav, go: (String?) -> Unit, clear: () -> Unit, choose: (Int) -> Unit, gone: () -> Unit) {
    val uri = LocalUriHandler.current
    val a = reels.known[c.id]
    val close = { go(null) }
    when (which) {
        "menu" -> Sheet(close) {
            Line(Icons.AutoMirrored.Rounded.Notes, "Deskripsi") { go("about") }
            Line(Icons.Rounded.OpenInFull, "Hapus layar", "Sembunyikan semua tulisan dan tombol. Ketuk layar untuk mengembalikannya") { clear(); close() }
            Line(Icons.Rounded.ClosedCaption, "Teks", if (a?.captions.isNullOrEmpty()) "Tidak tersedia" else side?.caption?.name ?: "Mati") { if (!a?.captions.isNullOrEmpty()) go("cc") }
            Line(Icons.Rounded.HighQuality, "Kualitas video", (if (reels.chosen == 0) "Otomatis" else "${reels.chosen}p")) { go("quality") }
            Line(Icons.Rounded.Download, "Unduh") { close(); nav.download(c) }
            Line(Icons.Rounded.NotInterested, "Tidak tertarik") { Store.hide(c.id); close(); gone() }
            Line(Icons.Rounded.RemoveCircleOutline, "Jangan rekomendasikan channel ini") { if (c.channelId.isNotEmpty()) Store.hide(c.channelId); close(); gone() }
            Line(Icons.Rounded.Flag, "Laporkan", "Membuka video ini di YouTube untuk dilaporkan") { close(); runCatching { uri.openUri("https://m.youtube.com/watch?v=${c.id}") } }
            Line(Icons.Rounded.Feedback, "Kirim masukan", "Tulis masukan untuk LumiTube di GitHub") { close(); runCatching { uri.openUri("https://github.com/${Updater.REPO}/issues/new") } }
        }
        "about" -> Sheet(close, "Deskripsi", true) { AboutVideo(c, side?.page, nav, a?.captions.orEmpty(), 0.0) {} }
        "comments" -> Sheet(close, "Komentar", true) { side?.page?.comments?.let { CommentList(it, c.id, nav) } }
        "cc" -> Sheet(close, "Teks") { LazyColumn { item { Line(null, "Mati", on = side?.caption == null) { side?.show(null); close() } }; items(a?.captions.orEmpty()) { t -> Line(null, t.name, on = side?.caption == t) { side?.show(t); close() } } } }
        "quality" -> Sheet(close, "Kualitas video") { Line(null, "Otomatis", on = reels.chosen == 0) { choose(0); close() }; a?.heights.orEmpty().forEach { h -> Line(null, "${h}p", on = reels.chosen == h) { choose(h); close() } } }
    }
}

@Composable
private fun Side(icon: ImageVector, say: String, tint: Color, onClick: () -> Unit) = Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) { Sym(icon, say, 27.dp, tint); Text(say, Modifier.padding(top = 2.dp), Color.White, style = Type.tiny, maxLines = 1) }
