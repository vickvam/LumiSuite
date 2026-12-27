package com.vickvam.lumitube

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings as Android
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.vickvam.lumitube.yt.objects
import com.vickvam.lumitube.yt.open
import com.vickvam.lumitube.yt.whyNot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Updates from the GitHub releases of LumiSuite. The repo can hold more apps, so only tags "lumitube-v…" count. */
object Updater {
    const val REPO = "vickvam/LumiSuite"
    /** Each app has its own releases: the phone's are "lumitube-v…", those for a television "lumitube-tv-v…" */
    private val TAG = if (BuildConfig.TV) "lumitube-tv-v" else "lumitube-v"
    private val FILE = if (BuildConfig.TV) "LumiTube-TV" else "LumiTube"

    data class Release(val version: String, val url: String, val size: Long, val sha256: String?, val notes: String)

    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object Latest : State
        /** There is one; whether it's wanted is asked first. */
        data class Available(val release: Release) : State
        data class Loading(val release: Release, val progress: Float) : State
        data class Ready(val release: Release, val file: File) : State
        data class Failed(val why: String) : State
    }

    var state by mutableStateOf<State>(State.Idle); private set

    /** Whether the question about an update is on screen. */
    var asking by mutableStateOf(false)
    private var lookedAt = 0L
    /** The version that runs; the test build can pretend to be another. */
    private val installed get() = if (BuildConfig.BUILD_TYPE == "smoke") runCatching { File(Store.ctx.filesDir, "version.txt").readText().trim() }.getOrDefault(BuildConfig.VERSION_NAME) else BuildConfig.VERSION_NAME

    /** At every opening of the app. */
    fun opened() { if (Store.settings.updateOnStart && System.currentTimeMillis() - lookedAt > 60_000) { lookedAt = System.currentTimeMillis(); check(quiet = true) } }

    /** Looks for a newer release and asks whether to install it. `quiet`: says nothing when there is none. */
    fun check(quiet: Boolean = false) {
        if (state is State.Checking || state is State.Loading || quiet && state is State.Ready) { if (state is State.Ready) asking = true; return }
        state = State.Checking
        Store.scope.launch {
            try {
                val r = withContext(Dispatchers.IO) { runCatching { newest(fetch(), installed) }.getOrElse { e -> runCatching { published(installed) }.getOrElse { throw e } } }
                if (r == null) { state = if (quiet) State.Idle else State.Latest; return@launch }
                state = State.Available(r); asking = true
            } catch (e: Exception) { state = if (quiet) State.Idle else State.Failed(whyNot(e)) }
        }
    }

    /** Downloads the update that was asked about, then hands it to Android's installer. */
    fun get(r: Release, ctx: Context) {
        state = State.Loading(r, 0f)
        Store.scope.launch {
            try {
                val f = withContext(Dispatchers.IO) { download(r) }
                state = State.Ready(r, f)
                if (asking) runCatching { install(ctx, f) }
            } catch (e: Exception) { state = State.Failed(whyNot(e)) }
        }
    }

    private fun fetch(): JSONArray {
        val c = open("https://api.github.com/repos/$REPO/releases?per_page=50", 12_000, mapOf("Accept" to "application/vnd.github+json"))
        try {
            if (c.responseCode == 403 || c.responseCode == 429) throw IOException("GitHub sedang membatasi permintaan. Coba lagi nanti")
            if (c.responseCode >= 400) throw IOException("GitHub tidak bisa dihubungi (${c.responseCode})")
            return JSONArray(c.inputStream.bufferedReader().readText())
        } finally { c.disconnect() }
    }

    /** The same without GitHub's API, which answers only 60 times an hour for everyone behind one address, as on mobile data:
     *  the version written in the repo, if its APK is really there. */
    fun published(installed: String): Release? {
        val said = open("https://raw.githubusercontent.com/$REPO/main/LumiTube/${if (BuildConfig.TV) "tv/" else ""}version.properties", 12_000)
        val v = try {
            if (said.responseCode >= 400) throw IOException("GitHub tidak bisa dihubungi (${said.responseCode})")
            said.inputStream.bufferedReader().readLines().firstOrNull { it.startsWith("versionName=") }?.substringAfter('=')?.trim() ?: throw IOException("Versi terbaru tidak terbaca")
        } finally { said.disconnect() }
        if (!newer(v, installed)) return null
        val url = "https://github.com/$REPO/releases/download/$TAG$v/$FILE-$v.apk"
        val c = open(url, 12_000).apply { requestMethod = "HEAD" }
        try { return if (c.responseCode == 200) Release(v, url, c.contentLengthLong.coerceAtLeast(0), null, "") else null } finally { c.disconnect() }
    }

    /** The newest release above `installed` that has an APK. */
    fun newest(releases: JSONArray, installed: String): Release? = releases.objects()
        .filter { it.optString("tag_name").startsWith(TAG) && !it.optBoolean("draft") && !it.optBoolean("prerelease") }
        .mapNotNull { r ->
            val a = r.optJSONArray("assets")?.objects().orEmpty().firstOrNull { it.optString("name").endsWith(".apk") } ?: return@mapNotNull null
            val url = a.optString("browser_download_url").takeIf { it.startsWith("https://github.com/$REPO/") } ?: return@mapNotNull null
            Release(r.getString("tag_name").removePrefix(TAG), url, a.optLong("size"), a.optString("digest").takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:"), r.optString("body").trim())
        }
        .fold(null as Release?) { best, r -> if (newer(r.version, best?.version ?: installed)) r else best }

    fun newer(a: String, b: String): Boolean {
        fun parse(v: String) = v.split('.').map { p -> p.takeWhile { it.isDigit() }.toLongOrNull() ?: 0L }
        val (x, y) = parse(a) to parse(b)
        for (i in 0 until maxOf(x.size, y.size)) { val d = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 }); if (d != 0) return d > 0 }
        return false
    }

    private suspend fun download(r: Release): File {
        val dir = File(Store.ctx.cacheDir, "updates").apply { deleteRecursively(); mkdirs() }
        val f = File(dir, "LumiTube-${r.version.filter { it.isDigit() || it == '.' }}.apk")
        val sha = MessageDigest.getInstance("SHA-256")
        val c = open(r.url, 30_000)
        try {
            if (c.responseCode >= 400) throw IOException("Unduhan gagal (${c.responseCode})")
            var got = 0L
            var shown = 0L
            c.inputStream.use { input -> f.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n); sha.update(buf, 0, n); got += n
                    if (got - shown > 200_000 && r.size > 0) { shown = got; withContext(Dispatchers.Main) { state = State.Loading(r, got.toFloat() / r.size) } }
                }
            } }
            if (r.size > 0 && got != r.size) throw IOException("Unduhan terputus. Coba lagi")
        } finally { c.disconnect() }
        val sum = sha.digest().joinToString("") { "%02x".format(it) }
        if (r.sha256 != null && !r.sha256.equals(sum, true)) { f.delete(); throw IOException("File pembaruan rusak dan sudah dihapus") }
        val (mine, theirs) = keys(Store.ctx, null) to keys(Store.ctx, f)
        if (mine.isNotEmpty() && theirs.isNotEmpty() && mine != theirs) { f.delete(); throw IOException("Pembaruan ini ditandatangani kunci lain dan ditolak") }
        return f
    }

    @Suppress("DEPRECATION")
    private fun keys(ctx: Context, apk: File?): Set<String> = runCatching {
        val flag = if (android.os.Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val p: PackageInfo? = if (apk == null) ctx.packageManager.getPackageInfo(ctx.packageName, flag) else ctx.packageManager.getPackageArchiveInfo(apk.path, flag)
        (if (android.os.Build.VERSION.SDK_INT >= 28) p?.signingInfo?.apkContentsSigners else p?.signatures)?.map { it.toCharsString() }?.toSet()
    }.getOrNull().orEmpty()

    /** Android's own installer takes over; the first time it asks to allow installs from LumiTube. */
    fun install(ctx: Context, f: File) {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(Intent(Android.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
