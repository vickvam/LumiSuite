package com.vickvam.lumibox

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.coroutines.coroutineContext

/** A film or an episode on the phone, or on its way there. */
@Serializable
data class Saved(
    val key: String, val film: Film, val episode: Episode? = null, val season: String = "", val height: Int = 0, val size: Long = 0, val done: Boolean = false, val paused: Boolean = false, val problem: String? = null,
    val words: List<Subtitle> = emptyList(), val intro: Part? = null, val recap: Part? = null, val credits: Double? = null, val on: Long = 0,
    /** Its copy in the gallery */
    val copy: String? = null,
) {
    val file get() = File(Downloads.dir, name(key) + ".video")
    fun stream() = Stream(listOf(Video(Uri.fromFile(file).toString(), height)), words, intro = intro, recap = recap, credits = credits)
    companion object { fun name(key: String) = key.map { if (it.isLetterOrDigit()) it else '_' }.joinToString("").take(80) + "-" + key.hashCode().toUInt().toString(16) }
}

object Downloads {
    var all by mutableStateOf<List<Saved>>(emptyList()); private set
    /** Of the one that comes in now, 0 to 1 */
    var progress by mutableFloatStateOf(0f); private set
    var busy by mutableStateOf<String?>(null); private set
    private var job: Job? = null
    val dir: File get() = File(Store.ctx.filesDir, "films").apply { mkdirs() }

    fun start() { all = Store.downloads().filter { !it.done || it.file.exists() } }
    fun find(key: String) = all.firstOrNull { it.key == key }
    fun ready(key: String) = find(key)?.takeIf { it.done && it.file.exists() }
    val used get() = dir.listFiles()?.sumOf { it.length() } ?: 0L
    private fun put(s: Saved) { all = if (find(s.key) != null) all.map { if (it.key == s.key) s else it } else all + s; Store.keepDownloads(all) }
    private fun change(key: String, f: (Saved) -> Saved) { find(key)?.let { put(f(it)) } }

    fun copied(key: String, uri: String) = change(key) { it.copy(copy = uri) }

    /** Waits for Wi-Fi */
    val waiting get() = Store.settings.downloadWifiOnly && !Store.onWifi

    fun add(f: Film, e: Episode? = null, season: String = "") { val key = e?.id ?: f.id; if (find(key)?.let { it.done || it.problem == null && !it.paused } == true) return; put((find(key) ?: Saved(key, f, e, season, on = System.currentTimeMillis())).copy(problem = null, paused = false)); go() }
    fun pause(key: String) { change(key) { it.copy(paused = true) }; if (busy == key) { job?.cancel(); job = null; busy = null; go() } }
    fun resume(key: String) { change(key) { it.copy(paused = false, problem = null) }; go() }
    fun remove(keys: Collection<String>) {
        if (busy in keys) { job?.cancel(); job = null; busy = null }
        val gone = all.filter { it.key in keys }
        all = all.filter { it.key !in keys }; Store.keepDownloads(all)
        Store.scope.launch(Dispatchers.IO) { gone.forEach { g -> dir.listFiles()?.filter { it.name.startsWith(Saved.name(g.key) + ".") }?.forEach { it.delete() } } }
        go()
    }
    /** The network is back: what failed on it goes on */
    fun again() { if (all.any { !it.done && it.problem != null }) { all = all.map { if (!it.done) it.copy(problem = null) else it } }; go() }

    fun go() {
        if (job?.isActive == true) { if (waiting) { job?.cancel(); job = null; busy = null }; return }
        if (!Store.online || waiting) return
        val next = all.firstOrNull { !it.done && !it.paused && it.problem == null } ?: return
        busy = next.key; progress = if (next.size > 0) (next.file.length().toFloat() / next.size).coerceIn(0f, 1f) else 0f
        DownloadService.wake(Store.ctx)
        job = Store.scope.launch {
            var why: String? = null
            for (n in 1..4) {
                why = runCatching { withContext(Dispatchers.IO) { fetch(next.key) } }.exceptionOrNull()?.also { if (it is kotlinx.coroutines.CancellationException) throw it }?.let(::whyNot)
                if (why == null || !Store.online) break
                delay(n * 2500L)
            }
            // without internet it simply waits
            if (why != null && Store.online) change(next.key) { it.copy(problem = why) }
            if (why == null && Store.settings.copyToGallery) ready(next.key)?.let { Gallery.copy(it) }
            busy = null; job = null
            if (Store.online) go()
        }
    }

    private suspend fun fetch(key: String) {
        var s = find(key) ?: return
        val stream = Catalog.source.stream(s.film.id, s.episode?.id)
        if (!stream.download) throw IOException("Film ini tidak boleh diunduh")
        val files = stream.videos.filter { v -> v.height > 0 && listOf(".m3u8", ".mpd").none { v.url.substringBefore('?').endsWith(it) } }.ifEmpty { throw IOException("Film ini hanya bisa ditonton langsung, belum bisa diunduh") }
        // the same one as before, if part of it is here
        val v = files.firstOrNull { it.height == s.height && s.file.exists() } ?: best(files, Store.settings.download.most).also { s.file.delete() }
        val words = stream.subtitles.mapNotNull { w -> val f = File(dir, Saved.name(key) + "." + w.language + "." + w.url.substringBefore('?').substringAfterLast('.').take(4)); runCatching { small(w.url, stream.headers, f); w.copy(url = Uri.fromFile(f).toString()) }.getOrNull() }
        val film = s.film.copy(poster = picture(key, "poster", s.film.poster), wide = picture(key, "wide", s.film.wide))
        val ep = s.episode?.let { it.copy(picture = picture(key, "episode", it.picture)) }
        withContext(Dispatchers.Main) { change(key) { it.copy(film = film, episode = ep, height = v.height, words = words, intro = stream.intro, recap = stream.recap, credits = stream.credits) } }
        s = find(key) ?: return
        val have = s.file.length()
        val req = Request.Builder().url(v.url).apply { stream.headers.forEach { (k, x) -> header(k, x) }; if (have > 0) header("Range", "bytes=$have-") }.build()
        http.newCall(req).execute().use { r ->
            if (r.code == 416 && s.size == have) return@use
            if (!r.isSuccessful) { if (r.code == 416) s.file.delete(); throw IOException("Server menolak unduhan ini (${r.code})") }
            val on = r.code == 206
            val total = r.body.contentLength().let { if (it < 0) 0 else it + if (on) have else 0 }
            if (total > 0 && dir.usableSpace < total - (if (on) have else 0) + 200_000_000) throw IOException("Ruang di HP tidak cukup. Film ini perlu ${bytes(total)}")
            withContext(Dispatchers.Main) { change(key) { it.copy(size = total) } }
            var got = if (on) have else 0L; var told = 0L
            FileOutputStream(s.file, on).use { out -> r.body.byteStream().use { input ->
                val buf = ByteArray(128 * 1024)
                while (true) {
                    coroutineContext.ensureActive()
                    val n = input.read(buf); if (n < 0) break
                    out.write(buf, 0, n); got += n
                    val now = System.currentTimeMillis()
                    if (total > 0 && now - told > 400) { told = now; withContext(Dispatchers.Main) { progress = got.toFloat() / total } }
                }
            } }
            if (total > 0 && got < total) throw IOException("Unduhan terputus. Coba lagi.")
        }
        withContext(Dispatchers.Main) { change(key) { it.copy(done = true, size = it.file.length(), on = System.currentTimeMillis()) } }
    }
    private fun small(url: String, headers: Map<String, String>, to: File) { if (to.length() > 0) return; http.newCall(Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.build()).execute().use { r -> if (!r.isSuccessful) throw IOException("${r.code}"); to.outputStream().use { o -> r.body.byteStream().copyTo(o) } } }
    /** Its picture too, so it's there without internet */
    private fun picture(key: String, what: String, url: String?): String? { if (url == null || !url.startsWith("http")) return url; val f = File(dir, Saved.name(key) + "." + what + ".img"); return runCatching { small(url, emptyMap(), f); Uri.fromFile(f).toString() }.getOrDefault(url) }

    private var tidied: String? = null
    /** An episode was seen to its end. With "Unduhan pintar" it goes, and the next one comes. */
    fun watched(f: Film, e: Episode, seasons: List<Season>) {
        if (!Store.settings.smart || tidied == e.id || ready(e.id) == null) return
        tidied = e.id
        val list = seasons.flatMap { s -> s.episodes.map { s.name to it } }
        val next = list.getOrNull(list.indexOfFirst { it.second.id == e.id } + 1)
        if (next != null && next.second.id != e.id) add(f, next.second, next.first)
        // the file stays open as long as it plays
        Store.scope.launch { while (Now.episode?.id == e.id) delay(1500); remove(listOf(e.id)) }
    }
}

/** A copy in Movies/LumiBox, for other apps. From Android 10 on, where no permission is needed for it. */
object Gallery {
    val can = Build.VERSION.SDK_INT >= 29
    suspend fun copy(s: Saved): Boolean = withContext(Dispatchers.IO) {
        if (!can || s.copy != null) return@withContext s.copy != null
        runCatching {
            val r = Store.ctx.contentResolver
            val head = s.file.inputStream().use { i -> ByteArray(4).also { i.read(it) } }
            val webm = head[0] == 0x1A.toByte() && head[1] == 0x45.toByte()
            val title = (s.film.title + (s.episode?.let { " " + mark(s.season, it).replace(":", "") + " " + it.title } ?: "")).map { if (it in "\\/:*?\"<>|") ' ' else it }.joinToString("").trim()
            val uri = r.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, title + if (webm) ".webm" else ".mp4"); put(MediaStore.Video.Media.MIME_TYPE, if (webm) "video/webm" else "video/mp4"); put(MediaStore.Video.Media.TITLE, title)
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/LumiBox"); put(MediaStore.Video.Media.IS_PENDING, 1)
            }) ?: return@runCatching false
            try { r.openOutputStream(uri)!!.use { o -> s.file.inputStream().use { it.copyTo(o) } } } catch (e: Exception) { r.delete(uri, null, null); throw e }
            r.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            withContext(Dispatchers.Main) { Downloads.copied(s.key, uri.toString()) }
            true
        }.getOrDefault(false)
    }
}

/** Keeps the phone awake for the downloads, with a notification that shows how far they are. */
class DownloadService : Service() {
    private var job: Job? = null
    companion object {
        private const val ID = 7
        fun wake(ctx: Context) { runCatching { ctx.startForegroundService(Intent(ctx, DownloadService::class.java)) } }
    }
    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("unduhan", "Unduhan", NotificationManager.IMPORTANCE_LOW))
        runCatching { if (Build.VERSION.SDK_INT >= 29) startForeground(ID, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(ID, note()) }
        if (job == null) job = Store.scope.launch {
            while (isActive) { delay(900); if (Downloads.busy == null) { delay(1200); if (Downloads.busy == null) break }; runCatching { nm.notify(ID, note()) } }
            job = null; stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
        }
        return START_NOT_STICKY
    }
    override fun onTimeout(startId: Int, fgsType: Int) { job?.cancel(); job = null; stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
    private fun note(): Notification {
        val s = Downloads.busy?.let(Downloads::find)
        val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java).putExtra("tab", "unduhan"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val rest = Downloads.all.count { !it.done && !it.paused && it.problem == null } - 1
        return Notification.Builder(this, "unduhan").setSmallIcon(R.drawable.ic_stat).setContentTitle(s?.let { it.film.title + (it.episode?.let { e -> " · " + mark(s.season, e) } ?: "") } ?: "Mengunduh")
            .setContentText("${(Downloads.progress * 100).toInt()}%" + if (rest > 0) "  ·  $rest lagi menunggu" else "").setProgress(100, (Downloads.progress * 100).toInt(), Downloads.progress == 0f).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open).build()
    }
}
