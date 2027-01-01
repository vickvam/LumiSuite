package com.vickvam.lumitube.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.vickvam.lumitube.BuildConfig
import com.vickvam.lumitube.Official
import com.vickvam.lumitube.OfficialPlayer

/** To YouTube itself: its app, or else the browser. Said outright, as LumiTube opens such links too. */
fun openYouTube(ctx: Context, id: String) {
    val at = Uri.parse("https://www.youtube.com/watch?v=$id")
    val ways = listOf("com.google.android.youtube", "com.google.android.youtube.tv").map { Intent(Intent.ACTION_VIEW, at).setPackage(it) } +
        Intent(Intent.ACTION_VIEW, at).apply { selector = Intent(Intent.ACTION_VIEW, Uri.parse("https://")).addCategory(Intent.CATEGORY_BROWSABLE) }
    for (i in ways) try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (_: ActivityNotFoundException) {} catch (_: SecurityException) {}
    android.widget.Toast.makeText(ctx, "Aplikasi YouTube dan browser tidak ditemukan", android.widget.Toast.LENGTH_SHORT).show()
}

private tailrec fun Context.activity(): Activity? = this as? Activity ?: (this as? ContextWrapper)?.baseContext?.activity()

/** YouTube's own player, with its own buttons and nothing over it. `onFull`: its button for the whole screen was pressed. */
@Composable
fun OfficialView(o: OfficialPlayer, modifier: Modifier, focus: Boolean = true, full: Boolean = false, onFull: ((Boolean) -> Unit)? = null) = key(o) {
    val life = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(life) {
        var halted = false
        val w = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP && o.going) { halted = true; o.halt() } else if (e == Lifecycle.Event.ON_START && halted) { halted = false; o.hold(true) } }
        life.addObserver(w)
        onDispose { life.removeObserver(w) }
    }
    val page = androidx.compose.runtime.remember { arrayOfNulls<Page>(1) }
    androidx.compose.runtime.LaunchedEffect(full) { if (!full) page[0]?.narrowed() }
    Box(modifier.background(Color.Black)) {
        if (o.problem == null) AndroidView({ c -> FrameLayout(c).also { f -> runCatching { f.addView(Page(c.activity() ?: c, o, focus, onFull).also { page[0] = it }, -1, -1) }.onFailure { o.fail("Android System WebView belum terpasang atau perlu diperbarui di Play Store") } } }, Modifier.fillMaxSize(),
            onRelease = { f -> page[0]?.close(); page[0] = null; f.removeAllViews() })
    }
}

@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
private class Page(ctx: Context, private val o: OfficialPlayer, focus: Boolean, private val onFull: ((Boolean) -> Unit)?) : WebView(ctx) {
    private val main = Handler(Looper.getMainLooper())
    private var whole: View? = null
    private var leave: WebChromeClient.CustomViewCallback? = null
    private val way: (String) -> Unit = { s -> evaluateJavascript(s, null) }

    private inner class Ear { @JavascriptInterface fun say(s: String) { main.post { if (o.send === way) o.hear(s) } } }

    init {
        setBackgroundColor(0xFF000000.toInt())
        // on a television the remote speaks to the app, which passes it on
        isFocusable = focus; isFocusableInTouchMode = focus
        settings.javaScriptEnabled = true; settings.domStorageEnabled = true; settings.mediaPlaybackRequiresUserGesture = false
        settings.allowFileAccess = false; settings.allowContentAccess = false
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        addJavascriptInterface(Ear(), "Lumi")
        webViewClient = object : WebViewClient() {
            // YouTube's name and the title in its player lead to YouTube
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean { if (!r.isForMainFrame) return false; if (r.hasGesture()) openYouTube(context, o.id); return true }
            override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean { o.fail("Pemutar YouTube berhenti. Coba lagi"); return true }
        }
        webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(v: View, cb: CustomViewCallback) {
                val a = context as? Activity
                if (onFull == null || a == null) return cb.onCustomViewHidden()
                whole = v; leave = cb
                (a.window.decorView as ViewGroup).addView(v, FrameLayout.LayoutParams(-1, -1)); onFull(true)
            }
            override fun onHideCustomView() { narrow(); onFull?.invoke(false) }
        }
        o.send = way
        loadDataWithBaseURL(Official.HOME, Official.page(o), "text/html", "utf-8", null)
        if (BuildConfig.BUILD_TYPE == "smoke") setWebContentsDebuggingEnabled(true)
    }

    private fun narrow() { whole?.let { (it.parent as? ViewGroup)?.removeView(it) }; whole = null; leave = null }
    fun narrowed() { leave?.let { narrow(); it.onCustomViewHidden() } }
    fun close() { narrowed(); if (o.send === way) o.send = null; stopLoading(); loadUrl("about:blank"); destroy() }
}
