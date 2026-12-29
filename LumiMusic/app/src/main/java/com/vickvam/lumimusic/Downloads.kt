package com.vickvam.lumimusic

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.vickvam.lumimusic.yt.Link
import com.vickvam.lumimusic.yt.Music
import com.vickvam.lumimusic.yt.Song
import com.vickvam.lumimusic.yt.Words
import com.vickvam.lumimusic.yt.YouTube
import com.vickvam.lumimusic.yt.fetchBytes
import com.vickvam.lumimusic.yt.open
import com.vickvam.lumimusic.yt.sized
import com.vickvam.lumimusic.yt.whyNot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import kotlin.coroutines.coroutineContext

/** A song kept on the phone, with its cover and words beside it. */
@Serializable
data class Download(val song: Song, val done: Boolean = false, val bytes: Long = 0, val problem: String? = null, val added: Long = 0,
    /** Where its copy in the Music folder is */
    val copy: String? = null) {
    private fun file(kind: String) = File(Downloads.dir, "${song.id}.$kind")
    fun audio() = file("audio")
    fun art() = file("jpg")
    fun words() = file("lrc")
}

/** Downloads, one after another. They go on where they stopped. */
object Downloads {
    private val json = Json { ignoreUnknownKeys = true }
    lateinit var dir: File; private set
    var all by mutableStateOf<List<Download>>(emptyList()); private set
    /** Watched by what shows it, so a button knows at once that it's done or gone */
    private var index by mutableStateOf(emptyMap<String, Download>())
    val progress = mutableStateMapOf<String, Float>()
    private var job: Job? = null
    private var current: String? = null

    fun start(ctx: Context) {
        dir = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "unduhan").apply { mkdirs() }
        // files somebody deleted by hand aren't downloads any more
        all = runCatching { json.decodeFromString<List<Download>>(File(ctx.filesDir, "downloads.json").readText()) }.getOrDefault(emptyList()).filter { !it.done || it.audio().exists() }
        index = all.associateBy { it.song.id }
    }

    private fun change(new: List<Download>) {
        all = new; index = new.associateBy { it.song.id }
        val text = json.encodeToString(new)
        Store.scope.launch(Dispatchers.IO) { synchronized(this@Downloads) { File(Store.ctx.filesDir, "downloads.json").let { f -> val n = File(f.path + ".new"); n.writeText(text); n.renameTo(f) } } }
    }

    fun find(id: String) = index[id]
    private fun edit(id: String, f: (Download) -> Download) = change(all.map { if (it.song.id == id) f(it) else it })
    fun copied(id: String, at: String) = edit(id) { it.copy(copy = at) }
    /** What couldn't be copied is tried again. */
    fun copyAgain() { if (all.any { it.copy == Copies.FAILED }) change(all.map { if (it.copy == Copies.FAILED) it.copy(copy = null) else it }); Copies.go() }
    val done get() = all.filter { it.done }
    val used get() = done.sumOf { it.bytes }

    fun add(songs: List<Song>): Int {
        val again = songs.filter { find(it.id)?.problem != null }.map { it.id }.toSet()
        val new = songs.filter { !it.local && find(it.id) == null }.distinctBy { it.id }
        val now = System.currentTimeMillis()
        if (new.isEmpty() && again.isEmpty()) return 0
        change(new.reversed().mapIndexed { i, s -> Download(s.copy(at = 0), added = now + i) } + all.map { if (it.song.id in again) it.copy(problem = null) else it })
        go()
        return new.size + again.size
    }
    fun again() { if (all.any { !it.done && it.problem != null }) { change(all.map { if (!it.done) it.copy(problem = null) else it }); go() } }

    fun remove(ids: Set<String>) {
        val gone = all.filter { it.song.id in ids }
        if (gone.isEmpty()) return
        val was = if (current in ids) job else null
        was?.cancel(); if (was != null) job = null
        change(all.filter { it.song.id !in ids }); ids.forEach(progress::remove)
        Store.scope.launch { was?.join(); withContext(Dispatchers.IO) { gone.forEach { listOf(it.audio(), it.art(), it.words()).forEach(File::delete); Copies.remove(it.copy) } }; go() }
    }

    private fun nextOne() = all.lastOrNull { !it.done && it.problem == null }

    fun go() {
        if (job?.isActive == true) return
        if (nextOne() == null) { DownloadService.stop(Store.ctx); return }
        DownloadService.start(Store.ctx)
        job = Store.scope.launch {
            var tries = 0
            while (true) {
                val d = nextOne() ?: break
                val id = d.song.id
                current = id
                if (Store.settings.downloadWifiOnly && !Store.onWifi) { edit(id) { it.copy(problem = "Menunggu Wi-Fi") }; continue }
                try {
                    val size = withContext(Dispatchers.IO) { fetch(d) }
                    edit(id) { it.copy(done = true, bytes = size) }
                    progress.remove(id); tries = 0
                    Copies.go()
                } catch (e: CancellationException) { throw e } catch (e: Throwable) {
                    if (e.message == com.vickvam.lumimusic.yt.DENIED) YouTube.refused(id) else YouTube.forget(id)
                    if (++tries < 7 && find(id) != null) delay(1_000L * tries) else { edit(id) { it.copy(problem = whyNot(e)) }; progress.remove(id); tries = 0 }
                }
            }
            current = null
            DownloadService.stop(Store.ctx)
        }
    }

    private suspend fun fetch(d: Download): Long {
        // the test build has a sample instead of YouTube, which refuses the test servers
        if (BuildConfig.BUILD_TYPE == "smoke") File(dir, "uji.audio").takeIf { it.exists() }?.let { f ->
            for (i in 1..20) { delay(500); withContext(Dispatchers.Main) { progress[d.song.id] = i / 20f; DownloadService.show(Store.ctx, d.song.title, i / 20f) } }
            f.copyTo(d.audio(), true); return d.audio().length()
        }
        val a = YouTube.video(d.song.id)
        val s = a.sound(Store.settings.download)
        if (s.size > 0 && dir.usableSpace < s.size + 50_000_000) throw IOException("Ruang penyimpanan tidak cukup")
        val part = File(dir, "${d.song.id}.${com.vickvam.lumimusic.yt.fileOf(s.url)}.part")
        dir.listFiles().orEmpty().filter { it.name.startsWith("${d.song.id}.") && it.name.endsWith(".part") && it != part }.forEach { it.delete() }
        if (!d.art().exists()) d.song.cover?.let { fetchBytes(sized(it, 544)!!) }?.let { d.art().writeBytes(it) }
        RandomAccessFile(part, "rw").use { out ->
            var at = out.length()
            if (s.size in 1 until at) { at = 0; out.setLength(0) }
            out.seek(at)
            var shown = 0L
            while (s.size == 0L || at < s.size) {
                coroutineContext.ensureActive()
                val end = if (s.size > 0) minOf(at + 4_000_000, s.size) - 1 else at + 4_000_000 - 1
                val c = open(s.url, 20_000, YouTube.headersFor(s.url) + ("Range" to "bytes=$at-$end"))
                try {
                    val code = c.responseCode
                    if (code == 416 && s.size == 0L) break
                    if (code != 206 && !(code == 200 && at == 0L)) throw IOException(if (code == 403 || code == 410) com.vickvam.lumimusic.yt.DENIED else "Unduhan terputus ($code)")
                    var got = 0L
                    c.inputStream.use { input ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buf); if (n < 0) break
                            out.write(buf, 0, n); at += n; got += n
                            val now = System.currentTimeMillis()
                            if (now - shown > 500) { shown = now; val p = if (s.size > 0) (at.toFloat() / s.size).coerceIn(0f, 1f) else 0f; withContext(Dispatchers.Main) { progress[d.song.id] = p; DownloadService.show(Store.ctx, d.song.title, p) } }
                        }
                    }
                    if (got == 0L) throw IOException("Unduhan terputus")
                    if (s.size == 0L && got < 4_000_000) break
                } finally { c.disconnect() }
            }
        }
        part.renameTo(d.audio())
        // its words too, so they're there without a network
        if (!d.words().exists()) runCatching { Words.of(d.song.copy(length = d.song.length.takeIf { it > 0 } ?: a.length)) { Music.follow(d.song.id, null).lyrics } }.getOrNull()?.let { d.words().writeText(Words.written(it)) }
        return d.audio().length()
    }
}

/** The music that's on the phone itself. */
object Files {
    var songs by mutableStateOf<List<Song>?>(null); private set
    val permission get() = if (Build.VERSION.SDK_INT >= 33) android.Manifest.permission.READ_MEDIA_AUDIO else android.Manifest.permission.READ_EXTERNAL_STORAGE
    val allowed get() = Store.ctx.checkSelfPermission(permission) == android.content.pm.PackageManager.PERMISSION_GRANTED

    fun load() {
        if (!allowed) return
        Store.scope.launch { songs = withContext(Dispatchers.IO) { runCatching(::read).getOrDefault(emptyList()) } }
    }
    private fun read(): List<Song> {
        val out = mutableListOf<Song>()
        val a = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        Store.ctx.contentResolver.query(a, arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.DURATION), "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} > 20000", null, "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE")?.use { c ->
            // copies of downloads that are in the app already
            val own = Downloads.all.mapNotNullTo(HashSet()) { it.copy?.substringAfterLast('/') }
            while (c.moveToNext()) if (c.getLong(0).toString() !in own) out += Song("file:${c.getLong(0)}", c.getString(1).orEmpty(), listOf(Link(c.getString(2)?.takeIf { it != "<unknown>" } ?: "Tidak dikenal")), c.getString(3)?.let { Link(it) },
                ContentUris.withAppendedId(android.net.Uri.parse("content://media/external/audio/albumart"), c.getLong(4)).toString(), c.getLong(5) / 1000.0)
        }
        return out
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
            val open = PendingIntent.getActivity(ctx, 1, Intent(ctx, MainActivity::class.java).putExtra("tab", "unduhan"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            return NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_stat).setContentTitle(title).setContentText("Mengunduh ${(p * 100).toInt()}%").setProgress(100, (p * 100).toInt(), p <= 0f).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open).build()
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
