package lumi.assistant.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import lumi.assistant.inti.*
import java.io.File
import java.security.MessageDigest

/** Updates from the GitHub releases of LumiSuite. The repo holds more apps, so only this one's tags count. */
object Updater {
    const val REPO = "vickvam/LumiSuite"
    class Release(val version: String, val url: String, val size: Long, val sha: String, val notes: String)
    sealed interface State { data object Idle : State; data object Checking : State; data object Latest : State; class Available(val r: Release) : State; class Loading(val r: Release, val part: Float) : State; class Ready(val r: Release, val file: File) : State; class Failed(val why: String) : State }
    var state by mutableStateOf<State>(State.Idle); private set
    var asking by mutableStateOf(false)
    private var at = 0L

    fun opened() { if (App.settings.updateOnStart && now() - at > 60_000) { at = now(); check(true) } }
    fun check(quiet: Boolean = false) {
        if (state is State.Checking || state is State.Loading || quiet && state is State.Ready) { if (state is State.Ready) asking = true; return }
        state = State.Checking
        App.act { state = try { val r = withContext(Dispatchers.IO) { newest() }; if (r == null) (if (quiet) State.Idle else State.Latest) else { asking = true; State.Available(r) } } catch (e: Trouble) { if (quiet) State.Idle else State.Failed(e.say) } }
    }
    private fun newest(): Release? {
        val (c, t) = App.k.net.call("GET", "https://api.github.com/repos/$REPO/releases?per_page=60", mapOf("Accept" to "application/vnd.github+json", "User-Agent" to "LumiAssistant"), timeoutMs = 15_000)
        val l = if (c < 400) parse(t).list.filter { it["tag_name"].s.orEmpty().startsWith(TAG) && !it["draft"].b && !it["prerelease"].b }.mapNotNull { r -> val a = r["assets"].list.firstOrNull { it["name"].s.orEmpty().endsWith(END) } ?: return@mapNotNull null; val u = a["browser_download_url"].s?.takeIf { it.startsWith("https://github.com/$REPO/") } ?: return@mapNotNull null; Release(r["tag_name"].s!!.removePrefix(TAG), u, a["size"].n ?: 0, a["digest"].s.orEmpty().removePrefix("sha256:"), r["body"].s.orEmpty().trim()) }
        else {
            // GitHub's interface answers only 60 times an hour for everyone behind one address; the file in the repository always
            val (d, v) = App.k.net.call("GET", "https://raw.githubusercontent.com/$REPO/main/$NOTE", timeoutMs = 12_000); if (d >= 400) throw Trouble("GitHub tidak bisa dihubungi ($d)"); val n = v.lines().firstOrNull { it.startsWith("versionName=") }?.substringAfter('=')?.trim() ?: throw Trouble("Versi terbaru tidak terbaca")
            val u = "https://github.com/$REPO/releases/download/$TAG$n/$FILE-$n$END"; val s = App.k.net.call("GET", "$u.sha256", timeoutMs = 12_000); if (s.first != 200) emptyList() else listOf(Release(n, u, 0, s.second.trim().substringBefore(' '), ""))
        }
        return l.fold(null as Release?) { b, r -> if (newer(r.version, b?.version ?: VERSION)) r else b }
    }
    fun newer(a: String, b: String): Boolean { val p = { v: String -> v.split('.').map { it.takeWhile(Char::isDigit).toLongOrNull() ?: 0L } }; val x = p(a); val y = p(b); for (i in 0 until maxOf(x.size, y.size)) { val d = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 }); if (d != 0) return d > 0 }; return false }
    fun get(r: Release) {
        state = State.Loading(r, 0f)
        App.act { state = try {
            val f = withContext(Dispatchers.IO) {
                val d = updates().apply { wipe(); mkdirs() }; val f = File(d, "$FILE-${r.version.filter { it.isDigit() || it == '.' }}$END"); val m = MessageDigest.getInstance("SHA-256")
                App.k.net.open(Req("GET", r.url, timeoutMs = 600_000)).use { a -> if (a.code >= 400) throw Trouble("Unduhan gagal (${a.code})"); val all = if (r.size > 0) r.size else a.header("content-length")?.toLongOrNull() ?: 0; var got = 0L; var shown = 0L
                    f.outputStream().use { o -> val b = ByteArray(64 * 1024); while (true) { val n = a.stream.read(b); if (n < 0) break; o.write(b, 0, n); m.update(b, 0, n); got += n; if (got - shown > 300_000 && all > 0) { shown = got; val part = got.toFloat() / all; withContext(main) { state = State.Loading(r, part) } } } } }
                if (r.sha.isEmpty() || !m.digest().hex().equals(r.sha, true)) { f.delete(); throw Trouble("File pembaruan rusak dan sudah dihapus") }
                trusted(f)?.let { f.delete(); throw Trouble(it) }; f
            }
            State.Ready(r, f).also { if (asking && App.k.working.isEmpty()) install(f) }
        } catch (e: Trouble) { State.Failed(e.say) } catch (e: java.io.IOException) { State.Failed(whyNot(e)) } }
    }
}
