package com.vickvam.lumitube

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.YouTube
import com.vickvam.lumitube.yt.fetchBytes
import com.vickvam.lumitube.yt.open
import com.vickvam.lumitube.yt.whyNot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import kotlin.coroutines.coroutineContext

/** A download. `height` 0: the sound only. */
@Serializable
data class Download(val clip: Clip, val height: Int, val done: Boolean = false, val bytes: Long = 0, val problem: String? = null, val paused: Boolean = false, val added: Long = 0,
    /** A recording of a broadcast; `apart`: its sound is in a file of its own */
    val live: Boolean = false, val fromStart: Boolean = false, val apart: Boolean = true,
    /** Its copy in the phone's gallery; "-": it couldn't be put there */
    val gallery: String? = null) {
    private fun file(kind: String) = File(Downloads.dir, "${clip.id}.$kind")
    fun video(): File? = if (height == 0) null else file("video")
    fun audio(): File = file("audio")
    fun sound(): File? = if (apart) audio() else null
    fun art(): File = file("jpg")
}

/** Downloads, one after another. They go on where they stopped. */
object Downloads {
    private val json = Json { ignoreUnknownKeys = true }
    lateinit var dir: File; private set
    var all by mutableStateOf<List<Download>>(emptyList()); private set
    /** How far each is, 0 to 1, and bytes a second. */
    val progress = mutableStateMapOf<String, Float>()
    var speed by mutableStateOf(0L); private set
    private var job: Job? = null
    private var current: String? = null

    fun start(ctx: Context) {
        dir = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "unduhan").apply { mkdirs() }
        all = runCatching { json.decodeFromString<List<Download>>(File(ctx.filesDir, "downloads.json").readText()) }.getOrDefault(emptyList())
            // files somebody deleted by hand aren't downloads any more
            .filter { !it.done || it.sound()?.exists() != false && it.video()?.exists() != false }
            // a recording the app was closed in the middle of: what's there can be watched
            .map { if (it.live && !it.done) it.copy(done = (it.video()?.length() ?: 0) > 0, bytes = it.video()?.length() ?: 0, problem = "Rekaman terhenti", clip = it.clip.copy(live = false)) else it }
    }

    private fun change(new: List<Download>) {
        all = new
        val text = json.encodeToString(new)
        Store.scope.launch(Dispatchers.IO) { synchronized(this@Downloads) { File(Store.ctx.filesDir, "downloads.json").let { f -> val n = File(f.path + ".new"); n.writeText(text); n.renameTo(f) } } }
    }

    fun find(id: String) = all.firstOrNull { it.clip.id == id }
    private fun edit(id: String, f: (Download) -> Download) = change(all.map { if (it.clip.id == id) f(it) else it })
    fun inGallery(id: String, uri: String) = edit(id) { it.copy(gallery = uri) }
    val used get() = all.filter { it.done }.sumOf { it.bytes }

    fun add(c: Clip, height: Int) {
        if (find(c.id)?.done == true) return
        if (find(c.id) != null) remove(c.id)
        change(listOf(Download(c, height, added = System.currentTimeMillis())) + all)
        go()
    }

    /** A whole list at once, in the order it has. */
    fun addAll(clips: List<Clip>, height: Int): Int {
        val new = clips.filter { c -> !c.members && !c.live && find(c.id) == null }
        val now = System.currentTimeMillis()
        change(new.reversed().mapIndexed { i, c -> Download(c, height, added = now + i) } + all)
        go()
        return new.size
    }

    // ---------- broadcasts ----------

    private val recording = HashMap<String, Job>()
    /** Seconds recorded so far. */
    val recorded = mutableStateMapOf<String, Double>()

    /** Records a broadcast until it ends or you stop it: from now on, or from as far back as YouTube keeps it. */
    fun record(c: Clip, fromStart: Boolean, height: Int) {
        if (find(c.id) != null) return
        change(listOf(Download(c, height, added = System.currentTimeMillis(), live = true, fromStart = fromStart)) + all)
        recorded[c.id] = 0.0
        DownloadService.start(Store.ctx)
        recording[c.id] = Store.scope.launch {
            var why: String? = null
            try {
                withContext(Dispatchers.IO) {
                    fetchBytes(thumb(c.id, true))?.let { find(c.id)?.art()?.writeBytes(it) }
                    Recorder(c.id, height, fromStart, dir) { seconds, title ->
                        withContext(Dispatchers.Main) { recorded[c.id] = seconds; DownloadService.show(Store.ctx, "Merekam: ${title.ifEmpty { c.title }}", -1f) }
                    }.run { apart, tall -> withContext(Dispatchers.Main) { edit(c.id) { it.copy(apart = apart, height = tall) } } }
                }
            } catch (e: CancellationException) { /* stopped by you */ } catch (e: Throwable) { why = whyNot(e) }
            finished(c.id, why)
        }
    }

    fun stop(id: String) { recording[id]?.cancel() }

    private fun finished(id: String, why: String?) {
        recording.remove(id)
        val seconds = recorded.remove(id) ?: 0.0
        find(id)?.let { d ->
            val size = (d.video()?.length() ?: 0) + (d.sound()?.length() ?: 0)
            edit(id) { if (size > 0) it.copy(done = true, bytes = size, problem = null, clip = it.clip.copy(live = false, length = seconds)) else it.copy(problem = why ?: "Belum ada yang terekam") }
        }
        if (recording.isEmpty() && job?.isActive != true) DownloadService.stop(Store.ctx)
        Gallery.go()
    }

    /** The network is back: those that failed for want of it go on. */
    fun again() { if (all.any { !it.done && !it.live && !it.paused && it.problem != null }) { change(all.map { if (!it.done && !it.live && it.problem != null) it.copy(problem = null) else it }); go() } }

    fun pause(id: String) { edit(id) { it.copy(paused = true) }; if (current == id) { job?.cancel(); job = null; go() } }
    fun resume(id: String) { edit(id) { it.copy(paused = false, problem = null) }; go() }
    fun remove(id: String) = remove(setOf(id))
    /** Stops everything of a list that isn't there yet. */
    fun cancel(ids: Collection<String>) = remove(ids.filter { find(it)?.done == false }.toSet())

    fun remove(ids: Set<String>) {
        val gone = all.filter { it.clip.id in ids }
        if (gone.isEmpty()) return
        for (id in ids) recording[id]?.let { it.cancel(); recording.remove(id) }
        val was = if (current in ids) job else null
        was?.cancel()
        if (was != null) job = null
        change(all.filter { it.clip.id !in ids })
        ids.forEach(progress::remove)
        Store.scope.launch { was?.join(); withContext(Dispatchers.IO) { for (d in gone) { val id = d.clip.id; if (find(id) == null) listOf(d.audio(), File(dir, "$id.video"), d.art(), File(dir, "$id.part")).forEach { it.delete() }; d.gallery?.let(Gallery::delete) } }; go() }
    }

    private fun nextOne() = all.lastOrNull { !it.live && !it.done && !it.paused && it.problem == null }

    fun go() {
        if (job?.isActive == true) return
        if (nextOne() == null) { if (recording.isEmpty()) DownloadService.stop(Store.ctx); return }
        DownloadService.start(Store.ctx)
        job = Store.scope.launch {
            var tries = 0
            while (true) {
                val d = nextOne() ?: break
                val id = d.clip.id
                current = id
                if (Store.settings.downloadWifiOnly && !Store.onWifi) { edit(id) { it.copy(problem = "Menunggu Wi-Fi. Ketuk untuk mencoba lagi") }; continue }
                try {
                    val size = withContext(Dispatchers.IO) { fetch(d) }
                    edit(id) { it.copy(done = true, bytes = size) }
                    progress.remove(id); tries = 0
                    Gallery.go()
                } catch (e: CancellationException) { throw e } catch (e: Throwable) {
                    YouTube.refused(id)
                    if (++tries < 4 && find(id) != null) delay(2_000L * tries) else { edit(id) { it.copy(problem = whyNot(e)) }; tries = 0 }
                }
            }
            current = null
            speed = 0
            if (recording.isEmpty()) DownloadService.stop(Store.ctx)
        }
    }

    private suspend fun fetch(d: Download): Long {
        val a = YouTube.video(d.clip.id)
        if (a.hls != null) throw IOException("Ini siaran langsung. Unduh lewat halaman videonya")
        val pic = if (d.height == 0) null else a.pick(d.height, true)
        if (pic != null && pic.height != d.height) withContext(Dispatchers.Main) { edit(d.clip.id) { it.copy(height = pic.height) } }
        if (!d.art().exists()) (fetchBytes(thumb(d.clip.id, true)))?.let { d.art().writeBytes(it) }
        val total = (pic?.size ?: 0) + a.plainSize
        if (total > 0 && dir.usableSpace < total + 50_000_000) throw IOException("Ruang penyimpanan tidak cukup")
        // another picture than the last time can't go on in the same file
        val mark = File(dir, "${d.clip.id}.part")
        val kind = "${pic?.height}-${pic?.vp9}-${pic?.size}-${a.plainSize}"
        if (!mark.exists() || mark.readText() != kind) { d.audio().delete(); File(dir, "${d.clip.id}.video").delete(); mark.writeText(kind) }
        var before = 0L
        if (pic != null) before = part(d, pic.url, File(dir, "${d.clip.id}.video"), pic.size, 0, total)
        val sum = before + part(d, a.plainSound, d.audio(), a.plainSize, before, total)
        mark.delete()
        return sum
    }

    /** One file in parts of 4 MB, on from what's there. */
    private suspend fun part(d: Download, url: String, file: File, size: Long, before: Long, total: Long): Long {
        RandomAccessFile(file, "rw").use { out ->
            var at = out.length()
            if (size in 1 until at) { at = 0; out.setLength(0) }
            out.seek(at)
            var shown = System.currentTimeMillis()
            var since = 0L
            while (size == 0L || at < size) {
                coroutineContext.ensureActive()
                val end = if (size > 0) minOf(at + 4_000_000, size) - 1 else at + 4_000_000 - 1
                val c = open(url, 20_000, YouTube.headersFor(url) + ("Range" to "bytes=$at-$end"))
                try {
                    val code = c.responseCode
                    if (code == 416 && size == 0L) break
                    if (code != 206 && !(code == 200 && at == 0L)) throw IOException(if (code == 403 || code == 410) "YouTube sedang menolak unduhan ini. Coba lagi nanti" else "Unduhan terputus. Coba lagi")
                    var got = 0L
                    c.inputStream.use { input ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n); at += n; got += n; since += n
                            val now = System.currentTimeMillis()
                            if (now - shown > 700) {
                                val (p, s) = (if (total > 0) (before + at).toFloat() / total else 0f) to since * 1000 / (now - shown)
                                shown = now; since = 0
                                withContext(Dispatchers.Main) { progress[d.clip.id] = p.coerceIn(0f, 1f); speed = s; DownloadService.show(Store.ctx, d.clip.title, p) }
                            }
                        }
                    }
                    if (got == 0L) throw IOException("Unduhan terputus")
                    if (size == 0L && got < 4_000_000) break
                } finally { c.disconnect() }
            }
            return at
        }
    }
}

/** Keeps downloads going while the app isn't on screen. */
class DownloadService : Service() {
    companion object {
        private const val CHANNEL = "unduhan"
        private const val ID = 71

        fun start(ctx: Context) { runCatching { ctx.startForegroundService(Intent(ctx, DownloadService::class.java)) } }
        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, DownloadService::class.java)) }
        fun show(ctx: Context, title: String, p: Float) { runCatching { ctx.getSystemService(NotificationManager::class.java).notify(ID, note(ctx, title, p)) } }

        private fun note(ctx: Context, title: String, p: Float): Notification {
            ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Unduhan", NotificationManager.IMPORTANCE_LOW))
            val open = PendingIntent.getActivity(ctx, 1, Intent(ctx, MainActivity::class.java).putExtra("tab", "koleksi"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            return NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_stat).setContentTitle(title).setContentText(if (p < 0) "Siaran langsung sedang direkam" else "Mengunduh ${(p * 100).toInt()}%")
                .setProgress(100, (p * 100).toInt().coerceAtLeast(0), p <= 0f).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open).build()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        runCatching { ServiceCompat.startForeground(this, ID, note(this, "Menyiapkan unduhan", 0f), if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0) }.onFailure { stopSelf() }
        return START_NOT_STICKY
    }

    /** Android lets such a service run for some hours a day only. */
    override fun onTimeout(startId: Int, fgsType: Int) { stopSelf() }
}
