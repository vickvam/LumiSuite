package com.vickvam.lumitube

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vickvam.lumitube.yt.Addresses
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.YouTube
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lumi.desk.Context
import lumi.desk.Log
import lumi.desk.Mp4
import lumi.desk.Toast
import lumi.desk.Web
import lumi.desk.fileName
import lumi.desk.freeFile
import lumi.desk.knownFolder
import lumi.desk.media.ExoPlayer
import lumi.desk.media.FileSupply
import lumi.desk.media.MediaItem
import lumi.desk.media.MediaSource
import lumi.desk.media.UrlSupply
import java.io.File

// What the shared sources ask the system for, as Windows has it.

object R {
    object drawable { const val ic_drop = "drawable/ic_drop.xml"; const val ic_stat = "drawable/ic_stat.xml" }
    object font { const val jakarta_regular = "font/jakarta_regular.ttf"; const val jakarta_medium = "font/jakarta_medium.ttf"; const val jakarta_semibold = "font/jakarta_semibold.ttf"; const val jakarta_bold = "font/jakarta_bold.ttf"; const val jakarta_extrabold = "font/jakarta_extrabold.ttf" }
}

object Sources {
    private fun net(url: String) = UrlSupply(YouTube.net, url, YouTube.headersFor(url))
    fun online(a: Addresses, height: Int, meta: MediaItem, plain: Boolean = Store.fast): MediaSource =
        if (a.hls != null) MediaSource(null, null, meta, a.hls, YouTube.headersFor(a.hls)) else MediaSource(net(a.pick(height, plain).url), net(a.sound), meta)
    fun offline(ctx: Context, video: File?, audio: File?, meta: MediaItem): MediaSource = if (video == null) MediaSource(FileSupply(audio!!), null, meta) else MediaSource(FileSupply(video), audio?.let(::FileSupply), meta)
    fun small(ctx: Context, sound: Boolean) = ExoPlayer("LumiTube", true, true).apply { repeatMode = lumi.desk.media.Player.REPEAT_MODE_ONE }
    fun player(ctx: Context) = ExoPlayer("LumiTube", Store.fast, buttons = true).also { e -> e.pressed = { w -> when (w) { "next" -> Now.next(); "previous" -> Now.previous(); "play" -> if (Now.open && !e.playWhenReady) Now.toggle(); else -> if (e.playWhenReady) Now.toggle() } } }
}

/** Only televisions get the next video ready beforehand. */
object Ready { fun look(c: Clip) {}; fun take(a: Addresses, id: String, height: Int, plain: Boolean, start: Long): Pair<MediaSource, Long>? = null }

/** Sharp stills of the segments are cut on the phone only; here YouTube's own are shown. */
object Frames { val ready = mutableStateMapOf<String, File>(); fun key(id: String, at: Double) = "${id}_${at.toInt()}"; fun want(id: String, at: Double) {}; fun fresh() {} }

/** What goes on after the window was closed, and how far it is; the sign beside the clock shows it. */
object DownloadService {
    var line by mutableStateOf<String?>(null); private set
    fun start(ctx: Context) { if (line == null) line = "Menyiapkan unduhan" }
    fun stop(ctx: Context) { line = null }
    fun show(ctx: Context, title: String, p: Float) { line = if (p < 0) title else "Mengunduh ${(p * 100).toInt()}%  ·  ${title.take(60)}" }
}

/** Google's own sign-in page, in a window of its own. LumiTube never reads what's typed there. */
class LoginActivity { companion object {
    private var on = false
    fun open() {
        if (on) return
        on = true
        Store.scope.launch {
            val url = "https://accounts.google.com/ServiceLogin?service=youtube&uilel=3&passive=true&hl=id&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26app%3Ddesktop%26hl%3Did%26next%3D%252F"
            runCatching { withContext(Dispatchers.IO) { Web.signIn("Masuk ke YouTube", url, App.icon, Store.settings.look != Look.Light) } }
                .onSuccess { c -> if (c != null) { lumi.desk.CookieManager.keep(c); Sync.run() } }.onFailure { Toast.say(it.message ?: "Halaman masuk tidak bisa dibuka") }
            on = false
        }
    }
} }

/** The code that opens YouTube's locked addresses, as files for the small program that runs it. */
fun solverCode(): List<File> = listOf("solver-lib.js" to ";globalThis.lib=lib;globalThis.require=function(n){return (lib.lib||lib)[n]};0", "solver-core.js" to ";globalThis.jsc=jsc;0").map { (n, end) ->
    File(File(Store.ctx.cacheDir, "pemecah").apply { mkdirs() }, "${BuildConfig.VERSION_NAME}-$n").also { f -> if (!f.exists()) f.writeText(Store::class.java.getResource("/$n")!!.readText() + end) }
}

/** Finished downloads once more as one ordinary file each, in Windows' folder for videos. */
object Gallery {
    private var job: Job? = null
    var busy by mutableStateOf<String?>(null); private set
    val allowed get() = true
    val folder get() = File(App.media ?: knownFolder(false), "LumiTube")
    fun go() {
        if (job?.isActive == true || !Store.settings.toGallery) return
        job = Store.scope.launch {
            while (Store.settings.toGallery) {
                val d = Downloads.all.lastOrNull { it.done && it.gallery == null } ?: break
                busy = d.clip.id
                val at = withContext(Dispatchers.IO) { runCatching { put(d) }.getOrElse { Log.w("LumiTube", "salinan", it); null } }
                if (Downloads.find(d.clip.id) == null) at?.let(::delete) else Downloads.inGallery(d.clip.id, at ?: "-")
            }
            busy = null
        }
    }
    private fun put(d: Download): String {
        val parts = listOfNotNull(d.video(), d.sound())
        check(parts.isNotEmpty() && parts.all(Mp4::isOne)) { "Bukan MP4" }
        check(folder.apply { mkdirs() }.usableSpace > d.bytes + 100_000_000) { "Ruang penyimpanan tidak cukup" }
        val to = freeFile(if (d.height == 0) File(App.media ?: knownFolder(true), "LumiTube") else folder, fileName(d.clip.title, d.clip.id) + if (d.height == 0) ".m4a" else ".mp4")
        try { Mp4.join(parts, to) } catch (e: Throwable) { to.delete(); throw e }
        return to.path
    }
    fun delete(at: String) { if (at != "-") File(at).delete() }
}
