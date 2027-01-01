package com.vickvam.lumiassistant

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import lumi.assistant.ui.*

class MainActivity : ComponentActivity() {
    companion object { var seen = false; private set }
    private var intro by mutableStateOf(false); private var built by mutableStateOf(false)
    private val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen(); super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        // cleared away and opened again: the first page from its top
        if (savedInstanceState == null) { App.fresh(); intro = !handle(intent) }
        setContent { LumiTheme {
            val dark = isDark(); LaunchedEffect(dark) { WindowCompat.getInsetsController(window, window.decorView).run { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark } }
            // another page has nothing to do with the keyboard of the last one
            val page = App.places.lastOrNull() to App.tab; val focus = androidx.compose.ui.platform.LocalFocusManager.current; LaunchedEffect(page) { focus.clearFocus(); WindowCompat.getInsetsController(window, window.decorView).hide(androidx.core.view.WindowInsetsCompat.Type.ime()) }
            // asked when there's something to tell
            val busy = App.projects.any { it.busy }; LaunchedEffect(busy) { if (busy && Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
            Box(Modifier.fillMaxSize()) { if (built || !intro) { Shell(); if (!intro) UpdateDialog() } else Box(Modifier.fillMaxSize().backdrop()); if (intro) Intro({ built = true }) { intro = false } }
        } }
    }
    private fun handle(i: Intent?): Boolean { val id = i?.getStringExtra("proyek") ?: return false; i.removeExtra("proyek"); App.places.clear(); App.tab = if (App.projects.firstOrNull { it.id == id }?.place == "tanya") 0 else 1; App.go(Place.Work(id)); return true }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); handle(intent) }
    /** Long enough away to have been closed, in your eyes; picking a file or copying something takes less */
    private var left = 0L
    override fun onStart() { super.onStart(); seen = true; if (left > 0 && System.currentTimeMillis() - left > 5 * 60_000) App.empty(); left = 0; Updater.opened(); App.k.wake() }
    override fun onStop() { super.onStop(); seen = false; left = System.currentTimeMillis() }
}

/** A page an AI made, shown as it is. It has no way to this app's files. */
class PreviewActivity : ComponentActivity() {
    companion object { var html = "" }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val w = android.webkit.WebView(this).apply { settings.javaScriptEnabled = true; settings.allowFileAccess = false; settings.allowContentAccess = false; webViewClient = android.webkit.WebViewClient() }
        setContentView(w); w.setOnApplyWindowInsetsListener { v, i -> @Suppress("DEPRECATION") v.setPadding(0, i.systemWindowInsetTop, 0, i.systemWindowInsetBottom); i }
        w.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
    }
}
