package com.vickvam.lumimusic

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vickvam.lumimusic.yt.Addresses
import com.vickvam.lumimusic.yt.Link
import com.vickvam.lumimusic.yt.Song
import com.vickvam.lumimusic.yt.YouTube
import com.vickvam.lumimusic.yt.fileOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lumi.desk.Context
import lumi.desk.Mp4
import lumi.desk.Toast
import lumi.desk.Web
import lumi.desk.WebM
import lumi.desk.fileName
import lumi.desk.freeFile
import lumi.desk.knownFolder
import lumi.desk.media.ExoPlayer
import lumi.desk.media.FileSupply
import lumi.desk.media.HttpRefused
import lumi.desk.media.MediaSource
import lumi.desk.media.Supply
import lumi.desk.media.Tone
import lumi.desk.media.UrlSupply
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import java.io.File
import java.io.IOException
import java.io.InputStream

// What the shared sources ask the system for, as Windows has it.

object R {
    object drawable { const val ic_drop = "drawable/ic_drop.xml"; const val ic_stat = "drawable/ic_stat.xml" }
    object font { const val jakarta_regular = "font/jakarta_regular.ttf"; const val jakarta_medium = "font/jakarta_medium.ttf"; const val jakarta_semibold = "font/jakarta_semibold.ttf"; const val jakarta_bold = "font/jakarta_bold.ttf"; const val jakarta_extrabold = "font/jakarta_extrabold.ttf" }
}

/** A song: from a file, a download, what was heard before, or YouTube, whose address for it is looked up only when the player gets to it. */
class SongSupply(private val id: String, private val picture: Boolean) : Supply() {
    private var ready = false
    private var file: File? = null
    private var kept: lumi.desk.media.Store.Kept? = null
    private var from: Addresses? = null
    private var url = ""
    /** Which file it is reading: another one's bytes don't fit behind it */
    private var kind: String? = null
    private var quality = Quality.High
    private var size = -1L
    private var refusals = 0

    @Synchronized private fun prepare() {
        if (ready) return
        if (BuildConfig.BUILD_TYPE == "smoke") File(Downloads.dir, if (picture) "uji.video" else "uji.audio").takeIf { it.exists() }?.let { file = it }
        if (file == null && !picture) {
            if (id.startsWith("file:")) file = File(id.removePrefix("file:")).also { if (!it.exists()) throw IOException("File lagu ini sudah tidak ada") }
            else Downloads.find(id)?.takeIf { it.done && it.audio().exists() }?.let { file = it.audio() }
            // the whole song is here already: no question to YouTube at all
            if (file == null) for (q in Quality.entries) if (kept == null && (q <= Store.quality || !Store.online)) kept = Sources.cache.find("$id~$q~").firstOrNull { it.whole }?.also { it.touch(); size = it.size }
        }
        file?.let { size = it.length() }
        if (file == null && kept == null) online()
        ready = true
    }

    private fun online() {
        if (kind == null) quality = Store.quality
        while (true) {
            val a = YouTube.video(id)
            val urls = if (picture) a.pictures.map { it.url } else a.sounds.map { it.url }
            url = if (kind != null) urls.firstOrNull { fileOf(it) == kind } ?: throw IOException("Sumber lagu ini berganti") else if (picture) (a.pick(720) ?: throw IOException("Lagu ini tidak punya video")).url else a.sound(quality).url
            from = a
            try {
                if (size < 0) size = Regex("[?&]clen=(\\d+)").find(url)?.groupValues?.get(1)?.toLongOrNull() ?: UrlSupply.part(YouTube.net, url, YouTube.headersFor(url), 0, 1).use(UrlSupply::total)
                kind = fileOf(url)
                if (kept == null) kept = Sources.cache.of("$id~${if (picture) "video" else quality}~$kind", size)
                return
            } catch (e: IOException) { another(e) }
        }
    }
    /** YouTube refuses an address now and then: another one is found, and it goes on from the same place. */
    @Synchronized private fun another(e: IOException) { if (e !is HttpRefused || e.code != 403 && e.code != 410 || ++refusals > 3) throw e; YouTube.refused(id, from) }

    override fun size(): Long { prepare(); return size }
    override fun from(at: Long): InputStream { prepare(); return file?.let { FileSupply(it).from(at) } ?: Reader(at) }

    /** Reads what's kept from the disk and the rest from YouTube, and keeps that too. */
    private inner class Reader(private var at: Long) : InputStream() {
        private val k = kept!!
        private var net: InputStream? = null
        private var netAt = 0L; private var netEnd = 0L
        private val piece = ByteArray(k.bit)
        private var tries = 0
        /** What was read further than asked for */
        private var left: ByteArray? = null
        override fun read(): Int { val b = ByteArray(1); return if (read(b, 0, 1) < 0) -1 else b[0].toInt() and 255 }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (at >= size) return -1
            left?.let { l -> val m = minOf(l.size, len); System.arraycopy(l, 0, b, off, m); at += m; left = if (m < l.size) l.copyOfRange(m, l.size) else null; return m }
            while (true) {
                if (net == null && k.has(at)) return k.read(at, b, off, len).also { if (it > 0) at += it }
                try {
                    if (net == null) {
                        if (url.isEmpty()) synchronized(this@SongSupply) { if (url.isEmpty()) online() }
                        val a = k.start(at); netEnd = k.gap(at, 4_000_000)
                        net = UrlSupply.part(YouTube.net, url, YouTube.headersFor(url), a, netEnd).body.byteStream(); netAt = a
                    }
                    // from the start of the piece on, so whole ones can be kept
                    val into = (netAt % k.bit).toInt()
                    val n = net!!.read(piece, into, minOf((k.bit - into).toLong(), netEnd - netAt).toInt())
                    if (n < 0) throw IOException("terputus")
                    val was = netAt; netAt += n; tries = 0
                    if (netAt % k.bit == 0L || netAt == size) k.put((was / k.bit).toInt(), piece, ((netAt - 1) % k.bit + 1).toInt())
                    if (netAt >= netEnd) { net!!.close(); net = null }
                    if (netAt > at) { val from = (at - (was / k.bit) * k.bit).toInt(); val m = minOf((netAt - at).toInt(), len); System.arraycopy(piece, from, b, off, m); at += m; if (at < netAt) left = piece.copyOfRange(from + m, from + m + (netAt - at).toInt()); return m }
                } catch (e: IOException) {
                    runCatching { net?.close() }; net = null; left = null
                    if (e is HttpRefused) { another(e); synchronized(this@SongSupply) { online() } } else { if (++tries > 4) throw e; Thread.sleep(400L * tries) }
                }
            }
        }
        override fun close() { net?.close(); net = null }
    }
}

object Sources {
    lateinit var cache: lumi.desk.media.Store; private set
    fun start(ctx: Context) { cache = lumi.desk.media.Store(File(ctx.cacheDir, "lagu")) { Store.settings.cache * 1_000_000L } }
    fun player() = ExoPlayer("LumiMusic", Store.fast, buttons = true) { i ->
        val id = i.uri!!.lastPathSegment!!
        if (i.uri!!.host == "video") MediaSource(SongSupply(id, true), SongSupply(i.mediaId, false), i) else MediaSource(SongSupply(id, false), null, i)
    }.also { e -> Tone.player = e; e.pressed = { w -> when (w) { "next" -> Now.forward(); "previous" -> Now.back(); "play" -> if (Now.song != null && !Now.going) Now.toggle(); else -> if (Now.going) Now.toggle() } } }
    fun resized() { Store.scope.launch(Dispatchers.IO) { runCatching { cache.fit() } } }
    val kept get() = cache.used
    fun forget() = cache.clear()
}

/** Finished downloads once more as ordinary files in Windows' folder for music, with names, cover and words inside. */
val folder get() = File(App.media ?: knownFolder(true), "LumiMusic")
fun copyOf(d: Download, about: About): String {
    val webm = WebM.isOne(d.audio())
    val to = freeFile(folder, fileName(Copies.named(d.song), d.song.id) + if (webm) ".ogg" else ".m4a")
    try {
        if (webm) {
            // the head stands before the sound, so it's known at the first packet
            WebM(d.audio()).use { w -> to.outputStream().buffered().use { out -> var o: Ogg? = null; w.packets { p -> (o ?: Ogg(out, w.head, about).also { o = it }).packet(p) }; (o ?: throw IOException("Tidak ada suara")).end() } }
        } else { Mp4.join(listOf(d.audio()), to); Mp4Tags.write(to, about) }
    } catch (e: Throwable) { to.delete(); throw e }
    return to.path
}

/** The music that's on the computer itself. */
object Files {
    var songs by mutableStateOf<List<Song>?>(null); private set
    const val allowed = true
    private val ENDS = setOf("mp3", "m4a", "flac", "ogg", "opus", "wav", "wma", "aac")
    fun load() { Store.scope.launch { songs = withContext(Dispatchers.IO) { runCatching(::read).getOrDefault(emptyList()) } } }
    private fun read(): List<Song> {
        java.util.logging.Logger.getLogger("org.jaudiotagger").level = java.util.logging.Level.OFF
        // copies of downloads are in the app already
        val own = Downloads.all.mapNotNullTo(HashSet()) { it.copy }
        val covers = File(Store.ctx.cacheDir, "sampul").apply { mkdirs() }
        return (App.media ?: knownFolder(true)).walkTopDown().maxDepth(8).filter { it.isFile && it.extension.lowercase() in ENDS && it.path !in own }.take(5000).map { f ->
            val a = runCatching { AudioFileIO.read(f) }.getOrNull()
            fun tag(k: FieldKey) = runCatching { a?.tag?.getFirst(k)?.trim() }.getOrNull().orEmpty()
            val art = File(covers, "%08x-%d.jpg".format(f.path.hashCode(), f.lastModified() / 1000))
            if (!art.exists()) runCatching { a?.tag?.firstArtwork?.binaryData?.let(art::writeBytes) }
            // without words inside, the name says it: "Artist - Title"
            val said = f.nameWithoutExtension.split(" - ", limit = 2)
            Song("file:${f.path}", tag(FieldKey.TITLE).ifEmpty { said.last() }, listOf(Link(tag(FieldKey.ARTIST).ifEmpty { if (said.size > 1) said[0] else "Tidak dikenal" })), tag(FieldKey.ALBUM).takeIf { it.isNotEmpty() }?.let { Link(it) }, art.takeIf { it.exists() }?.let { lumi.desk.Uri.fromFile(it).toString() }, (a?.audioHeader?.trackLength ?: 0).toDouble())
        }.sortedBy { it.title.lowercase() }.toList()
    }
}

/** What goes on after the window was closed, and how far it is; the sign beside the clock shows it. */
object DownloadService {
    var line by mutableStateOf<String?>(null); private set
    fun start(ctx: Context) { if (line == null) line = "Menyiapkan unduhan" }
    fun stop(ctx: Context) { line = null }
    fun show(ctx: Context, title: String, p: Float) { line = "Mengunduh ${(p * 100).toInt()}%  ·  ${title.take(60)}" }
}

/** Google's own sign-in page, in a window of its own. LumiMusic never reads what's typed there. */
class LoginActivity { companion object {
    private var on = false
    fun open() {
        if (on) return
        on = true
        Store.scope.launch {
            val url = "https://accounts.google.com/ServiceLogin?service=youtube&uilel=3&passive=true&hl=id&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26app%3Ddesktop%26hl%3Did%26next%3Dhttps%253A%252F%252Fmusic.youtube.com%252F"
            runCatching { withContext(Dispatchers.IO) { Web.signIn("Masuk ke YouTube Music", url, App.icon, Store.settings.look != Look.Light) } }
                .onSuccess { c -> if (c != null) { lumi.desk.CookieManager.keep(c); com.vickvam.lumimusic.ui.Pages.forget(); Sync.run() } }.onFailure { Toast.say(it.message ?: "Halaman masuk tidak bisa dibuka") }
            on = false
        }
    }
} }

/** The code that opens YouTube's locked addresses, as files for the small program that runs it. */
fun solverCode(): List<File> = listOf("solver-lib.js" to ";globalThis.lib=lib;globalThis.require=function(n){return (lib.lib||lib)[n]};0", "solver-core.js" to ";globalThis.jsc=jsc;0").map { (n, end) ->
    File(File(Store.ctx.cacheDir, "pemecah").apply { mkdirs() }, "${BuildConfig.VERSION_NAME}-$n").also { f -> if (!f.exists()) f.writeText(Store::class.java.getResource("/$n")!!.readText() + end) }
}
