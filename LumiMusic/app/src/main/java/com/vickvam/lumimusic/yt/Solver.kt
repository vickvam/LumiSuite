package com.vickvam.lumimusic.yt

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Opens the locked addresses some of YouTube's players get. The reading of the player's code is by yt-dlp's EJS
 *  (assets/solver-*.js, Unlicense); it runs in a WebView that has no page, no cookies of ours and no way to the network. */
@SuppressLint("StaticFieldLeak")
object Solver {
    private lateinit var ctx: Context
    private val main = Handler(Looper.getMainLooper())
    private var web: WebView? = null
    private var version = ""
    private var stamp = 0
    private var checked = 0L
    private val known = HashMap<String, String>()

    fun start(context: Context) { ctx = context.applicationContext }

    private fun file(name: String) = File(File(ctx.cacheDir, "player").apply { mkdirs() }, name)

    /** The player's code, kept until YouTube has another. */
    @Synchronized private fun code(): File {
        if (version.isEmpty() || System.currentTimeMillis() - checked > 6 * 3600_000) {
            val api = open("https://www.youtube.com/iframe_api", 10_000).inputStream.use { it.bufferedReader().readText() }
            val now = Regex("player\\\\?/([0-9a-fA-F]{8})\\\\?/").find(api)?.groupValues?.get(1) ?: throw IOException("Kode pemutar YouTube tidak ditemukan")
            if (now != version) { version = now; stamp = 0; known.clear() }
            checked = System.currentTimeMillis()
        }
        val f = file("$version.js")
        if (!f.exists()) {
            f.parentFile?.listFiles()?.forEach { it.delete() }
            val text = open("https://www.youtube.com/s/player/$version/player_ias.vflset/en_US/base.js", 30_000).inputStream.use { it.readBytes() }
            File(f.path + ".new").let { it.writeBytes(text); it.renameTo(f) }
        }
        return f
    }

    /** The keys YouTube's own player carries, one of which its attestation service answers. They are not written down
     *  here: they are read from the player's code, which is already kept for the signatures. None when it can't be read. */
    @Synchronized fun serviceKeys(): List<String> = runCatching {
        Regex("AIza[0-9A-Za-z_\\-]{35}").findAll(code().readText()).map { it.value }.distinct().toList()
    }.getOrDefault(emptyList())

    fun stamp(): Int {
        val f = code()
        if (stamp == 0) stamp = Regex("(?:signatureTimestamp|sts)\\s*:\\s*(\\d{5})").find(f.readText())?.groupValues?.get(1)?.toInt() ?: throw IOException("Kode pemutar YouTube tidak terbaca")
        return stamp
    }

    /** What each locked `s` and each `n` turns into. */
    @Synchronized fun solve(sigs: List<String>, ns: List<String>): Pair<Map<String, String>, Map<String, String>> {
        val f = code()
        val (s, n) = sigs.filter { "s:$it" !in known } to ns.filter { "n:$it" !in known }
        if (s.isNotEmpty() || n.isNotEmpty()) {
            val done = file("$version.done.js")
            val ask = JSONObject().put("type", if (done.exists()) "preprocessed" else "player").put(if (done.exists()) "preprocessed_player" else "player", (if (done.exists()) done else f).readText()).put("output_preprocessed", true)
                .put("requests", JSONArray().put(JSONObject().put("type", "sig").put("challenges", JSONArray(s))).put(JSONObject().put("type", "n").put("challenges", JSONArray(n))))
            val answer = JSONObject(run(ask.toString()))
            answer.optString("error").takeIf { it.isNotEmpty() }?.let { throw IOException("Pemecah gagal: $it") }
            answer.optString("preprocessed_player").takeIf { it.isNotEmpty() }?.let { done.writeText(it) }
            listOf("s", "n").forEachIndexed { i, kind -> answer.getJSONArray("responses").getJSONObject(i).optJSONObject("data")?.let { d -> d.keys().forEach { k -> known["$kind:$k"] = d.getString(k) } } }
        }
        return sigs.mapNotNull { k -> known["s:$k"]?.let { k to it } }.toMap() to ns.mapNotNull { k -> known["n:$k"]?.let { k to it } }.toMap()
    }

    private class Bridge { @Volatile var ask = ""; @Volatile var answer = ""; @Volatile var done = CountDownLatch(1)
        @JavascriptInterface fun take() = ask
        @JavascriptInterface fun give(s: String) { answer = s; done.countDown() } }
    private val bridge = Bridge()

    @SuppressLint("SetJavaScriptEnabled")
    private fun run(ask: String): String {
        check(Looper.myLooper() != Looper.getMainLooper())
        bridge.ask = ask; bridge.done = CountDownLatch(1)
        main.post {
            runCatching {
                val w = web ?: WebView(ctx).also { w ->
                    w.settings.javaScriptEnabled = true
                    w.settings.blockNetworkLoads = true
                    w.settings.allowFileAccess = false
                    w.settings.allowContentAccess = false
                    w.addJavascriptInterface(bridge, "Lumi")
                    // without this, a renderer the system reclaims takes the whole app down with it
                    w.webViewClient = object : android.webkit.WebViewClient() {
                        override fun onRenderProcessGone(view: android.webkit.WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                            android.util.Log.w("Lumi", "pemecah: renderer mati (crash=${detail.didCrash()}), WebView dibuang")
                            view.destroy()
                            if (web === view) web = null
                            bridge.give(JSONObject().put("error", "Pemecah berhenti").toString())
                            return true
                        }
                    }
                    fun asset(n: String) = ctx.assets.open(n).use { it.bufferedReader().readText() }
                    w.evaluateJavascript(asset("solver-lib.js") + ";globalThis.lib=lib;globalThis.require=function(n){return (lib.lib||lib)[n]};0", null)
                    w.evaluateJavascript(asset("solver-core.js") + ";globalThis.jsc=jsc;0", null)
                    web = w
                }
                w.evaluateJavascript("(function(){try{Lumi.give(JSON.stringify(jsc.default(JSON.parse(Lumi.take()))))}catch(e){Lumi.give(JSON.stringify({error:String(e&&e.stack||e)}))}})()", null)
            }.onFailure { bridge.give(JSONObject().put("error", it.toString()).toString()) }
        }
        if (!bridge.done.await(40, TimeUnit.SECONDS)) throw IOException("Pemecah terlalu lama")
        bridge.ask = ""
        // a WebView is heavy: it goes after a minute without work
        main.removeCallbacks(free); main.postDelayed(free, 60_000)
        return bridge.answer
    }

    private val free = Runnable { web?.destroy(); web = null }
}
