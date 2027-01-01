package com.vickvam.lumitube

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.vickvam.lumitube.yt.Addresses
import com.vickvam.lumitube.yt.Caption
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.Cue
import com.vickvam.lumitube.yt.VideoPage
import com.vickvam.lumitube.yt.Videos
import com.vickvam.lumitube.yt.YouTube
import com.vickvam.lumitube.yt.loadSubtitles
import com.vickvam.lumitube.yt.whyNot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A pile of Shorts: some to start with, then YouTube's own stream of them. */
class Deck(start: List<Clip>, val first: Int = 0) {
    var clips by mutableStateOf(start); private set
    var problem by mutableStateOf<String?>(null); private set
    var busy by mutableStateOf(false); private set
    private var more: String? = null
    private var words = (System.currentTimeMillis() / 1000 % WORDS.size).toInt()

    /** Every Short that was in it, so a renewed pile holds others */
    private val seen = start.mapTo(LinkedHashSet()) { it.id }
    /** Counts the renewals: each starts at the top. */
    var turn by mutableStateOf(0); private set
    /** Where a television stopped in it */
    var at = first

    fun further() = ask(false)
    /** Another pile, once its first ones are here. */
    fun refresh() = ask(true)

    private fun ask(new: Boolean) {
        if (busy) return
        busy = true; problem = null
        Store.scope.launch {
            var got = 0
            var clear = new
            fun add(l: List<Clip>) {
                val fresh = l.filter { it.id !in seen && !Store.isHidden(it) }.distinctBy { it.id }
                if (fresh.isEmpty()) return
                seen += fresh.map { it.id }; while (seen.size > 1500) seen.remove(seen.first())
                got += fresh.size
                if (clear) { clear = false; clips = fresh; turn++ } else clips = clips + fresh
            }
            runCatching {
                // the first page of the stream holds one only: each is shown as soon as it's here
                for (i in 0..4) {
                    val f = withContext(Dispatchers.IO) { runCatching { Videos.reels(more, Sync.signedIn) }.getOrNull() } ?: break
                    more = f.more; add(f.clips)
                    if (got >= 4 || more == null) break
                }
                if (got == 0) add(withContext(Dispatchers.IO) { Videos.shorts(WORDS[words++ % WORDS.size]).clips.shuffled() })
            }.onFailure { if (it is CancellationException) throw it; problem = whyNot(it) }
            busy = false
        }
    }

    /** Those not reached yet stand there at once the next time. */
    fun keep(from: Int) = Store.keepList("shorts", clips.drop(from).take(12))

    private companion object { val WORDS = listOf("#shorts viral indonesia", "#shorts lucu", "#shorts musik", "#shorts fakta unik", "#shorts masak", "#shorts teknologi", "#shorts olahraga", "#shorts alam") }
}

/** Looks up where videos are before they're asked for, so a tap finds it known. */
object Ahead {
    private var job: Job? = null
    fun look(ids: List<String>) {
        job?.cancel()
        if (!Store.online) return
        job = Store.scope.launch { for (id in ids) if (YouTube.known(id) == null && Downloads.find(id)?.done != true) withContext(Dispatchers.IO) { runCatching { YouTube.peek(id) } } }
    }
}

/** Several players taking turns, as Flow does it: the Short on screen and its neighbours are ready at once, so a swipe
 *  only starts a player that already shows its first picture. */
@OptIn(UnstableApi::class)
class Reels(private val ctx: Context) {
    inner class Slot(val exo: ExoPlayer) {
        var id by mutableStateOf<String?>(null)
        var drawn by mutableStateOf(false)
        var playing by mutableStateOf(false)
        /** Is to play, though it may still be loading */
        var going by mutableStateOf(false)
        /** Has been seen moving. What a player drew off the screen may not be there yet once it slides in, so till then its still is shown */
        var begun by mutableStateOf(false)
        var ratio by mutableStateOf(9f / 16)
        var why by mutableStateOf<String?>(null)
        var height by mutableStateOf(0)
        var job: Job? = null
        var tries = 0
        /** In YouTube's own player, where the one here isn't let */
        var official by mutableStateOf<OfficialPlayer?>(null)
        /** After a stall in a smaller size */
        var small = false
        init {
            exo.addListener(object : Player.Listener {
                override fun onRenderedFirstFrame() { drawn = true; if (playing) begun = true }
                override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying; if (isPlaying && drawn) begun = true }
                override fun onVideoSizeChanged(v: VideoSize) { if (v.height > 0) ratio = v.width.toFloat() / v.height }
                override fun onPlayWhenReadyChanged(on: Boolean, reason: Int) { going = on; official?.hold(on) }
                override fun onPlayerError(e: PlaybackException) {
                    val c = id ?: return
                    if (official != null) return
                    if (e.code == 403) YouTube.refused(c)
                    if (tries++ < (if (e.code == 403) 1 else 3)) again()
                    else if (Store.online && Downloads.find(c)?.done != true && !Official.cut(e)) { if (e.code == 403) Official.refused(); give() }
                    else why = if (Store.online) "Video ini tidak bisa diputar" else "Tidak ada koneksi internet"
                    known.remove(c)
                }
            })
        }
    }

    /** Over to YouTube's own player, from the same place. */
    private fun Slot.give() {
        val c = id ?: return
        why = null; drawn = false; begun = false; playing = false
        official = OfficialPlayer(c, exo.currentPosition / 1000.0, true) { o ->
            if (official !== o) return@OfficialPlayer
            playing = o.playing; why = o.problem
            if (exo.playWhenReady != o.going) exo.playWhenReady = o.going
            if (o.ended) o.seek(0.0)
        }.also { it.hold(exo.playWhenReady) }
        exo.stop(); exo.clearMediaItems()
    }

    /** Loads what this slot holds anew from where it stands, with a new address: the old one may be what's wrong. */
    private fun Slot.again() {
        val c = id ?: return
        val on = exo.playWhenReady
        val from = exo.currentPosition
        YouTube.forget(c); known.remove(c)
        small = tries > 1
        id = null
        load(this, c, on, from)
    }

    private val slots = List(if (Store.fast && !BuildConfig.TV) 2 else 3) { Slot(Sources.small(ctx, true)) }
    /** What's known of each: title, channel, and where it is. */
    val known = mutableStateMapOf<String, Addresses>()
    var chosen by mutableStateOf(0); private set
    private var ahead: Job? = null

    fun slot(index: Int) = slots[index % slots.size]
    private fun quality() = if (chosen > 0) chosen else minOf(Store.quality, 720)

    private suspend fun lookUp(id: String): Addresses = known[id]?.takeIf { it.fresh } ?: withContext(Dispatchers.IO) { YouTube.video(id) }.also { known[id] = it }

    private fun load(s: Slot, id: String, play: Boolean, from: Long = 0) {
        if (s.id == id) { s.exo.playWhenReady = play; return }
        s.job?.cancel()
        s.id = id; s.drawn = false; s.begun = false; s.why = null; s.official = null
        s.exo.stop(); s.exo.clearMediaItems()
        s.exo.playWhenReady = play
        if (Official.near && Store.online && Downloads.find(id)?.done != true) { s.give(); return }
        s.job = Store.scope.launch {
            try {
                val item = MediaItem.Builder().setMediaId(id).build()
                val d = Downloads.find(id)?.takeIf { it.done && it.height > 0 }
                if (d != null) { s.height = d.height; s.exo.setMediaSource(Sources.offline(ctx, d.video(), d.sound(), item)); s.exo.prepare(); runCatching { lookUp(id) }; return@launch }
                val a = lookUp(id)
                val h = if (s.small) minOf(quality(), 360) else quality()
                s.height = if (a.hls != null) 0 else a.pick(h, Store.fast).height
                s.exo.setMediaSource(Sources.online(a, h, item), from)
                s.exo.prepare()
            } catch (e: CancellationException) { throw e } catch (e: Throwable) {
                if (Official.refusal(e)) Official.refused()
                if (s.id == id && Store.online && !Official.cut(e)) s.give() else s.why = whyNot(e)
            }
        }
    }

    /** `index` is on screen now. */
    fun settle(clips: List<Clip>, index: Int, play: Boolean) {
        val c = clips.getOrNull(index) ?: return
        slots.forEach { if (it !== slot(index)) it.exo.playWhenReady = false }
        slot(index).let { if (it.id != c.id) it.small = false; it.tries = 0; load(it, c.id, play) }
        watch(index, c.id)
        clips.getOrNull(index + 1)?.let { load(slot(index + 1), it.id, false) }
        if (slots.size > 2) clips.getOrNull(index - 1)?.let { load(slot(index - 1), it.id, false) }
        // the addresses of a few more, so none is waited for even when you swipe fast
        ahead?.cancel()
        ahead = Store.scope.launch { for (n in clips.drop(index + 2).take(if (Store.fast && !BuildConfig.TV) 1 else 4)) if (known[n.id]?.fresh != true) withContext(Dispatchers.IO) { YouTube.peek(n.id) }?.let { known[n.id] = it } }
    }

    private var guard: Job? = null
    /** It played when the app left the screen. */
    var halted = false
    /** One that doesn't get on for some seconds is started over by itself. */
    private fun watch(index: Int, id: String) {
        guard?.cancel()
        guard = Store.scope.launch {
            var last = -1L
            var idle = 0
            while (true) {
                kotlinx.coroutines.delay(1000)
                val s = slot(index)
                if (s.id != id || s.official != null || !s.exo.playWhenReady || s.playing || s.why != null || s.job?.isActive == true || s.exo.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) { idle = 0; continue }
                val now = s.exo.bufferedPosition
                if (now == last) idle++ else idle = 0
                last = now
                if (idle >= 4) { idle = 0; if (s.tries++ < 3) s.again() else if (Store.online) s.give() else s.why = "Tidak ada koneksi internet. Ketuk untuk mencoba lagi" }
            }
        }
    }
    fun retry(index: Int) { val s = slot(index); Official.trust(); s.tries = 0; s.why = null; s.exo.playWhenReady = true; s.again() }

    fun choose(height: Int, clips: List<Clip>, index: Int) { chosen = height; val s = slot(index); s.id = null; load(s, clips[index].id, true) }
    fun pause() = slots.forEach { it.exo.playWhenReady = false }
    fun release() { ahead?.cancel(); guard?.cancel(); slots.forEach { it.job?.cancel(); it.exo.release() } }
}

/** The one small player of the lists: the video you stopped at plays there without sound. */
@OptIn(UnstableApi::class)
object Previews {
    private var exo: ExoPlayer? = null
    /** The app is in front, and nothing lies over the lists. Else nothing may start here, however late it was asked for. */
    var front by mutableStateOf(false); private set
    private var resumed = false
    private var covered = false
    fun resumed(on: Boolean) { resumed = on; weigh() }
    fun covered(on: Boolean) { covered = on; weigh() }
    private fun weigh() { front = resumed && !covered; if (!front) { release(); sound = false } }

    var id by mutableStateOf<String?>(null); private set
    var drawn by mutableStateOf(false); private set
    var ratio by mutableStateOf(16f / 9); private set
    var sound by mutableStateOf(false); private set
    private var job: Job? = null
    val player get() = exo
    private var view: java.lang.ref.WeakReference<android.view.TextureView>? = null
    fun show(on: android.view.TextureView) { view = java.lang.ref.WeakReference(on); exo?.setVideoTextureView(on) }
    /** What it shows right now, to stand there till the large player has started. */
    fun picture(): android.graphics.Bitmap? = view?.get()?.takeIf { it.isAvailable && it.width > 0 }?.let { v -> runCatching { v.getBitmap(v.width, v.height) }.getOrNull() }
    val at get() = exo?.currentPosition?.div(1000.0) ?: 0.0

    fun show(c: Clip?) {
        if (c?.id == id) return
        job?.cancel()
        exo?.stop(); exo?.clearMediaItems()
        id = null; drawn = false
        if (c == null || c.members || !front || !Store.previews || Now.open && Now.exo.playWhenReady) return
        val p = exo ?: Sources.small(Store.ctx, false).also { e ->
            exo = e
            e.addListener(object : Player.Listener {
                override fun onRenderedFirstFrame() { drawn = true }
                override fun onVideoSizeChanged(v: VideoSize) { if (v.height > 0) ratio = v.width.toFloat() / v.height }
                override fun onPlayerError(error: PlaybackException) { stop() }
            })
        }
        p.volume = if (sound) 1f else 0f
        id = c.id
        job = Store.scope.launch {
            try {
                val item = MediaItem.Builder().setMediaId(c.id).build()
                val d = Downloads.find(c.id)?.takeIf { it.done && it.height > 0 }
                p.setMediaSource(if (d != null) Sources.offline(Store.ctx, d.video(), d.sound(), item) else Sources.online(withContext(Dispatchers.IO) { YouTube.peek(c.id) } ?: error("Belum tersedia"), 360, item))
                if (!front || exo !== p) return@launch
                p.prepare(); p.play()
            } catch (e: CancellationException) { throw e } catch (e: Throwable) { id = null }
        }
    }

    fun stop() { job?.cancel(); id = null; drawn = false; exo?.stop(); exo?.clearMediaItems() }
    fun toggleSound() { sound = !sound; exo?.volume = if (sound) 1f else 0f }
    fun release() { stop(); exo?.release(); exo = null }
}

/** Subtitles and the page of the Short on screen. */
class ReelSide(val id: String) {
    var page by mutableStateOf<VideoPage?>(null); private set
    var caption by mutableStateOf<Caption?>(null); private set
    var cues by mutableStateOf<List<Cue>>(emptyList()); private set
    var avatar by mutableStateOf<String?>(null); private set
    private var asked = false
    fun load() {
        if (asked) return
        asked = true
        Store.scope.launch {
            for (n in 0..2) { page = withContext(Dispatchers.IO) { runCatching { Videos.page(id) }.getOrNull() }; if (page != null) break; kotlinx.coroutines.delay(900L * (n + 1)) }
            val p = page
            if (p == null) { asked = false; return@launch }
            // several makers, or an answer without their pictures: ask the channel itself
            avatar = p.avatar ?: p.channelId.ifEmpty { null }?.let { c -> withContext(Dispatchers.IO) { runCatching { Videos.channel(c).channel.avatar }.getOrNull() } }
        }
    }
    companion object {
        private val all = LinkedHashMap<String, ReelSide>()
        fun of(id: String) = all.getOrPut(id) { if (all.size > 60) all.remove(all.keys.first()); ReelSide(id) }
    }

    fun show(c: Caption?) { caption = c; cues = emptyList(); if (c != null) Store.scope.launch { cues = withContext(Dispatchers.IO) { runCatching { loadSubtitles(c) }.getOrDefault(emptyList()) } } }
}
