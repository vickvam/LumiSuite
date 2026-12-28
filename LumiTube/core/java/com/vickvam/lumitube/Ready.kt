package com.vickvam.lumitube

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.preload.DefaultPreloadManager
import com.vickvam.lumitube.yt.Addresses
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.Cuts
import com.vickvam.lumitube.yt.YouTube
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** On a television: the video the remote rests on is loaded for its first seconds before OK is pressed, so it starts at once.
 *  Only its data is fetched. No second decoder is needed, of which a television has few. */
@OptIn(UnstableApi::class)
object Ready {
    private class One(val of: Addresses, val id: String, val at: Long, val height: Int, val plain: Boolean, val source: MediaSource,
        /** Where it was asked to start; `at` is the nearest whole picture before */
        val asked: Long)

    private var manager: DefaultPreloadManager? = null
    @Volatile private var from = 0L
    private var one: One? = null
    private var job: Job? = null
    private var wanted: String? = null

    /** The app's player, made to take over what was loaded here. */
    fun player(ctx: Context, how: ExoPlayer.Builder, load: LoadControl, parts: RenderersFactory): ExoPlayer {
        val b = DefaultPreloadManager.Builder(ctx) { _: Int -> DefaultPreloadManager.PreloadStatus.specifiedRangeLoaded(from, 4_000) }.setLoadControl(load).setRenderersFactory(parts)
        manager = b.build()
        return b.buildExoPlayer(how)
    }

    fun look(c: Clip) {
        if (manager == null || wanted == c.id || c.live || c.members || !Store.online || Downloads.find(c.id)?.done == true) return
        job?.cancel()
        wanted = c.id
        job = Store.scope.launch {
            try { prepare(c, withContext(Dispatchers.IO) { YouTube.peek(c.id) } ?: run { wanted = null; return@launch }) } catch (e: CancellationException) { throw e } catch (e: Throwable) { wanted = null }
        }
    }

    private suspend fun prepare(c: Clip, a: Addresses) {
        val m = manager ?: return
        if (a.hls != null) return
        val plain = Store.fast
        val picture = a.pick(Store.quality, plain)
        val height = picture.height
        val asked = (Store.stoppedAt(c.id) * 1000).toLong()
        val cut = withContext(Dispatchers.IO) { Cuts.before(picture, asked) }
        drop()
        from = cut
        val source = Sources.online(a, height, Now.item(c), plain)
        m.add(source, 0)
        one = One(a, c.id, from, height, plain, m.getMediaSource(source.mediaItem) ?: return, asked)
        m.invalidate()
    }

    /** What was loaded of this video and from where, if it's just that; else nothing. Loaded from another address, which may be the one that was refused, it's of no use. */
    fun take(a: Addresses, id: String, height: Int, plain: Boolean, at: Long): Pair<MediaSource, Long>? {
        if (wanted != id) { job?.cancel(); wanted = null; drop(); return null }
        return one?.takeIf { it.of === a && it.height == height && it.plain == plain && it.asked == at }?.let { it.source to it.at }.also { if (it == null) { job?.cancel(); wanted = null; drop() } }
    }

    /** What the player has taken stays with the player till that is done with it. */
    private fun drop() { one?.let { manager?.remove(it.source.mediaItem) }; one = null }
}
