package com.vickvam.lumitube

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
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.vickvam.lumitube.yt.Addresses
import com.vickvam.lumitube.yt.Caption
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.Cue
import com.vickvam.lumitube.yt.VideoPage
import com.vickvam.lumitube.yt.Videos
import com.vickvam.lumitube.yt.YouTube
import com.vickvam.lumitube.yt.cuesAt
import com.vickvam.lumitube.yt.loadSubtitles
import com.vickvam.lumitube.yt.pickCaption
import com.vickvam.lumitube.yt.whyNot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** YouTube sends a file asked for whole hardly faster than it plays, but its parts at full speed.
 *  Adapted from Sonavelt, MIT License, Copyright (c) 2026 Agapenordev. See THIRD_PARTY.md. */
@OptIn(UnstableApi::class)
class Parts(private val http: DataSource) : DataSource by http {
    private var spec: DataSpec? = null
    private var at = 0L
    private var end = 0L
    private var partEnd = 0L

    override fun open(dataSpec: DataSpec): Long {
        val size = dataSpec.uri.getQueryParameter("clen")?.toLongOrNull()
        spec = dataSpec
        at = dataSpec.position
        end = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> at + dataSpec.length
            size != null && size > at -> size
            else -> { partEnd = Long.MAX_VALUE; end = Long.MAX_VALUE; return http.open(dataSpec) }
        }
        next()
        return end - at
    }

    private fun next() {
        partEnd = minOf(at + 4_000_000L, end)
        http.open(spec!!.buildUpon().setPosition(at).setLength(partEnd - at).build())
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (at >= end) return C.RESULT_END_OF_INPUT
        if (at >= partEnd) { http.close(); next() }
        return http.read(buffer, offset, length).also { if (it > 0) at += it }
    }

    override fun getResponseHeaders(): Map<String, List<String>> = http.responseHeaders
}

@OptIn(UnstableApi::class)
object Sources {
    private val http = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(false).setConnectTimeoutMs(12_000).setReadTimeoutMs(15_000)
    private val stream = ResolvingDataSource.Factory(http) { it.withAdditionalHeaders(YouTube.headersFor(it.uri.toString())) }
    private val net = ProgressiveMediaSource.Factory { Parts(stream.createDataSource()) }

    fun online(a: Addresses, height: Int, meta: MediaItem): MediaSource = MergingMediaSource(
        net.createMediaSource(meta.buildUpon().setUri(a.pick(height, Store.fast).url).build()),
        net.createMediaSource(MediaItem.fromUri(a.sound)),
    )

    /** From the files of a download. Sound alone when there is no picture. */
    fun offline(ctx: Context, video: File?, audio: File, meta: MediaItem): MediaSource {
        val files = ProgressiveMediaSource.Factory(DefaultDataSource.Factory(ctx))
        fun of(f: File) = meta.buildUpon().setUri(Uri.fromFile(f)).build()
        return if (video == null) files.createMediaSource(of(audio)) else MergingMediaSource(files.createMediaSource(of(video)), files.createMediaSource(of(audio)))
    }

    fun player(ctx: Context): ExoPlayer {
        val (most, start) = if (Store.fast) 20_000 to 700 else 50_000 to 500
        return ExoPlayer.Builder(ctx)
            .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(minOf(15_000, most), most, start, 1_500).setPrioritizeTimeOverSizeThresholds(true).build())
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
    }
}

fun thumb(id: String, big: Boolean = !Store.fast) = "https://i.ytimg.com/vi/$id/${if (big) "hqdefault" else "mqdefault"}.jpg"

/** The one player of the app and what the watch page shows of it. Use on the main thread. */
@OptIn(UnstableApi::class)
object Now {
    lateinit var exo: ExoPlayer; private set
    var clip by mutableStateOf<Clip?>(null); private set
    var page by mutableStateOf<VideoPage?>(null); private set
    var pageProblem by mutableStateOf<String?>(null); private set
    var addresses by mutableStateOf<Addresses?>(null); private set
    var problem by mutableStateOf<String?>(null); private set
    var loading by mutableStateOf(false); private set
    var playing by mutableStateOf(false); private set
    var ended by mutableStateOf(false); private set
    /** A picture of this very video is on screen. */
    var drawn by mutableStateOf(false); private set
    var at by mutableDoubleStateOf(0.0); private set
    var length by mutableDoubleStateOf(0.0); private set
    var buffered by mutableDoubleStateOf(0.0); private set
    var ratio by mutableFloatStateOf(16f / 9); private set
    var height by mutableIntStateOf(0); private set
    var speed by mutableFloatStateOf(1f); private set
    var hurried by mutableStateOf(false); private set
    var loop by mutableStateOf(false); private set
    var offline by mutableStateOf(false); private set
    var caption by mutableStateOf<Caption?>(null); private set
    var cues by mutableStateOf<List<Cue>>(emptyList()); private set
    /** When the sleep timer stops the video, in milliseconds; -1: at the end of this one; 0: off. */
    var sleepAt by mutableStateOf(0L)
    var expanded by mutableStateOf(false)
    var queue by mutableStateOf<List<Clip>>(emptyList()); private set
    private val past = ArrayDeque<Clip>()
    private var chosen = 0
    private var job: Job? = null
    private var retried = 0
    private var saved = 0.0

    val saying get() = cuesAt(cues, at).joinToString("\n") { it.text }
    val live get() = clip != null

    fun start(ctx: Context) {
        exo = Sources.player(ctx)
        exo.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                playing = player.isPlaying
                loading = player.playbackState == Player.STATE_BUFFERING
                if (player.duration != C.TIME_UNSET) length = player.duration / 1000.0
                tick()
            }
            override fun onPlaybackStateChanged(state: Int) {
                ended = state == Player.STATE_ENDED
                if (state == Player.STATE_READY) problem = null
                if (ended) finished()
            }
            override fun onRenderedFirstFrame() { drawn = true }
            override fun onVideoSizeChanged(v: VideoSize) { if (v.height > 0) ratio = v.width * v.pixelWidthHeightRatio / v.height }
            override fun onPlayerError(e: PlaybackException) = failed(e)
        })
        Store.scope.launch {
            while (isActive) {
                if (exo.isPlaying) {
                    tick()
                    if (kotlin.math.abs(at - saved) > 15) remember()
                    if (sleepAt > 0 && System.currentTimeMillis() > sleepAt) { sleepAt = 0; exo.pause() }
                }
                delay(if (Store.fast) 500 else 200)
            }
        }
    }

    private fun tick() { at = exo.currentPosition / 1000.0; buffered = exo.bufferedPosition / 1000.0 }

    fun remember() { val c = clip ?: return; saved = at; if (at > 3) Store.watched(c, at) }

    /** Watch this one, the ones in `then` after it. */
    fun play(c: Clip, then: List<Clip> = emptyList(), open: Boolean = true) {
        if (open) expanded = true
        if (clip?.id == c.id && problem == null && !ended) { if (!exo.playWhenReady) exo.play(); return }
        remember()
        clip?.let { past.addLast(it); if (past.size > 50) past.removeFirst() }
        if (then.isNotEmpty() || queue.none { it.id == c.id }) queue = then.filter { it.id != c.id } else queue = queue.dropWhile { it.id != c.id }.drop(1)
        begin(c)
    }

    private fun begin(c: Clip) {
        clip = c
        page = null; pageProblem = null; addresses = null; problem = null; ended = false; drawn = false
        caption = null; cues = emptyList(); chosen = 0; retried = 0; hurried = false
        at = 0.0; buffered = 0.0; length = c.length; saved = 0.0; ratio = 16f / 9
        exo.stop(); exo.clearMediaItems()
        PlaybackService.wake(Store.ctx)
        load(Store.stoppedAt(c.id))
        loadPage()
    }

    fun loadPage() {
        val c = clip ?: return
        pageProblem = null
        Store.scope.launch {
            runCatching { withContext(Dispatchers.IO) { Videos.page(c.id) } }.onSuccess { p ->
                if (clip?.id != c.id) return@launch
                page = p
                clip = c.copy(title = p.title.ifEmpty { c.title }, channel = p.channel.ifEmpty { c.channel }, channelId = p.channelId.ifEmpty { c.channelId }, avatar = p.avatar ?: c.avatar, views = p.views.ifEmpty { c.views })
            }.onFailure { if (clip?.id == c.id) pageProblem = whyNot(it) }
        }
    }

    private fun item(c: Clip) = MediaItem.Builder().setMediaId(c.id).setMediaMetadata(
        MediaMetadata.Builder().setTitle(c.title).setArtist(c.channel).setArtworkUri(Uri.parse(thumb(c.id, true))).apply {
            // offline the still comes from the download
            Downloads.find(c.id)?.takeIf { it.done && it.art().exists() }?.let { d -> runCatching { setArtworkData(d.art().readBytes(), MediaMetadata.PICTURE_TYPE_FRONT_COVER) } }
        }.build()).build()

    private fun load(from: Double) {
        val c = clip ?: return
        job?.cancel()
        loading = true
        job = Store.scope.launch {
            val d = Downloads.find(c.id)?.takeIf { it.done && chosen == 0 }
            offline = d != null
            val source = try {
                if (d != null) { height = d.height; Sources.offline(Store.ctx, d.video(), d.audio(), item(c)) }
                else {
                    val a = withContext(Dispatchers.IO) { YouTube.video(c.id) }
                    addresses = a
                    val pic = a.pick(if (chosen > 0) chosen else Store.quality, Store.fast)
                    height = pic.height
                    Sources.online(a, height, item(c))
                }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) {
                loading = false
                problem = whyNot(e)
                return@launch
            }
            exo.setMediaSource(source, (from * 1000).toLong())
            exo.setPlaybackSpeed(speed)
            exo.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            exo.prepare()
            exo.play()
            if (Store.settings.captions.isNotEmpty() && caption == null) addresses?.let { a -> pickCaption(a.captions, Store.settings.captions)?.let(::showCaption) }
        }
    }

    private fun failed(e: PlaybackException) {
        val c = clip ?: return
        val code = generateSequence<Throwable>(e) { it.cause }.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()?.responseCode
        // an address runs out after some hours or when the network changes: look it up again, twice at most
        if (retried < 2 && !offline) {
            retried++
            if (code == 403 && addresses?.let { System.currentTimeMillis() - it.at < 60_000 } == true) YouTube.refusedQuickWay()
            YouTube.forget(c.id)
            load(at)
        } else { loading = false; problem = if (!Store.online && !offline) "Tidak ada koneksi internet" else "Video tidak bisa diputar" + (code?.let { " ($it)" } ?: "") }
    }

    fun retry() { retried = 0; problem = null; clip?.let { YouTube.forget(it.id) }; load(at); if (page == null) loadPage() }

    private fun finished() {
        remember()
        if (sleepAt == -1L) { sleepAt = 0; return }
        if (Store.settings.autoplay) next()
    }

    fun toggle() { if (ended) { exo.seekTo(0); exo.play() } else if (exo.playWhenReady) { exo.pause(); remember() } else exo.play() }
    fun seek(to: Double) { val t = to.coerceIn(0.0, if (length > 0) length else to); at = t; exo.seekTo((t * 1000).toLong()) }
    val upNext: Clip? get() = queue.firstOrNull() ?: page?.related?.firstOrNull { r -> !r.isShort && past.none { it.id == r.id } }
    val hasPrevious get() = past.isNotEmpty()
    fun next() { val n = upNext ?: return; val rest = queue.drop(1); val c = clip; remember(); c?.let { past.addLast(it) }; queue = rest; begin(n) }
    fun previous() { if (at > 5 || past.isEmpty()) seek(0.0) else { val p = past.removeLast(); clip?.let { queue = listOf(it) + queue }; remember(); begin(p) } }
    fun add(c: Clip, first: Boolean) { queue = if (first) listOf(c) + queue.filter { it.id != c.id } else queue.filter { it.id != c.id } + c }

    fun go(speed: Float) { this.speed = speed; exo.setPlaybackSpeed(speed) }
    /** Twice as fast while a finger is held on the video. */
    fun hurry(on: Boolean) { hurried = on; exo.setPlaybackSpeed(if (on) 2f else speed) }
    fun toggleLoop() { loop = !loop; exo.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF }
    fun choose(height: Int) { chosen = height; retried = 0; load(at) }
    fun showCaption(c: Caption?) {
        caption = c
        cues = emptyList()
        Store.set { it.copy(captions = c?.key.orEmpty()) }
        if (c != null) Store.scope.launch { runCatching { withContext(Dispatchers.IO) { loadSubtitles(c) } }.onSuccess { if (caption == c) cues = it }.onFailure { if (caption == c) caption = null } }
    }

    fun close() {
        remember()
        job?.cancel()
        expanded = false
        clip = null; page = null; queue = emptyList(); past.clear(); addresses = null; cues = emptyList(); loading = false
        exo.stop(); exo.clearMediaItems()
    }
}

/** Keeps the sound going in the background and shows the controls in the notification and on the lock screen. */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    companion object {
        /** The session has to exist before the video starts, so the system sees a media app. */
        fun wake(ctx: Context) { runCatching { ctx.startService(Intent(ctx, PlaybackService::class.java)) } }
    }

    /** Next and previous come from the app's own queue. */
    private object Buttons : ForwardingPlayer(Now.exo) {
        override fun getAvailableCommands(): Player.Commands = super.getAvailableCommands().buildUpon()
            .addAll(Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM).build()
        override fun isCommandAvailable(command: Int) = availableCommands.contains(command)
        override fun hasNextMediaItem() = Now.upNext != null
        override fun hasPreviousMediaItem() = Now.hasPrevious
        override fun seekToNext() = Now.next()
        override fun seekToNextMediaItem() = Now.next()
        override fun seekToPrevious() = Now.previous()
        override fun seekToPreviousMediaItem() = Now.previous()
    }

    override fun onCreate() {
        super.onCreate()
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        session = MediaSession.Builder(this, Buttons).setSessionActivity(open).build().also(::addSession)
    }

    override fun onGetSession(info: MediaSession.ControllerInfo) = session

    override fun onTaskRemoved(rootIntent: Intent?) { if (!Now.exo.playWhenReady || !Store.settings.background) { Now.exo.pause(); stopSelf() } }

    override fun onDestroy() { session?.release(); session = null; super.onDestroy() }
}
