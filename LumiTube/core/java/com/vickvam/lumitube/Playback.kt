package com.vickvam.lumitube

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.runtime.derivedStateOf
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
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.hls.HlsMediaSource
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
        return http.read(buffer, offset, minOf(length.toLong(), partEnd - at).toInt()).also { if (it > 0) at += it }
    }

    override fun getResponseHeaders(): Map<String, List<String>> = http.responseHeaders
}

@OptIn(UnstableApi::class)
object Sources {
    private val http = androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(YouTube.net as okhttp3.Call.Factory)
    private val stream = ResolvingDataSource.Factory(http) { it.withAdditionalHeaders(YouTube.headersFor(it.uri.toString())) }
    /** A refusal is said at once: asked again at the same address, YouTube refuses again, and that takes seconds. */
    private val quick = object : androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy() {
        override fun getRetryDelayMsFor(info: androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy.LoadErrorInfo): Long =
            if ((info.exception as? HttpDataSource.InvalidResponseCodeException)?.responseCode in listOf(403, 404, 410)) C.TIME_UNSET else super.getRetryDelayMsFor(info)
    }
    val net = ProgressiveMediaSource.Factory { Parts(stream.createDataSource()) }.setLoadErrorHandlingPolicy(quick)

    fun live(a: Addresses, meta: MediaItem): MediaSource = HlsMediaSource.Factory(stream).setAllowChunklessPreparation(true).createMediaSource(meta.buildUpon().setUri(a.hls).build())

    fun online(a: Addresses, height: Int, meta: MediaItem, plain: Boolean = Store.fast): MediaSource = if (a.hls != null) live(a, meta) else MergingMediaSource(
        net.createMediaSource(meta.buildUpon().setUri(a.pick(height, plain).url).build()),
        net.createMediaSource(MediaItem.fromUri(a.sound)),
    )

    /** From the files of a download. Sound alone when there is no picture. */
    fun offline(ctx: Context, video: File?, audio: File?, meta: MediaItem): MediaSource {
        val files = ProgressiveMediaSource.Factory(DefaultDataSource.Factory(ctx))
        fun of(f: File) = meta.buildUpon().setUri(Uri.fromFile(f)).build()
        return if (video == null) files.createMediaSource(of(audio!!)) else if (audio == null) files.createMediaSource(of(video)) else MergingMediaSource(files.createMediaSource(of(video)), files.createMediaSource(of(audio)))
    }

    private fun parts(ctx: Context) = androidx.media3.exoplayer.DefaultRenderersFactory(ctx).setEnableDecoderFallback(true)

    /** For Shorts and previews: starts on a quarter of a second. It fills up all the time, not only once it's nearly empty. */
    fun small(ctx: Context, sound: Boolean): ExoPlayer = ExoPlayer.Builder(ctx, parts(ctx))
        .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(10_000, 15_000, 250, 800).setTargetBufferBytes(8 shl 20).setPrioritizeTimeOverSizeThresholds(false).build())
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), sound)
        .setHandleAudioBecomingNoisy(sound).build().apply { repeatMode = Player.REPEAT_MODE_ONE }

    fun player(ctx: Context): ExoPlayer {
        // enough before it starts, and more after a stall: better one short wait than many
        val (least, most) = if (Store.fast) 15_000 to 30_000 else 30_000 to 70_000
        val load = DefaultLoadControl.Builder().setBufferDurationsMs(least, most, 400, 2_000).setPrioritizeTimeOverSizeThresholds(true).build()
        val how = ExoPlayer.Builder(ctx, parts(ctx)).setLoadControl(load)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
        return if (BuildConfig.TV) Ready.player(ctx, how, load, parts(ctx)) else how.build()
    }
}

/** What the server answered when it wouldn't send the video, if that's what went wrong */
val PlaybackException.code: Int? @OptIn(UnstableApi::class) get() = generateSequence<Throwable>(this) { it.cause }.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()?.responseCode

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
    /** What stands there till the video moves: the last picture of its preview. */
    var still by mutableStateOf<android.graphics.Bitmap?>(null); private set
    /** It goes on from the middle, so its first picture would be the wrong one. */
    var midway by mutableStateOf(false); private set
    var at by mutableDoubleStateOf(0.0); private set
    var length by mutableDoubleStateOf(0.0); private set
    var buffered by mutableDoubleStateOf(0.0); private set
    var ratio by mutableFloatStateOf(16f / 9); private set
    var height by mutableIntStateOf(0); private set
    var speed by mutableFloatStateOf(1f); private set
    var hurried by mutableStateOf(false); private set
    /** What comes after the end: nothing more, the playlist anew, or this very video */
    var again by mutableStateOf(Again.Off); private set
    val loop get() = again == Again.One
    var offline by mutableStateOf(false); private set
    var caption by mutableStateOf<Caption?>(null); private set
    var cues by mutableStateOf<List<Cue>>(emptyList()); private set
    /** When the sleep timer stops the video, in milliseconds; -1: at the end of this one; 0: off. */
    var sleepAt by mutableStateOf(0L)
    var expanded by mutableStateOf(false)
    /** The playlist that is being watched */
    var lineup by mutableStateOf<Lineup?>(null); private set
    /** Its list lies open under the video */
    var listing by mutableStateOf(false)
    private var loose by mutableStateOf<List<Clip>>(emptyList())
    val queue: List<Clip> get() = lineup?.rest(clip?.id) ?: loose
    private val past = ArrayDeque<Clip>()
    private var chosen = 0
    private var job: Job? = null
    private var retried = 0
    private var failedAt = 0.0
    /** Where it was to start */
    private var asked = 0.0
    private var saved = 0.0

    val saying by derivedStateOf { if (cues.isEmpty()) "" else cuesAt(cues, at).joinToString("\n") { it.text } }
    val open get() = clip != null
    /** A broadcast under way */
    var onAir by mutableStateOf(false); private set
    /** Seconds behind it */
    var behind by mutableDoubleStateOf(0.0); private set
    /** The quality went down by itself, for a slow network or phone */
    var eased by mutableStateOf(false); private set
    private var most = 0
    private var plain = false
    private var seekedAt = 0L
    /** Its address is being looked up */
    private var looking = false
    private val stalls = ArrayDeque<Long>()
    private var shownPlace = 0L

    fun start(ctx: Context) {
        exo = Sources.player(ctx)
        exo.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (official != null) return
                playing = player.isPlaying
                if (playing && Previews.id != null) Previews.stop()
                loading = looking || player.playbackState == Player.STATE_BUFFERING
                if (player.duration != C.TIME_UNSET) length = player.duration / 1000.0
                tick()
            }
            override fun onPlayWhenReadyChanged(on: Boolean, reason: Int) { official?.hold(on) }
            override fun onPlaybackStateChanged(state: Int) {
                if (official != null) return
                ended = state == Player.STATE_ENDED
                if (state == Player.STATE_READY) problem = null
                if (state == Player.STATE_BUFFERING && drawn && exo.playWhenReady && System.currentTimeMillis() - seekedAt > 4000) stalled()
                if (ended) finished()
            }
            override fun onRenderedFirstFrame() { drawn = true }
            override fun onVideoSizeChanged(v: VideoSize) { if (v.height > 0) ratio = v.width * v.pixelWidthHeightRatio / v.height }
            override fun onPlayerError(e: PlaybackException) = failed(e)
        })
        exo.addAnalyticsListener(object : AnalyticsListener {
            override fun onDroppedVideoFrames(t: AnalyticsListener.EventTime, dropped: Int, elapsedMs: Long) {
                // the chip can't keep up: H.264 is easier than VP9, and a smaller picture easier still
                if (offline || chosen > 0 || elapsedMs <= 0 || dropped * 1000 / elapsedMs < 6) return
                if (!plain) { plain = true; load(at) } else ease()
            }
        })
        Store.scope.launch {
            var idle = 0L; var last = -1L; var since = 0L
            while (isActive) {
                // nothing at all comes in: another address, instead of waiting for this one
                val t = System.currentTimeMillis()
                if (exo.playbackState == Player.STATE_BUFFERING && exo.playWhenReady && !offline && !onAir && !looking && Store.online && exo.bufferedPosition == last) idle += t - since else idle = 0
                last = exo.bufferedPosition; since = t
                if (idle > 9000) { idle = 0; failedAt = at; if (retried++ < 2) { clip?.let { YouTube.refused(it.id) }; load(if (midway && !drawn) asked else at) } else give(if (midway && !drawn) asked else at) }
                if (exo.isPlaying) {
                    tick()
                    mark()
                    // the next one is ready when this one ends
                    if (BuildConfig.TV && !offline && !onAir && length > 0 && length - at < 25 && Store.settings.autoplay) upNext?.let { if (!Official.near) Ready.look(it) }
                    if (sleepAt > 0 && System.currentTimeMillis() > sleepAt) { sleepAt = 0; exo.pause() }
                }
                delay(if (Store.fast) 500 else 200)
            }
        }
    }

    private fun mark() { if (kotlin.math.abs(at - saved) > 15) { saved = at; clip?.let { c -> if (shownPlace == 0L && at > 3) { shownPlace = 1; Store.watched(c, at) } else Store.place(c, at) } } }

    /** YouTube's own player has it, as YouTube wouldn't hand out the video itself. What the player here is told to do, that one does too. */
    var official by mutableStateOf<OfficialPlayer?>(null); private set

    private fun give(from: Double) {
        val c = clip ?: return
        android.util.Log.i("LumiTube", "pemutar resmi: ${c.id} dari $from")
        job?.cancel(); looking = false; loading = false; problem = null; offline = false; drawn = false; playing = false; ended = false
        caption = null; cues = emptyList(); ratio = 16f / 9; height = 0
        official = OfficialPlayer(c.id, from.coerceAtLeast(0.0), c.short, ::heard).also { if (speed != 1f) it.speed(speed) }
        exo.stop(); exo.clearMediaItems(); exo.play()
        Previews.stop()
    }

    private fun heard(o: OfficialPlayer) {
        if (official !== o) return
        val over = o.ended && !ended
        playing = o.playing; ended = o.ended; problem = o.problem
        at = o.at; if (o.length > 0) length = o.length
        if (exo.playWhenReady != o.going) exo.playWhenReady = o.going
        if (playing) {
            mark()
            if (sleepAt > 0 && System.currentTimeMillis() > sleepAt) { sleepAt = 0; exo.pause() }
        }
        if (over) { if (loop) o.seek(0.0) else finished() }
    }
    /** Where it is this very moment */
    val here get() = official?.at ?: (exo.currentPosition / 1000.0)

    private fun tick() {
        at = exo.currentPosition / 1000.0
        buffered = exo.bufferedPosition / 1000.0
        if (onAir) behind = exo.currentLiveOffset.let { if (it == C.TIME_UNSET) (length - at).coerceAtLeast(0.0) else it / 1000.0 }
    }

    private fun stalled() {
        val now = System.currentTimeMillis()
        stalls.addLast(now)
        while (stalls.isNotEmpty() && now - stalls.first() > 60_000) stalls.removeFirst()
        if (stalls.size >= 2 && chosen == 0 && !offline && !onAir) { stalls.clear(); ease() }
    }

    /** One step down in quality, when it was left to the app. */
    private fun ease() {
        val lower = addresses?.heights?.firstOrNull { it < height && it >= 240 } ?: return
        most = lower; eased = true
        load(at)
    }

    fun toLive() { seekedAt = System.currentTimeMillis(); exo.seekToDefaultPosition(); exo.play() }

    fun remember() { val c = clip ?: return; saved = at; if (at > 3) Store.watched(c, at) }

    /** Watch this one, the ones in `then` after it. */
    fun play(c: Clip, then: List<Clip> = emptyList(), open: Boolean = true, from: Double? = null, of: Lineup? = null) {
        if (!Party.mayPick(c)) return
        if (open) expanded = true
        if (clip?.id == c.id && problem == null && !ended) { if (of != null) { lineup = of; loose = emptyList() }; if (from != null) seek(from); if (!exo.playWhenReady) exo.play(); return }
        remember()
        clip?.let { past.addLast(it); if (past.size > 50) past.removeFirst() }
        lineup = of
        loose = if (of != null) emptyList() else if (then.isNotEmpty() || loose.none { it.id == c.id }) then.filter { it.id != c.id } else loose.dropWhile { it.id != c.id }.drop(1)
        begin(c, from)
    }

    /** Watch a playlist with its list open, from this one of its videos on. */
    fun playList(name: String, clips: List<Clip>, c: Clip? = clips.firstOrNull()) { if (c == null || !Party.mayPick(c)) return; listing = true; play(c, of = Lineup.of(name, clips)) }
    /** Another one of the playlist that's on */
    fun pick(c: Clip) { if (lineup?.has(c.id) == true) play(c, of = lineup) else play(c) }
    fun shuffle() { lineup = lineup?.turn(clip?.id) }
    fun arrange(l: List<Clip>) { lineup = lineup?.arranged(l) }
    /** Off, the whole playlist, this one. A single video has no whole to repeat. */
    fun cycle() { repeat(when (again) { Again.Off -> if ((lineup?.clips?.size ?: 0) > 1) Again.All else Again.One; Again.All -> Again.One; Again.One -> Again.Off }) }
    private fun repeat(a: Again) { again = a; exo.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF }

    /** As the host of a shared room says. */
    fun follow(c: Clip, from: Double) { remember(); expanded = true; begin(c, from) }

    private fun begin(c: Clip, from: Double? = null) {
        clip = c; official = null
        if (lineup?.has(c.id) == false) lineup = null
        page = null; pageProblem = null; addresses = null; problem = null; ended = false; drawn = false
        caption = null; cues = emptyList(); chosen = 0; retried = 0; hurried = false
        val seen = Previews.id == c.id && Previews.drawn
        still = if (seen) Previews.picture() else null
        at = 0.0; buffered = 0.0; length = c.length; saved = 0.0; ratio = if (seen) Previews.ratio else 16f / 9
        onAir = c.live; behind = 0.0; eased = false; most = 0; plain = Store.fast; stalls.clear(); shownPlace = 0
        exo.stop(); exo.clearMediaItems()
        PlaybackService.wake(Store.ctx)
        val start = from ?: if (seen && !c.live && Previews.at > 1 && !BuildConfig.TV) Previews.at else if (c.live) -1.0 else Store.stoppedAt(c.id)
        midway = start > 2; asked = start; failedAt = 0.0
        Previews.stop()
        load(start)
        loadPage()
    }

    fun loadPage() {
        val c = clip ?: return
        pageProblem = null
        Store.scope.launch {
            runCatching { withContext(Dispatchers.IO) { Videos.page(c.id) } }.onSuccess { p ->
                if (clip?.id != c.id) return@launch
                page = p
                if (p.live && !offline) onAir = true
                clip = c.copy(title = p.title.ifEmpty { c.title }, channel = p.channel.ifEmpty { c.channel }, channelId = p.channelId.ifEmpty { c.channelId }, avatar = p.avatar ?: c.avatar, views = p.views.ifEmpty { c.views }, length = if (length > 0 && !onAir) length else c.length)
                // the next one is ready when its turn comes
                delay(9000)
                if (clip?.id == c.id && playing && !offline) upNext?.let { n -> withContext(Dispatchers.IO) { runCatching { YouTube.peek(n.id) } } }
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; if (clip?.id == c.id) pageProblem = whyNot(it) }
        }
    }

    fun item(c: Clip) = MediaItem.Builder().setMediaId(c.id).setMediaMetadata(
        MediaMetadata.Builder().setTitle(c.title).setArtist(c.channel).setArtworkUri(Uri.parse(thumb(c.id, true))).apply {
            // offline the still comes from the download
            Downloads.find(c.id)?.takeIf { it.done && it.art().exists() }?.let { d -> runCatching { setArtworkData(d.art().readBytes(), MediaMetadata.PICTURE_TYPE_FRONT_COVER) } }
        }.build()).build()

    private fun load(from: Double) {
        val c = clip ?: return
        job?.cancel()
        official = null
        if (Official.near && Store.online && Downloads.find(c.id)?.done != true) return give(from)
        loading = true; looking = true
        job = Store.scope.launch {
            val d = Downloads.find(c.id)?.takeIf { it.done && chosen == 0 }
            offline = d != null
            var start = (from.coerceAtLeast(0.0) * 1000).toLong()
            val source = try {
                if (d != null) { height = d.height; onAir = false; Sources.offline(Store.ctx, d.video(), d.sound(), item(c)) }
                else {
                    val a = withContext(Dispatchers.IO) { YouTube.video(c.id) }
                    addresses = a
                    onAir = a.hls != null
                    if (!onAir) height = a.pick(if (chosen > 0) chosen else if (most > 0) minOf(most, Store.quality) else Store.quality, plain).height
                    val ready = if (BuildConfig.TV && !onAir) Ready.take(a, c.id, height, plain, start) else null
                    if (ready != null) start = ready.second else if (BuildConfig.TV && !onAir && start > 2000) start = withContext(Dispatchers.IO) { com.vickvam.lumitube.yt.Cuts.before(a.pick(height, plain), start) }
                    ready?.first ?: Sources.online(a, height, item(c), plain)
                }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) {
                if (Official.refusal(e)) Official.refused()
                if (Store.online && !Official.cut(e)) { give(from); return@launch }
                loading = false; looking = false
                problem = whyNot(e)
                return@launch
            }
            looking = false
            seekedAt = System.currentTimeMillis()
            if (onAir && (from < 0 || c.live && from == 0.0)) exo.setMediaSource(source) else exo.setMediaSource(source, start)
            exo.setPlaybackSpeed(speed)
            exo.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            exo.prepare()
            exo.play()
            if (Store.settings.captions.isNotEmpty() && caption == null) addresses?.let { a -> pickCaption(a.captions, Store.settings.captions)?.let(::showCaption) }
        }
    }

    private fun failed(e: PlaybackException) {
        val c = clip ?: return
        val code = e.code
        if (at > failedAt + 30) retried = 0
        failedAt = at
        // an address runs out after some hours or when the network changes, and YouTube refuses a new one now and then: look it up again
        val most = if (code == 403) 1 else 3
        if (retried < most && !offline) {
            retried++
            if (code == 403) YouTube.refused(c.id) else YouTube.forget(c.id)
            load(if (midway && !drawn) asked else at)
        } else if (Store.online && !offline && !Official.cut(e)) { if (code == 403) Official.refused(); give(if (midway && !drawn) asked else at) }
        else { loading = false; problem = if (!Store.online && !offline) "Tidak ada koneksi internet" else "Video tidak bisa diputar" + (code?.let { " ($it)" } ?: "") }
    }

    /** From the start of all ways again, the app's own player first */
    fun retry() { retried = 0; problem = null; official = null; Official.trust(); clip?.let { YouTube.refused(it.id) }; load(if (midway && !drawn) asked else at); if (page == null) loadPage() }

    private fun finished() {
        remember()
        if (Party.guest) return
        if (sleepAt == -1L) { sleepAt = 0; return }
        // a playlist goes on by itself, whatever is set for single videos
        if (lineup != null || Store.settings.autoplay) next()
    }

    fun toggle() { if (!Party.may(if (exo.playWhenReady) "pause" else "play")) return; if (ended) { official?.seek(0.0) ?: exo.seekTo(0); exo.play() } else if (exo.playWhenReady) { exo.pause(); remember() } else exo.play() }
    fun seek(to: Double) { if (Party.may("seek", to)) jump(to) }
    fun jump(to: Double) { seekedAt = System.currentTimeMillis(); val t = to.coerceIn(0.0, if (length > 0) length else to); at = t; official?.let { return it.seek(t) }; exo.seekTo((t * 1000).toLong()) }
    val upNext: Clip? get() = lineup?.let { return it.after(clip?.id, again == Again.All) } ?: loose.firstOrNull() ?: page?.related?.firstOrNull { r -> !r.isShort && past.none { it.id == r.id } }
    val hasPrevious get() = lineup != null || past.isNotEmpty()
    fun next() { val n = upNext ?: return; if (!Party.mayPick(n)) return; val c = clip; remember(); c?.let { past.addLast(it); if (past.size > 50) past.removeFirst() }; loose = loose.drop(1); begin(n, if (n.id == c?.id) 0.0 else null) }
    fun previous() { if (Party.guest) return; val l = lineup; if (l != null) { val p = if (at > 5) null else l.before(clip?.id, again == Again.All); if (p == null) seek(0.0) else { remember(); begin(p, if (p.id == clip?.id) 0.0 else null) } } else if (at > 5 || past.isEmpty()) seek(0.0) else { val p = past.removeLast(); clip?.let { loose = listOf(it) + loose }; remember(); begin(p) } }
    fun add(c: Clip, first: Boolean) { lineup?.let { lineup = it.with(c, clip?.id, first); return }; loose = if (first) listOf(c) + loose.filter { it.id != c.id } else loose.filter { it.id != c.id } + c }

    fun go(speed: Float) { this.speed = speed; official?.speed(speed); exo.setPlaybackSpeed(speed) }
    /** Twice as fast while a finger is held on the video. */
    fun hurry(on: Boolean) { hurried = on; exo.setPlaybackSpeed(if (on) 2f else speed) }
    fun toggleLoop() = repeat(if (loop) Again.Off else Again.One)
    fun choose(height: Int) { chosen = height; eased = false; most = 0; retried = 0; load(at) }
    fun showCaption(c: Caption?) {
        caption = c
        cues = emptyList()
        Store.set { it.copy(captions = c?.key.orEmpty()) }
        if (c != null) Store.scope.launch { runCatching { withContext(Dispatchers.IO) { loadSubtitles(c) } }.onSuccess { if (caption == c) cues = it }.onFailure { if (caption == c) caption = null } }
    }

    /** It plays, or is about to */
    val busy get() = clip != null && exo.playWhenReady && !ended

    fun close() {
        remember()
        job?.cancel()
        Party.leave()
        expanded = false; onAir = false; looking = false; official = null; playing = false
        clip = null; page = null; loose = emptyList(); lineup = null; listing = false; past.clear(); addresses = null; cues = emptyList(); loading = false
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
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).putExtra("player", true), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        session = MediaSession.Builder(this, Buttons).setSessionActivity(open).build().also(::addSession)
    }

    override fun onGetSession(info: MediaSession.ControllerInfo) = session

    /** Cleared from the list of recent apps: it's over, like on YouTube. Leaving the app some other way lets it play on. */
    override fun onTaskRemoved(rootIntent: Intent?) { Now.close(); pauseAllPlayersAndStopSelf() }

    override fun onDestroy() { session?.release(); session = null; super.onDestroy() }
}
