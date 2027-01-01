package com.vickvam.lumimusic

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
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
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.vickvam.lumimusic.yt.Addresses
import com.vickvam.lumimusic.yt.Lyrics
import com.vickvam.lumimusic.yt.Music
import com.vickvam.lumimusic.yt.Shelf
import com.vickvam.lumimusic.yt.Song
import com.vickvam.lumimusic.yt.Words
import com.vickvam.lumimusic.yt.YouTube
import com.vickvam.lumimusic.yt.fileOf
import com.vickvam.lumimusic.yt.sized
import com.vickvam.lumimusic.yt.whyNot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.math.pow

/** YouTube slows a file down that's asked for in one piece, so it's asked for in parts of four megabytes.
 *  Adapted from Sonavelt, MIT License, Copyright (c) 2026 Agapenordev. See THIRD_PARTY.md. */
@OptIn(UnstableApi::class)
private class Parts(private val http: DataSource) : DataSource by http {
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
    private fun next() { partEnd = minOf(at + 4_000_000L, end); http.open(spec!!.buildUpon().setPosition(at).setLength(partEnd - at).build()) }
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (at >= end) return C.RESULT_END_OF_INPUT
        if (at >= partEnd) { http.close(); next() }
        return http.read(buffer, offset, minOf(length.toLong(), partEnd - at).toInt()).also { if (it > 0) at += it }
    }
    override fun getResponseHeaders(): Map<String, List<String>> = http.responseHeaders
}

/** "lumi://song/ID" or "lumi://video/ID": from a download, from what was heard before, or from YouTube, whose address for it is
 *  looked up only when the player gets to it. */
@OptIn(UnstableApi::class)
private class Stream(private val files: DataSource, private val cached: CacheDataSource, private val cache: SimpleCache) : DataSource {
    private var on: DataSource? = null
    private lateinit var spec: DataSpec
    private var from: Addresses? = null
    /** Which file it is reading: another one's bytes don't fit behind it */
    private var kind: String? = null
    private var quality = Quality.High
    private var at = 0L
    private var end = -1L
    private var refusals = 0

    override fun addTransferListener(l: TransferListener) { files.addTransferListener(l); cached.addTransferListener(l) }
    private val picture get() = spec.uri.host == "video"
    private val id get() = spec.uri.lastPathSegment!!

    override fun open(spec: DataSpec): Long {
        this.spec = spec; at = spec.position; from = null; refusals = 0
        val size = here()
        end = if (size >= 0) at + size else -1
        return size
    }

    private fun here(): Long {
        fun with(d: DataSource, s: DataSpec): Long { on = d; return d.open(s) }
        // stand-ins for the walk-through on an emulator, where YouTube doesn't answer
        if (BuildConfig.BUILD_TYPE == "smoke") File(Downloads.dir, if (picture) "uji.video" else "uji.audio").takeIf { it.exists() }?.let { return with(files, spec.buildUpon().setUri(Uri.fromFile(it)).build()) }
        if (!picture) {
            if (id.startsWith("file:")) return with(files, spec.buildUpon().setUri(Uri.parse("content://media/external/audio/media/" + id.removePrefix("file:"))).build())
            Downloads.find(id)?.takeIf { it.done && it.audio().exists() }?.let { return with(files, spec.buildUpon().setUri(Uri.fromFile(it.audio())).build()) }
            // the whole song is here already: no question to YouTube at all
            if (kind == null) for (q in Quality.entries) if (q <= Store.quality || !Store.online) for (key in cache.keys) if (key.startsWith("$id~$q~")) {
                val size = ContentMetadata.getContentLength(cache.getContentMetadata(key))
                if (size > 0 && cache.isCached(key, 0, size)) return with(cached, spec.buildUpon().setUri("https://cached.invalid/$id").setKey(key).build())
            }
        }
        return online(spec)
    }

    private fun online(s: DataSpec): Long {
        if (kind == null) quality = Store.quality
        while (true) {
            val a = YouTube.video(id)
            val urls = if (picture) a.pictures.map { it.url } else a.sounds.map { it.url }
            val url = if (kind != null) urls.firstOrNull { fileOf(it) == kind } ?: throw IOException("Sumber lagu ini berganti")
                else if (picture) (a.pick(if (Store.onWifi) 720 else 480) ?: throw IOException("Lagu ini tidak punya video")).url else a.sound(quality).url
            try {
                on = cached
                val size = cached.open(s.buildUpon().setUri(Uri.parse(url)).setKey("$id~${if (picture) "video" else quality}~${fileOf(url)}").build().withAdditionalHeaders(YouTube.headersFor(url)))
                from = a; kind = fileOf(url)
                return size
            } catch (e: IOException) { another(e, a) }
        }
    }
    /** YouTube refuses an address now and then: another one is found, and it goes on from the same place. */
    private fun another(e: IOException, a: Addresses) {
        runCatching { on?.close() }
        if (generateSequence<Throwable>(e) { it.cause }.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()?.responseCode !in listOf(403, 410) || ++refusals > 3) throw e
        YouTube.refused(id, a)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        while (true) {
            try { return on!!.read(buffer, offset, length).also { if (it > 0) at += it } }
            catch (e: IOException) {
                another(e, from ?: throw e)
                online(spec.buildUpon().setPosition(at).setLength(if (end >= 0) end - at else C.LENGTH_UNSET.toLong()).build())
            }
        }
    }
    override fun getUri(): Uri? = on?.uri
    override fun getResponseHeaders(): Map<String, List<String>> = on?.responseHeaders.orEmpty()
    override fun close() { on?.close(); on = null }
}

/** When the room for songs heard is full, what wasn't heard for longest goes first. */
@OptIn(UnstableApi::class)
private class Room : CacheEvictor {
    private val all = java.util.TreeSet<CacheSpan> { a, b -> if (a.lastTouchTimestamp != b.lastTouchTimestamp) a.lastTouchTimestamp.compareTo(b.lastTouchTimestamp) else a.compareTo(b) }
    private var size = 0L
    fun fit(c: Cache, more: Long) { while (all.isNotEmpty() && size + more > Store.settings.cache * 1_000_000L) c.removeSpan(all.first()) }
    override fun requiresCacheSpanTouches() = true
    override fun onCacheInitialized() {}
    override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) { if (length != C.LENGTH_UNSET.toLong()) fit(cache, length) }
    override fun onSpanAdded(cache: Cache, span: CacheSpan) { all += span; size += span.length; fit(cache, 0) }
    override fun onSpanRemoved(cache: Cache, span: CacheSpan) { all -= span; size -= span.length }
    override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) { onSpanRemoved(cache, oldSpan); onSpanAdded(cache, newSpan) }
}

@OptIn(UnstableApi::class)
object Sources {
    lateinit var cache: SimpleCache; private set
    private lateinit var progressive: ProgressiveMediaSource.Factory

    fun start(ctx: Context) {
        cache = SimpleCache(File(ctx.cacheDir, "lagu"), room, StandaloneDatabaseProvider(ctx))
        val http = OkHttpDataSource.Factory(YouTube.net as okhttp3.Call.Factory)
        val cached = CacheDataSource.Factory().setCache(cache).setUpstreamDataSourceFactory { Parts(http.createDataSource()) }.setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val files = DefaultDataSource.Factory(ctx)
        progressive = ProgressiveMediaSource.Factory({ Stream(files.createDataSource(), cached.createDataSource(), cache) }).setLoadErrorHandlingPolicy(object : DefaultLoadErrorHandlingPolicy() {
            /** Only a bad connection gets better by waiting: a refusal was answered already, by asking otherwise. */
            override fun getRetryDelayMsFor(i: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
                val e = i.exception
                return if (e !is HttpDataSource.InvalidResponseCodeException && (e is HttpDataSource.HttpDataSourceException || e is java.net.SocketTimeoutException)) super.getRetryDelayMsFor(i) else C.TIME_UNSET
            }
        })
    }

    /** With its picture when the item asks for the video. */
    val factory = object : MediaSource.Factory {
        override fun setDrmSessionManagerProvider(p: DrmSessionManagerProvider) = this
        override fun setLoadErrorHandlingPolicy(p: LoadErrorHandlingPolicy) = this
        override fun getSupportedTypes() = intArrayOf(C.CONTENT_TYPE_OTHER)
        override fun createMediaSource(item: MediaItem): MediaSource {
            val uri = item.localConfiguration!!.uri
            val sound = progressive.createMediaSource(item.buildUpon().setUri(Uri.parse("lumi://song/" + uri.lastPathSegment)).build())
            return if (uri.host == "video") MergingMediaSource(sound, progressive.createMediaSource(MediaItem.fromUri(uri))) else sound
        }
    }
    private val room = Room()
    /** The room for songs heard was changed in the settings. */
    fun resized() { Store.scope.launch(Dispatchers.IO) { runCatching { synchronized(cache) { room.fit(cache, 0) } } } }
    val kept get() = cache.cacheSpace
    fun forget() { cache.keys.toList().forEach { runCatching { cache.removeResource(it) } } }
}

/** A song in the queue; the same one can stand there twice, so each place has a number. */
/** `extra`: not chosen by anybody, but put behind the others because it's like them */
class Queued(val key: Long, val song: Song, val extra: Boolean = false)

/** What a list goes round with: all that was chosen for it, and what's playing. */
fun rounds(queue: List<Queued>, index: Int) = queue.filterIndexed { i, q -> !q.extra || i == index }

/** The one player of the app and what the screens show of it. Use on the main thread. */
@OptIn(UnstableApi::class)
object Now {
    lateinit var exo: ExoPlayer; private set
    var queue by mutableStateOf<List<Queued>>(emptyList()); private set
    var index by mutableIntStateOf(0); private set
    /** Where the queue came from: "Radio Teh Hijau", an album's name */
    var from by mutableStateOf(""); private set
    var playing by mutableStateOf(false); private set
    /** Wants to play, though it may still be loading */
    var going by mutableStateOf(false); private set
    var loading by mutableStateOf(false); private set
    var problem by mutableStateOf<String?>(null); private set
    /** It has been loading for a while */
    var slow by mutableStateOf(false); private set
    var at by mutableDoubleStateOf(0.0); private set
    var length by mutableDoubleStateOf(0.0); private set
    var repeat by mutableIntStateOf(Player.REPEAT_MODE_OFF); private set
    /** One song was chosen, not a list: what follows it is only like it, and there's no "all" to repeat */
    private var lone = false
    /** That it was one song, though others were put behind it since; and that its radio was asked for outright */
    private var single by mutableStateOf(false)
    private var asked by mutableStateOf(false)
    /** Whether songs like these follow at the end */
    val followed get() = asked || if (single) Store.settings.radio else Store.settings.radioList
    /** What's still to come of the list is a radio's, not the list's own */
    private val similar get() = asked || list?.startsWith("RDAMVM") == true
    private fun chosen(one: Boolean, radio: Boolean = false) { single = one; asked = radio; alone(one) }
    private fun alone(yes: Boolean) { lone = yes; if (yes && repeat == Player.REPEAT_MODE_ALL) { repeat = Player.REPEAT_MODE_OFF; exo.repeatMode = repeat } }
    var shuffled by mutableStateOf(false); private set
    var speed by mutableFloatStateOf(1f); private set
    var pitch by mutableFloatStateOf(1f); private set
    /** When it stops by itself, in milliseconds; -1: after this song; 0: not */
    var sleepAt by mutableStateOf(0L)
    /** The player covers the screen */
    var expanded by mutableStateOf(false)
    /** The picture of the video is shown */
    var watching by mutableStateOf(false); private set
    var ratio by mutableFloatStateOf(16f / 9); private set
    var lookingForVideo by mutableStateOf(false); private set
    val song: Song? get() = queue.getOrNull(index)?.song
    /** After the last one the first, when it all repeats */
    private val after get() = if (index + 1 < queue.size) index + 1 else if (repeat == Player.REPEAT_MODE_ALL && queue.size > 1) 0 else -1
    val upNext: Song? get() = queue.getOrNull(after)?.song

    /** What the song's page says, looked up when it's shown. */
    var lyrics by mutableStateOf<Result<Lyrics?>?>(null); private set
    var related by mutableStateOf<Result<List<Shelf>>?>(null); private set

    private var counter = 0L
    private var more: String? = null
    private var list: String? = null
    private var growing: Job? = null
    private var tries = 0
    private var skipped = 0
    private var counted = -1L
    private var shown = -1L
    /** The place in the queue whose picture is watched */
    private var watched = -1L
    private var stuckAt = 0L
    private var loaded = 0L
    private var before: List<Long> = emptyList()
    private val loud = HashMap<String, Double>()
    private val videos = HashMap<String, String>()
    private var effects: Pair<Equalizer, BassBoost?>? = null

    fun start(ctx: Context) {
        val sound = object : androidx.media3.exoplayer.DefaultRenderersFactory(ctx) { override fun buildAudioSink(c: Context, float: Boolean, params: Boolean) = androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(c).setEnableAudioOutputPlaybackParameters(params).setAudioProcessors(arrayOf(Tone)).build() }
        exo = ExoPlayer.Builder(ctx, sound).setMediaSourceFactory(Sources.factory)
            .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(30_000, 60_000, 500, 1_500).build())
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true).setWakeMode(C.WAKE_MODE_NETWORK).setSkipSilenceEnabled(Store.settings.skipSilence).build()
        exo.audioSessionId = ctx.getSystemService(AudioManager::class.java).generateAudioSessionId()
        exo.addListener(object : Player.Listener {
            override fun onEvents(p: Player, e: Player.Events) {
                if (official != null) { going = p.playWhenReady && official?.ended != true && problem == null; return }
                playing = p.isPlaying
                if (playing) skipped = 0
                if (p.playWhenReady && !going) PlaybackService.wake(Store.ctx)
                going = p.playWhenReady && p.playbackState != Player.STATE_ENDED
                loading = p.playbackState == Player.STATE_BUFFERING && p.playWhenReady
                if (p.playbackState == Player.STATE_READY) problem = null
                tick()
            }
            override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                index = exo.currentMediaItemIndex
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && sleepAt == -1L) { sleepAt = 0; exo.pause() }
                changed()
            }
            override fun onVideoSizeChanged(v: VideoSize) { if (v.height > 0) ratio = v.width * v.pixelWidthHeightRatio / v.height }
            override fun onPlayWhenReadyChanged(on: Boolean, reason: Int) { official?.hold(on); Party.turned(on) }
            override fun onPlayerError(e: PlaybackException) = failed(e)
            override fun onPlaybackStateChanged(s: Int) { if (s == Player.STATE_ENDED && queue.isNotEmpty()) grow(true) }
        })
        equalize()
        Store.scope.launch {
            var n = 0
            while (isActive) {
                attend()
                if (exo.isPlaying) {
                    if (n % 40 == 39) tries = 0
                    tick()
                    count()
                    if (n++ % 40 == 0) keep()
                    // it didn't come the first time
                    if (n % 100 == 0 && queue.size - index < 3) grow()
                    if (sleepAt > 0 && System.currentTimeMillis() > sleepAt) { sleepAt = 0; exo.pause() }
                }
                delay(if (Store.fast) 400 else 200)
            }
        }
    }

    /** Listened to, once it got on for a while */
    private fun count() { val s = song ?: return; if (queue[index].key != counted && (at > 30 || length > 0 && at > length / 2)) { counted = queue[index].key; Store.heard(s) } }

    /** YouTube's own player has the song, as YouTube wouldn't hand out the file. The player here keeps the queue and what's wished for; that one does it. */
    var official by mutableStateOf<OfficialPlayer?>(null); private set
    private var over = false
    private var noted = 0.0
    private var failed: OfficialPlayer? = null
    private fun theirs(s: Song) = Official.near && Store.online && !s.local && Downloads.find(s.id)?.done != true
    private fun prep() { if (official == null) exo.prepare() }

    private fun give(from: Double) {
        val s = song ?: return
        android.util.Log.i("LumiMusic", "pemutar resmi: ${s.id} dari $from")
        problem = null; tries = 0; playing = false; loading = true; slow = false; over = false; stuckAt = 0
        official = OfficialPlayer(videos[s.id] ?: s.id, from, false, ::heard).also { if (speed != 1f) it.speed(speed); it.hold(exo.playWhenReady) }
        at = from; going = exo.playWhenReady
        exo.stop()
    }

    private fun heard(o: OfficialPlayer) {
        if (official !== o) return
        val s = song ?: return
        o.problem?.let { if (failed !== o) { failed = o; barred(o, s, it) }; return }
        playing = o.playing; loading = o.going && !o.ready; at = o.at; if (o.length > 0) length = o.length
        if (exo.playWhenReady != o.going) exo.playWhenReady = o.going
        going = o.going && !o.ended
        if (playing) {
            skipped = 0; count()
            if (kotlin.math.abs(at - noted) > 10) { noted = at; keep() }
            if (sleepAt > 0 && System.currentTimeMillis() > sleepAt) { sleepAt = 0; exo.pause() }
        }
        val now = o.ended && !over
        over = o.ended
        if (now) when {
            sleepAt == -1L -> { sleepAt = 0; exo.pause() }
            exo.repeatMode == Player.REPEAT_MODE_ONE -> o.seek(0.0)
            after >= 0 -> exo.seekTo(after, 0)
            else -> grow(true)
        }
    }

    /** YouTube's player can't either. Many recordings may only be shown on YouTube, while the song's video may be shown anywhere. */
    private fun barred(o: OfficialPlayer, s: Song, why: String) {
        playing = false; loading = false
        if (o.barred && !s.video && s.id !in videos) {
            loading = true
            Store.scope.launch {
                val v = withContext(Dispatchers.IO) { runCatching { Music.clipOf(s) }.getOrNull() }
                if (official !== o) return@launch
                if (v != null && v.id != o.id) { videos[s.id] = v.id; give(o.at) } else { loading = false; stop(s, why) }
            }
        } else stop(s, why)
    }
    private fun stop(s: Song, why: String) {
        if (exo.playWhenReady && skipped < 2 && upNext != null) { skipped++; say("${s.title} dilewati: $why"); exo.seekTo(after, 0); return }
        skipped = 0; going = false; problem = why
    }

    private fun tick() {
        official?.let { at = it.at; length = if (it.length > 0) it.length else song?.length ?: 0.0; return }
        at = exo.currentPosition.coerceAtLeast(0) / 1000.0
        length = exo.duration.takeIf { it != C.TIME_UNSET }?.div(1000.0) ?: song?.length ?: 0.0
        // as loud as the others, and softly in and out
        val s = Store.settings
        val gain = if (s.even) 10.0.pow(-((song?.let { loud[it.id] } ?: 0.0).coerceIn(0.0, 14.0)) / 20) else 1.0
        val edge = if (s.fade > 0 && length > s.fade * 3) minOf(1.0, (at + 0.2) / s.fade, (length - at) / s.fade).coerceIn(0.0, 1.0) else 1.0
        val v = (gain * edge).toFloat()
        if (kotlin.math.abs(exo.volume - v) > 0.004f) exo.volume = v
    }

    /** Loading, and nothing comes: said after some seconds, and after more of them another address is tried. */
    private fun attend() {
        val now = System.currentTimeMillis()
        val waits = exo.playbackState == Player.STATE_BUFFERING && exo.playWhenReady && problem == null
        if (!waits || exo.totalBufferedDuration != loaded || stuckAt == 0L) { stuckAt = if (waits) now else 0; loaded = exo.totalBufferedDuration }
        val long = if (stuckAt == 0L) 0 else now - stuckAt
        if (slow != long > 5_000) slow = long > 5_000
        if (long > 18_000) { stuckAt = 0; song?.let { YouTube.refused(it.id) }; again("Terlalu lama memuat. Coba lagi") }
    }

    /** Where the player is now, for what moves with the song. */
    fun here() = official?.at ?: (exo.currentPosition / 1000.0)

    /** What was left is there again, paused. */
    fun restore() {
        if (queue.isNotEmpty()) return
        val l = Store.left()
        if (l.songs.isNotEmpty()) { val extra = l.extra.toSet(); put(l.songs, l.index.coerceIn(l.songs.indices), l.at); queue = queue.mapIndexed { i, q -> Queued(q.key, q.song, i in extra) }; repeat = l.repeat; exo.repeatMode = l.repeat; from = l.from; chosen(l.lone); exo.playWhenReady = false }
    }
    /** It plays, or is about to */
    val busy get() = queue.isNotEmpty() && exo.playWhenReady && exo.playbackState != Player.STATE_ENDED

    fun keep() { if (queue.isNotEmpty()) {
        // whole, as long as that's reasonable: it may be going round
        val a = if (queue.size <= 600) 0 else (index - 20).coerceAtLeast(0)
        val q = queue.subList(a, minOf(queue.size, a + 600))
        Store.leave(Left(q.map { it.song }, index - a, at, from, lone, q.indices.filter { q[it].extra }, repeat))
    } }

    private fun item(s: Song, watch: Boolean = false): MediaItem = MediaItem.Builder().setMediaId(s.id).setUri(if (watch) "lumi://video/${videos[s.id] ?: s.id}" else "lumi://song/${Uri.encode(s.id)}")
        .setMediaMetadata(MediaMetadata.Builder().setTitle(s.title).setArtist(s.by).setAlbumTitle(s.album?.name).setIsPlayable(true).setIsBrowsable(false)
            .setArtworkUri((Downloads.find(s.id)?.art()?.takeIf { it.exists() }?.let(Uri::fromFile)) ?: s.cover?.let { Uri.parse(sized(it, 544)) }).build()).build()

    private fun put(songs: List<Song>, start: Int, from: Double = 0.0) {
        queue = songs.map { Queued(counter++, it) }
        index = start; shuffled = false; watching = false; problem = null; tries = 0
        official = null
        exo.setMediaItems(songs.map { item(it) }, start, (from * 1000).toLong())
        prep()
        changed()
    }

    // ---------- what to play ----------

    /** These songs from one of them on. `radio`: like ones follow when they end. */
    fun play(songs: List<Song>, start: Int = 0, name: String = "", shuffle: Boolean = false, rest: String? = null) {
        if (songs.isEmpty() || !Party.mayPick(listOf(songs[start.coerceIn(songs.indices)]))) return
        growing?.cancel(); more = null; list = null
        from = name
        val all = if (shuffle) songs.shuffled() else songs
        put(all, if (shuffle) 0 else start.coerceIn(all.indices)); chosen(all.size == 1)
        shuffled = false
        exo.play()
        if (rest != null) { growing?.cancel(); shuffleRest = shuffle; fill(rest) }
    }

    /** What the host of a room plays. */
    fun follow(s: Song, at: Double, on: Boolean) { growing?.cancel(); more = null; list = null; from = "Dengar bersama"; put(listOf(s), 0, at); chosen(true); exo.playWhenReady = on }

    /** One song. What goes with it follows, if that's set. */
    fun one(s: Song) = begin(s, false)
    /** Its radio, asked for outright. */
    fun radio(s: Song) = begin(s, true)
    private fun begin(s: Song, radio: Boolean) {
        if (!Party.mayPick(listOf(s))) return
        if (s.local) return play(listOf(s), 0, "File di HP")
        val goes = radio || Store.settings.radio
        growing?.cancel(); more = null; list = if (goes) "RDAMVM${s.id}" else null
        from = if (goes) "Radio ${s.title}" else s.title
        if (song?.id == s.id && problem == null) { if (index + 1 < queue.size) cut(index + 1); if (exo.playbackState == Player.STATE_ENDED) exo.seekTo(index, 0) } else put(listOf(s), 0)
        chosen(true, radio); exo.play()
        // a link gives no name, so that is asked for in any case
        if (goes || s.length <= 0) growing = Store.scope.launch {
            runCatching { withContext(Dispatchers.IO) { Music.radio(s.id) } }.onSuccess { f -> if (goes && followed) { more = f.more; append(f.songs.filter { it.id != s.id }, true) }; if (s.length <= 0) f.songs.firstOrNull { it.id == s.id }?.let { known -> refresh(known) } }
        }
    }

    /** A list of YouTube Music by its id, as the play button on a tile does. */
    fun list(id: String, name: String, song: String? = null, shuffle: Boolean = false) {
        if (!Party.mayList()) return
        growing?.cancel(); more = null; list = id
        loading = true
        growing = Store.scope.launch {
            runCatching { withContext(Dispatchers.IO) { Music.follow(song, id, if (id.startsWith("RDAO")) "wAEB8gECGAE%3D" else "wAEB") } }.onSuccess { f ->
                if (f.songs.isEmpty()) { loading = false; say("Daftar ini belum bisa diputar"); return@onSuccess }
                more = f.more; from = name
                put(if (shuffle) f.songs.shuffled() else f.songs, 0); chosen(f.songs.size == 1, id.startsWith("RD") && !id.startsWith("RDCLAK")); exo.play()
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; loading = false; say(whyNot(it)) }
        }
    }

    /** A line at the bottom of the screen, shortly. */
    var notice by mutableStateOf<String?>(null)
    fun say(text: String) { notice = text }

    /** The song's own details from its queue, where a link gave only its id. */
    private fun refresh(s: Song) { val i = queue.indexOfFirst { it.song.id == s.id }; if (i >= 0) { queue = queue.mapIndexed { n, q -> if (n == i) Queued(q.key, s, q.extra) else q }; exo.replaceMediaItem(i, item(s, watching && i == index)) } }

    private fun append(songs: List<Song>, extra: Boolean = false) { if (songs.isEmpty()) return; queue = queue + songs.map { Queued(counter++, it, extra) }; exo.addMediaItems(songs.map { item(it) }) }

    /** "Repeat all" is about what was chosen: what the radio put behind it goes, or the end would never come. */
    private fun trim() {
        val keep = rounds(queue, index)
        if (keep.size == queue.size) return
        val out = queue.indices.filter { queue[it].extra && it != index }
        val now = queue.getOrNull(index)?.key
        queue = keep
        index = keep.indexOfFirst { it.key == now }.coerceAtLeast(0)
        out.asReversed().forEach(exo::removeMediaItem)
    }

    /** The rest of a long list, which comes in parts, so that it's played and repeated whole. */
    private fun fill(first: String) {
        growing = Store.scope.launch {
            var token: String? = first; var n = 0
            while (token != null && n++ < 30) {
                val (songs, next) = withContext(Dispatchers.IO) { runCatching { Music.songsMore(token!!) } }.getOrNull() ?: break
                val there = queue.mapTo(HashSet()) { it.song.id }
                append(songs.filter { it.id !in there }.let { if (shuffleRest) it.shuffled() else it })
                token = next?.takeIf { it != token }
            }
        }
    }
    private var shuffleRest = false

    /** More songs like these when the end is near. */
    private fun grow(ended: Boolean = false) {
        if (growing?.isActive == true || !Store.online || Party.guest) return
        val token = more.takeIf { followed || !similar }
        // going round, only what the list itself still has
        if (repeat != Player.REPEAT_MODE_OFF && (token == null || similar)) return
        val own = token != null && !similar
        val last = queue.lastOrNull()?.song ?: return
        if (token == null && (!followed || last.local)) return
        growing = Store.scope.launch {
            runCatching { withContext(Dispatchers.IO) { if (token != null) Music.followMore(token, list) else { list = "RDAMVM${last.id}"; Music.radio(last.id) } } }.onSuccess { f ->
                val there = queue.takeLast(120).mapTo(HashSet()) { it.song.id }
                more = f.more?.takeIf { it != token }
                // a link's song whose name couldn't be asked before
                queue.firstOrNull { it.song.length <= 0 && it.song.artists.isEmpty() }?.let { q -> f.songs.firstOrNull { it.id == q.song.id }?.let(::refresh) }
                val was = queue.size
                // turned on while it was asked for
                if (!own && (repeat != Player.REPEAT_MODE_OFF || !followed)) return@onSuccess
                append(f.songs.filter { it.id !in there }, !own)
                if ((ended || exo.playbackState == Player.STATE_ENDED && exo.playWhenReady) && queue.size > was) { exo.seekTo(was, 0); prep(); exo.play() }
            }
        }
    }

    /** The radio was turned on or off while it plays. */
    fun retune() {
        if (queue.isEmpty()) return
        // a setting never starts music that had come to its end
        if (followed) { if (queue.size - index < 6 && exo.playbackState != Player.STATE_ENDED) grow(); return }
        if (similar) { growing?.cancel(); more = null; list = null; if (single) from = song?.title.orEmpty() }
        trim()
    }

    fun next(songs: List<Song>) { if (!Party.mayPick(songs, "next")) return; alone(false); if (queue.isEmpty()) return play(songs); val i = index + 1; queue = queue.take(i) + songs.map { Queued(counter++, it) } + queue.drop(i); exo.addMediaItems(i, songs.map { item(it) }); say(if (songs.size == 1) "Diputar setelah ini" else "${songs.size} lagu diputar setelah ini") }
    fun later(songs: List<Song>) { if (!Party.mayPick(songs, "later")) return; alone(false); if (queue.isEmpty()) return play(songs); append(songs); say(if (songs.size == 1) "Ditambahkan ke antrean" else "${songs.size} lagu ditambahkan ke antrean") }
    private fun cut(at: Int) { queue = queue.take(at); exo.removeMediaItems(at, exo.mediaItemCount) }
    fun remove(key: Long) { val i = queue.indexOfFirst { it.key == key }; if (i < 0) return; if (queue.size == 1) return close(); queue = queue.filter { it.key != key }; exo.removeMediaItem(i); index = exo.currentMediaItemIndex }
    fun move(from: Int, to: Int) { if (from == to || from !in queue.indices || to !in queue.indices) return; queue = queue.toMutableList().apply { add(to, removeAt(from)) }; exo.moveMediaItem(from, to); index = exo.currentMediaItemIndex }
    fun clearUpcoming() { more = null; cut(index + 1) }

    /** Mixes what comes, and puts it back in its order. The song that plays isn't touched. */
    fun shuffle() {
        val head = queue.take(index + 1)
        val rest = queue.drop(index + 1)
        val new = if (!shuffled) { before = rest.map { it.key }; rest.shuffled() } else { val place = before.withIndex().associate { it.value to it.index }; rest.sortedBy { place[it.key] ?: Int.MAX_VALUE } }
        shuffled = !shuffled
        queue = head + new
        exo.replaceMediaItems(index + 1, exo.mediaItemCount, new.map { item(it.song) })
    }
    fun turnRepeat() { repeat = if (lone) { if (repeat == Player.REPEAT_MODE_OFF) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF } else when (repeat) { Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL; Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE; else -> Player.REPEAT_MODE_OFF }; exo.repeatMode = repeat; if (repeat == Player.REPEAT_MODE_ALL) trim() }

    // ---------- what the buttons do ----------

    fun toggle() { if (!Party.mayToggle()) return; if (problem != null) return retry(); official?.let { if (it.ended) { it.seek(0.0); exo.play(); return } }; if (exo.playbackState == Player.STATE_ENDED) { exo.seekTo(index, 0); exo.play(); return }; if (exo.playWhenReady) { exo.pause(); keep() } else { if (exo.playbackState == Player.STATE_IDLE) prep(); exo.play() } }
    fun seek(to: Double) { if (!Party.may("seek", to)) return; official?.let { it.seek(to.coerceAtLeast(0.0)); at = to; return }; exo.seekTo((to * 1000).toLong().coerceAtLeast(0)); at = to; tick() }
    fun jump(i: Int) { if (i in queue.indices) { tries = 0; problem = null; exo.seekTo(i, 0); prep(); exo.play() } }
    fun forward() { if (!Party.may("forward")) return; if (exo.hasNextMediaItem()) { exo.seekToNextMediaItem(); if (problem != null) { problem = null; prep() }; exo.play() } }
    /** Back to its start, and from there to the one before. */
    fun back() { if (!Party.may("back")) return; if (at > 4 || !exo.hasPreviousMediaItem()) seek(0.0) else backOne() }
    fun backOne() { if (!Party.may("back")) return; if (exo.hasPreviousMediaItem()) { exo.seekToPreviousMediaItem(); if (problem != null) { problem = null; prep() } } }
    fun go(speed: Float, pitch: Float) { this.speed = speed; this.pitch = pitch; official?.speed(speed); exo.playbackParameters = PlaybackParameters(speed, pitch) }
    fun skipSilence(on: Boolean) { Store.set { it.copy(skipSilence = on) }; exo.skipSilenceEnabled = on }

    private fun changed() {
        val key = queue.getOrNull(index)?.key
        // the same song with or without its picture
        if (key == shown && key != null) return tick()
        shown = key ?: -1
        tries = 0; lyrics = null; related = null
        val s = song ?: return
        if (watching && key != watched) {
            watching = false
            // left behind, it's a mere song again
            queue.indexOfFirst { it.key == watched }.let { i -> if (i >= 0 && i != index) exo.replaceMediaItem(i, item(queue[i].song)) }
        }
        if (theirs(s)) give(exo.currentPosition / 1000.0) else if (official != null) { official = null; playing = false; exo.prepare() }
        if (repeat == Player.REPEAT_MODE_ALL) trim()
        if (queue.size - index < 6 && exo.playWhenReady) grow()
        tick(); keep()
        if (s.local || official != null) return
        Store.scope.launch {
            // how loud it is comes with its address; and the next one's is known before it's needed
            loud[s.id] ?: withContext(Dispatchers.IO) { var n = 0; while (n++ < 20 && YouTube.known(s.id) == null) delay(500); YouTube.known(s.id)?.loud }?.let { loud[s.id] = it; if (song?.id == s.id) tick() }
            upNext?.takeIf { !it.local && Downloads.find(it.id)?.done != true && exo.playWhenReady }?.let { n -> withContext(Dispatchers.IO) { runCatching { YouTube.peek(n.id) } } }
        }
    }

    private fun failed(e: PlaybackException) {
        // the picture isn't worth the song
        if (watching) { say("Videonya belum bisa diputar"); return watch(false) }
        // at its end it's the next one that failed, while it was got ready
        if (length > 0 && length - exo.currentPosition / 1000.0 < 8 && upNext != null && exo.repeatMode != Player.REPEAT_MODE_ONE) { exo.seekTo(after, 0); exo.prepare(); return }
        val why = generateSequence<Throwable>(e) { it.cause }.firstOrNull { it is IOException && it.message != null && it.cause == null } ?: e
        val said = whyNot(why).ifEmpty { "Lagu ini belum bisa diputar" }
        android.util.Log.w("LumiMusic", "failed ${song?.id} ${e.errorCodeName}: $why")
        again(said, e)
    }
    /** Once more from the same place; then the next song. */
    private fun again(said: String, e: Throwable? = null) {
        val s = song ?: return
        if (tries < 1 && Store.online) { tries++; YouTube.forget(s.id); val p = exo.currentPosition; exo.stop(); exo.seekTo(index, p); exo.prepare(); return }
        if (Store.online && !s.local && (e == null || !Official.cut(e))) {
            if (e == null || said == com.vickvam.lumimusic.yt.DENIED || Official.refusal(e)) Official.refused()
            return give(exo.currentPosition / 1000.0)
        }
        // one song that can't be had doesn't stop the music; several in a row mean something else is wrong
        if (Store.online && exo.playWhenReady && skipped < 2 && upNext != null) { skipped++; say("${s.title} dilewati: $said"); tries = 0; exo.seekTo(after, 0); exo.prepare(); return }
        skipped = 0; exo.stop()
        problem = if (!Store.online) "Tidak ada koneksi internet" else said
    }
    /** From the start of all ways again, the app's own player first */
    fun retry() { tries = 0; problem = null; official = null; Official.trust(); song?.let { YouTube.forget(it.id) }; exo.prepare(); exo.play() }

    /** The song's video in place of its cover, on from the same moment; for a mere recording the official video is looked for. */
    fun watch(on: Boolean) {
        val s = song ?: return
        if (on == watching || s.local) return
        if (official != null) return say("Videonya sudah tampil di pemutar resmi YouTube")
        if (on && Party.code != null) return say("Videonya tidak ikut di Dengar bersama")
        fun swap() {
            val p = exo.currentPosition; val i = index
            watching = on; watched = if (on) queue[i].key else -1
            // put in and taken out, as the player would keep a source it thinks is the same
            exo.addMediaItem(i + 1, item(s, on)); exo.removeMediaItem(i)
            exo.seekTo(i, p); exo.prepare()
        }
        if (!on || s.video || s.id in videos) return swap()
        if (lookingForVideo) return
        lookingForVideo = true
        Store.scope.launch {
            val v = withContext(Dispatchers.IO) { runCatching { Music.clipOf(s) } }
            lookingForVideo = false
            if (song?.id != s.id) return@launch
            v.getOrNull()?.let { videos[s.id] = it.id; swap() } ?: say(if (v.isFailure) whyNot(v.exceptionOrNull()) else "Lagu ini tidak punya video")
        }
    }

    /** Gone from the notification too. */
    fun close() { clear(); Store.leave(Left()) }
    private fun clear() { Party.leave(); growing?.cancel(); official = null; playing = false; going = false; loading = false; queue = emptyList(); index = 0; shown = -1; exo.stop(); exo.clearMediaItems(); expanded = false; watching = false; problem = null; more = null }

    // ---------- words and relatives ----------

    private var tabs: Pair<String, com.vickvam.lumimusic.yt.Follow>? = null
    private fun follow(id: String) = tabs?.takeIf { it.first == id }?.second ?: Music.follow(id, null).also { tabs = id to it }

    fun loadLyrics(again: Boolean = false) {
        val s = song ?: return
        if (lyrics != null && !again) return
        lyrics = null
        Store.scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Downloads.find(s.id)?.words()?.takeIf { it.exists() }?.let { Words.read(it.readText()) } ?: Words.of(if (s.length > 0) s else s.copy(length = length)) { if (s.local) null else follow(s.id).lyrics } } }
            if (song?.id == s.id) lyrics = r
        }
    }
    fun loadRelated() {
        val s = song ?: return
        if (related?.isSuccess == true || s.local) return
        related = null
        Store.scope.launch { val r = withContext(Dispatchers.IO) { runCatching { follow(s.id).related?.let { Music.page(it).shelves }.orEmpty() } }; if (song?.id == s.id) related = r }
    }

    // ---------- the equalizer ----------

    class Bands(val names: List<String>, val low: Int, val high: Int)
    var bands: Bands? = null; private set

    /** As the settings say. */
    fun equalize() {
        val s = Store.settings
        if (effects == null) effects = runCatching { Equalizer(0, exo.audioSessionId) to runCatching { BassBoost(0, exo.audioSessionId) }.getOrNull() }.getOrNull()
        val (eq, bass) = effects ?: return
        runCatching {
            if (bands == null) bands = Bands((0 until eq.numberOfBands).map { val hz = eq.getCenterFreq(it.toShort()) / 1000; if (hz >= 1000) "${hz / 1000} kHz" else "$hz Hz" }, eq.bandLevelRange[0].toInt(), eq.bandLevelRange[1].toInt())
            if (s.bands.isNotEmpty() && s.bands.size != eq.numberOfBands.toInt()) { Store.set { it.copy(bands = spread(it.bands, eq.numberOfBands.toInt())) }; return equalize() }
            eq.enabled = s.equalizer
            for (i in 0 until eq.numberOfBands) eq.setBandLevel(i.toShort(), (s.bands.getOrNull(i) ?: 0).coerceIn(bands!!.low, bands!!.high).toShort())
            bass?.enabled = s.equalizer && s.bass > 0
            if (s.bass > 0) bass?.setStrength(s.bass.toShort())
        }
    }
}

/** Levels of a phone with another number of bands, spread over these. */
fun spread(was: List<Int>, n: Int): List<Int> = if (was.isEmpty() || was.size == n) was else if (was.size == 1) List(n) { was[0] } else List(n) { i -> val x = i * (was.size - 1f) / (n - 1); val a = x.toInt().coerceAtMost(was.size - 2); (was[a] + (was[a + 1] - was[a]) * (x - a)).toInt() }

/** Keeps the music going in the background and shows its buttons in the notification, on the lock screen and on a headset. */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private val like = SessionCommand("suka", android.os.Bundle.EMPTY)

    companion object { fun wake(ctx: Context) { runCatching { ctx.startService(Intent(ctx, PlaybackService::class.java)) } } }

    private fun heart() = CommandButton.Builder(if (Now.song?.let { Store.isLiked(it.id) } == true) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED).setDisplayName("Suka").setSessionCommand(like).build()

    private inner class Calls : MediaSession.Callback {
        override fun onConnect(s: MediaSession, c: MediaSession.ControllerInfo): MediaSession.ConnectionResult = MediaSession.ConnectionResult.AcceptedResultBuilder(s)
            .setAvailableSessionCommands(MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon().add(like).build()).setMediaButtonPreferences(listOf(heart())).build()
        override fun onCustomCommand(s: MediaSession, c: MediaSession.ControllerInfo, command: SessionCommand, args: android.os.Bundle): ListenableFuture<SessionResult> {
            if (command.customAction == "suka") Now.song?.let { Store.toggleLike(it) }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    override fun onCreate() {
        super.onCreate()
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).putExtra("player", true), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        session = MediaSession.Builder(this, Now.exo).setSessionActivity(open).setCallback(Calls()).build().also(::addSession)
        watching = Store.scope.launch { androidx.compose.runtime.snapshotFlow { Now.song?.let { Store.isLiked(it.id) } }.collect { session?.setMediaButtonPreferences(listOf(heart())) } }
    }
    private var watching: Job? = null

    override fun onGetSession(info: MediaSession.ControllerInfo) = session
    override fun onTaskRemoved(rootIntent: Intent?) { if (Now.busy && Store.settings.afterClose && Now.official == null) Now.keep() else { Now.close(); pauseAllPlayersAndStopSelf() } }
    override fun onDestroy() { watching?.cancel(); session?.release(); session = null; super.onDestroy() }
}
