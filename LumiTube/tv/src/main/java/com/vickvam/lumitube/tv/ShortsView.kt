package com.vickvam.lumitube.tv

import android.view.KeyEvent
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.NotInterested
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.vickvam.lumitube.Deck
import com.vickvam.lumitube.Now
import com.vickvam.lumitube.ReelSide
import com.vickvam.lumitube.Reels
import com.vickvam.lumitube.Store
import com.vickvam.lumitube.countWords
import com.vickvam.lumitube.ui.Avatar
import com.vickvam.lumitube.ui.Late
import com.vickvam.lumitube.ui.Sym
import com.vickvam.lumitube.ui.Thumb
import com.vickvam.lumitube.ui.Type
import com.vickvam.lumitube.ui.Wait
import com.vickvam.lumitube.ui.shaped
import com.vickvam.lumitube.yt.Channel
import com.vickvam.lumitube.yt.Comment
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Shorts over the whole screen: up and down go from one to the next. */
@Composable
fun ShortsView(deck: Deck, go: Go, warm: Reels? = null, stream: Boolean = false, close: () -> Unit) {
    val ctx = LocalContext.current
    val reels = remember { warm ?: Reels(ctx.applicationContext) }
    var at by remember(deck) { mutableIntStateOf(deck.at.coerceIn(0, (deck.clips.size - 1).coerceAtLeast(0))) }
    var panel by remember { mutableStateOf<String?>(null) }
    val root = remember { FocusRequester() }
    val before = remember { Focus.holder }
    val clips = deck.clips
    val c = clips.getOrNull(at)
    BackHandler { close() }
    DisposableEffect(Unit) { onDispose { reels.release(); Store.scope.launch { delay(60); if (Focus.wanted == null && runCatching { before?.requestFocus() }.isFailure) Focus.wanted = FIRST } } }
    LaunchedEffect(Unit) { Now.exo.pause(); if (clips.isEmpty()) deck.further() }
    LaunchedEffect(at, c?.id) { deck.at = at; if (stream) deck.keep(at + 1); if (c != null) { reels.settle(clips, at, true); ReelSide.of(c.id).load(); Store.watched(c.copy(short = true), 0.0) }; if (at >= clips.size - 4) deck.further() }
    LaunchedEffect(panel) { if (panel == null) { delay(50); runCatching { root.requestFocus() } } }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { if (reels.halted) { reels.halted = false; reels.slot(at).exo.playWhenReady = true }; onPauseOrDispose { reels.halted = reels.slot(at).exo.playWhenReady; reels.pause() } }
    val side = c?.let { ReelSide.of(it.id) }
    val page = side?.page
    val full = c?.copy(title = c.title.ifEmpty { page?.title.orEmpty() }, channel = c.channel.ifEmpty { page?.channel.orEmpty() }, channelId = c.channelId.ifEmpty { page?.channelId.orEmpty() }, avatar = side?.avatar ?: c.avatar, short = true)
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF07225A), Color(0xFF020A1E)))).onPreviewKeyEvent { k ->
        val e = k.nativeKeyEvent; val down = e.action == KeyEvent.ACTION_DOWN
        if (panel != null) return@onPreviewKeyEvent false
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_CHANNEL_DOWN -> { if (down && at < clips.lastIndex) at++; true }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_CHANNEL_UP -> { if (down && at > 0) at--; true }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MENU -> { if (down && e.repeatCount == 0 && c != null) panel = "main"; true }
            KeyEvent.KEYCODE_DPAD_LEFT -> true
            else -> if (isOk(e.keyCode) || e.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) { if (down && e.repeatCount == 0) { val s = reels.slot(at); if (s.why != null) reels.retry(at) else s.exo.playWhenReady = !s.exo.playWhenReady }; true } else false
        }
    }.focusRequester(root).focusable()) {
        if (c == null) Box(Modifier.fillMaxSize(), Alignment.Center) { if (deck.problem != null) Text(deck.problem.orEmpty(), color = Color.White, style = Type.title) else Wait() }
        else {
            val slot = reels.slot(at)
            val theirs = slot.official?.takeIf { slot.id == c.id }
            Box(Modifier.align(Alignment.Center).fillMaxHeight().padding(vertical = 14.dp).aspectRatio(9f / 16, true).clip(RoundedCornerShape(22.dp)).background(Color.Black), Alignment.Center) {
                if (theirs != null) { if (slot.why == null) com.vickvam.lumitube.ui.OfficialView(theirs, Modifier.fillMaxSize(), focus = false) }
                else key(slot) { Box(Modifier.shaped { slot.ratio }) { AndroidView({ TextureView(it).also(slot.exo::setVideoTextureView) }, Modifier.fillMaxSize(), onRelease = { slot.exo.clearVideoTextureView(it) }) } }
                if (theirs == null && (!slot.begun || slot.id != c.id)) Thumb(c.id, Modifier.fillMaxSize(), true)
                if (slot.why != null) Text(slot.why.orEmpty() + "\nTekan OK untuk mencoba lagi", Modifier.padding(20.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xD9020C24)).padding(14.dp), Color.White, style = Type.action, textAlign = TextAlign.Center)
                else if (theirs != null) {}
                else if (!slot.playing && slot.exo.playWhenReady) Late(900) { CircularProgressIndicator(Modifier.size(44.dp), Color(0xFF6BD6FF), 3.dp) }
                else if (!slot.playing && slot.begun) Box(Modifier.size(70.dp).clip(CircleShape).background(Color(0x80020C24)), Alignment.Center) { Sym(Icons.Rounded.PlayArrow, "Dijeda", 42.dp, Color.White) }
            }
            Column(Modifier.align(Alignment.BottomStart).padding(start = 40.dp, bottom = 34.dp).width(270.dp), Arrangement.spacedBy(10.dp)) {
                Row(Modifier, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Avatar(full?.avatar, 42.dp, full?.channel.orEmpty()); Text(full?.channel.orEmpty(), color = Color.White, style = Type.head, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                Text(full?.title.orEmpty(), color = Color.White, style = Type.body, maxLines = 5, overflow = TextOverflow.Ellipsis)
                val views = page?.views ?: c.views
                Text(listOf(if (views.isNullOrEmpty()) "" else countWords(views) + " ditonton", page?.likes?.takeIf { it.isNotEmpty() }?.let { countWords(it) + " suka" }.orEmpty()).filter { it.isNotEmpty() }.joinToString("  ·  "), color = Color(0xFFA6C1E4), style = Type.small)
            }
            Column(Modifier.align(Alignment.BottomEnd).padding(end = 40.dp, bottom = 34.dp), Arrangement.spacedBy(8.dp), Alignment.End) { (listOf("Atas / bawah  ·  Short lain", "OK  ·  Jeda atau putar", "Kanan  ·  Suka, simpan, komentar") + if (theirs != null) listOf("Lewat pemutar resmi YouTube") else emptyList()).forEach { Text(it, color = Color(0xFF7C97BC), style = Type.small) } }
        }
        if (full != null) when (panel) {
            "main" -> SidePanel(full.title.ifEmpty { "Short" }, { panel = null }, full.channel, dim = false) {
                item { Row1(Icons.Rounded.ThumbUp, if (Store.isLiked(full.id)) "Batal suka" else "Suka", on = Store.isLiked(full.id), first = true, key = "like") { Store.toggleLike(full) } }
                item { Row1(Icons.AutoMirrored.Rounded.PlaylistAdd, "Simpan ke playlist") { panel = "save" } }
                if (page?.comments != null) item { Row1(Icons.AutoMirrored.Rounded.Comment, "Komentar") { panel = "comments" } }
                if (full.channelId.isNotEmpty()) {
                    item { Row1(Icons.Rounded.AccountCircle, "Buka channel", full.channel) { close(); go.to(Page.Of(full.channelId)) } }
                    item { val on = Store.follows(full.channelId); Row1(Icons.Rounded.Subscriptions, if (on) "Berhenti mengikuti" else "Ikuti channel", on = on, key = "follow") { Store.toggleFollow(Channel(full.channelId, full.channel, full.avatar)) } }
                }
                item { Row1(Icons.Rounded.NotInterested, "Tidak tertarik") { Store.hide(full.id); panel = null; if (at < clips.lastIndex) at++ } }
            }
            "save" -> SavePanel(full) { panel = null }
            "comments" -> CommentsPanel(page?.comments.orEmpty(), full.id) { panel = null }
        }
    }
}
