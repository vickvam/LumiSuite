package com.vickvam.lumitube

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.provider.Settings.System as Sys
import android.util.Rational
import android.view.OrientationEventListener
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.request.allowRgb565
import coil3.request.crossfade
import com.vickvam.lumitube.ui.ChannelView
import com.vickvam.lumitube.ui.ClipMenu
import com.vickvam.lumitube.ui.Collection
import com.vickvam.lumitube.ui.DownloadSheet
import com.vickvam.lumitube.ui.Following
import com.vickvam.lumitube.ui.Header
import com.vickvam.lumitube.ui.Home
import com.vickvam.lumitube.ui.ListPage
import com.vickvam.lumitube.ui.Intro
import com.vickvam.lumitube.ui.LumiTheme
import com.vickvam.lumitube.ui.Nav
import com.vickvam.lumitube.ui.Place
import com.vickvam.lumitube.ui.Ripples
import com.vickvam.lumitube.ui.PartyPage
import com.vickvam.lumitube.ui.SaveSheet
import com.vickvam.lumitube.ui.SetPage
import com.vickvam.lumitube.ui.freshChannel
import com.vickvam.lumitube.ui.openTarget
import com.vickvam.lumitube.ui.SearchPage
import com.vickvam.lumitube.ui.SettingsPage
import com.vickvam.lumitube.ui.Sym
import com.vickvam.lumitube.ui.Type
import com.vickvam.lumitube.ui.UpdateDialog
import com.vickvam.lumitube.ui.WatchLayer
import com.vickvam.lumitube.ui.backdrop
import com.vickvam.lumitube.ui.isDark
import com.vickvam.lumitube.ui.water
import com.vickvam.lumitube.yt.Account
import com.vickvam.lumitube.yt.Clip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class App : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        Store.start(this)
        Downloads.start(this)
        Now.start(this)
        Store.followNetwork()
        com.vickvam.lumitube.yt.Solver.start(this)
        Store.scope.launch(Dispatchers.IO) { com.vickvam.lumitube.yt.YouTube.warm() }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .memoryCache { MemoryCache.Builder().maxSizePercent(context, if (Store.fast) 0.12 else 0.22).build() }
        .allowRgb565(Store.fast).crossfade(!Store.fast).build()
}

class MainActivity : ComponentActivity() {
    private var full by mutableStateOf(false)
    /** The opening animation; a link goes straight to its video */
    private var intro by mutableStateOf(false)
    private var built by mutableStateOf(false)
    private var inPip by mutableStateOf(false)
    private var tab by mutableIntStateOf(0)
    /** Counts the taps on the tabs: each opens its page at the top. Going back from a video or channel doesn't. */
    private var turn by mutableIntStateOf(0)
    private val places = mutableStateListOf<Place>()
    private var wanted by mutableStateOf<String?>(null)
    private var deck by mutableStateOf<Deck?>(null)
    private val stream by lazy { Deck(emptyList()) }
    private var turner: OrientationEventListener? = null
    private val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        if (savedInstanceState == null) { handle(intent); intro = wanted == null }
        Downloads.go()
        Gallery.go()
        setContent {
            LumiTheme {
                val dark = isDark()
                LaunchedEffect(dark, tab, places.size, full, deck) { WindowCompat.getInsetsController(window, window.decorView).run { val light = !dark && !(tab == 1 && places.isEmpty()) && deck == null && !full; isAppearanceLightStatusBars = light; isAppearanceLightNavigationBars = light } }
                if (built || !intro) Shell()
                if (intro) Intro({ built = true }) { intro = false }
            }
            LaunchedEffect(full, Now.ratio, Now.open) { applyFull() }
            LaunchedEffect(Unit) { snapshotFlow { Triple(Now.playing, Now.ratio, Now.expanded) }.collect { pipParams() } }
        }
        turner = object : OrientationEventListener(this) {
            private var lying: Boolean? = null
            override fun onOrientationChanged(deg: Int) {
                if (deg == ORIENTATION_UNKNOWN) return
                val now = when (deg) { in 65..115, in 245..295 -> true; in 0..25, in 335..359 -> false; else -> return }
                val before = lying
                lying = now
                // only when the phone was turned just now, and the system may turn the screen
                if (before == null || before == now || !Now.expanded || Now.ratio < 1f || Sys.getInt(contentResolver, Sys.ACCELEROMETER_ROTATION, 0) == 0) return
                full = now
            }
        }
    }

    private val tablet get() = resources.configuration.smallestScreenWidthDp >= 600

    private fun applyFull() {
        if (!Now.open && full) full = false
        requestedOrientation = if (full && Now.ratio > 1f) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else if (tablet) ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (full) bars.hide(WindowInsetsCompat.Type.systemBars()) else bars.show(WindowInsetsCompat.Type.systemBars())
    }

    private fun handle(i: Intent?) {
        val link = i?.dataString ?: i?.getStringExtra(Intent.EXTRA_TEXT)?.let { t -> Regex("https?://\\S+").find(t)?.value }
        // the pages are there only once the screen is drawn
        if (link != null) wanted = link
        if (i?.getStringExtra("tab") == "koleksi") { tab = 3; places.clear(); places += Place.List("downloads"); Now.expanded = false }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }
    override fun onStart() { super.onStart(); Sync.check(); Updater.opened(); turner?.enable() }
    override fun onResume() { super.onResume(); Previews.resumed(true) }
    override fun onPause() { super.onPause(); Previews.resumed(false) }

    override fun onStop() {
        super.onStop()
        turner?.disable()
        Now.remember()
        Store.scope.launch { Store.save() }
        Previews.release()
        if (!Store.settings.background) Now.exo.pause()
    }

    private fun pipParams() {
        val b = PictureInPictureParams.Builder().setAspectRatio(Rational((Now.ratio.coerceIn(0.45f, 2.3f) * 1000).toInt(), 1000))
        if (Build.VERSION.SDK_INT >= 31) b.setAutoEnterEnabled(Store.settings.pip && Now.playing && Now.expanded)
        runCatching { setPictureInPictureParams(b.build()) }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < 31 && Store.settings.pip && Now.playing && Now.expanded) runCatching { enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational((Now.ratio.coerceIn(0.45f, 2.3f) * 1000).toInt(), 1000)).build()) }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) { super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        val was = inPip
        inPip = isInPictureInPictureMode
        // closed with its cross, the activity is already stopped; opened large again, it's started
        if (was && !isInPictureInPictureMode && lifecycle.currentState == androidx.lifecycle.Lifecycle.State.CREATED) {
            Now.exo.pause(); Now.remember()
            if (Store.settings.closeWithPip) { Now.close(); stopService(Intent(this, PlaybackService::class.java)); finishAndRemoveTask() }
        }
    }

    @Composable
    private fun Shell() {
        var menu by remember { mutableStateOf<Clip?>(null) }
        var within by remember { mutableStateOf<String?>(null) }
        var saving by remember { mutableStateOf<Clip?>(null) }
        var keeping by remember { mutableStateOf<Clip?>(null) }
        val keep = rememberSaveableStateHolder()
        // a page that was closed is forgotten: opened again, it's new
        val kept = remember { HashSet<String>() }
        LaunchedEffect(places.toList()) { val now = places.map { it.toString() }.toSet(); (kept - now).forEach(keep::removeState); kept.clear(); kept += now }
        val download = { c: Clip -> if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else if (!Gallery.allowed) ask.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE); saving = c }
        val nav = remember { Nav({ if (it is Place.Of) freshChannel(it.channel); if (places.lastOrNull() != it) places += it; Now.expanded = false; full = false; deck = null }, { places.removeLastOrNull() }, { within = null; menu = it }, download, { l, i -> deck = Deck(l, i); Now.expanded = false; full = false }, { keeping = it }, { c, l -> within = l; menu = c }) }
        // the first Shorts are there before their tab is opened
        LaunchedEffect(Unit) { delay(3000); if (stream.clips.isEmpty()) stream.further(); snapshotFlow { stream.clips.size }.first { it > 0 }; if (tab != 1 && !Now.playing) withContext(Dispatchers.IO) { stream.clips.take(2).forEach { c -> runCatching { com.vickvam.lumitube.yt.YouTube.peek(c.id) } } } }
        LaunchedEffect(deck != null, tab, full, inPip, Now.expanded) { Previews.covered(deck != null || tab == 1 && places.isEmpty() || full || inPip || Now.expanded) }
        LaunchedEffect(wanted) { wanted?.let { wanted = null; openTarget(it, nav) } }
        BackHandler(deck != null) { deck = null }
        BackHandler(deck == null && (places.isNotEmpty() || tab != 0)) { if (places.isNotEmpty()) places.removeAt(places.lastIndex) else tab = 0 }
        val navTall = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        // offline is said once it lasts, and shortly that it's over
        var line by remember { mutableStateOf<Boolean?>(null) }
        LaunchedEffect(Store.online) { if (!Store.online) { delay(1200); line = false } else if (line == false) { line = true; delay(2500); line = null } }
        val barTall = 62.dp + navTall + (if (line != null) 24.dp else 0.dp)
        Box(Modifier.fillMaxSize().backdrop(tab == 0 && places.isEmpty() && !Now.expanded && deck == null)) {
            if (!full && !inPip) {
                val place = places.lastOrNull()
                keep.SaveableStateProvider(place?.toString() ?: "tab$tab-$turn") {
                    when (place) {
                        null -> when (tab) { 0 -> Home(nav); 1 -> Ripples(stream, !Now.expanded && deck == null, nav, true); 2 -> Following(nav); else -> Collection(nav) }
                        is Place.Search -> SearchPage(place.words, nav)
                        is Place.Of -> ChannelView(place.channel, nav)
                        is Place.Set -> SetPage(place.id, place.name, nav)
                        Place.Party -> PartyPage(nav)
                        is Place.List -> ListPage(place.kind, nav)
                        Place.Setup -> SettingsPage(nav)
                    }
                }
                Tabs(Modifier.align(Alignment.BottomCenter))
                deck?.let { d -> Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) {}) { androidx.compose.runtime.key(d) { Ripples(d, !Now.expanded, nav, false) { deck = null } } } }
            }
            // no small player over Shorts, as they have their own sound and controls
            if (Now.expanded || full || inPip || deck == null && !(tab == 1 && places.isEmpty())) WatchLayer(full, inPip, barTall, { full = it }, nav)
            if (!full && !inPip) line?.let { on ->
                Row(Modifier.align(Alignment.BottomCenter).padding(bottom = navTall + (if (Now.expanded || deck != null) 0.dp else 62.dp)).fillMaxWidth().height(24.dp).background(if (on) Color(0xFF1F7BFF) else Color(0xFF26364F)), Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                    Sym(if (on) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff, null, 14.dp, Color.White); Text(if (on) "Kembali online" else "Anda sedang offline", color = Color.White, style = Type.tiny)
                }
            }
            menu?.let { c -> ClipMenu(c, { menu = null }, download, { keeping = it }, within) }
            if (!full && !inPip && !intro) UpdateDialog()
            keeping?.let { c -> SaveSheet(c) { keeping = null } }
            saving?.let { c -> DownloadSheet(c) { saving = null } }
        }
    }

    @Composable
    private fun Tabs(modifier: Modifier) {
        val w = water
        val ripple = tab == 1 && places.isEmpty()
        val base = if (ripple) Color(0xFF020A1E) else w.deep
        Row(modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(base.copy(alpha = 0f), base.copy(alpha = 0.94f), base))).padding(top = 10.dp).navigationBarsPadding().height(62.dp), Arrangement.SpaceAround, Alignment.CenterVertically) {
            listOf(Icons.Rounded.Home to "Beranda", Icons.Rounded.WaterDrop to "Shorts", Icons.Rounded.Subscriptions to "Langganan", Icons.Rounded.VideoLibrary to "Koleksi").forEachIndexed { i, (icon, name) ->
                val on = tab == i
                val soft = if (ripple) Color(0xFFA6C1E4) else w.soft
                Column(Modifier.weight(1f).fillMaxHeight().clickable(remember { MutableInteractionSource() }, null) { places.clear(); com.vickvam.lumitube.ui.Feeds.top(); tab = i; turn++; Now.expanded = false }, Arrangement.Center, Alignment.CenterHorizontally) {
                    Box(Modifier.width(56.dp).height(30.dp).clip(CircleShape).then(if (on) Modifier.background(w.flow) else Modifier), Alignment.Center) { Sym(icon, null, 22.dp, if (on) Color.White else soft) }
                    Text(name, Modifier.padding(top = 3.dp), if (on) (if (ripple) Color.White else w.text) else soft, style = Type.tiny)
                }
            }
        }
    }
}

/** Google's own sign-in page. LumiTube never reads what's typed there; when YouTube says you're in, the sync starts. */
class LoginActivity : ComponentActivity() {
    private var busy by mutableStateOf(true)
    private var host by mutableStateOf("accounts.google.com")
    private var web: WebView? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        setContent {
            LumiTheme(true) {
                Column(Modifier.fillMaxSize().backdrop()) {
                    Header("Masuk ke YouTube", { finish() })
                    Text(host, Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp), water.soft, style = Type.small)
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    AndroidView({ ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) { busy = true; host = android.net.Uri.parse(url).host.orEmpty() }
                                override fun onPageFinished(view: WebView, url: String) { busy = false; done(url) }
                            }
                            loadUrl("https://accounts.google.com/ServiceLogin?service=youtube&uilel=3&passive=true&hl=id&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26app%3Ddesktop%26hl%3Did%26next%3D%252F")
                            web = this
                        }
                    }, Modifier.weight(1f).fillMaxWidth().imePadding())
                }
                BackHandler { if (web?.canGoBack() == true) web?.goBack() else finish() }
            }
        }
    }

    private fun done(url: String) {
        val h = android.net.Uri.parse(url).host.orEmpty()
        if (isFinishing || !(h == "youtube.com" || h.endsWith(".youtube.com")) || !Account.signedIn) return
        CookieManager.getInstance().flush()
        Sync.run()
        finish()
    }

    override fun onDestroy() { web?.destroy(); web = null; super.onDestroy() }
}
