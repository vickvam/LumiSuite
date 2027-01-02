// The PO Token in the phone's own WebView. BotGuard, the check YouTube puts on its player, is run there: the program,
// its code and the visitor come from the site's own home page (see PoTokenRules), as YouTube hands them to its own
// player, and what it answers is exchanged for a token. One WebView serves many videos until its token runs out;
// refused tokens start it over. Nothing here throws at the caller: no token simply leaves the older ways. Every call
// blocks: keep it off the main thread. Idea from Flow (github.com/Flow-Tube/Flow) and Metrolist; written for LumiMusic.
package com.vickvam.lumimusic.yt

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Which of YouTube's pages the check is taken from. */
class Site(val home: String, val cookie: String)

@SuppressLint("StaticFieldLeak")
object PoTokens : TokenSource {
    private lateinit var ctx: Context
    private val main = Handler(Looper.getMainLooper())
    private const val REQUEST_KEY = "O43z0dpjhgX20SCx4KAo"
    private const val GENERATE_IT = "https://jnn-pa.googleapis.com/\$rpc/google.internal.waa.v1.Waa/GenerateIT"
    private const val CHECK_LIFE = 5 * 3600_000L
    private const val TOKEN_LIFE = 40 * 60_000L

    fun start(context: Context) { ctx = context.applicationContext }

    /** One check: what the home page handed its player, and the tokens made from it. */
    private class Check {
        var at = 0L
        var visitorData = ""
        var clientVersion = ""
        var apiKey = ""
        val tokens = HashMap<String, Pair<String, Long>>()
    }

    private var web: WebView? = null
    private val talk = Talk()
    private val checks = HashMap<String, Check>()

    /** Why the last token failed, in a few words; for the notes. */
    @Volatile var lastError: String? = null
        private set

    /** Refused by YouTube: the check runs again for the next video. */
    @Synchronized override fun refused() { checks.clear() }

    /** Prepares the check before the first video is asked for, so that one does not wait for it. */
    fun warm() { runCatching { checkOf(WEB) } }

    /** A video's tokens from youtube.com's own check. */
    @Synchronized override fun pair(videoId: String): PoTokenPair? = runCatching {
        val c = checkOf(WEB) ?: return@runCatching null
        val content = token(c, videoId)
        PoTokenPair(content, content, c.visitorData, c.clientVersion)
    }.onFailure { lastError = "${it.javaClass.simpleName}: ${it.message}"; android.util.Log.w("Lumi", "po token: $lastError") }.getOrNull()

    /** A token bound to [videoId] (a content-bound one, as YouTube's own page asks), kept while it is good. */
    private fun token(c: Check, videoId: String): String {
        val now = System.currentTimeMillis()
        c.tokens[videoId]?.takeIf { now - it.second < TOKEN_LIFE }?.let { return it.first }
        // a cold token (short) is never kept: it would fail minutes into playback
        var token = mint(c, videoId)
        if (isLowTrustPo(token)) token = mint(c, videoId)
        c.tokens[videoId] = token to now
        return token
    }

    private fun checkOf(site: Site): Check? {
        val now = System.currentTimeMillis()
        checks[site.home]?.takeIf { now - it.at < CHECK_LIFE }?.let { return it }
        val html = open(site.home, 8_000, mapOf("User-Agent" to BROWSER_UA, "Accept-Language" to "en-US", "Cookie" to site.cookie))
            .inputStream.use { it.bufferedReader().readText() }
        // the page calls ytAtN with the challenge packed inside a JavaScript string: ytAtN({'R': '...\x7b...'})
        var at = html.indexOf("window.ytAtN(")
        while (at >= 0) {
            var i = at + "window.ytAtN(".length
            while (i < html.length && html[i].isWhitespace()) i++
            if (i < html.length && html[i] == '{') break
            at = html.indexOf("window.ytAtN(", at + 1)
        }
        if (at < 0) throw IOException("Halaman tanpa tantangan")
        val r = html.indexOf("'R':", at)
        if (r < 0) throw IOException("Tantangan tidak berbentuk R")
        val quoted = html.indexOf('\'', r + 4)
        val json = JSONObject(decodeJs(html, quoted + 1, '\''))
        val bg = json.optJSONObject("bgChallenge") ?: throw IOException("Tantangan tidak terbaca")
        val visitor = Regex("\"(?:VISITOR_DATA|EOM_VISITOR_DATA)\":\"([^\"]+)\"").find(html)?.groupValues?.get(1).orEmpty().replace("%3D", "=", true)
        val version = Regex("\"INNERTUBE_CONTEXT_CLIENT_VERSION\":\"([^\"]+)\"").find(html)?.groupValues?.get(1).orEmpty()
        val event = Regex("\"EVENT_ID\":\"([^\"]+)\"").find(html)?.groupValues?.get(1).orEmpty()
        val program = bg.optString("program")
        val name = bg.optString("globalName")
        val url = bg.optJSONObject("interpreterUrl")?.optString("privateDoNotAccessOrElseTrustedResourceUrlWrappedValue").orEmpty()
        if (visitor.isEmpty() || version.isEmpty() || program.isEmpty() || name.isEmpty() || url.isEmpty()) throw IOException("Tantangan tidak lengkap")
        val interpreter = open(if (url.startsWith("//")) "https:$url" else url, 10_000, mapOf("User-Agent" to BROWSER_UA)).inputStream.use { it.bufferedReader().readText() }
        val script = ctx.assets.open("po-token.js").bufferedReader().use { it.readText() }
        load(script, interpreter)?.let { throw IOException(it) }
        say("__lumi.start(${JSONObject.quote(program)},${JSONObject.quote(name)},${JSONObject.quote(event)})")
        val answer = JSONObject(say("__lumi.snapshot(\"\")"))
        // the key the page itself calls the service with (App = the service the check belongs to): never written down here
        val key = Regex("""\"INNERTUBE_API_KEY\":\"([^\"]+)\""").find(html)?.groupValues?.get(1).orEmpty()
        if (key.isEmpty()) throw IOException("Tanpa kunci halaman")
        say("__lumi.minter(${JSONObject.quote(exchange(answer.optString("answer"), key))})")
        return Check().also { it.at = now; it.visitorData = visitor; it.clientVersion = version; it.apiKey = key; checks[site.home] = it }
    }

    /** What GenerateIT answers: the key the tokens are minted with. */
    private fun exchange(answer: String, apiKey: String): String {
        val c = open(GENERATE_IT, 12_000, mapOf("Content-Type" to "application/json+protobuf", "x-goog-api-key" to apiKey,
            "x-user-agent" to "grpc-web-javascript/0.1", "Accept" to "application/json", "User-Agent" to BROWSER_UA))
        c.doOutput = true
        c.outputStream.use { it.write("[\"$REQUEST_KEY\",${JSONObject.quote(answer)}]".toByteArray()) }
        if (c.responseCode != 200) throw IOException("GenerateIT ${c.responseCode}")
        val all = JSONArray(c.inputStream.use { it.bufferedReader().readText() })
        for (i in 0 until all.length()) (all.opt(i) as? String)?.takeIf { it.length > 40 }?.let { return it }
        throw IOException("Tanpa kunci")
    }

    private fun mint(c: Check, binding: String): String {
        val token = say("__lumi.mint(${JSONObject.quote(binding)})")
        if (token.isEmpty()) throw IOException("Token kosong")
        return token
    }

    // ---------- the WebView ----------

    /** A page nobody sees, with no cookies of ours and no way to the network: only the check runs there.
     *  Returns what went wrong, or null when the check's code is in place. */
    private fun load(script: String, interpreter: String): String? {
        val armed = CountDownLatch(1)
        var wrong: String? = null
        main.post {
            runCatching {
                val w = web ?: WebView(ctx).also { w ->
                    w.settings.javaScriptEnabled = true
                    w.settings.blockNetworkLoads = true
                    w.settings.allowFileAccess = false
                    w.settings.allowContentAccess = false
                    w.settings.domStorageEnabled = false
                    w.addJavascriptInterface(talk, "Lumi")
                    web = w
                }
                w.webViewClient = object : android.webkit.WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String) {
                        view.evaluateJavascript(script, null)
                        view.evaluateJavascript(interpreter, null)
                        view.evaluateJavascript("typeof __lumi === 'object' && typeof __lumi.start === 'function' ? 'ok' : 'script'") { r ->
                            if (r.orEmpty().trim('"') != "ok") wrong = "kode tidak termuat"
                            armed.countDown()
                        }
                    }
                }
                w.loadDataWithBaseURL("https://www.youtube.com/", "<!DOCTYPE html><html><head><meta charset=\"utf-8\"></head><body></body></html>", "text/html", "utf-8", null)
            }.onFailure { wrong = it.toString(); armed.countDown() }
        }
        if (!armed.await(15, TimeUnit.SECONDS)) return "halaman terlalu lama"
        return wrong
    }

    /** One piece of the script, and what it answered. */
    private fun say(call: String, waitMs: Int = 12_000): String {
        talk.arm()
        main.post {
            runCatching {
                web?.evaluateJavascript("(function(){try{Promise.resolve($call).then(function(v){Lumi.done(typeof v === 'string' ? v : JSON.stringify(v))}).catch(function(e){Lumi.none(String(e && e.message || e))})}catch(e){Lumi.none(String(e && e.message || e))}})()", null)
            }.onFailure { talk.none(it.toString()) }
        }
        return talk.await(waitMs)
    }

    /** What the page answers, and the thread waiting for it. */
    private class Talk {
        @Volatile private var answer: String? = null
        @Volatile private var failed: String? = null
        private var latch = CountDownLatch(1)

        @Synchronized fun arm() { answer = null; failed = null; latch = CountDownLatch(1) }

        @JavascriptInterface fun done(s: String) { answer = s; latch.countDown() }
        @JavascriptInterface fun none(s: String) { failed = s; latch.countDown() }

        fun await(waitMs: Int): String {
            if (!latch.await(waitMs.toLong(), TimeUnit.MILLISECONDS)) throw IOException("Terlalu lama")
            failed?.let { throw IOException(it.take(120)) }
            return answer.orEmpty()
        }
    }

    /** The home page writes the challenge inside a JavaScript string. */
    private fun decodeJs(s: String, from: Int, quote: Char): String {
        val out = StringBuilder()
        var i = from
        while (i < s.length) {
            val c = s[i++]
            if (c == quote) return out.toString()
            if (c != '\\') { out.append(c); continue }
            when (val e = s[i++]) {
                'x' -> { out.append(s.substring(i, i + 2).toInt(16).toChar()); i += 2 }
                'u' -> { out.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                'n' -> out.append('\n')
                'r' -> out.append('\r')
                't' -> out.append('\t')
                else -> out.append(e)
            }
        }
        throw IOException("Teks tidak selesai")
    }

    private val WEB = Site("https://www.youtube.com/?app=desktop&persist_app=1", "PREF=hl=en&gl=US&app=desktop")
}
