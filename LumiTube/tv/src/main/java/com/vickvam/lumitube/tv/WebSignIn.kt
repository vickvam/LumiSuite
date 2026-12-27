@file:SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
package com.vickvam.lumitube.tv

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.vickvam.lumitube.ui.Type
import com.vickvam.lumitube.ui.water
import com.vickvam.lumitube.yt.Account
import kotlinx.coroutines.delay

/** A web page with a pointer that the arrow keys move: the pages Google signs you in on aren't made for a remote. */
private class Pointer(ctx: Context) : FrameLayout(ctx) {
    val web = WebView(ctx)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0A5FE0.toInt(); style = Paint.Style.STROKE; strokeWidth = 3 * resources.displayMetrics.density }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x6652CDFF }
    private var x0 = -1f
    private var y0 = -1f
    private var downAt = 0L

    init { setWillNotDraw(false); addView(web, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)) }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); if (x0 < 0 || x0 > w || y0 > h) { x0 = w / 2f; y0 = h / 2f } }

    override fun dispatchDraw(canvas: Canvas) { super.dispatchDraw(canvas); val r = 11 * resources.displayMetrics.density; canvas.drawCircle(x0, y0, r, fill); canvas.drawCircle(x0, y0, r, ring) }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val (dx, dy) = when (e.keyCode) { KeyEvent.KEYCODE_DPAD_LEFT -> -1 to 0; KeyEvent.KEYCODE_DPAD_RIGHT -> 1 to 0; KeyEvent.KEYCODE_DPAD_UP -> 0 to -1; KeyEvent.KEYCODE_DPAD_DOWN -> 0 to 1
            KeyEvent.KEYCODE_DPAD_CENTER -> { press(e.action); return true }
            else -> return super.dispatchKeyEvent(e) }
        if (e.action == KeyEvent.ACTION_DOWN) {
            // the longer it's held, the faster it goes
            val step = resources.displayMetrics.density * minOf(12f + e.repeatCount * 3f, 42f)
            val (x, y) = x0 + dx * step to y0 + dy * step
            // at the edge the page moves instead
            if (y < 0 || y > height) web.scrollBy(0, (dy * step * 1.6f).toInt().let { if (it < 0) maxOf(it, -web.scrollY) else it })
            x0 = x.coerceIn(0f, width.toFloat()); y0 = y.coerceIn(0f, height.toFloat())
            invalidate()
        }
        return true
    }

    private fun press(action: Int) {
        val now = SystemClock.uptimeMillis()
        if (action == KeyEvent.ACTION_DOWN) { if (downAt == 0L) { downAt = now; web.requestFocus(); touch(MotionEvent.ACTION_DOWN, now) } } else if (downAt > 0) { touch(MotionEvent.ACTION_UP, now); downAt = 0 }
    }
    private fun touch(kind: Int, now: Long) { val m = MotionEvent.obtain(downAt, now, kind, x0, y0, 0); m.source = InputDevice.SOURCE_TOUCHSCREEN; web.dispatchTouchEvent(m); m.recycle() }
}

/** Google's own sign-in page. LumiTube never reads what's typed there; when YouTube says you're in, the sync starts. */
@Composable
fun WebSignIn(onClose: () -> Unit, onDone: () -> Unit) {
    var busy by remember { mutableStateOf(true) }
    var host by remember { mutableStateOf("accounts.google.com") }
    var view by remember { mutableStateOf<Pointer?>(null) }
    var ended by remember { mutableStateOf(false) }
    BackHandler { val w = view?.web; if (w?.canGoBack() == true) w.goBack() else onClose() }
    LaunchedEffect(view) { delay(150); Focus.wanted = null; view?.web?.requestFocus() }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().background(water.panel).padding(horizontal = 24.dp, vertical = 9.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(host, color = water.text, style = Type.head)
            Text("Tombol arah: gerakkan penunjuk  ·  OK: ketuk  ·  Kembali: mundur", color = water.soft, style = Type.small)
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        AndroidView({ ctx ->
            Pointer(ctx).apply {
                web.settings.javaScriptEnabled = true
                web.settings.domStorageEnabled = true
                web.settings.allowFileAccess = false
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
                web.webViewClient = object : WebViewClient() {
                    override fun onPageStarted(v: WebView, url: String, favicon: Bitmap?) { busy = true; host = Uri.parse(url).host.orEmpty() }
                    override fun onPageFinished(v: WebView, url: String) {
                        busy = false
                        val h = Uri.parse(url).host.orEmpty()
                        if (ended || !(h == "youtube.com" || h.endsWith(".youtube.com")) || !Account.signedIn) return
                        ended = true; CookieManager.getInstance().flush(); onDone()
                    }
                }
                web.loadUrl("https://accounts.google.com/ServiceLogin?service=youtube&uilel=3&passive=true&hl=id&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26app%3Ddesktop%26hl%3Did%26next%3D%252F")
                view = this
            }
        }, Modifier.weight(1f).fillMaxWidth(), onRelease = { it.web.destroy() })
    }
    DisposableEffect(Unit) { onDispose { Focus.wanted = FIRST } }
}
