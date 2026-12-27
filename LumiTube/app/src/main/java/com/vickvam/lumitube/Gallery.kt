package com.vickvam.lumitube

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileDescriptor
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/** Puts finished downloads as one ordinary file each into the gallery, one after another. */
object Gallery {
    private var job: Job? = null
    /** The one being put there */
    var busy by mutableStateOf<String?>(null); private set

    fun go() {
        if (job?.isActive == true || !Store.settings.toGallery) return
        job = Store.scope.launch {
            while (Store.settings.toGallery) {
                val d = Downloads.all.lastOrNull { it.done && it.gallery == null } ?: break
                busy = d.clip.id
                val uri = withContext(Dispatchers.IO) { runCatching { put(d) }.getOrElse { android.util.Log.w("LumiTube", "galeri", it); null } }
                // deleted in the meantime
                if (Downloads.find(d.clip.id) == null) uri?.let(::delete) else Downloads.inGallery(d.clip.id, uri ?: "-")
            }
            busy = null
        }
    }

    val allowed get() = Build.VERSION.SDK_INT >= 29 || Store.ctx.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

    fun put(d: Download): String {
        val ctx = Store.ctx
        check(allowed) { "Belum diizinkan" }
        val parts = listOfNotNull(d.video(), d.sound())
        check(parts.isNotEmpty() && Downloads.dir.usableSpace > d.bytes + 100_000_000) { "Ruang penyimpanan tidak cukup" }
        val open = kind(parts)
        val end = if (d.height == 0) (if (open) "ogg" else "m4a") else if (open) "webm" else "mp4"
        val mime = if (d.height == 0) (if (open) "audio/ogg" else "audio/mp4") else "video/$end"
        val name = d.clip.title.map { if (it in "\\/:*?\"<>|\n\r\t") ' ' else it }.joinToString("").trim().take(90).ifEmpty { d.clip.id } + ".$end"
        if (Build.VERSION.SDK_INT < 29) {
            val folder = File(Environment.getExternalStoragePublicDirectory(if (d.height == 0) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES), "LumiTube").apply { mkdirs() }
            val f = File(folder, name)
            RandomAccessFile(f, "rw").use { it.setLength(0); join(parts, it.fd, open) }
            MediaScannerConnection.scanFile(ctx, arrayOf(f.path), arrayOf(mime), null)
            return Uri.fromFile(f).toString()
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name); put(MediaStore.MediaColumns.MIME_TYPE, mime); put(MediaStore.MediaColumns.IS_PENDING, 1)
            put(MediaStore.MediaColumns.RELATIVE_PATH, (if (d.height == 0) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES) + "/LumiTube")
            if (d.height == 0) put(MediaStore.Audio.AudioColumns.ARTIST, d.clip.channel)
        }
        val uri = ctx.contentResolver.insert(if (d.height == 0) MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) else MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values) ?: error("Galeri tidak menerima file")
        try {
            ctx.contentResolver.openFileDescriptor(uri, "rw")!!.use { join(parts, it.fileDescriptor, open) }
            ctx.contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            return uri.toString()
        } catch (e: Throwable) { ctx.contentResolver.delete(uri, null, null); throw e }
    }

    fun delete(uri: String) {
        if (uri == "-") return
        runCatching { val u = Uri.parse(uri); if (u.scheme == "file") File(u.path!!).delete() else Store.ctx.contentResolver.delete(u, null, null) }
    }

    private fun tracks(f: File): Pair<MediaExtractor, List<Pair<Int, MediaFormat>>> { val x = MediaExtractor(); x.setDataSource(f.path); return x to (0 until x.trackCount).map { it to x.getTrackFormat(it) }.filter { (_, m) -> m.getString(MediaFormat.KEY_MIME).orEmpty().let { it.startsWith("video/") || it.startsWith("audio/") } } }

    /** VP9 and Opus go into a WebM, H.264 and AAC into an MP4. */
    private fun kind(parts: List<File>): Boolean {
        val all = parts.flatMap { f -> val (x, t) = tracks(f); x.release(); t.map { it.second.getString(MediaFormat.KEY_MIME).orEmpty() } }
        // the picture decides; sound alone by itself
        return (all.firstOrNull { it.startsWith("video/") } ?: all.firstOrNull().orEmpty()) in setOf("video/x-vnd.on2.vp9", "video/x-vnd.on2.vp8", "audio/opus", "audio/vorbis")
    }

    /** Writes picture and sound together, unchanged. */
    fun join(parts: List<File>, out: FileDescriptor, open: Boolean) {
        class Lane(val x: MediaExtractor, val from: Int, val to: Int)
        val all = parts.map(::tracks)
        val onlySound = all.none { (_, t) -> t.any { it.second.getString(MediaFormat.KEY_MIME)!!.startsWith("video/") } }
        val m = MediaMuxer(out, if (!open) MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4 else if (onlySound && Build.VERSION.SDK_INT >= 29) MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG else MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM)
        var started = false
        try {
            val lanes = mutableListOf<Lane>()
            for ((x, t) in all) for ((i, f) in t) { x.selectTrack(i); lanes += Lane(x, i, m.addTrack(f)) }
            m.start(); started = true
            val buf = ByteBuffer.allocateDirect(4 shl 20)
            val info = MediaCodec.BufferInfo()
            val live = all.map { it.first }.toMutableList()
            while (live.isNotEmpty()) {
                // always the earliest, so both stay side by side in the file
                val x = live.minBy { it.sampleTime.let { t -> if (t < 0) Long.MAX_VALUE else t } }
                val n = if (x.sampleTime < 0) -1 else x.readSampleData(buf, 0)
                if (n < 0) { live -= x; continue }
                info.set(0, n, x.sampleTime, if (x.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                lanes.firstOrNull { it.x === x && it.from == x.sampleTrackIndex }?.let { m.writeSampleData(it.to, buf, info) }
                x.advance()
            }
            m.stop()
        } finally { if (started) runCatching { m.release() } else m.release(); all.forEach { it.first.release() } }
    }
}
