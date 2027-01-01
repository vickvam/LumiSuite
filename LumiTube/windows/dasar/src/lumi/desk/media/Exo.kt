package lumi.desk.media

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onSizeChanged
import lumi.desk.Context
import lumi.desk.Log
import lumi.desk.Uri
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import javax.swing.SwingUtilities
import kotlin.math.cbrt

// The part of Media3's player that the shared sources speak with, played by mpv. Used on the main thread, like the original.

object C { const val TIME_UNSET = Long.MIN_VALUE + 1; const val USAGE_MEDIA = 1; const val AUDIO_CONTENT_TYPE_MOVIE = 3; const val AUDIO_CONTENT_TYPE_MUSIC = 2; const val WAKE_MODE_NETWORK = 2 }

class MediaMetadata(val title: String?, val artist: String?, val artwork: Uri?) {
    class Builder { private var t: String? = null; private var a: String? = null; private var u: Uri? = null
        fun setTitle(s: String?) = apply { t = s }; fun setArtist(s: String?) = apply { a = s }; fun setAlbumTitle(s: String?) = this; fun setArtworkUri(x: Uri?) = apply { u = x }
        fun setIsPlayable(b: Boolean) = this; fun setIsBrowsable(b: Boolean) = this; fun setArtworkData(b: ByteArray, k: Int) = this
        fun build() = MediaMetadata(t, a, u) }
    companion object { const val PICTURE_TYPE_FRONT_COVER = 3 }
}
class MediaItem(val mediaId: String, val uri: Uri?, val mediaMetadata: MediaMetadata) {
    class Local(val uri: Uri)
    val localConfiguration get() = uri?.let(::Local)
    fun buildUpon() = Builder().setMediaId(mediaId).setUri(uri).setMediaMetadata(mediaMetadata)
    class Builder { private var i = ""; private var u: Uri? = null; private var m = MediaMetadata(null, null, null)
        fun setMediaId(s: String) = apply { i = s }; fun setUri(s: String?) = apply { u = s?.let(Uri::parse) }; fun setUri(x: Uri?) = apply { u = x }; fun setMediaMetadata(x: MediaMetadata) = apply { m = x }
        fun build() = MediaItem(i, u, m) }
}
/** What to play: a picture with its sound beside it, or one thing with both. `headers` only for a broadcast, which mpv fetches itself. */
class MediaSource(val main: Supply?, val sound: Supply?, val item: MediaItem, val live: String? = null, val headers: Map<String, String> = emptyMap())

class PlaybackException(message: String, override val cause: Throwable?) : Exception(message, cause) { val errorCodeName get() = message.orEmpty() }
val PlaybackException.code: Int? get() = generateSequence<Throwable>(this) { it.cause }.filterIsInstance<HttpRefused>().firstOrNull()?.code
class VideoSize(val width: Int, val height: Int, val pixelWidthHeightRatio: Float = 1f)
class PlaybackParameters(val speed: Float, val pitch: Float = 1f)

interface Player {
    class Events
    interface Listener {
        fun onEvents(player: Player, events: Events) {}
        fun onPlaybackStateChanged(state: Int) {}
        fun onRenderedFirstFrame() {}
        fun onVideoSizeChanged(v: VideoSize) {}
        fun onPlayerError(e: PlaybackException) {}
        fun onIsPlayingChanged(isPlaying: Boolean) {}
        fun onPlayWhenReadyChanged(on: Boolean, reason: Int) {}
        fun onMediaItemTransition(item: MediaItem?, reason: Int) {}
    }
    val isPlaying: Boolean; val playbackState: Int; val duration: Long; val playWhenReady: Boolean
    companion object {
        const val STATE_IDLE = 1; const val STATE_BUFFERING = 2; const val STATE_READY = 3; const val STATE_ENDED = 4
        const val REPEAT_MODE_OFF = 0; const val REPEAT_MODE_ONE = 1; const val REPEAT_MODE_ALL = 2
        const val MEDIA_ITEM_TRANSITION_REASON_AUTO = 1; const val MEDIA_ITEM_TRANSITION_REASON_SEEK = 2; const val PLAYBACK_SUPPRESSION_REASON_NONE = 0
    }
}
interface AnalyticsListener { class EventTime; fun onDroppedVideoFrames(t: EventTime, dropped: Int, elapsedMs: Long) {} }

/** How loud it is. On Windows this is the computer's own volume: made softer there, it's softer here, and the other way round.
 *  Without a sound device, and in the silent tests, it's the app's own. */
object Loud {
    var level by mutableFloatStateOf(1f); private set
    /** 1: silent, by the app or by Windows */
    var off by mutableIntStateOf(0); private set
    internal val players = java.util.concurrent.CopyOnWriteArrayList<ExoPlayer>()
    var keep: (Float) -> Unit = {}
    /** The level is Windows' own */
    var shared = false; private set
    private var mine = false; private var theirs = false; private var own = 1f; private var moved = 0L
    internal val part get() = if (mine) 0f else if (shared) 1f else level
    /** For what plays outside of this player, from 0 to 100 */
    val outside get() = if (off == 1) 0 else if (shared) 100 else (level * 100).toInt()
    private fun change() { off = if (mine || theirs) 1 else 0; players.forEach { it.loud() } }

    fun set(v: Float) {
        level = v.coerceIn(0f, 1f); mine = false; moved = System.currentTimeMillis()
        if (shared) { Master.ask(level, false); theirs = false } else { own = level; keep(level) }
        change()
    }
    fun start(v: Float) {
        level = v; own = v
        if (lumi.desk.isWindows && System.getProperty("lumi.diam") == null) Master.follow({ l, m -> SwingUtilities.invokeLater {
            // while it's being dragged here, what Windows says is already old
            if (System.currentTimeMillis() - moved > 350 || !shared) level = l
            theirs = m; shared = true; change()
        } }) { SwingUtilities.invokeLater { if (shared) { shared = false; theirs = false; level = own; change() } } }
    }
    fun mute() { if (off == 1) { mine = false; if (theirs) { theirs = false; Master.ask(mute = false) } } else mine = true; change() }
}

/** `buttons`: the media keys and Windows' own media panel steer this one. `find`: what an item of a queue is played from. */
class ExoPlayer(name: String, light: Boolean, small: Boolean = false, private val buttons: Boolean = false, private val find: ((MediaItem) -> MediaSource)? = null) : Player {
    val audioSessionId = 0
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<Player.Listener>()
    private val watchers = java.util.concurrent.CopyOnWriteArrayList<AnalyticsListener>()
    fun addListener(l: Player.Listener) { listeners += l }
    fun addAnalyticsListener(l: AnalyticsListener) { watchers += l }

    /** "next" or "previous" on the keyboard or a headset */
    var pressed: (String) -> Unit = {}

    private val mpv = Mpv(buildMap {
        put("vo", "libmpv"); put("hwdec", "d3d11va-copy,dxva2-copy"); put("terminal", "no"); put("config", "no"); put("ytdl", "no"); put("load-scripts", "no"); put("osc", "no"); put("osd-level", "0")
        put("input-default-bindings", "no"); put("input-vo-keyboard", "no"); put("idle", "yes"); put("keep-open", "yes"); put("keep-open-pause", "no"); put("pause", "yes")
        put("audio-display", "no"); put("sub-auto", "no"); put("audio-client-name", name); put("force-window", "no"); put("gapless-audio", "weak"); put("prefetch-playlist", "yes")
        put("cache", "yes"); put("demuxer-max-bytes", if (small) "10MiB" else if (light) "40MiB" else "120MiB"); put("demuxer-max-back-bytes", if (small) "4MiB" else "30MiB"); put("demuxer-readahead-secs", if (small) "12" else if (light) "30" else "70")
        put("network-timeout", "60"); put("cache-pause-wait", if (small) "0.5" else "1.5"); put("cache-pause-initial", "no"); put("sws-fast", "yes"); put("sws-scaler", "bilinear"); put("zimg-fast", "yes")
        put("vd-lavc-threads", if (small || light) "2" else "0"); put("volume-max", "100"); put("hr-seek", "yes"); put("media-controls", if (buttons) "yes" else "no")
        if (!lumi.desk.isWindows || System.getProperty("lumi.diam") != null) put("ao", "null")
    }, { s -> SwingUtilities.invokeLater { heard(s) } }, ::arrived)

    /** Next to the loudness of the app: for songs louder than others, and soft ends. Stands before the first use of it below, or that would find nothing here and make the player silent. */
    var volume = 1f; set(v) { field = v; loud() }
    init { Loud.players += this; loud(); if (buttons) for ((k, w) in listOf("NEXT" to "next", "PREV" to "previous", "PLAY" to "play", "PAUSE" to "pause", "PLAYPAUSE" to "toggle", "PLAYONLY" to "play", "PAUSEONLY" to "pause", "STOP" to "pause")) mpv.run("keybind", k, "script-message lumi $w") }

    // ---------- what it plays ----------

    private var items = mutableListOf<MediaItem>()
    private var single: MediaSource? = null
    private var on: MediaSource? = null
    private var entry = -1L
    private var ahead: Pair<MediaItem, Long>? = null
    private var aheadSource: MediaSource? = null
    var currentMediaItemIndex = 0; private set
    val mediaItemCount get() = items.size
    private var startAt = 0L
    private var alive = true

    private enum class Phase { Idle, Loading, Open }
    private var phase = Phase.Idle
    private var waits = false; private var seeking = false; private var over = false; private var restarted = false
    override var playWhenReady = false; set(v) { if (field == v) return; field = v; mpv.set("pause", if (v) "no" else "yes"); mark(); listeners.forEach { it.onPlayWhenReadyChanged(v, 1) }; tell() }
    private var pos = 0.0; private var posAt = 0L; private var long = 0.0; private var cached = 0.0
    private var rate = 1f
    val playbackSuppressionReason = Player.PLAYBACK_SUPPRESSION_REASON_NONE
    val currentLiveOffset get() = if (on?.live != null && long > 0) ((long - now()) * 1000).toLong().coerceAtLeast(0) else C.TIME_UNSET

    override val playbackState get() = when { phase == Phase.Idle -> Player.STATE_IDLE; over -> Player.STATE_ENDED; phase == Phase.Loading || waits || seeking || !restarted -> Player.STATE_BUFFERING; else -> Player.STATE_READY }
    override val isPlaying get() = playWhenReady && playbackState == Player.STATE_READY
    override val duration get() = if (long > 0) (long * 1000).toLong() else C.TIME_UNSET
    /** Between two messages of mpv the time goes on by itself, so what follows it moves evenly. */
    private fun now() = if (isPlaying) (pos + ((System.nanoTime() - posAt) / 1e9 * rate).coerceIn(0.0, 0.6)).let { if (long > 0) minOf(it, long) else it } else pos
    private fun mark() { pos = now(); posAt = System.nanoTime() }
    val currentPosition get() = (now() * 1000).toLong()
    val bufferedPosition get() = (maxOf(cached, pos) * 1000).toLong()
    val totalBufferedDuration get() = bufferedPosition - (pos * 1000).toLong()

    var repeatMode = Player.REPEAT_MODE_OFF; set(v) { field = v; mpv.set("loop-file", if (v == Player.REPEAT_MODE_ONE) "inf" else "no"); look() }
    internal fun loud() { mpv.set("volume", "%.2f".format(java.util.Locale.ROOT, 100 * cbrt(volume.coerceIn(0f, 1f)) * Loud.part)) }
    var playbackParameters = PlaybackParameters(1f); set(v) { mark(); field = v; rate = v.speed; mpv.set("speed", "${v.speed}"); mpv.set("pitch", "${v.pitch}") }
    fun setPlaybackSpeed(s: Float) { playbackParameters = PlaybackParameters(s) }
    /** Bands and bass, as mpv's own filters */
    fun tone(filter: String) = mpv.set("af", filter)
    fun hears(what: String) = mpv.get(what)

    fun setMediaSource(s: MediaSource, start: Long = 0) { items.clear(); single = s; startAt = start; currentMediaItemIndex = 0 }
    fun setMediaItems(l: List<MediaItem>, i: Int, at: Long) { single = null; items = l.toMutableList(); currentMediaItemIndex = i; startAt = at; phase = Phase.Idle; listeners.forEach { it.onMediaItemTransition(l.getOrNull(i), 0) } }
    fun addMediaItems(l: List<MediaItem>) { items += l; look() }
    fun addMediaItems(i: Int, l: List<MediaItem>) { items.addAll(i, l); if (i <= currentMediaItemIndex) currentMediaItemIndex += l.size; look() }
    fun addMediaItem(i: Int, m: MediaItem) = addMediaItems(i, listOf(m))
    fun removeMediaItem(i: Int) = removeMediaItems(i, i + 1)
    fun removeMediaItems(a: Int, b: Int) {
        val end = minOf(b, items.size); if (a >= end) return
        val here = currentMediaItemIndex in a until end
        for (k in end - 1 downTo a) items.removeAt(k)
        if (currentMediaItemIndex >= end) currentMediaItemIndex -= end - a else if (here) currentMediaItemIndex = a
        // the one that played went: the one in its place comes on, once it's prepared
        if (here) { val go = phase != Phase.Idle; halt(); startAt = 0; if (items.isNotEmpty()) { currentMediaItemIndex = currentMediaItemIndex.coerceAtMost(items.lastIndex); listeners.forEach { it.onMediaItemTransition(items[currentMediaItemIndex], 3) }; if (go) prepare() } }
        look()
    }
    fun replaceMediaItem(i: Int, m: MediaItem) { items[i] = m; look() }
    fun replaceMediaItems(a: Int, b: Int, l: List<MediaItem>) { val end = minOf(b, items.size); for (k in end - 1 downTo a) items.removeAt(k); items.addAll(a, l); look() }
    fun moveMediaItem(a: Int, b: Int) {
        val c = currentMediaItemIndex
        items.add(b, items.removeAt(a))
        currentMediaItemIndex = if (c == a) b else if (a < c && b >= c) c - 1 else if (a > c && b <= c) c + 1 else c
        look()
    }
    fun clearMediaItems() { items.clear(); single = null; halt() }

    private fun nextIndex() = if (currentMediaItemIndex + 1 < items.size) currentMediaItemIndex + 1 else if (repeatMode == Player.REPEAT_MODE_ALL && items.size > 1) 0 else -1
    fun hasNextMediaItem() = nextIndex() >= 0
    fun hasPreviousMediaItem() = currentMediaItemIndex > 0 || repeatMode == Player.REPEAT_MODE_ALL && items.size > 1
    fun seekToNextMediaItem() { val i = nextIndex(); if (i >= 0) go(i, 0) }
    fun seekToPreviousMediaItem() { go(if (currentMediaItemIndex > 0) currentMediaItemIndex - 1 else items.lastIndex, 0) }

    fun play() { playWhenReady = true }
    fun pause() { playWhenReady = false }

    fun prepare() {
        if (phase != Phase.Idle || !alive) return
        val s = single ?: items.getOrNull(currentMediaItemIndex)?.let { find!!(it) } ?: return
        begin(s)
    }
    private fun begin(s: MediaSource) {
        on = s; phase = Phase.Loading; over = false; waits = false; seeking = false; restarted = false; ahead = null; aheadSource = null; tries = 0
        pos = startAt / 1000.0; posAt = System.nanoTime(); long = 0.0; cached = 0.0; fresh = true; image = null; frame++
        mpv.run("change-list", "audio-files", "clr", "")
        mpv.run("change-list", "http-header-fields", "clr", "")
        s.sound?.let { mpv.run("change-list", "audio-files", "append", Relay.add(it)) }
        s.headers.forEach { (k, v) -> if (k.equals("User-Agent", true)) mpv.set("user-agent", v) else mpv.run("change-list", "http-header-fields", "append", "$k: $v") }
        mpv.set("force-media-title", listOfNotNull(s.item.mediaMetadata.title, s.item.mediaMetadata.artist).filter { it.isNotEmpty() }.joinToString("  –  "))
        mpv.set("pause", if (playWhenReady) "no" else "yes")
        entry = mpv.load(s.live ?: Relay.add(s.main!!), "replace", if (startAt > 0) "start=%.3f".format(java.util.Locale.ROOT, startAt / 1000.0) else "")
        tell()
    }
    private fun halt() { if (phase != Phase.Idle || on != null) mpv.run("stop"); phase = Phase.Idle; on = null; entry = -1; ahead = null; over = false; pos = 0.0; long = 0.0; cached = 0.0; image = null; frame++; tell() }
    fun stop() { val p = now(); halt(); startAt = (p * 1000).toLong() }

    fun seekTo(ms: Long) = go(currentMediaItemIndex, ms)
    fun seekTo(i: Int, ms: Long) = go(i, ms)
    private fun go(i: Int, ms: Long) {
        if (i != currentMediaItemIndex) {
            if (i !in items.indices) return
            currentMediaItemIndex = i; startAt = ms
            val was = phase
            if (was != Phase.Idle) { phase = Phase.Idle; prepare() }
            listeners.forEach { it.onMediaItemTransition(items[i], Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) }
            return tell()
        }
        pos = ms / 1000.0; posAt = System.nanoTime(); startAt = ms
        when (phase) { Phase.Idle -> {}; Phase.Loading -> wanted = ms; Phase.Open -> { over = false; seeking = true; restarted = false; mpv.run("seek", "%.3f".format(java.util.Locale.ROOT, ms / 1000.0), "absolute") } }
        tell()
    }
    private var wanted = -1L
    fun seekToDefaultPosition() { if (phase == Phase.Open) { seeking = true; mpv.run("seek", "100", "absolute-percent") } }

    /** The song after this one is told to mpv some time before, so there's no gap between them. */
    private fun look() {
        if (single != null || find == null || phase != Phase.Open || !alive) return
        val i = nextIndex()
        val n = items.getOrNull(i)?.takeIf { repeatMode != Player.REPEAT_MODE_ONE && it.uri?.host != "video" }
        if (ahead != null && ahead!!.first !== n) { mpv.run("playlist-remove", "1"); ahead = null; aheadSource = null }
        if (n != null && ahead == null && long > 0 && long - pos < 25 && on?.sound == null) { val s = find!!(n); aheadSource = s; ahead = n to mpv.load(Relay.add(s.main!!), "append") }
    }

    // ---------- what mpv says ----------

    // the first time something plays, it's looked at whether it can be heard, and written down: a silent player looks just like one that sounds
    private var checked = false
    private fun check() {
        checked = true
        if (!lumi.desk.isWindows || System.getProperty("lumi.diam") != null) return
        Ears.aside {
            Thread.sleep(4000)
            if (!alive || !isPlaying || Loud.off == 1 || Loud.level < 0.05f || volume < 0.05f) { checked = false; return@aside }
            fun about() = listOf("current-ao", "audio-device", "volume", "mute", "ao-volume", "ao-mute", "af", "audio-params/format", "audio-params/samplerate", "audio-out-params/format", "audio-out-params/samplerate", "audio-out-params/channels", "audio-codec-name").joinToString(" ") { "${it.substringAfterLast("audio-")}=${mpv.get(it)}" }
            var (mine, all) = Ears.listen(3000)
            Log.w("suara", "aplikasi %.4f, perangkat %.4f; ${about()}".format(java.util.Locale.ROOT, mine, all))
            if (mine < 0.0003f && alive && isPlaying) {
                mpv.run("ao-reload"); Thread.sleep(2500)
                val again = Ears.listen(3000); Log.w("suara", "senyap, alat suara dibuka ulang: aplikasi %.4f, perangkat %.4f; ${about()}".format(java.util.Locale.ROOT, again.first, again.second))
            }
        }
    }
    private var tries = 0
    private var state = Player.STATE_IDLE
    private var was = false
    private fun tell() {
        val s = playbackState; val p = isPlaying
        if (s != state) { state = s; posAt = System.nanoTime(); listeners.forEach { it.onPlaybackStateChanged(s) } }
        if (p && !checked) check()
        if (p != was) { was = p; posAt = System.nanoTime(); listeners.forEach { it.onIsPlayingChanged(p) } }
        listeners.forEach { it.onEvents(this, Player.Events()) }
    }
    private fun fail(why: Throwable?, said: String) {
        halt()
        Log.w("mpv", "gagal: $said ${why ?: ""}")
        val e = PlaybackException(said, why)
        listeners.forEach { it.onPlayerError(e) }
        tell()
    }

    private fun heard(s: Said) {
        if (!alive) return
        when (s) {
            is Said.Told -> if (s.words.firstOrNull() == "lumi") when (val w = s.words.getOrNull(1)) { "next", "previous" -> pressed(w); "play" -> pressed("play"); "pause" -> pressed("pause"); "toggle" -> pressed(if (playWhenReady) "pause" else "play") }
            is Said.Started -> ahead?.takeIf { it.second == s.entry }?.let { (item, id) ->
                // mpv went on by itself
                val i = nextIndex()
                entry = id; ahead = null; on = aheadSource; aheadSource = null
                currentMediaItemIndex = if (i >= 0 && items.getOrNull(i) === item) i else items.indexOf(item).coerceAtLeast(0)
                phase = Phase.Loading; over = false; restarted = false; pos = 0.0; posAt = System.nanoTime(); long = 0.0; cached = 0.0; startAt = 0
                mpv.set("force-media-title", listOfNotNull(item.mediaMetadata.title, item.mediaMetadata.artist).filter { it.isNotEmpty() }.joinToString("  –  "))
                listeners.forEach { it.onMediaItemTransition(item, Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) }; tell()
            }
            is Said.Ended -> if (s.entry == entry && s.reason == 4) fail(on?.main?.problem ?: on?.sound?.problem, s.error)
            Said.Loaded -> if (phase == Phase.Loading) {
                val o = on
                // without its sound the picture would go on silent
                if (o?.sound != null && mpv.get("current-tracks/audio/id") == null) return fail(o.sound.problem, "tanpa suara")
                phase = Phase.Open
                if (wanted >= 0) { val t = wanted; wanted = -1; go(currentMediaItemIndex, t) }
                tell()
            }
            Said.Restarted -> { restarted = true; seeking = false; posAt = System.nanoTime(); tell() }
            is Said.Prop -> when (s.name) {
                "time-pos" -> if (s.number != null && phase == Phase.Open && !(seeking && !restarted)) { pos = s.number; posAt = System.nanoTime(); if (long > 0 && long - pos < 26 && ahead == null) look() }
                "duration" -> if (s.number != null && s.number > 0) { long = s.number; tell() }
                "demuxer-cache-time" -> cached = s.number ?: 0.0
                "paused-for-cache" -> { waits = s.flag == true; tell() }
                "seeking" -> { if (s.flag == false && restarted) seeking = false; tell() }
                "eof-reached" -> if (s.flag == true && phase == Phase.Open) ended() else if (s.flag == false && over) { over = false; tell() }
                "video-params/aspect" -> s.number?.takeIf { it > 0 }?.let { a -> listeners.forEach { it.onVideoSizeChanged(VideoSize((a * 1000).toInt(), 1000)) } }
            }
        }
    }

    private fun ended() {
        val why = on?.main?.problem ?: on?.sound?.problem
        // the line broke off: that's no end
        if (why != null && long > 0 && long - pos > 3) return fail(why, "terputus")
        if (repeatMode == Player.REPEAT_MODE_ONE) return
        val i = nextIndex()
        if (single == null && i >= 0) { currentMediaItemIndex = i; startAt = 0; phase = Phase.Idle; prepare(); listeners.forEach { it.onMediaItemTransition(items[i], Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) }; return tell() }
        if (long > 0) pos = long
        over = true; tell()
    }

    // ---------- its picture ----------

    internal var image: Image? = null; private set
    internal var frame by mutableLongStateOf(0L); private set
    private var fresh = true
    private val waiting = java.util.concurrent.atomic.AtomicReference<Image?>()
    private fun arrived(i: Image) {
        // a picture that wasn't fetched in time is let go
        if (waiting.getAndSet(i)?.also { it.close() } == null) SwingUtilities.invokeLater {
            val n = waiting.getAndSet(null) ?: return@invokeLater
            if (phase == Phase.Idle || phase == Phase.Loading) { n.close(); return@invokeLater }
            image = n; frame++
            if (fresh) { fresh = false; listeners.forEach { it.onRenderedFirstFrame() } }
        }
    }
    private val places = HashMap<Any, Int>()
    internal fun seen(by: Any, wide: Int?) { if (wide == null) places -= by else places[by] = wide; mpv.seen = places.values.maxOrNull() ?: 0; if (wide != null && image == null && phase == Phase.Open && !isPlaying) mpv.run("seek", "0", "relative+exact") }
    /** What it shows right now */
    fun picture() = image?.let { i -> runCatching { org.jetbrains.skia.Bitmap.makeFromImage(i).asComposeImageBitmap() }.getOrNull() }

    fun release() { if (!alive) return; alive = false; Loud.players -= this; listeners.clear(); phase = Phase.Idle; image = null; mpv.close() }
}

private val smooth = FilterMipmap(FilterMode.LINEAR, MipmapMode.NONE)
/** Where a player's picture stands. Two places can show the same one. */
@Composable
fun Picture(exo: ExoPlayer, modifier: Modifier) {
    val me = androidx.compose.runtime.remember { Any() }
    DisposableEffect(exo) { exo.seen(me, 640); onDispose { exo.seen(me, null) } }
    Canvas(modifier.onSizeChanged { exo.seen(me, it.width) }) {
        exo.frame
        val i = exo.image ?: return@Canvas
        drawIntoCanvas { it.nativeCanvas.drawImageRect(i, Rect.makeWH(i.width.toFloat(), i.height.toFloat()), Rect.makeWH(size.width, size.height), smooth, null, true) }
    }
}
