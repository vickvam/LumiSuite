package com.vickvam.lumimusic

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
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
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.vickvam.lumimusic.yt.Card
import com.vickvam.lumimusic.yt.Lyrics
import com.vickvam.lumimusic.yt.Music
import com.vickvam.lumimusic.yt.Shelf
import com.vickvam.lumimusic.yt.Song
import com.vickvam.lumimusic.yt.Words
import com.vickvam.lumimusic.yt.YouTube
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
    override fun addTransferListener(l: TransferListener) { files.addTransferListener(l); cached.addTransferListener(l) }

    override fun open(spec: DataSpec): Long {
        val id = spec.uri.lastPathSegment!!
        val picture = spec.uri.host == "video"
        fun with(d: DataSource, s: DataSpec): Long { on = d; return d.open(s) }
        if (!picture) {
            if (id.startsWith("file:")) return with(files, spec.buildUpon().setUri(Uri.parse("content://media/external/audio/media/" + id.removePrefix("file:"))).build())
            Downloads.find(id)?.takeIf { it.done && it.audio().exists() }?.let { return with(files, spec.buildUpon().setUri(Uri.fromFile(it.audio())).build()) }
            // the whole song is here already: no question to YouTube at all
            for (q in Quality.entries) { val key = "$id.$q"; val size = ContentMetadata.getContentLength(cache.getContentMetadata(key)); if (size > 0 && (q <= Store.quality || !Store.online) && cache.isCached(key, 0, size)) return with(cached, spec.buildUpon().setUri("https://cached.invalid/$id").setKey(key).build()) }
        }
        var n = 0
        while (true) {
            val a = YouTube.video(id)
            val q = Store.quality
            val url = if (picture) (a.pick(if (Store.onWifi) 720 else 480) ?: throw IOException("Lagu ini tidak punya video")).url else a.sound(q).url
            try { return with(cached, spec.buildUpon().setUri(Uri.parse(url)).setKey(if (picture) "$id.video.${Uri.parse(url).getQueryParameter("itag")}" else "$id.$q").build().withAdditionalHeaders(YouTube.headersFor(url))) }
            catch (e: IOException) {
                val code = generateSequence<Throwable>(e) { it.cause }.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()?.responseCode
                runCatching { on?.close() }
                // YouTube refuses an address now and then: another one is found
                if (code != 403 || n++ >= 2) throw e
                YouTube.refused(id)
            }
        }
    }
    override fun read(buffer: ByteArray, offset: Int, length: Int) = on!!.read(buffer, offset, length)
    override fun getUri(): Uri? = on?.uri
    override fun getResponseHeaders(): Map<String, List<String>> = on?.responseHeaders.orEmpty()
    override fun close() { on?.close(); on = null }
}

@OptIn(UnstableApi::class)
object Sources {
    lateinit var cache: SimpleCache; private set
    private lateinit var progressive: ProgressiveMediaSource.Factory

    fun start(ctx: Context) {
        cache = SimpleCache(File(ctx.cacheDir, "lagu"), LeastRecentlyUsedCacheEvictor(Store.settings.cache * 1_000_000L), StandaloneDatabaseProvider(ctx))
        val http = OkHttpDataSource.Factory(YouTube.net as okhttp3.Call.Factory)
        val cached = CacheDataSource.Factory().setCache(cache).setUpstreamDataSourceFactory { Parts(http.createDataSource()) }.setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val files = DefaultDataSource.Factory(ctx)
        progressive = ProgressiveMediaSource.Factory({ Stream(files.createDataSource(), cached.createDataSource(), cache) })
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
    val kept get() = cache.cacheSpace
    fun forget() { cache.keys.toList().forEach { runCatching { cache.removeResource(it) } } }
}

/** A song in the queue; the same one can stand there twice, so each place has a number. */
class Queued(val key: Long, val song: Song)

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
    var at by mutableDoubleStateOf(0.0); private set
    var length by mutableDoubleStateOf(0.0); private set
    var repeat by mutableIntStateOf(Player.REPEAT_MODE_OFF); private set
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
    val upNext: Song? get() = queue.getOrNull(index + 1)?.song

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
    private var before: List<Long> = emptyList()
    private val loud = HashMap<String, Double>()
    private val videos = HashMap<String, String>()
    private var effects: Pair<Equalizer, BassBoost?>? = null

    fun start(ctx: Context) {
        exo = ExoPlayer.Builder(ctx).setMediaSourceFactory(Sources.factory)
            .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(30_000, 60_000, 500, 1_500).build())
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true).setWakeMode(C.WAKE_MODE_NETWORK).setSkipSilenceEnabled(Store.settings.skipSilence).build()
        exo.audioSessionId = ctx.getSystemService(AudioManager::class.java).generateAudioSessionId()
        exo.addListener(object : Player.Listener {
            override fun onEvents(p: Player, e: Player.Events) {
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
            override fun onPlayerError(e: PlaybackException) = failed(e)
            override fun onPlaybackStateChanged(s: Int) { if (s == Player.STATE_ENDED && queue.isNotEmpty() && Store.settings.radio) grow(true) }
        })
        equalize()
        val l = Store.left()
        if (l.songs.isNotEmpty()) { put(l.songs, l.index.coerceIn(l.songs.indices), l.at); from = l.from; exo.playWhenReady = false }
        Store.scope.launch {
            var n = 0
            while (isActive) {
                if (exo.isPlaying) {
                    tick()
                    val s = song
                    if (s != null && queue[index].key != counted && (at > 30 || length > 0 && at > length / 2)) { counted = queue[index].key; Store.heard(s) }
                    if (n++ % 40 == 0) keep()
                    // it didn't come the first time
                    if (n % 100 == 0 && queue.size - index < 3) grow()
                    if (sleepAt > 0 && System.currentTimeMillis() > sleepAt) { sleepAt = 0; exo.pause() }
                }
                delay(if (Store.fast) 400 else 200)
            }
        }
    }

    private fun tick() {
        at = exo.currentPosition.coerceAtLeast(0) / 1000.0
        length = exo.duration.takeIf { it != C.TIME_UNSET }?.div(1000.0) ?: song?.length ?: 0.0
        // as loud as the others, and softly in and out
        val s = Store.settings
        val gain = if (s.even) 10.0.pow(-((song?.let { loud[it.id] } ?: 0.0).coerceIn(0.0, 14.0)) / 20) else 1.0
        val edge = if (s.fade > 0 && length > s.fade * 3) minOf(1.0, (at + 0.2) / s.fade, (length - at) / s.fade).coerceIn(0.0, 1.0) else 1.0
        val v = (gain * edge).toFloat()
        if (kotlin.math.abs(exo.volume - v) > 0.004f) exo.volume = v
    }

    fun keep() { Store.leave(Left(queue.map { it.song }.let { q -> val a = (index - 20).coerceAtLeast(0); q.subList(a, minOf(q.size, a + 200)) }, minOf(index, 20), at, from)) }

    private fun item(s: Song, watch: Boolean = false): MediaItem = MediaItem.Builder().setMediaId(s.id).setUri(if (watch) "lumi://video/${videos[s.id] ?: s.id}" else "lumi://song/${Uri.encode(s.id)}")
        .setMediaMetadata(MediaMetadata.Builder().setTitle(s.title).setArtist(s.by).setAlbumTitle(s.album?.name).setIsPlayable(true).setIsBrowsable(false)
            .setArtworkUri((Downloads.find(s.id)?.art()?.takeIf { it.exists() }?.let(Uri::fromFile)) ?: s.cover?.let { Uri.parse(sized(it, 544)) }).build()).build()

    private fun put(songs: List<Song>, start: Int, from: Double = 0.0) {
        queue = songs.map { Queued(counter++, it) }
        index = start; shuffled = false; watching = false; problem = null; tries = 0
        exo.setMediaItems(songs.map { item(it) }, start, (from * 1000).toLong())
        exo.prepare()
        changed()
    }

    // ---------- what to play ----------

    /** These songs from one of them on. `radio`: like ones follow when they end. */
    fun play(songs: List<Song>, start: Int = 0, name: String = "", shuffle: Boolean = false) {
        if (songs.isEmpty()) return
        growing?.cancel(); more = null; list = null
        from = name
        val all = if (shuffle) songs.shuffled() else songs
        put(all, if (shuffle) 0 else start.coerceIn(all.indices))
        shuffled = false
        exo.play()
    }

    /** One song, and after it what goes with it. */
    fun radio(s: Song) {
        if (s.local) return play(listOf(s), 0, "File di HP")
        growing?.cancel(); more = null; list = "RDAMVM${s.id}"
        from = "Radio ${s.title}"
        if (song?.id == s.id && problem == null) { if (index + 1 < queue.size) cut(index + 1); if (exo.playbackState == Player.STATE_ENDED) exo.seekTo(index, 0) } else put(listOf(s), 0)
        exo.play()
        growing = Store.scope.launch {
            runCatching { withContext(Dispatchers.IO) { Music.radio(s.id) } }.onSuccess { f -> more = f.more; append(f.songs.filter { it.id != s.id }); if (s.length <= 0) f.songs.firstOrNull { it.id == s.id }?.let { known -> refresh(known) } }
        }
    }

    /** A list of YouTube Music by its id, as the play button on a tile does. */
    fun list(id: String, name: String, song: String? = null, shuffle: Boolean = false) {
        growing?.cancel(); more = null; list = id
        loading = true
        growing = Store.scope.launch {
            runCatching { withContext(Dispatchers.IO) { Music.follow(song, id, if (id.startsWith("RDAO")) "wAEB8gECGAE%3D" else "wAEB") } }.onSuccess { f ->
                if (f.songs.isEmpty()) { loading = false; say("Daftar ini belum bisa diputar"); return@onSuccess }
                more = f.more; from = name
                put(if (shuffle) f.songs.shuffled() else f.songs, 0); exo.play()
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; loading = false; say(whyNot(it)) }
        }
    }

    /** A line at the bottom of the screen, shortly. */
    var notice by mutableStateOf<String?>(null)
    fun say(text: String) { notice = text }

    /** The song's own details from its queue, where a link gave only its id. */
    private fun refresh(s: Song) { val i = queue.indexOfFirst { it.song.id == s.id }; if (i >= 0) { queue = queue.mapIndexed { n, q -> if (n == i) Queued(q.key, s) else q }; exo.replaceMediaItem(i, item(s, watching && i == index)) } }

    private fun append(songs: List<Song>) { if (songs.isEmpty()) return; queue = queue + songs.map { Queued(counter++, it) }; exo.addMediaItems(songs.map { item(it) }) }

    /** More songs like these when the end is near. */
    private fun grow(ended: Boolean = false) {
        if (growing?.isActive == true || !Store.online) return
        val token = more
        val last = queue.lastOrNull()?.song ?: return
        if (token == null && (!Store.settings.radio || last.local)) return
        growing = Store.scope.launch {
            runCatching { withContext(Dispatchers.IO) { if (token != null) Music.followMore(token, list) else { list = "RDAMVM${last.id}"; Music.radio(last.id) } } }.onSuccess { f ->
                val there = queue.takeLast(120).mapTo(HashSet()) { it.song.id }
                more = f.more?.takeIf { it != token }
                val was = queue.size
                append(f.songs.filter { it.id !in there })
                if (ended && queue.size > was) { exo.seekTo(was, 0); exo.prepare(); exo.play() }
            }
        }
    }

    fun next(songs: List<Song>) { if (queue.isEmpty()) return play(songs); val i = index + 1; queue = queue.take(i) + songs.map { Queued(counter++, it) } + queue.drop(i); exo.addMediaItems(i, songs.map { item(it) }); say(if (songs.size == 1) "Diputar setelah ini" else "${songs.size} lagu diputar setelah ini") }
    fun later(songs: List<Song>) { if (queue.isEmpty()) return play(songs); append(songs); say(if (songs.size == 1) "Ditambahkan ke antrean" else "${songs.size} lagu ditambahkan ke antrean") }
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
    fun turnRepeat() { repeat = when (repeat) { Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL; Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE; else -> Player.REPEAT_MODE_OFF }; exo.repeatMode = repeat }

    // ---------- what the buttons do ----------

    fun toggle() { if (problem != null) return retry(); if (exo.playbackState == Player.STATE_ENDED) { exo.seekTo(index, 0); exo.play(); return }; if (exo.playWhenReady) { exo.pause(); keep() } else { if (exo.playbackState == Player.STATE_IDLE) exo.prepare(); exo.play() } }
    fun seek(to: Double) { exo.seekTo((to * 1000).toLong().coerceAtLeast(0)); at = to; tick() }
    fun jump(i: Int) { if (i in queue.indices) { tries = 0; problem = null; exo.seekTo(i, 0); exo.prepare(); exo.play() } }
    fun forward() { if (exo.hasNextMediaItem()) { exo.seekToNextMediaItem(); if (problem != null) { problem = null; exo.prepare() }; exo.play() } }
    /** Back to its start, and from there to the one before. */
    fun back() { if (at > 4 || !exo.hasPreviousMediaItem()) seek(0.0) else backOne() }
    fun backOne() { if (exo.hasPreviousMediaItem()) { exo.seekToPreviousMediaItem(); if (problem != null) { problem = null; exo.prepare() } } }
    fun go(speed: Float, pitch: Float) { this.speed = speed; this.pitch = pitch; exo.playbackParameters = PlaybackParameters(speed, pitch) }
    fun skipSilence(on: Boolean) { Store.set { it.copy(skipSilence = on) }; exo.skipSilenceEnabled = on }

    private fun changed() {
        tries = 0; lyrics = null; related = null
        val s = song ?: return
        if (watching && exo.currentMediaItem?.localConfiguration?.uri?.host != "video") watching = false
        if (queue.size - index < 6 && exo.playWhenReady) grow()
        tick(); keep()
        if (s.local) return
        Store.scope.launch {
            // how loud it is comes with its address; and the next one's is known before it's needed
            loud[s.id] ?: withContext(Dispatchers.IO) { var n = 0; while (n++ < 20 && YouTube.known(s.id) == null) delay(500); YouTube.known(s.id)?.loud }?.let { loud[s.id] = it; if (song?.id == s.id) tick() }
            upNext?.takeIf { !it.local && Downloads.find(it.id)?.done != true && exo.playWhenReady }?.let { n -> withContext(Dispatchers.IO) { runCatching { YouTube.peek(n.id) } } }
        }
    }

    private fun failed(e: PlaybackException) {
        val s = song ?: return
        if (tries < 2 && Store.online) { tries++; YouTube.forget(s.id); val p = exo.currentPosition; exo.seekTo(index, p); exo.prepare(); return }
        val why = generateSequence<Throwable>(e) { it.cause }.firstOrNull { it is IOException && it.message != null && it.cause == null } ?: e
        val said = whyNot(why).ifEmpty { "Lagu ini belum bisa diputar" }
        // one song that can't be had doesn't stop the music; several in a row mean something else is wrong
        if (Store.online && exo.playWhenReady && skipped < 2 && upNext != null) { skipped++; say("${s.title} dilewati: $said"); tries = 0; exo.seekTo(index + 1, 0); exo.prepare(); return }
        skipped = 0
        problem = if (!Store.online) "Tidak ada koneksi internet" else said
    }
    fun retry() { tries = 0; problem = null; song?.let { YouTube.forget(it.id) }; exo.prepare(); exo.play() }

    /** The song's video in place of its cover, on from the same moment; for a mere recording the official video is looked for. */
    fun watch(on: Boolean) {
        val s = song ?: return
        if (on == watching || s.local) return
        fun swap() { val p = exo.currentPosition; watching = on; exo.replaceMediaItem(index, item(s, on)); exo.seekTo(index, p); exo.prepare() }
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
    fun close() { growing?.cancel(); exo.stop(); exo.clearMediaItems(); queue = emptyList(); index = 0; expanded = false; watching = false; problem = null; more = null; Store.leave(Left()) }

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

    /** As the settings say. Some phones have none. */
    fun equalize() {
        val s = Store.settings
        if (effects == null) effects = runCatching { Equalizer(0, exo.audioSessionId) to runCatching { BassBoost(0, exo.audioSessionId) }.getOrNull() }.getOrNull()
        val (eq, bass) = effects ?: return
        runCatching {
            if (bands == null) bands = Bands((0 until eq.numberOfBands).map { val hz = eq.getCenterFreq(it.toShort()) / 1000; if (hz >= 1000) "${hz / 1000} kHz" else "$hz Hz" }, eq.bandLevelRange[0].toInt(), eq.bandLevelRange[1].toInt())
            eq.enabled = s.equalizer
            for (i in 0 until eq.numberOfBands) eq.setBandLevel(i.toShort(), (s.bands.getOrNull(i) ?: 0).coerceIn(bands!!.low, bands!!.high).toShort())
            bass?.enabled = s.equalizer && s.bass > 0
            if (s.bass > 0) bass?.setStrength(s.bass.toShort())
        }
    }
}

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
    override fun onTaskRemoved(rootIntent: Intent?) { Now.keep(); if (!Now.exo.playWhenReady || !Store.settings.afterClose) { Now.exo.pause(); stopSelf() } }
    override fun onDestroy() { watching?.cancel(); session?.release(); session = null; super.onDestroy() }
}
