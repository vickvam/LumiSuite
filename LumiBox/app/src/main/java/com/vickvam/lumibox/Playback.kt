package com.vickvam.lumibox

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.IOException

/** A sound or a language of the words that can be chosen. `group` and `index` say where it stands in the video. */
class Track(val name: String, val language: String?, val on: Boolean, val group: Tracks.Group, val index: Int)

/** The film that plays: one at a time, over the whole screen or in the small window. */
@OptIn(UnstableApi::class)
object Now {
    lateinit var exo: ExoPlayer; private set
    private lateinit var net: OkHttpDataSource.Factory
    private var session: MediaSession? = null

    /** The player is on screen */
    var open by mutableStateOf(false); private set
    var film by mutableStateOf<Film?>(null); private set
    var episode by mutableStateOf<Episode?>(null); private set
    var season by mutableStateOf(""); private set
    var seasons by mutableStateOf<List<Season>>(emptyList()); private set
    var similar by mutableStateOf<List<Film>>(emptyList()); private set
    var stream by mutableStateOf<Stream?>(null); private set
    /** From a file on the phone */
    var offline by mutableStateOf(false); private set

    var at by mutableDoubleStateOf(0.0); private set
    var length by mutableDoubleStateOf(0.0); private set
    var buffered by mutableDoubleStateOf(0.0); private set
    var playing by mutableStateOf(false); private set
    var loading by mutableStateOf(false); private set
    var ended by mutableStateOf(false); private set
    var problem by mutableStateOf<String?>(null); private set
    /** The first picture stands there */
    var drawn by mutableStateOf(false); private set
    var ratio by mutableFloatStateOf(16f / 9); private set
    var height by mutableIntStateOf(0); private set
    /** The one chosen by hand; 0: by itself */
    var wish by mutableIntStateOf(0); private set
    var speed by mutableFloatStateOf(1f); private set
    var hurried by mutableStateOf(false); private set
    var words by mutableStateOf<List<String>>(emptyList()); private set
    var sounds by mutableStateOf<List<Track>>(emptyList()); private set
    var texts by mutableStateOf<List<Track>>(emptyList()); private set
    /** The picture became lighter by itself, because the network is slow */
    var eased by mutableStateOf(false)
    /** Several episodes went by without a touch */
    var asking by mutableStateOf(false)
    /** The timer said: not on to the next one */
    var rest by mutableStateOf(false); private set
    var notice by mutableStateOf<String?>(null)

    /** When it pauses by itself: a moment, or `AFTER` this one */
    var sleep by mutableStateOf(0L)
    const val AFTER = -1L

    private var untouched = 0
    private var stalls = 0
    private var tries = 0
    private var asked: Job? = null
    private var slow: Job? = null
    private var kept = 0L
    private var own: List<Subtitle> = emptyList()
    private var current: Video? = null

    fun say(s: String) { notice = s }

    fun start(ctx: Context) {
        net = OkHttpDataSource.Factory(http).setUserAgent(AGENT)
        exo = ExoPlayer.Builder(ctx).setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(ctx, net)))
            .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(30_000, 90_000, 1200, 2500).build())
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .setHandleAudioBecomingNoisy(true).setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000).setWakeMode(C.WAKE_MODE_NETWORK).build()
        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying; if (isPlaying) tries = 0 else keep() }
            override fun onPlaybackStateChanged(state: Int) {
                loading = state == Player.STATE_BUFFERING || state == Player.STATE_IDLE && open && problem == null
                if (state == Player.STATE_READY) { length = exo.duration.takeIf { it > 0 }?.let { it / 1000.0 } ?: length; slow?.cancel() }
                if (state == Player.STATE_BUFFERING && drawn) lag()
                if (state == Player.STATE_ENDED && !ended) { ended = true; at = length; keep(); if (sleep == AFTER) { sleep = 0; rest = true } }
            }
            override fun onPlayerError(error: PlaybackException) = broke(error)
            override fun onVideoSizeChanged(v: VideoSize) { if (v.width > 0 && v.height > 0) { ratio = v.width * v.pixelWidthHeightRatio / v.height; height = v.height } }
            override fun onRenderedFirstFrame() { drawn = true }
            override fun onCues(c: CueGroup) { words = c.cues.mapNotNull { it.text?.toString()?.trim() }.filter { it.isNotEmpty() } }
            override fun onTracksChanged(t: Tracks) = tracks(t)
        })
        val back = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        session = MediaSession.Builder(ctx, exo).setId("lumibox").setSessionActivity(back).build()
        Store.scope.launch { while (true) { delay(if (playing) 200 else 500); if (open) tick() } }
    }

    private fun tick() {
        if (exo.playbackState == Player.STATE_IDLE || film == null) return
        if (!ended) at = exo.currentPosition / 1000.0
        buffered = exo.bufferedPosition / 1000.0
        if (playing && System.currentTimeMillis() - kept > 10_000) keep()
        if (sleep > 0 && System.currentTimeMillis() > sleep) { sleep = 0; exo.pause(); say("Timer selesai. Selamat tidur") }
    }

    /** Where you are in it is written down: every ten seconds, and whenever it stops. */
    private fun keep() {
        val f = film ?: return
        if (length <= 0 || !drawn || local) return
        kept = System.currentTimeMillis()
        Store.saw(Seen(f, episode, season, at, length, kept))
        val e = episode
        if (e != null && at > length * 0.94) Downloads.watched(f, e, seasons)
    }
    private val local get() = film?.id?.startsWith("content:") == true

    // ---------- begin and end ----------

    /** Plays a film or an episode. `from` null: where it was left. */
    fun play(f: Film, e: Episode? = null, s: String = "", from: Double? = null, by: Boolean = true) {
        if (by) untouched = 0
        keep(); Peek.stop()
        val same = film?.id == f.id
        if (!same) { seasons = emptyList(); similar = emptyList(); own = emptyList() } else if (episode?.id != e?.id) own = emptyList()
        clear()
        open = true; film = f; episode = e; season = s; loading = true
        asked?.cancel()
        asked = Store.scope.launch {
            if (seasons.isEmpty() && !local) launch { runCatching { Catalog.source.details(f.id) }.onSuccess { if (film?.id == f.id) { seasons = it.seasons; similar = it.similar.seen() } } }
            // a series asked for as a whole: where you were in it, or its first episode
            if (f.series && e == null) {
                val was = Store.seen(f.id)
                val all = runCatching { withTimeout(25_000) { Catalog.source.details(f.id) } }.getOrElse { return@launch fail(it) }.also { seasons = it.seasons }.seasons
                val list = all.flatMap { x -> x.episodes.map { x.name to it } }
                val i = list.indexOfFirst { it.second.id == was?.episode?.id }
                val pick = (if (i >= 0 && was?.done == true) list.getOrNull(i + 1) ?: list.firstOrNull() else list.getOrNull(i.coerceAtLeast(0))) ?: return@launch fail(IOException("Serial ini belum punya episode"))
                season = pick.first; episode = pick.second
            }
            begin(from ?: Store.seen(f.id, episode?.id)?.takeIf { !it.done }?.at ?: 0.0)
        }
    }
    private fun clear() { ended = false; rest = false; problem = null; drawn = false; at = 0.0; length = 0.0; buffered = 0.0; words = emptyList(); sounds = emptyList(); texts = emptyList(); stream = null; height = 0; stalls = 0; tries = 0; eased = false; asking = false; current = null; exo.stop(); exo.clearMediaItems() }

    /** A video of the phone itself */
    fun file(l: Local) { play(Film(l.uri, l.name), from = 0.0) }

    private suspend fun begin(from: Double) {
        val f = film ?: return
        val key = episode?.id ?: f.id
        val saved = Downloads.ready(key)
        val s = when {
            local -> Stream(listOf(Video(f.id)))
            saved != null -> saved.stream()
            else -> try {
                fetchStream(f, episode)
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                if ((episode?.id ?: film?.id) != key) return
                return fail(IOException("Terlalu lama tidak ada jawaban. Coba lagi."))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                if ((episode?.id ?: film?.id) != key) return
                return fail(e)
            }
        }
        if ((episode?.id ?: film?.id) != key) return
        if (s.videos.isEmpty()) return fail(IOException("Film ini belum punya video"))
        stream = s; offline = local || saved != null
        val top = if (wish > 0) wish else Store.quality.most
        load(best(s.videos, top), from, true)
    }

    /** Asked once more by itself when the first answer doesn't come, so a passing fault doesn't need a tap. */
    private suspend fun fetchStream(f: Film, ep: Episode?): Stream = withTimeout(35_000) {
        try {
            Catalog.source.stream(f.id, ep?.id)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            delay(700)
            Catalog.source.stream(f.id, ep?.id)
        }
    }

    private fun load(v: Video, from: Double, go: Boolean) {
        val s = stream ?: return
        current = v; problem = null; at = from
        net.setDefaultRequestProperties(s.headers)
        val item = MediaItem.Builder().setUri(v.url).setMediaMetadata(MediaMetadata.Builder().setTitle(episode?.let { "${mark(season, it)} ${it.title}" } ?: film?.title).setArtist(if (episode != null) film?.title else null).build())
            .setSubtitleConfigurations((s.subtitles + own).map { MediaItem.SubtitleConfiguration.Builder(Uri.parse(it.url)).setMimeType(kind(it.url)).setLanguage(it.language).setLabel(it.name).build() }).build()
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon().clearOverrides().setMaxVideoSize(Int.MAX_VALUE, if (v.height > 0) Int.MAX_VALUE else if (wish > 0) wish else Store.quality.most.coerceAtLeast(240))
            .setPreferredAudioLanguage(Store.mine.sound).setPreferredTextLanguage(if (own.isNotEmpty()) "x-lumi" else Store.mine.words?.ifEmpty { null } ?: "id").setTrackTypeDisabled(C.TRACK_TYPE_TEXT, Store.mine.words == "" && own.isEmpty()).build()
        exo.setMediaItem(item, (from * 1000).toLong()); exo.setPlaybackSpeed(speed); exo.prepare(); exo.playWhenReady = go
    }

    private fun fail(e: Throwable) { loading = false; problem = whyNot(e) }

    /** Refused or broken: the address is asked for anew once, then another file of it, and only then it's said. */
    private fun broke(e: PlaybackException) {
        val s = stream; val v = current
        if (s == null || v == null) return fail(e)
        val here = exo.currentPosition.coerceAtLeast((at * 1000).toLong()) / 1000.0
        tries++
        if (offline) { problem = if (local) "Video ini tidak bisa dibuka di HP ini" else "File unduhan ini rusak. Hapus lalu unduh lagi"; loading = false; return }
        if (!Store.online) return fail(e)
        val other = s.videos.filter { it.height in 1 until v.height.coerceAtLeast(1) }.maxByOrNull { it.height } ?: s.videos.firstOrNull { it !== v }
        when {
            tries == 1 -> { loading = true; asked = Store.scope.launch { delay(600); val f = film ?: return@launch; val ep = episode; val at0 = here; try { val s = fetchStream(f, ep); if (film?.id != f.id || episode?.id != ep?.id) return@launch; stream = s; load(s.videos.firstOrNull { x -> x.height == v.height } ?: best(s.videos, v.height), at0, true) } catch (e: kotlinx.coroutines.CancellationException) { if (e !is kotlinx.coroutines.TimeoutCancellationException) throw e else fail(IOException("Terlalu lama tidak ada jawaban. Coba lagi.")) } catch (e: Throwable) { if (film?.id == f.id && episode?.id == ep?.id) fail(e) } } }
            tries <= 3 && other != null -> { loading = true; load(other, here, true) }
            e.errorCode in 4000..4999 -> { loading = false; problem = "HP ini tidak bisa memutar format video ini" }
            else -> { loading = false; problem = if (e.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS) "Server menolak video ini. Coba lagi sebentar lagi." else whyNot(e.cause) }
        }
    }
    fun retry() { val f = film ?: return; val a = at; tries = 0; problem = null; loading = true; asked?.cancel(); asked = Store.scope.launch { if (f.series && episode == null) play(f) else begin(a) } }

    /** Twice waiting, or once for long: a lighter picture, unless one was chosen. */
    private fun lag() {
        if (offline || wish > 0) return
        stalls++
        slow?.cancel()
        slow = Store.scope.launch { delay(if (stalls > 2) 600 else 7000); lighter() }
    }
    private fun lighter() {
        val s = stream ?: return; val v = current ?: return
        val less = s.videos.filter { it.height in 1 until v.height }.maxByOrNull { it.height } ?: return
        stalls = 0; load(less, exo.currentPosition / 1000.0, exo.playWhenReady); eased = true
    }

    fun close() { keep(); asked?.cancel(); slow?.cancel(); hurry(false); clear(); open = false; loading = false; film = null; episode = null; offline = false; speed = 1f; wish = 0; sleep = 0; own = emptyList(); exo.setPlaybackSpeed(1f); Store.flush() }

    // ---------- what the player's buttons do ----------

    fun touched() { untouched = 0 }
    fun toggle() { untouched = 0; if (ended) { seek(0.0); exo.play() } else if (exo.playWhenReady) exo.pause() else exo.play() }
    fun pause() = exo.pause()
    fun resume() = exo.play()
    fun seek(t: Double) { val to = t.coerceIn(0.0, (length - 0.5).coerceAtLeast(0.0)); if (ended) { ended = false; exo.play() }; at = to; exo.seekTo((to * 1000).toLong()) }
    fun pace(v: Float) { speed = v; exo.setPlaybackSpeed(v) }
    /** Held down: twice as fast as long as the finger lies there */
    fun hurry(on: Boolean) { if (on == hurried) return; hurried = on; exo.setPlaybackSpeed(if (on) 2f else speed) }
    fun choose(h: Int) {
        wish = h; eased = false
        val s = stream ?: return
        val v = best(s.videos, if (h > 0) h else Store.quality.most)
        if (v !== current || v.height == 0) load(v, at, exo.playWhenReady)
    }

    /** What follows after this episode */
    val upNext: Pair<String, Episode>? get() { val e = episode ?: return null; val all = seasons.flatMap { s -> s.episodes.map { s.name to it } }; return all.getOrNull(all.indexOfFirst { it.second.id == e.id }.takeIf { it >= 0 }?.plus(1) ?: return null) }
    fun next(by: Boolean) {
        val (s, e) = upNext ?: return
        val f = film ?: return
        if (!by && Store.settings.askStill && ++untouched > 3) { asking = true; exo.pause(); return }
        // so the list goes on with the next one
        Store.saw(Seen(f, episode, season, length, length, System.currentTimeMillis()))
        play(f, e, s, by = by)
    }
    fun still() { asking = false; untouched = 0; if (ended) { val (s, e) = upNext ?: return; play(film ?: return, e, s) } else exo.play() }

    // ---------- sound and words ----------

    private fun tracks(t: Tracks) {
        fun of(type: Int) = t.groups.filter { it.type == type }.flatMap { g -> (0 until g.length).filter { g.isTrackSupported(it) }.map { i -> val f = g.getTrackFormat(i); Track(f.label ?: speech(f.language) ?: if (type == C.TRACK_TYPE_AUDIO) "Asli" else "Teks", f.language, g.isTrackSelected(i), g, i) } }
        sounds = of(C.TRACK_TYPE_AUDIO); texts = of(C.TRACK_TYPE_TEXT)
    }
    fun hear(t: Track) { exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon().setOverrideForType(TrackSelectionOverride(t.group.mediaTrackGroup, t.index)).build(); Store.update { it.copy(sound = t.language) } }
    fun read(t: Track?) {
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, t == null).apply { if (t != null) setOverrideForType(TrackSelectionOverride(t.group.mediaTrackGroup, t.index)) }.build()
        if (t == null) words = emptyList()
        Store.update { it.copy(words = if (t == null) "" else if (t.language == "x-lumi") it.words else t.language ?: it.words) }
    }
    /** A file with words from the phone, for this film only */
    fun bring(f: File, name: String) { own = listOf(Subtitle(Uri.fromFile(f).toString(), "x-lumi", name)); current?.let { load(it, at, exo.playWhenReady) } }
}

fun best(all: List<Video>, most: Int): Video = all.filter { it.height in 1..most }.maxByOrNull { it.height } ?: all.firstOrNull { it.height == 0 } ?: all.minBy { it.height }
private fun kind(url: String) = when (url.substringBefore('?').substringAfterLast('.').lowercase()) { "vtt" -> MimeTypes.TEXT_VTT; "ass", "ssa" -> MimeTypes.TEXT_SSA; "ttml", "xml", "dfxp" -> MimeTypes.APPLICATION_TTML; else -> MimeTypes.APPLICATION_SUBRIP }
fun speech(tag: String?): String? = tag?.takeIf { it.isNotEmpty() && it != "und" }?.let { java.util.Locale.forLanguageTag(it).getDisplayLanguage(java.util.Locale.forLanguageTag("id")).replaceFirstChar(Char::uppercase) }

/** A second, small player: the silent scene on a film's page, Klip, and the picture under the finger on the time line. Never beside the first one's sound. */
@OptIn(UnstableApi::class)
object Peek {
    private var made: ExoPlayer? = null
    private lateinit var net: OkHttpDataSource.Factory
    /** What it shows; and what stands there already */
    var key by mutableStateOf<String?>(null); private set
    var drawn by mutableStateOf<String?>(null); private set
    var ratio by mutableFloatStateOf(16f / 9); private set
    var loud by mutableStateOf(false); private set
    var running by mutableStateOf(false); private set
    /** The video behind it couldn't be fetched (yet); a tap asks again */
    var trouble by mutableStateOf(false); private set
    private var from = 0L
    private var span = 0L
    private var asked: Job? = null

    val exo: ExoPlayer get() = made ?: run {
        val ctx = Store.ctx
        net = OkHttpDataSource.Factory(http).setUserAgent(AGENT)
        ExoPlayer.Builder(ctx).setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(ctx, net))).setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(6_000, 12_000, 500, 1000).build())
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), false).build().also { p ->
                made = p
                p.addListener(object : Player.Listener {
                    override fun onRenderedFirstFrame() { drawn = key }
                    override fun onIsPlayingChanged(isPlaying: Boolean) { running = isPlaying }
                    override fun onVideoSizeChanged(v: VideoSize) { if (v.width > 0 && v.height > 0) ratio = v.width * v.pixelWidthHeightRatio / v.height }
                    override fun onPlayerError(error: PlaybackException) { stop() }
                    override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED && span > 0) p.seekTo(from) }
                })
            }
    }

    /** A scene of a film, from `at` for `long` seconds, then again. `sound`: whether it's heard. */
    fun show(name: String, film: String, episode: String?, at: Int, long: Int, sound: Boolean) {
        if (Now.open || (key == name && !trouble)) return
        stop(); key = name; loud = sound; trouble = false
        asked = Store.scope.launch {
            var s: Stream? = Downloads.ready(episode ?: film)?.stream()
            for (attempt in 0..1) {
                if (s?.videos?.isNotEmpty() == true) break
                if (attempt > 0) delay(700)
                if (key != name) return@launch
                s = runCatching { withTimeout(25_000) { Catalog.source.stream(film, episode) } }.getOrNull()
            }
            if (key != name) return@launch
            if (s == null || s.videos.isEmpty()) { trouble = true; return@launch }
            val p = exo
            net.setDefaultRequestProperties(s.headers)
            from = at * 1000L; span = long * 1000L
            p.setMediaItem(MediaItem.fromUri(best(s.videos, 480).url), from); p.volume = if (loud) 1f else 0f; p.setSeekParameters(SeekParameters.EXACT); p.prepare(); p.play()
            while (key == name) { delay(400); if (span > 0 && p.currentPosition > from + span) p.seekTo(from) }
        }
    }
    fun sound(on: Boolean) { loud = on; made?.volume = if (on) 1f else 0f }
    fun hold(on: Boolean) { made?.playWhenReady = !on }

    /** One still picture of what plays, for the finger on the time line. */
    fun still(t: Double) {
        val s = Now.stream ?: return
        val name = "still:" + (Now.episode?.id ?: Now.film?.id)
        val p = exo
        if (key != name) { stop(); key = name; loud = false; span = 0; net.setDefaultRequestProperties(s.headers); p.volume = 0f; p.setSeekParameters(SeekParameters.CLOSEST_SYNC); p.setMediaItem(MediaItem.fromUri(best(s.videos, 360).url), (t * 1000).toLong()); p.playWhenReady = false; p.prepare() }
        else if (p.playbackState != Player.STATE_BUFFERING) p.seekTo((t * 1000).toLong())
    }

    fun stop(name: String? = null) { if (name != null && key != name) return; asked?.cancel(); key = null; drawn = null; loud = false; trouble = false; made?.run { stop(); clearMediaItems() } }
    fun free() { stop(); made?.release(); made = null }
}
