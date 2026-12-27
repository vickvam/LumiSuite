package com.vickvam.lumitube

import android.graphics.Bitmap
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.runtime.mutableStateMapOf
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.inspector.frame.FrameExtractor
import com.vickvam.lumitube.yt.YouTube
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Sharp pictures of moments in a video. YouTube has only small ones, so they're taken from the video itself, one after another, and kept. */
@OptIn(UnstableApi::class)
object Frames {
    private const val HEIGHT = 480
    val ready = mutableStateMapOf<String, File>()
    private val one = Mutex()
    private var failures = 0

    fun key(id: String, at: Double) = "${id}_${at.toInt()}"
    private val dir get() = File(Store.ctx.cacheDir, "segmen").apply { mkdirs() }

    suspend fun want(id: String, at: Double) {
        val k = key(id, at)
        if (k in ready) return
        val f = File(dir, "$k.jpg")
        if (withContext(Dispatchers.IO) { f.length() > 0 }) { ready[k] = f; return }
        one.withLock {
            if (failures > 3) return
            // the video being watched comes first
            while (Now.open && Now.loading && !Now.ended || Now.playing && Now.buffered - Now.at < 6 && Now.length - Now.buffered > 1) delay(700)
            try {
                val picture = withTimeout(20_000) { take(id, at) }
                withContext(Dispatchers.IO) {
                    val n = File(dir, "$k.new")
                    n.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                    n.renameTo(f)
                    dir.listFiles().orEmpty().sortedByDescending { it.lastModified() }.drop(400).forEach { it.delete() }
                }
                ready[k] = f; failures = 0
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) { failures++ } catch (e: CancellationException) { throw e } catch (e: Throwable) { failures++ }
        }
    }
    /** Another video, another chance. */
    fun fresh() { failures = 0 }

    suspend fun take(id: String, at: Double): Bitmap {
        val d = Downloads.find(id)?.takeIf { it.done && it.height > 0 }
        val item = MediaItem.fromUri(d?.video()?.let(Uri::fromFile) ?: withContext(Dispatchers.IO) { Uri.parse(YouTube.video(id).pick(HEIGHT, true).url) })
        return picture(item, at, d != null)
    }

    suspend fun picture(item: MediaItem, at: Double, file: Boolean): Bitmap {
        val x = FrameExtractor.Builder(Store.ctx, item).setSeekParameters(SeekParameters.CLOSEST_SYNC)
            .setMediaSourceFactory(if (file) ProgressiveMediaSource.Factory(DefaultDataSource.Factory(Store.ctx)) else Sources.net).build()
        try {
            return suspendCancellableCoroutine { c ->
                val f = x.getFrame((at * 1000).toLong() + 400)
                f.addListener({ try { c.resume(f.get().bitmap) } catch (e: Throwable) { if (c.isActive) c.resumeWithException(e.cause ?: e) } }, Store.ctx.mainExecutorCompat())
            }
        } finally { x.close() }
    }

    private fun android.content.Context.mainExecutorCompat() = androidx.core.content.ContextCompat.getMainExecutor(this)
}
