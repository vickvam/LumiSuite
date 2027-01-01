package com.vickvam.lumimusic

import android.Manifest
import android.annotation.SuppressLint
import android.app.PictureInPictureParams
import android.content.Intent
import androidx.core.content.ContextCompat
import android.content.IntentFilter
import android.content.Context
import android.content.BroadcastReceiver
import android.content.res.Configuration
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import com.vickvam.lumimusic.ui.*
import com.vickvam.lumimusic.yt.Account
import com.vickvam.lumimusic.yt.Card
import com.vickvam.lumimusic.yt.Song
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var intro by mutableStateOf(false)
    private var built by mutableStateOf(false)
    private var tab by mutableIntStateOf(0)
    /** Counts the taps on the tabs: each opens its page at the top */
    private var turn by mutableIntStateOf(0)
    private val places = mutableStateListOf<Place>()
    private var wanted by mutableStateOf<String?>(null)
    private val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        // the home page from its top, not where it was left
        if (savedInstanceState == null) { if (!intent.hasExtra("player")) { Now.expanded = false; Pages.top() }; handle(intent); intro = wanted == null && places.isEmpty() }
        requestedOrientation = if (resources.configuration.smallestScreenWidthDp >= 600) ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        Downloads.go(); Copies.go()
        // only the system closed it: the queue is there again. Cleared away by hand, it starts empty, unless something plays.
        if (savedInstanceState != null) Now.restore() else if (!Now.busy && !intent.hasExtra("player")) { Now.close(); stopService(Intent(this, PlaybackService::class.java)) }
        ContextCompat.registerReceiver(this, recents, IntentFilter("android.intent.action.CLOSE_SYSTEM_DIALOGS").apply { addAction("com.miui.fullscreen_state_change") }, ContextCompat.RECEIVER_EXPORTED)
        setContent {
            // out of sight the system lets the screen go by itself; a short gap, as between two of them, changes nothing
            LaunchedEffect(Unit) { snapshotFlow { Store.settings.awake && (Now.playing) }.collectLatest { on -> if (on) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else { delay(5000); window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) } } }
            LumiTheme {
                val dark = isDark()
                LaunchedEffect(floats) { if (Build.VERSION.SDK_INT >= 31) runCatching { setPictureInPictureParams(window().build()) } }
                LaunchedEffect(dark) { WindowCompat.getInsetsController(window, window.decorView).run { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark } }
                // back from the small window it is as it was left
                val whole = rememberSaveableStateHolder()
                if (small) FloatingWords() else if (built || !intro) whole.SaveableStateProvider("all") { Shell() } else Box(Modifier.fillMaxSize().backdrop())
                if (intro && !small) Intro({ built = true }) { intro = false }
            }
        }
    }

    private var small by mutableStateOf(false)
    private val floats get() = Store.settings.floating && Now.playing && Now.official == null
    /** Its buttons are those of the player's notification */
    private fun window() = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 10)).also { if (Build.VERSION.SDK_INT >= 31) it.setAutoEnterEnabled(floats).setSeamlessResizeEnabled(false) }
    /** A page of the phone opened from here isn't leaving */
    private var opening = false
    @Suppress("DEPRECATION")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) { opening = true; super.startActivityForResult(intent, requestCode, options) }
    override fun onResume() { super.onResume(); opening = false }
    /** The recent apps are opened. Once another one is chosen there it's too late, the system refuses: so the small window comes as soon as they stand there.
     *  Not every phone sends this message, so it's looked for too: see `behind`. */
    private val recents = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val why = i.getStringExtra("reason") ?: i.getStringExtra("state")
            Notes.add("sistem: ${i.action?.substringAfterLast('.')} $why")
            if (android.provider.Settings.Global.getInt(contentResolver, "lumi_uji", 0) != 0) return
            if (why != "recentapps" && why != "fs_gesture" && why != "toRecents" && why != "taskSnapshot") return
            told = true; heard = android.os.SystemClock.uptimeMillis()
            // HyperOS pauses the app a hundredth of a second after this, and then refuses: no time to wait. It takes a picture of the app a little before, and tells that too
            if (!swiping && !isInMultiWindowMode && lifecycle.currentState == androidx.lifecycle.Lifecycle.State.RESUMED && shrink("segera, $why")) return
            look()
        }
    }
    private var told = false
    private var heard = 0L
    private var first = true
    private var since = 0L
    override fun onTopResumedActivityChanged(top: Boolean) { super.onTopResumedActivityChanged(top); Notes.add("di depan: $top"); first = top; if (!top) look() }
    override fun onWindowFocusChanged(f: Boolean) { super.onWindowFocusChanged(f); Notes.add("fokus: $f, tugas di belakang: ${behind()}"); if (f) told = false else look() }
    /** Another task has the phone's attention though this one is still on screen: the recent apps. Not so under the notifications, the volume or a dialog.
     *  Android has it only in words. */
    private fun behind() = runCatching { @Suppress("DEPRECATION") getSystemService(android.app.ActivityManager::class.java).getRunningTasks(5).firstOrNull { it.taskId == taskId }?.toString()?.contains("isFocused=false") }.getOrNull() == true
    private fun look() {
        if (Build.VERSION.SDK_INT < 31 && !told) return
        val v = window.decorView
        since = android.os.SystemClock.uptimeMillis(); v.removeCallbacks(late); v.postDelayed(late, if (Build.VERSION.SDK_INT < 31) 0 else if (swiping) 800 else 100)
    }
    /** With gestures the finger still holds the recent apps when they come; taken away from under it, the phone would go Home */
    private val swiping get() = android.provider.Settings.Secure.getInt(contentResolver, "navigation_mode", 0) == 2 || android.provider.Settings.Global.getInt(contentResolver, "force_fsg_nav_bar", 0) == 1
    private val late: Runnable = Runnable {
        if (isInMultiWindowMode || isInPictureInPictureMode || lifecycle.currentState != androidx.lifecycle.Lifecycle.State.RESUMED) return@Runnable
        val gone = android.os.SystemClock.uptimeMillis() - since
        if (Build.VERSION.SDK_INT < 31 || !hasWindowFocus() && (told || !first || behind()) || !first && gone > 600) shrink("terbaru")
        // a slow phone is still on its way there
        if (!isInPictureInPictureMode && gone < 3000) window.decorView.postDelayed(late, 120)
    }
    /** Back, where there's nothing left to go back to */
    private fun leave() { if (!shrink("kembali")) moveTaskToBack(true) }
    /** Home lets the system make the small window by itself. Straight to another app, by a swipe along the edge, it doesn't:
     *  then it has to be asked for, while the app is being left. It refuses where that isn't to another app.
     *  A link or a tap on the notification pauses it for a moment too, without anyone leaving: then it still has the focus. */
    private fun shrink(why: String): Boolean {
        Notes.add("minta, $why: putar=${Now.playing} pip=$isInPictureInPictureMode")
        if (!floats || opening || isInPictureInPictureMode || isFinishing) return false
        if (!getSystemService(android.os.PowerManager::class.java).isInteractive || getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked) return false
        val r = runCatching { enterPictureInPictureMode(window().build()) }; Notes.add("jendela kecil $why: $r"); return r.getOrDefault(false)
    }
    override fun onDestroy() { runCatching { unregisterReceiver(recents) }; super.onDestroy() }
    override fun onUserLeaveHint() { super.onUserLeaveHint(); shrink("tinggalkan") }
    override fun onPause() { super.onPause(); Notes.add("jeda, tugas di belakang: ${behind()}"); if (Build.VERSION.SDK_INT >= 31 && (!hasWindowFocus() || android.os.SystemClock.uptimeMillis() - heard < 1500)) shrink("jeda") }
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) { super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        Notes.add("mode kecil: $isInPictureInPictureMode")
        val was = small
        small = isInPictureInPictureMode
        // closed with its cross, the activity is already stopped; opened large again, it's started
        if (was && !small && lifecycle.currentState == androidx.lifecycle.Lifecycle.State.CREATED && Store.settings.closeWithPip) {
            Now.close(); stopService(Intent(this, PlaybackService::class.java)); finishAndRemoveTask()
        }
    }

    private fun handle(i: Intent?) {
        val link = i?.dataString ?: i?.getStringExtra(Intent.EXTRA_TEXT)?.let { t -> Regex("https?://\\S+").find(t)?.value }
        if (link != null) wanted = link
        if (i?.getStringExtra("tab") == "unduhan") { tab = 2; places.clear(); places += Place.Own("downloads"); Now.expanded = false }
        if (i?.getBooleanExtra("player", false) == true && Now.song != null) Now.expanded = true
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); handle(intent) }
    override fun onStart() { super.onStart(); Sync.check(); Updater.opened() }
    override fun onStop() { super.onStop(); if (Now.queue.isNotEmpty()) Now.keep(); Store.scope.launch { Store.save() } }

    @Composable
    private fun Shell() {
        var menu by remember { mutableStateOf<Pair<Song, String?>?>(null) }
        var card by remember { mutableStateOf<Card?>(null) }
        var saving by remember { mutableStateOf<List<Song>?>(null) }
        val keep = rememberSaveableStateHolder()
        val kept = remember { HashSet<String>() }
        LaunchedEffect(places.toList()) { val now = places.map { it.toString() }.toSet(); (kept - now).forEach(keep::removeState); kept.clear(); kept += now }
        val nav = remember { Nav({ if (places.lastOrNull() != it) places += it; Now.expanded = false }, { places.removeLastOrNull() }, { s, l -> menu = s to l }, { card = it }, { saving = it },
            { songs -> if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS); val n = Downloads.add(songs); Now.say(if (n == 0) "Sudah diunduh" else if (n == 1) "Mengunduh" else "Mengunduh $n lagu") }) }
        LaunchedEffect(wanted) { wanted?.let { wanted = null; if (!openLink(it, nav)) Now.say("Tautan ini tidak bisa dibuka di LumiMusic") } }
        BackHandler(floats) { leave() }
        BackHandler(places.isNotEmpty() || tab != 0) { if (places.isNotEmpty()) places.removeAt(places.lastIndex) else tab = 0 }
        val foot = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        // offline is said once it lasts, and shortly that it's over
        var line by remember { mutableStateOf<Boolean?>(null) }
        LaunchedEffect(Store.online) { if (!Store.online) { delay(1200); line = false } else if (line == false) { line = true; delay(2500); line = null } }
        val bar = 62.dp + foot + if (line != null) 24.dp else 0.dp
        Box(Modifier.fillMaxSize().backdrop(tab == 0 && places.isEmpty() && !Now.expanded)) {
            val place = places.lastOrNull()
            keep.SaveableStateProvider(place?.toString() ?: "tab$tab-$turn") {
                when (place) {
                    null -> when (tab) { 0 -> Home(nav); 1 -> Explore(nav); else -> LibraryPage(nav) }
                    is Place.Of -> TracksPage(place, nav)
                    is Place.Who -> ArtistPage(place, nav)
                    is Place.Pages -> AnyPage(place, nav)
                    is Place.Find -> SearchPage(place.words, nav)
                    is Place.Own -> OwnPage(place.list, nav)
                    Place.Setup -> SetupPage(nav)
                    Place.Tone -> TonePage(nav)
                    Place.Party -> PartyPage(nav)
                }
            }
            Tabs(Modifier.align(Alignment.BottomCenter))
            line?.let { on -> Row(Modifier.align(Alignment.BottomCenter).padding(bottom = foot + 62.dp).fillMaxWidth().height(24.dp).background(if (on) Color(0xFF1F7BFF) else Color(0xFF26364F)), Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                Sym(if (on) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff, null, 14.dp, Color.White); Text(if (on) "Kembali online" else "Anda sedang offline", color = Color.White, style = Type.tiny)
            } }
            PlayerLayer(bar, nav)
            val said = Now.notice
            var last by remember { mutableStateOf("") }
            LaunchedEffect(said) { if (said != null) { last = said; delay(1900); if (Now.notice == said) Now.notice = null } }
            AnimatedVisibility(said != null, Modifier.align(if (Now.expanded) Alignment.TopCenter else Alignment.BottomCenter).then(if (Now.expanded) Modifier.statusBarsPadding().padding(top = 60.dp) else Modifier.padding(bottom = bar + MINI + 14.dp)), fadeIn(), fadeOut()) { Text(said ?: last, Modifier.clip(CircleShape).background(Color(0xF20E3C8C)).padding(horizontal = 18.dp, vertical = 10.dp), Color.White, style = Type.action) }
            menu?.let { (s, l) -> SongMenu(s, l, nav, onClose = { menu = null }) }
            card?.let { c -> CardMenu(c, nav) { card = null } }
            saving?.let { s -> SaveSheet(s) { saving = null } }
            if (!intro) UpdateDialog()
        }
    }

    @Composable
    private fun Tabs(modifier: Modifier) {
        val w = water
        Row(modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(w.deep.copy(alpha = 0f), w.deep.copy(alpha = 0.94f), w.deep))).padding(top = 10.dp).navigationBarsPadding().height(62.dp), Arrangement.SpaceAround, Alignment.CenterVertically) {
            listOf(Icons.Rounded.Home to "Beranda", Icons.Rounded.Explore to "Jelajah", Icons.Rounded.LibraryMusic to "Koleksi").forEachIndexed { i, (icon, name) ->
                val on = tab == i
                Column(Modifier.weight(1f).fillMaxHeight().clickable(remember { MutableInteractionSource() }, null) { if (tab == i && places.isEmpty()) { if (i == 0) home().scroll.requestScrollToItem(0) }; places.clear(); tab = i; turn++ }, Arrangement.Center, Alignment.CenterHorizontally) {
                    Box(Modifier.width(56.dp).height(30.dp).clip(CircleShape).then(if (on) Modifier.background(w.flow) else Modifier), Alignment.Center) { Sym(icon, null, 22.dp, if (on) Color.White else w.soft) }
                    Text(name, Modifier.padding(top = 3.dp), if (on) w.text else w.soft, style = Type.tiny)
                }
            }
        }
    }
}

/** Google's own sign-in page. LumiMusic never reads what's typed there; when YouTube Music says you're in, the sync starts. */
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
                    Header("Masuk ke YouTube Music", { finish() })
                    Text(host, Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp), water.soft, style = Type.small)
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    AndroidView({ ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true; settings.domStorageEnabled = true; settings.allowFileAccess = false
                            CookieManager.getInstance().setAcceptCookie(true); CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) { busy = true; host = android.net.Uri.parse(url).host.orEmpty() }
                                override fun onPageFinished(view: WebView, url: String) { busy = false; done(url) }
                            }
                            loadUrl("https://accounts.google.com/ServiceLogin?service=youtube&uilel=3&passive=true&hl=id&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26app%3Ddesktop%26hl%3Did%26next%3Dhttps%253A%252F%252Fmusic.youtube.com%252F")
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
        Pages.forget(); Sync.run(); finish()
    }
    override fun onDestroy() { web?.destroy(); web = null; super.onDestroy() }
}
