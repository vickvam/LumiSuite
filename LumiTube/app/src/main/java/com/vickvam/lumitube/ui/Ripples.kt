package com.vickvam.lumitube.ui

import android.view.HapticFeedbackConstants
import android.view.TextureView
import androidx.annotation.OptIn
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
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import coil3.compose.AsyncImage
import com.vickvam.lumitube.Now
import com.vickvam.lumitube.Sources
import com.vickvam.lumitube.Store
import com.vickvam.lumitube.countWords
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.Found
import com.vickvam.lumitube.yt.Videos
import com.vickvam.lumitube.yt.YouTube
import com.vickvam.lumitube.yt.whyNot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val WORDS = listOf("#shorts viral indonesia", "#shorts lucu", "#shorts musik", "#shorts fakta unik", "#shorts masak", "#shorts teknologi", "#shorts olahraga", "#shorts alam")
private val feed by lazy {
    var turn = (System.currentTimeMillis() / 1000 % WORDS.size).toInt()
    Pager { _, there ->
        // another word each time: together they make a mixed stream
        val seen = Store.lib.history.take(200).map { it.id }.toSet()
        var all = emptyList<Clip>()
        var tries = 0
        while (all.size < 5 && tries++ < 3) all = all + Videos.shorts(WORDS[turn++ % WORDS.size]).clips.filter { c -> c.id !in seen && there.none { it.id == c.id } }
        Found(all.shuffled(), "next")
    }
}

/** "Riak": short videos, one above the other. */
@OptIn(UnstableApi::class)
@Composable
fun Ripples(active: Boolean, nav: Nav) {
    val ctx = LocalContext.current
    val exo = remember { Sources.player(ctx) }
    var ready by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var ratio by remember { mutableFloatStateOf(9f / 16) }
    var why by remember { mutableStateOf<String?>(null) }
    var fast by remember { mutableStateOf(false) }
    val pager = rememberPagerState { feed.clips.size }
    val now = feed.clips.getOrNull(pager.settledPage)
    DisposableEffect(Unit) {
        val l = object : Player.Listener {
            override fun onRenderedFirstFrame() { ready = true }
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onVideoSizeChanged(v: VideoSize) { if (v.height > 0) ratio = v.width.toFloat() / v.height }
            override fun onPlayerError(e: PlaybackException) { why = "Video ini tidak bisa diputar"; now?.let { YouTube.forget(it.id) } }
        }
        exo.addListener(l)
        exo.repeatMode = Player.REPEAT_MODE_ONE
        onDispose { exo.release() }
    }
    LaunchedEffect(Unit) { feed.first() }
    LaunchedEffect(pager.settledPage, feed.clips.size) { if (pager.settledPage >= feed.clips.size - 4) feed.further() }
    LaunchedEffect(now?.id) {
        ready = false; why = null; exo.stop()
        val c = now ?: return@LaunchedEffect
        runCatching { withContext(Dispatchers.IO) { YouTube.video(c.id) } }.onSuccess { a ->
            exo.setMediaSource(Sources.online(a, minOf(Store.quality, 720), MediaItem.Builder().setMediaId(c.id).build()))
            exo.prepare()
            exo.playWhenReady = active
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; why = whyNot(it) }
        // the next one starts at once then; not on slow phones
        if (!Store.fast) feed.clips.getOrNull(pager.settledPage + 1)?.let { n -> withContext(Dispatchers.IO) { runCatching { YouTube.video(n.id) } } }
        delay(4000)
        Store.watched(c, 0.0)
    }
    LaunchedEffect(active) { if (active) { Now.exo.pause(); if (now != null) exo.play() } else exo.pause() }

    Box(Modifier.fillMaxSize().background(Color(0xFF020A1E))) {
        if (feed.clips.isEmpty()) Box(Modifier.fillMaxSize(), Alignment.Center) { if (feed.problem != null) LumiTheme(true) { Empty("Riak belum muncul", feed.problem.orEmpty(), "Coba lagi") { feed.refresh() } } else CircularProgressIndicator(color = Color(0xFF6BD6FF)) }
        VerticalPager(pager, Modifier.fillMaxSize(), key = { feed.clips.getOrNull(it)?.id ?: it }) { i ->
            val c = feed.clips.getOrNull(i) ?: return@VerticalPager
            val here = i == pager.settledPage
            val view = LocalView.current
            Box(Modifier.fillMaxSize().pointerInput(c.id) {
                detectTapGestures(onTap = { if (exo.playWhenReady) exo.pause() else exo.play() }, onDoubleTap = { if (!Store.isLiked(c.id)) Store.toggleLike(c); view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) },
                    onLongPress = { fast = true; exo.setPlaybackSpeed(2f); view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }, onPress = { tryAwaitRelease(); if (fast) { fast = false; exo.setPlaybackSpeed(1f) } })
            }, Alignment.Center) {
                if (here) AndroidView({ TextureView(it).also(exo::setVideoTextureView) }, if (ratio < 0.8f) Modifier.fillMaxSize().padding(bottom = 60.dp) else Modifier.fillMaxWidth().aspectRatio(ratio), onRelease = { exo.clearVideoTextureView(it) })
                if (!here || !ready) AsyncImage("https://i.ytimg.com/vi/${c.id}/${if (Store.fast) "mqdefault" else "oardefault"}.jpg", null, Modifier.fillMaxSize().padding(bottom = 60.dp), contentScale = ContentScale.Crop, alpha = 0.7f)
                if (here && why != null) Text(why.orEmpty(), Modifier.clip(CircleShape).background(Color(0xB3041A45)).padding(horizontal = 16.dp, vertical = 9.dp), Color.White, style = Type.action)
                else if (here && !ready) CircularProgressIndicator(color = Color(0xFF6BD6FF))
                else if (here && !playing) Box(Modifier.clip(CircleShape).background(Color(0x66041A45)).padding(16.dp)) { Sym(Icons.Rounded.PlayArrow, null, 44.dp, Color.White) }
                Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3020A1E)))).navigationBarsPadding().padding(start = 16.dp, end = 8.dp, top = 60.dp, bottom = 78.dp), verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        if (c.channel.isNotEmpty()) Text(c.channel, Modifier.clickable(enabled = c.channelId.isNotEmpty()) { nav.go(Place.Of(c.channelId)) }, Color.White, style = Type.head)
                        Text(c.title, color = Color.White, style = Type.body, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (c.views.isNotEmpty()) Text(countWords(c.views) + " ditonton", color = Color(0xFFB9D9F5), style = Type.small)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Side(Icons.Rounded.Favorite, "Suka", if (Store.isLiked(c.id)) Color(0xFF52CDFF) else Color.White) { Store.toggleLike(c) }
                        Side(Icons.Rounded.WatchLater, "Simpan", if (Store.isLater(c.id)) Color(0xFF52CDFF) else Color.White) { Store.toggleLater(c) }
                        Side(Icons.Rounded.Download, "Unduh", Color.White) { nav.download(c) }
                        Side(Icons.Rounded.Share, "Bagikan", Color.White) { share(ctx, c) }
                    }
                }
            }
        }
        Row(Modifier.statusBarsPadding().height(56.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) { Text("Riak", color = Color.White, style = Type.big) }
        if (fast) Text("2×", Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 14.dp).clip(CircleShape).background(Color(0xB3041A45)).padding(horizontal = 14.dp, vertical = 6.dp), Color.White, style = Type.action)
    }
}

@Composable
private fun Side(icon: ImageVector, say: String, tint: Color, onClick: () -> Unit) = Column(Modifier.clip(CircleShape).clickable(onClick = onClick).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) { Sym(icon, say, 28.dp, tint); Text(say, color = Color.White, style = Type.tiny) }
