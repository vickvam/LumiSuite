package com.vickvam.lumibox

import android.Manifest
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.Rational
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
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.vickvam.lumibox.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

class MainActivity : ComponentActivity() {
    private var intro by mutableStateOf(false)
    private var built by mutableStateOf(false)
    /** Outside of the window: when the phone changes its look or its language Android makes a new one, and you stay where you are */
    private companion object { var tab by mutableIntStateOf(0); val places = mutableStateListOf<Place>() }
    private val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        // cleared away and opened again: the first page from its top, and nothing plays
        if (savedInstanceState == null) { tab = 0; places.clear(); Now.close(); homeTop(); mineTop(); freshTop(); clipsTop(); Who.start(); intro = !handle(intent) }
        Downloads.go()
        ContextCompat.registerReceiver(this, recents, IntentFilter("android.intent.action.CLOSE_SYSTEM_DIALOGS").apply { addAction("com.miui.fullscreen_state_change") }, ContextCompat.RECEIVER_EXPORTED)
        ContextCompat.registerReceiver(this, buttons, IntentFilter(BUTTON), ContextCompat.RECEIVER_NOT_EXPORTED)
        setContent {
            // out of sight the system lets the screen go by itself; a short gap, as between two episodes, changes nothing
            LaunchedEffect(Unit) { snapshotFlow { Store.settings.awake && (Now.playing || Now.open && Now.loading && Now.problem == null) }.collectLatest { on -> if (on) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else { delay(5000); window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) } } }
            LumiTheme {
                val dark = isDark()
                val tablet = resources.configuration.smallestScreenWidthDp >= 600
                val upright = Now.drawn && Now.ratio < 0.9f
                LaunchedEffect(floats, Now.ratio, Now.playing, small) { runCatching { setPictureInPictureParams(window().build()) } }
                LaunchedEffect(Now.open, upright) { requestedOrientation = when { Now.open && !upright -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE; tablet && !Now.open -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED; else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT } }
                LaunchedEffect(dark, Now.open) {
                    WindowCompat.getInsetsController(window, window.decorView).run {
                        isAppearanceLightStatusBars = !dark && !Now.open; isAppearanceLightNavigationBars = !dark && !Now.open
                        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        if (Now.open) hide(WindowInsetsCompat.Type.systemBars()) else show(WindowInsetsCompat.Type.systemBars())
                    }
                    if (Build.VERSION.SDK_INT >= 28) window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = if (Now.open) android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES else android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT }
                }
                val whole = rememberSaveableStateHolder()
                Box(Modifier.fillMaxSize()) {
                    // while a film covers everything the pages under it rest, and come back as they were
                    if (!Now.open) { if (built || !intro) whole.SaveableStateProvider("all") { Shell() } else Box(Modifier.fillMaxSize().backdrop()) }
                    else Player(small) { Now.close() }
                    if (intro && !small) Intro({ built = true }) { intro = false }
                    if (!small) Said()
                }
            }
        }
    }

    // ---------- the small window. Why it's asked for in so many ways stands in PERILAKU.md, "Jendela kecil di Android" ----------

    private var small by mutableStateOf(false)
    private val floats get() = Store.settings.floating && Now.open && Now.playing
    private val BUTTON = "com.vickvam.lumibox.BUTTON"
    private fun window(): PictureInPictureParams.Builder {
        fun button(n: Int, icon: Int, name: String) = RemoteAction(Icon.createWithResource(this, icon), name, name, PendingIntent.getBroadcast(this, n, Intent(BUTTON).setPackage(packageName).putExtra("n", n), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        val r = Now.ratio.coerceIn(0.45f, 2.35f)
        return PictureInPictureParams.Builder().setAspectRatio(Rational((r * 1000).toInt(), 1000)).setActions(listOf(button(1, R.drawable.ic_back10, "Mundur"), if (Now.playing) button(2, R.drawable.ic_pause, "Jeda") else button(2, R.drawable.ic_play, "Putar"), button(3, R.drawable.ic_on10, "Maju")))
            .also { if (Build.VERSION.SDK_INT >= 31) it.setAutoEnterEnabled(floats).setSeamlessResizeEnabled(true) }
    }
    private val buttons = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { when (i.getIntExtra("n", 0)) { 1 -> Now.seek(Now.at - Store.settings.skip); 2 -> Now.toggle(); 3 -> Now.seek(Now.at + Store.settings.skip) } } }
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
    /** Home lets the system make the small window by itself. Straight to another app, by a swipe along the edge, it doesn't:
     *  then it has to be asked for, while the app is being left. It refuses where that isn't to another app.
     *  A link or a tap on the notification pauses it for a moment too, without anyone leaving: then it still has the focus. */
    private fun shrink(why: String): Boolean {
        Notes.add("minta, $why: putar=${Now.playing} pip=$isInPictureInPictureMode")
        if (!floats || opening || isInPictureInPictureMode || isFinishing) return false
        if (!getSystemService(android.os.PowerManager::class.java).isInteractive || getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked) return false
        val r = runCatching { enterPictureInPictureMode(window().build()) }; Notes.add("jendela kecil $why: $r"); return r.getOrDefault(false)
    }
    override fun onDestroy() { runCatching { unregisterReceiver(recents); unregisterReceiver(buttons) }; super.onDestroy() }
    override fun onUserLeaveHint() { super.onUserLeaveHint(); shrink("tinggalkan") }
    override fun onPause() { super.onPause(); Notes.add("jeda, tugas di belakang: ${behind()}"); if (Build.VERSION.SDK_INT >= 31 && (!hasWindowFocus() || android.os.SystemClock.uptimeMillis() - heard < 1500)) shrink("jeda") }
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        Notes.add("mode kecil: $isInPictureInPictureMode")
        val was = small
        small = isInPictureInPictureMode
        // closed with its cross, the activity is already stopped; opened large again, it's started
        if (was && !small && lifecycle.currentState == androidx.lifecycle.Lifecycle.State.CREATED) { if (Store.settings.closeWithPip) { Now.close(); finishAndRemoveTask() } else Now.pause() }
    }

    /** True when it leads somewhere, so no intro comes first */
    private fun handle(i: Intent?): Boolean {
        if (i == null) return false
        if (i.action == Intent.ACTION_VIEW && i.data != null) { val u = i.data!!; val kept = runCatching { contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }.isSuccess; i.data = null; openFile(this, u, kept); Who.choosing = false; return true }
        if (i.getStringExtra("tab") == "unduhan") { i.removeExtra("tab"); tab = 3; places.clear(); places += Place.Own("downloads"); return true }
        return false
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); handle(intent) }
    override fun onStart() { super.onStart(); Updater.opened(); Downloads.go(); Peek.hold(false) }
    /** Out of sight a film waits; in the small window it's in sight */
    override fun onStop() { super.onStop(); if (!isInPictureInPictureMode && !isChangingConfigurations) Now.pause(); Peek.hold(true); Store.flush() }

    // ---------- the pages ----------

    @Composable
    private fun BoxScope.Said() {
        val said = Now.notice
        var last by remember { mutableStateOf("") }
        LaunchedEffect(said) { if (said != null) { last = said; delay(2200); if (Now.notice == said) Now.notice = null } }
        val foot = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        AnimatedVisibility(said != null, Modifier.align(if (Now.open) Alignment.TopCenter else Alignment.BottomCenter).padding(top = 18.dp, bottom = if (Now.open) 0.dp else foot + 82.dp, start = 20.dp, end = 20.dp), fadeIn(), fadeOut()) { Text(said ?: last, Modifier.clip(CircleShape).background(Color(0xF20E3C8C)).padding(horizontal = 18.dp, vertical = 10.dp), Color.White, style = Type.action, textAlign = TextAlign.Center) }
    }

    @Composable
    private fun Shell() {
        var menu by remember { mutableStateOf<Pair<Film, Boolean>?>(null) }
        var rating by remember { mutableStateOf<Film?>(null) }
        val keep = rememberSaveableStateHolder()
        val kept = remember { HashSet<String>() }
        fun name(p: Place) = if (p is Place.Of) "of ${p.film.id}" else p.toString()
        LaunchedEffect(places.toList()) { val now = places.map(::name).toSet(); (kept - now).forEach(keep::removeState); kept.clear(); kept += now }
        val nav = remember { Nav({ if (places.lastOrNull() != it) places += it }, { places.removeLastOrNull() }, { f, going -> menu = f to going }, { f, e, s -> Now.play(f, e, s) }, { f, e, s ->
            if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            Downloads.add(f, e, s); Now.say(if (Downloads.waiting) "Diunduh saat tersambung Wi-Fi" else "Mengunduh")
        }, { rating = it }) }
        BackHandler(places.isNotEmpty() || tab != 0) { if (places.isNotEmpty()) places.removeAt(places.lastIndex) else tab = 0 }
        val foot = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        // offline is said once it lasts, and shortly that it's over
        var line by remember { mutableStateOf<Boolean?>(null) }
        LaunchedEffect(Store.online) { if (!Store.online) { delay(1200); line = false } else if (line == false) { line = true; delay(2500); line = null } }
        Box(Modifier.fillMaxSize().backdrop(tab == 0 && places.isEmpty())) {
            val place = places.lastOrNull()
            // under a film's page the one it came from stays visible while it's drawn down
            val under = if (place is Place.Of) places.dropLast(1).lastOrNull { it !is Place.Of } else place
            Box(Modifier.fillMaxSize()) { keep.SaveableStateProvider(under?.let(::name) ?: "tab$tab-${Store.me.id}") {
                when (under) {
                    null, is Place.Of -> when (tab) { 0 -> HomePage(nav); 1 -> ClipsPage(nav, place == null && !Who.choosing && !intro); 2 -> FreshPage(nav); else -> MinePage(nav) }
                    is Place.Genre -> GenrePage(under.name, nav)
                    is Place.Own -> OwnPage(under.list, nav)
                    Place.Find -> FindPage(nav)
                    Place.Setup -> SetupPage(nav)
                    Place.People -> PeoplePage(false, nav.back)
                }
            } }
            if (place is Place.Of) key(name(place), places.size) { keep.SaveableStateProvider(name(place)) { DetailPage(place.film, nav) } }
            Tabs(Modifier.align(Alignment.BottomCenter))
            line?.let { on -> Row(Modifier.align(Alignment.BottomCenter).padding(bottom = foot + 62.dp).fillMaxWidth().height(24.dp).background(if (on) Color(0xFF1F7BFF) else Color(0xFF26364F)), Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                Sym(if (on) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff, null, 14.dp, Color.White); Text(if (on) "Kembali online" else "Anda sedang offline", color = Color.White, style = Type.tiny)
            } }
            menu?.let { (f, going) -> FilmMenu(f, going, nav) { menu = null } }
            rating?.let { f -> RateSheet(f) { rating = null } }
            if (Who.choosing) PeoplePage(true) {}
            Who.asking?.let { p -> PinPad(p, { Who.asking = null }) { Who.passed() } }
            if (!intro && !Who.choosing) UpdateDialog()
        }
    }

    @Composable
    private fun Tabs(modifier: Modifier) {
        val w = water
        Row(modifier.fillMaxWidth().background(Brush.verticalGradient(0f to w.deep.copy(alpha = 0f), 0.22f to w.deep.copy(alpha = 0.88f), 0.45f to w.deep.copy(alpha = 0.97f), 1f to w.deep)).padding(top = 10.dp).navigationBarsPadding().height(62.dp), Arrangement.SpaceAround, Alignment.CenterVertically) {
            listOf(Icons.Rounded.Home to "Beranda", Icons.Rounded.SlowMotionVideo to "Klip", Icons.Rounded.LocalFireDepartment to "Baru & Populer", Icons.Rounded.AccountCircle to "Saya").forEachIndexed { i, (icon, name) ->
                val on = tab == i
                Column(Modifier.weight(1f).fillMaxHeight().clickable(remember { MutableInteractionSource() }, null) { if (on && places.isEmpty()) when (i) { 0 -> homeTop(); 1 -> clipsTop(); 2 -> freshTop(); else -> mineTop() }; places.clear(); tab = i }, Arrangement.Center, Alignment.CenterHorizontally) {
                    Box(Modifier.width(56.dp).height(30.dp).clip(CircleShape).then(if (on) Modifier.background(w.flow) else Modifier), Alignment.Center) { if (i == 3) Face(Store.me, 22.dp) else Sym(icon, null, 22.dp, if (on) Color.White else w.soft) }
                    Text(name, Modifier.padding(top = 3.dp), if (on) w.text else w.soft, style = Type.tiny, maxLines = 1)
                }
            }
        }
    }
}
