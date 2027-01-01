package com.vickvam.lumitube

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import lumi.desk.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.request.crossfade
import com.vickvam.lumitube.ui.*
import com.vickvam.lumitube.yt.Clip
import com.vickvam.lumitube.yt.YouTube
import com.vickvam.lumitube.yt.target
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import lumi.desk.Awake
import lumi.desk.Back
import lumi.desk.ConnectivityManager
import lumi.desk.Context
import lumi.desk.CookieManager
import lumi.desk.Installer
import lumi.desk.Log
import lumi.desk.Single
import lumi.desk.TitleBar
import lumi.desk.Toast
import lumi.desk.Web
import lumi.desk.client
import lumi.desk.unseen
import lumi.desk.cover
import lumi.desk.followed
import lumi.desk.grip
import lumi.desk.media.Loud
import lumi.desk.onBare
import lumi.desk.media.Mpv
import lumi.desk.media.Picture
import lumi.desk.pastedText
import lumi.desk.rise
import java.awt.KeyboardFocusManager
import java.io.File
import kotlin.system.exitProcess

object App {
    var icon: File? = null
    /** Another place than Windows' folders for videos and music, for the tests */
    var media: File? = System.getProperty("lumi.media")?.let(::File)
    lateinit var ctx: Context
    /** Pages and what stands over them. Kept here, so keys, links and the sign beside the clock reach them too. */
    val places = mutableStateListOf<Place>()
    var tab by mutableIntStateOf(0)
    var turn by mutableIntStateOf(0)
    var deck by mutableStateOf<Deck?>(null)
    var wanted by mutableStateOf<String?>(null)
    var hidden by mutableStateOf(false)
    var front by mutableIntStateOf(0)
    val find = FocusRequester()
    val stream by lazy { Deck(Store.keptList("shorts")) }

    fun start(data: File, tools: File?) {
        Log.file = File(data, "catatan.txt")
        ctx = Context("com.vickvam.lumitube", File(data, "data"), File(data, "cache"))
        lumi.desk.theContext = ctx
        ctx.screens[LoginActivity::class.java] = { LoginActivity.open() }
        tools?.let { Mpv.folder = it; Web.exe = File(it, "web/LumiWeb.exe"); icon = File(it, "lumitube.ico").takeIf(File::exists) }
        Web.home = File(data, "web")
        CookieManager.start(File(ctx.filesDir, "sesi.bin"))
        if (BuildConfig.BUILD_TYPE == "smoke") ConnectivityManager.pretend = File(data, "offline")
        val prefs = ctx.getSharedPreferences("jendela", 0)
        Loud.start((prefs.getLong("volume", 100) / 100f).coerceIn(0f, 1f)); Loud.keep = { prefs.edit().putLong("volume", (it * 100).toLong()).apply() }
        Store.start(ctx)
        // one of these two, never both and never neither
        Store.settings.let { s -> if (s.background == s.closeWithPip) Store.set { it.copy(background = false, closeWithPip = true) } }
        Downloads.start(ctx); Now.start(ctx); Store.followNetwork()
        lumi.desk.still = { Store.fast }
        com.vickvam.lumitube.yt.Solver.start(ctx)
        SingletonImageLoader.setSafe { c -> ImageLoader.Builder(c).decoderCoroutineContext(Dispatchers.IO.limitedParallelism(2)).fetcherCoroutineContext(Dispatchers.IO.limitedParallelism(8)).memoryCache { MemoryCache.Builder().maxSizeBytes(if (Store.fast) 60L shl 20 else 160L shl 20).build() }.crossfade(!Store.fast).build() }
        Store.scope.launch(Dispatchers.IO) { YouTube.warm() }
        Awake.wanted = { Now.playing && Now.ratio > 0 && !hidden || Shown.slot?.playing == true }; Awake.start()
        Downloads.go(); Gallery.go()
        Store.scope.launch {
            // Google changes the session's cookies now and then: fetched anew before they're used
            if (com.vickvam.lumitube.yt.Account.signedIn) withContext(Dispatchers.IO) { runCatching { Web.renew() }.getOrNull() }?.let(CookieManager::keep)
            Sync.check()
        }
        Updater.opened()
    }

    fun link(args: List<String>) { args.firstOrNull { "youtu" in it }?.let { wanted = it.replace(Regex("^lumitube:/*"), "").let { l -> if (l.startsWith("http")) l else "https://$l" } }; hidden = false; front++ }

    /** Everything is written down, then it's over: no sound, no process, no sign. */
    fun leave() { runCatching { Now.remember(); runBlocking(Dispatchers.IO) { withTimeoutOrNull(3000) { Store.save() } } }; Web.close(); lumi.desk.vanish(); exitProcess(0) }
    fun go(p: Place) { if (p is Place.Of) freshChannel(p.channel); if (places.lastOrNull() != p) places += p; Now.expanded = false; Stage.full = false; deck = null }
    fun open(i: Int) { if (i == 1 && tab == 1 && places.isEmpty() && !Now.expanded) stream.refresh(); places.clear(); deck = null; Feeds.top(); tab = i; turn++; Now.expanded = false; Stage.full = false }
}

fun main(args: Array<String>) = begin(args)

fun begin(args: Array<String>) {
    if (args.firstOrNull() == "--siapkan") { System.setProperty("lumi.data", args[1]); lumi.desk.rehearse(listOf({ App.open(1) }, { App.open(2) }, { App.open(3) }, { App.go(Place.Setup) }, { App.go(Place.Search("musik")) }, { Feeds.of("Untuk Anda").clips.firstOrNull()?.let { Now.play(it) } }, { Now.expanded = true }, { Now.close(); App.open(0) }), App::leave) }
    val data = File(System.getProperty("lumi.data") ?: (System.getenv("LOCALAPPDATA")?.let { "$it/LumiTube" } ?: (System.getProperty("user.home") + "/.lumitube")))
    if (!Single.start(data, args) { App.link(it) }) exitProcess(0)
    System.setProperty("compose.swing.render.on.graphics", "false")
    Thread.setDefaultUncaughtExceptionHandler { t, e -> Log.w("LumiTube", "galat di ${t.name}: ${e.stackTraceToString().take(1500)}") }
    lumi.desk.Calm.ahead()
    App.start(data, System.getProperty("compose.application.resources.dir")?.let(::File))
    lumi.desk.Calm.mark("data siap")
    if (args.isNotEmpty()) App.link(args.toList())
    application { CompositionLocalProvider(androidx.compose.ui.window.LocalWindowExceptionHandlerFactory provides androidx.compose.ui.window.WindowExceptionHandlerFactory { androidx.compose.ui.window.WindowExceptionHandler { lumi.desk.oops("LumiTube", it, App::leave) } }) { Application() } }
}

@Composable
fun ApplicationScope.Application() {
    val place = remember { lumi.desk.Place(App.ctx.getSharedPreferences("jendela", 0), 1320, 840) }
    val state = place.state
    val icon = androidx.compose.ui.res.painterResource("lumitube.png")
    var intro by remember { mutableStateOf(App.wanted == null) }
    // the page is built when the opening has come to rest, so it glides evenly
    var built by remember { mutableStateOf(!intro) }
    LaunchedEffect(Unit) { snapshotFlow { state.isMinimized || App.hidden }.collect { lumi.desk.Calm.away = it } }
    val exit = { place.keep(); App.leave() }
    LaunchedEffect(Unit) { Installer.leave = exit }
    // closed is over; only what still has to be fetched goes on, and says so beside the clock
    val close = {
        if (DownloadService.line != null) { Now.close(); Stage.floating = false; Stage.reel = false; Shown.slot?.exo?.pause(); App.deck = null; App.hidden = true } else exit()
    }
    LaunchedEffect(App.hidden, DownloadService.line == null) { if (App.hidden && DownloadService.line == null) { delay(1500); if (App.hidden && DownloadService.line == null) exit() } }
    if (App.hidden) Tray(icon, tooltip = DownloadService.line ?: "LumiTube", onAction = { App.hidden = false; App.front++ }, menu = { Item(DownloadService.line ?: "LumiTube", enabled = false) {}; Item("Buka LumiTube") { App.hidden = false; App.front++ }; Item("Hentikan dan keluar") { exit() } })

    Window(close, state, !App.hidden, "LumiTube", icon, onPreviewKeyEvent = { it.key != Key.Escape && keys(it) }, onKeyEvent = { it.key == Key.Escape && keys(it) }) {
        val bar = remember { TitleBar(window) }
        LaunchedEffect(App.front) { if (App.front > 0) { state.isMinimized = false; window.rise() } }
        LaunchedEffect(Unit) { window.rise() }
        LaunchedEffect(Unit) { window.minimumSize = java.awt.Dimension(760, 540) }
        // the whole screen, and back to what it was
        var was by remember { mutableStateOf(WindowPlacement.Floating) }
        LaunchedEffect(Stage.full) { if (Stage.full) { was = state.placement; state.placement = WindowPlacement.Fullscreen; delay(120); repeat(3) { if (Stage.full) window.cover(); delay(80) } } else if (state.placement == WindowPlacement.Fullscreen) state.placement = was }
        LaunchedEffect(Unit) { lumi.desk.Pane.window = window }
        // YouTube's own player stays in the large window
        LaunchedEffect(Stage.floating, Now.official) { if (Now.official != null) Stage.floating = false }
        LaunchedEffect(Now.open) { if (!Now.open) { Stage.full = false; Stage.floating = false } }
        // you went to another program, or made the window small: what plays goes on in a small window over the others. Without that window, minimized is the sound alone, or a pause
        lumi.desk.Elsewhere.Follow(window)
        LaunchedEffect(Unit) {
            var halted = false; var mine = false; var out = false; var low = false
            snapshotFlow { state.isMinimized to (!App.hidden && (state.isMinimized || lumi.desk.Elsewhere.out)) }.collect { (min, left) ->
                if (left && !out && !Stage.floating && !Stage.reel) { if (Shown.leaves) { Stage.reel = true; mine = true } else if (Now.busy && Now.problem == null && Now.official == null && Store.settings.pip) { Stage.floating = true; mine = true } }
                if (!left && out && mine) { mine = false; Stage.floating = false; Stage.reel = false }
                if (min && !low) {
                    Previews.resumed(false); place.keep(); Now.remember()
                    if (!Stage.reel) Shown.slot?.exo?.let { if (it.playWhenReady) { it.pause(); halted = true } }
                    if (Now.official != null) Now.official?.halt()
                    else if (Now.busy && !Stage.floating && !Store.settings.background) Now.exo.pause()
                }
                if (!min && low) { if (Now.expanded) Now.official?.wake(); Previews.resumed(true); if (halted) { Shown.slot?.exo?.play(); halted = false } }
                out = left; low = min
            }
        }
        LumiTheme {
            val dark = isDark()
            LaunchedEffect(dark, Stage.full) { bar.show(TOP.value, dark, !Stage.full) }
            Box(Modifier.fillMaxSize().followed().onPointerEvent(PointerEventType.Press) { if (it.button == PointerButton.Back) back() }) {
                if (built) Shell(bar, intro)
                if (intro) Intro({ lumi.desk.Calm.opened(window, "pembuka selesai meluncur"); built = true }) { intro = false; lumi.desk.Calm.opened(window, "beranda tampil") }
            }
        }
    }
    LaunchedEffect(Shown.slot == null) { if (Shown.slot == null) Stage.reel = false }
    if (Stage.reel || Stage.floating && Now.open) androidx.compose.runtime.key(Stage.reel) { Small(icon, Stage.reel) { gone ->
        val reel = Stage.reel
        // opened by yourself beside the app you're still in, its cross closes only the small window's video
        val over = Store.settings.closeWithPip && (state.isMinimized || lumi.desk.Elsewhere.out)
        Stage.floating = false; Stage.reel = false
        if (!gone) { state.isMinimized = false; App.hidden = false; if (!reel) Now.expanded = true; App.front++ }
        else if (reel) { Shown.slot?.exo?.pause(); if (over) exit() }
        else { Now.exo.pause(); Now.remember(); if (over) exit() else Now.close() }
    } }
}

fun back() { if (Back.over > 0) { Back.go(); return }; if (Stage.full) Stage.full = false else if (App.deck != null && !Now.expanded && !Back.go()) App.deck = null else if (!Back.go()) { if (App.places.isNotEmpty()) App.places.removeAt(App.places.lastIndex) else if (App.tab != 0) App.open(0) } }

/** YouTube's own keys. None of them while something is typed. */
fun keys(e: KeyEvent): Boolean {
    lumi.desk.Calm.touched = System.nanoTime()
    if (e.type != KeyEventType.KeyDown) return false
    val typing = KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner?.inputMethodRequests != null
    if (e.key == Key.Escape || e.isAltPressed && e.key == Key.DirectionLeft) { if (typing) return false; back(); return true }
    if (e.key == Key.F5) { Fresh.go?.invoke(); return true }
    if (e.key == Key.F11) { if (Now.expanded) Stage.full = !Stage.full; return true }
    if (e.isCtrlPressed && e.key == Key.F) { App.find.requestFocus(); return true }
    if (typing || e.isAltPressed) return false
    if (e.isCtrlPressed) { if (e.key == Key.V) pastedText()?.trim()?.takeIf { "youtu" in it && target(it) != null }?.let { App.wanted = it }; return e.key == Key.V }
    if (e.key == Key.Slash) { App.find.requestFocus(); return true }
    val reel = Shown.slot.takeIf { !Now.expanded && (App.deck != null || App.tab == 1 && App.places.isEmpty()) }
    if (reel != null) when (e.key) {
        Key.DirectionDown, Key.PageDown, Key.J -> { Shown.step(1); return true }
        Key.DirectionUp, Key.PageUp, Key.K -> { Shown.step(-1); return true }
        Key.Spacebar -> { reel.exo.playWhenReady = !reel.exo.playWhenReady; return true }
        Key.M -> { Loud.mute(); return true }
        Key.P -> { Stage.reel = !Stage.reel; return true }
    }
    if (!Now.open) return false
    when (e.key) {
        Key.Spacebar, Key.K -> { Now.toggle(); return true }
        Key.J -> Stage.jump(-10); Key.L -> Stage.jump(10)
        Key.M -> { Loud.mute(); Stage.say(if (Loud.off == 1) "Dibisukan" else "Volume ${(Loud.level * 100).toInt()}%") }
        Key.N -> if (e.isShiftPressed) Now.next() else return false
        Key.P -> if (e.isShiftPressed) Now.previous() else { Stage.full = false; Stage.floating = !Stage.floating }
        Key.Comma, Key.Period -> { if (!e.isShiftPressed) return false; val l = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f); val i = (l.indexOfFirst { it >= Now.speed }.coerceAtLeast(0) + if (e.key == Key.Period) 1 else -1).coerceIn(l.indices); Now.go(l[i]); Stage.say("Kecepatan ${l[i]}×".replace('.', ',')) }
        else -> {
            if (!Now.expanded) return false
            when (e.key) {
                Key.F -> Stage.full = !Stage.full
                Key.T -> if (!Stage.full) Stage.wide = !Stage.wide
                Key.C -> { val all = Now.addresses?.captions.orEmpty(); if (all.isEmpty()) Stage.say("Tidak ada subtitle") else { val c = if (Now.caption != null) null else all.firstOrNull { it.lang.startsWith("id") } ?: all.first(); Now.showCaption(c); Stage.say(if (c == null) "Subtitle mati" else "Subtitle: ${c.name}") } }
                Key.DirectionLeft -> Stage.jump(-5); Key.DirectionRight -> Stage.jump(5)
                Key.DirectionUp, Key.DirectionDown -> { Loud.set(Loud.level + if (e.key == Key.DirectionUp) 0.05f else -0.05f); Stage.say("Volume ${(Loud.level * 100).toInt()}%") }
                else -> { val n = listOf(Key.Zero, Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine).indexOf(e.key); if (n < 0) return false; if (Now.length > 0 && !Now.onAir) Now.seek(Now.length * n / 10) }
            }
        }
    }
    return true
}

private class Door(val name: String, val icon: ImageVector, val on: () -> Boolean, val go: () -> Unit)

@Composable
private fun FrameWindowScope.Shell(bar: TitleBar, opening: Boolean) {
    val places = App.places
    var menu by remember { mutableStateOf<Clip?>(null) }
    var within by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf<Clip?>(null) }
    var keeping by remember { mutableStateOf<Clip?>(null) }
    val keep = rememberSaveableStateHolder()
    val kept = remember { HashSet<String>() }
    LaunchedEffect(places.toList()) { val now = places.map { it.toString() }.toSet(); (kept - now).forEach(keep::removeState); kept.clear(); kept += now; Fresh.go = null }
    val nav = remember { Nav(App::go, { if (places.isNotEmpty()) places.removeAt(places.lastIndex) }, { within = null; menu = it }, { saving = it }, { l, i -> App.deck = Deck(l, i); Now.expanded = false; Stage.full = false }, { keeping = it }, { c, l -> within = l; menu = c }) }
    LaunchedEffect(Unit) {
        News.start()
        withTimeoutOrNull(6000) { snapshotFlow { Feeds.ready }.first { it } }
        if (Sync.signedIn) News.load()
        if (App.stream.clips.size < 5) App.stream.further()
    }
    val shorts = App.deck != null || App.tab == 1 && places.isEmpty()
    LaunchedEffect(shorts, Stage.full, Now.expanded) { Previews.covered(shorts || Stage.full || Now.expanded) }
    LaunchedEffect(App.wanted) { App.wanted?.let { App.wanted = null; if (target(it) == null) Toast.say("Tautan ini tidak bisa dibuka di LumiTube") else openTarget(it, nav) } }
    val focus = LocalFocusManager.current
    var line by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Store.online) { if (!Store.online) { delay(1200); line = false } else if (line == false) { line = true; delay(2500); line = null } }
    val watching = Now.expanded && Now.open
    Box(Modifier.fillMaxSize().backdrop(App.tab == 0 && places.isEmpty() && !watching && App.deck == null).onBare { focus.clearFocus() }) {
        // once the watch page stands over it, the page below needn't be drawn with every picture of the video
        var covered by remember { mutableStateOf(false) }
        LaunchedEffect(watching) { if (watching) { delay(360); covered = true } else covered = false }
        Row(Modifier.fillMaxSize().padding(top = TOP).unseen { covered }) {
            if (!Stage.full) Rail(nav)
            val d = LocalDensity.current
            Box(Modifier.weight(1f).fillMaxHeight().onSizeChanged { Grid.fit(it.width / d.density) }) {
                val place = places.lastOrNull()
                keep.SaveableStateProvider(place?.toString() ?: "tab${App.tab}-${App.turn}") {
                    when (place) {
                        null -> when (App.tab) { 0 -> Home(nav); 1 -> Reel(App.stream, !Now.expanded && App.deck == null && !App.hidden, nav, null); 2 -> Following(nav); else -> Wide { Collection(nav) } }
                        is Place.Search -> FoundPage(place.words, nav)
                        is Place.Of -> ChannelView(place.channel, nav)
                        is Place.Set -> Wide { SetPage(place.id, place.name, nav) }
                        Place.Party -> Wide { PartyPage(nav) }
                        is Place.List -> Wide { ListPage(place.kind, nav) }
                        Place.Setup -> SettingsPage(nav)
                    }
                }
                App.deck?.let { d1 -> Box(Modifier.fillMaxSize().backdrop().onBare()) { androidx.compose.runtime.key(d1) { Reel(d1, !Now.expanded && !App.hidden, nav) { App.deck = null } } } }
                if (Now.open && !watching && !shorts) MiniBar(nav, Modifier.align(Alignment.BottomCenter))
            }
        }
        // the watch page comes up from the small player
        val quick = Store.fast
        AnimatedVisibility(watching && !Stage.full, Modifier.fillMaxSize().padding(top = TOP), slideInVertically(tween(if (quick) 0 else 300, easing = FastOutSlowInEasing)) { it }, slideOutVertically(tween(if (quick) 0 else 280, easing = FastOutSlowInEasing)) { it }) {
            Box(Modifier.fillMaxSize().backdropHere().onBare { focus.clearFocus() }) { WatchPage(nav) }
        }
        if (!Stage.full) Top(bar, nav)
        if (Stage.full && watching) { if (Stage.floating) Box(Modifier.fillMaxSize().background(Color.Black)) { Away() } else Screen(nav) }
        line?.let { on -> if (!Stage.full) Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(24.dp).background(if (on) Color(0xFF1F7BFF) else Color(0xFF26364F)), Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { Sym(if (on) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff, null, 14.dp, Color.White); Text(if (on) "Kembali online" else "Anda sedang offline", color = Color.White, style = Type.tiny) } }
        val said = Toast.text
        var last by remember { mutableStateOf("") }
        LaunchedEffect(said) { if (said != null) { last = said; delay(2400); if (Toast.text == said) Toast.text = null } }
        AnimatedVisibility(said != null, Modifier.align(Alignment.BottomCenter).padding(bottom = 104.dp), fadeIn(), fadeOut()) { Text(said ?: last, Modifier.clip(CircleShape).background(Color(0xF20E3C8C)).padding(horizontal = 18.dp, vertical = 10.dp), Color.White, style = Type.action) }
        menu?.let { c -> ClipMenu(c, { menu = null }, { saving = it }, { keeping = it }, within) }
        keeping?.let { c -> SaveSheet(c) { keeping = null } }
        saving?.let { c -> DownloadSheet(c) { saving = null } }
        if (!opening && !Stage.full) UpdateDialog()
    }
}

/** Text and rows never run over the whole width. */
@Composable
private fun Wide(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize(), Alignment.TopCenter) { Box(Modifier.widthIn(max = 1040.dp).fillMaxSize()) { content() } }

/** Shorts stand upright in the middle; the wheel and the arrow keys turn them. */
@Composable
private fun Reel(deck: Deck, active: Boolean, nav: Nav, back: (() -> Unit)?) {
    var turned by remember { mutableStateOf(0L) }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = 12.dp).onPointerEvent(PointerEventType.Scroll, androidx.compose.ui.input.pointer.PointerEventPass.Main) {
        val now = System.currentTimeMillis()
        if (it.changes.any { c -> c.isConsumed } || Shown.up > 0f || now - turned < 420) return@onPointerEvent
        turned = now; Shown.step(if (it.changes.first().scrollDelta.y > 0) 1 else -1)
    }, Alignment.Center) {
        Box(Modifier.fillMaxHeight().width(minOf(maxWidth, maxHeight * 0.64f)).clip(RoundedCornerShape(22.dp))) { Ripples(deck, active, nav, false, false, back) }
    }
}

/** The way to everything, at the left: icons in a narrow window, with names in a wide one. */
@Composable
private fun Rail(nav: Nav) = androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxHeight()) {
    val names = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width / LocalDensity.current.density > 1120
    val none = App.places.isEmpty() && App.deck == null
    val at = App.places.lastOrNull()
    fun list(kind: String): Pair<() -> Boolean, () -> Unit> = { at == Place.List(kind) } to { App.places.clear(); App.go(Place.List(kind)) }
    val doors = listOf(Door("Beranda", Icons.Rounded.Home, { none && App.tab == 0 }) { App.open(0) }, Door("Shorts", Icons.Rounded.WaterDrop, { App.deck != null || none && App.tab == 1 }) { App.open(1) }, Door("Langganan", Icons.Rounded.Subscriptions, { none && App.tab == 2 }) { App.open(2) }, Door("Koleksi", Icons.Rounded.VideoLibrary, { none && App.tab == 3 }) { App.open(3) })
    val lists = listOf("history" to ("Histori" to Icons.Rounded.History), "later" to ("Tonton Nanti" to Icons.Rounded.WatchLater), "liked" to ("Disukai" to Icons.Rounded.ThumbUp), "downloads" to ("Unduhan" to Icons.Rounded.Download)).map { (k, v) -> list(k).let { (on, go) -> Door(v.first, v.second, on, go) } }
    Column(Modifier.width(if (names) 216.dp else 84.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp), Arrangement.spacedBy(3.dp)) {
        doors.forEach { One(it, names) }
        Box(Modifier.padding(vertical = 8.dp, horizontal = 12.dp).fillMaxWidth().height(1.dp).background(water.line))
        lists.forEach { One(it, names) }
        val all = Store.lib.channels
        if (names && all.isNotEmpty()) {
            Box(Modifier.padding(vertical = 8.dp, horizontal = 12.dp).fillMaxWidth().height(1.dp).background(water.line))
            all.take(12).forEach { ch -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { App.places.clear(); App.go(Place.Of(ch.id)) }.padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) { ChannelFace(ch.avatar, 26.dp, ch.name, ch.id); Text(ch.name, Modifier.padding(start = 13.dp), water.text, style = Type.action, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
            if (all.size > 12) One(Door("Semua langganan", Icons.Rounded.Subscriptions, { at == Place.List("channels") }) { App.go(Place.List("channels")) }, true)
        }
    }
}
@Composable
private fun One(d: Door, names: Boolean) {
    val on = d.on()
    val m = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).then(if (on) Modifier.background(water.flow) else Modifier).clickable(onClick = d.go)
    if (names) Row(m.height(44.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) { Sym(d.icon, null, 22.dp, if (on) Color.White else water.text); Text(d.name, Modifier.padding(start = 15.dp), if (on) Color.White else water.text, style = Type.action, maxLines = 1) }
    else Column(m.padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) { Sym(d.icon, null, 23.dp, if (on) Color.White else water.text); Text(d.name, Modifier.padding(top = 3.dp), if (on) Color.White else water.soft, style = Type.tiny.copy(fontSize = androidx.compose.ui.unit.TextUnit(10f, androidx.compose.ui.unit.TextUnitType.Sp)), maxLines = 1) }
}

/** The title bar: a piece of the page, with the search in its middle. Held anywhere else, it moves the window. */
/** How tall the bar with the search field is */
private val TOP = 68.dp

@Composable
private fun FrameWindowScope.Top(bar: TitleBar, nav: Nav) = Row(Modifier.fillMaxWidth().height(TOP).grip(bar).padding(start = 14.dp, end = if (bar.own) 0.dp else 6.dp), verticalAlignment = Alignment.CenterVertically) {
    Row(Modifier.width(216.dp), verticalAlignment = Alignment.CenterVertically) {
        val may = Now.expanded || App.deck != null || App.places.isNotEmpty() || App.tab != 0
        Box(Modifier.client(bar)) { Tap(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali (Esc)", if (may) water.text else water.line, 22.dp) { back() } }
        Row(Modifier.client(bar).clip(RoundedCornerShape(14.dp)).clickable { App.open(0) }.padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) { Logo(28.dp); Text("LumiTube", Modifier.padding(start = 7.dp), water.text, style = Type.title, maxLines = 1, softWrap = false) }
    }
    Box(Modifier.weight(1f), Alignment.Center) { Box(Modifier.widthIn(max = 560.dp).client(bar)) { SearchBox(nav) } }
    Row(Modifier.client(bar), verticalAlignment = Alignment.CenterVertically) {
        Tap(Icons.Rounded.Groups, "Nonton bersama", if (Party.code != null) water.accent else water.text, 25.dp) { nav.go(Place.Party) }
        val me = Store.lib.me
        if (Sync.signedIn && me != null) Box(Modifier.padding(horizontal = 8.dp).clip(CircleShape).clickable { nav.go(Place.Setup) }) { Avatar(me.picture, 32.dp, me.name) } else Tap(Icons.Rounded.Settings, "Pengaturan") { nav.go(Place.Setup) }
    }
    if (bar.own) lumi.desk.WindowButtons(bar, window, water.text, Modifier.padding(start = 10.dp))
}

@Composable
private fun SearchBox(nav: Nav) {
    var typed by remember { mutableStateOf(TextFieldValue("")) }
    var open by remember { mutableStateOf(false) }
    var ideas by remember { mutableStateOf<List<String>>(emptyList()) }
    var at by remember { mutableIntStateOf(-1) }
    val focus = LocalFocusManager.current
    val now = (App.places.lastOrNull() as? Place.Search)?.words
    LaunchedEffect(now) { typed = TextFieldValue(now.orEmpty(), TextRange(now.orEmpty().length)) }
    LaunchedEffect(typed.text, open) { at = -1; if (open && typed.text.isNotBlank() && typed.text != now) { delay(160); ideas = withContext(Dispatchers.IO) { runCatching { YouTube.suggestions(typed.text) }.getOrDefault(emptyList()) } } else ideas = emptyList() }
    fun ask(q: String) {
        val t = q.trim(); if (t.isEmpty()) return
        focus.clearFocus(true); open = false
        if ("youtu" in t && target(t) != null) { openTarget(t, nav); typed = TextFieldValue(""); return }
        Store.searched(t)
        searches.filterKeys { it.words == t }.values.forEach { it.scroll.requestScrollToItem(0) }
        if (App.places.lastOrNull() is Place.Search) App.places.removeAt(App.places.lastIndex)
        nav.go(Place.Search(t))
    }
    val shown = if (typed.text.isBlank()) Store.lib.searches.take(10) else if (typed.text == now) emptyList() else ideas.take(10)
    Box {
        Row(Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(20.dp)).background(water.glass).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Sym(Icons.Rounded.Search, null, 19.dp, water.soft)
            Box(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                if (typed.text.isEmpty()) Text("Cari video atau tempel tautan", color = water.soft, style = Type.body, maxLines = 1)
                BasicTextField(typed, { typed = it }, Modifier.fillMaxWidth().focusRequester(App.find).onFocusChanged { if (it.isFocused && !open) typed = typed.copy(selection = TextRange(0, typed.text.length)); open = it.isFocused }.onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (e.key) { Key.DirectionDown -> { at = (at + 1).coerceAtMost(shown.lastIndex); true }; Key.DirectionUp -> { at = (at - 1).coerceAtLeast(-1); true }; Key.Escape -> { focus.clearFocus(); true }; Key.Enter, Key.NumPadEnter -> { ask(shown.getOrNull(at) ?: typed.text); true }; else -> false }
                }, textStyle = Type.body.copy(color = water.text), cursorBrush = SolidColor(water.accent), singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions { ask(typed.text) })
            }
            if (typed.text.isNotEmpty()) Tap(Icons.Rounded.Close, "Hapus", water.soft, 18.dp) { typed = TextFieldValue(""); App.find.requestFocus() }
        }
        if (open && shown.isNotEmpty()) androidx.compose.ui.window.Popup(Alignment.TopStart, androidx.compose.ui.unit.IntOffset(0, with(LocalDensity.current) { 46.dp.roundToPx() }), properties = androidx.compose.ui.window.PopupProperties(focusable = false)) {
            Column(Modifier.padding(6.dp).shadow(14.dp, RoundedCornerShape(18.dp)).width(540.dp).clip(RoundedCornerShape(18.dp)).background(water.panel).padding(vertical = 8.dp)) {
                shown.forEachIndexed { i, s -> Row(Modifier.fillMaxWidth().then(if (i == at) Modifier.background(water.glass) else Modifier).clickable { ask(s) }.padding(horizontal = 18.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Sym(if (typed.text.isBlank() || typed.text == now) Icons.Rounded.History else Icons.Rounded.Search, null, 18.dp, water.soft); Text(s, Modifier.weight(1f).padding(start = 14.dp), water.text, style = Type.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } }
            }
        }
    }
}

/** The video, or the Short, in a small window over all others. It never takes the keyboard from the program you're in. Closed, it's over; made large, it goes back where it was. */
@Composable
private fun Small(icon: androidx.compose.ui.graphics.painter.Painter, reel: Boolean, done: (Boolean) -> Unit) {
    val slot = if (reel) Shown.slot else null
    val r = (if (reel) slot?.ratio ?: (9f / 16) else Now.ratio).coerceIn(0.5f, 2.4f)
    val toggle = { if (reel) Shown.slot?.exo?.let { it.playWhenReady = !it.playWhenReady } else Now.toggle() }
    val s = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
    val wide = if (r > 1) 420 else 250
    val state = rememberWindowState(size = DpSize(wide.dp, (wide / r).dp), position = WindowPosition((s.x + s.width - wide - 24).dp, (s.y + s.height - wide / r - 24).dp))
    LaunchedEffect(r) { state.size = DpSize(state.size.width, state.size.width / r) }
    Window({ done(true) }, state, title = "LumiTube", icon = icon, undecorated = true, resizable = true, focusable = false, alwaysOnTop = true) {
        LumiTheme(true) {
            var over by remember { mutableStateOf(false) }
            Box(Modifier.fillMaxSize().background(Color.Black).onPointerEvent(PointerEventType.Enter) { over = true }.onPointerEvent(PointerEventType.Exit) { over = false }, Alignment.Center) {
                val exo = if (reel) slot?.exo else Now.exo
                if (exo != null) Picture(exo, Modifier.shaped { if (reel) slot?.ratio ?: (9f / 16) else Now.ratio })
                WindowDraggableArea(Modifier.fillMaxSize()) { Box(Modifier.fillMaxSize()) }
                if (over || !(if (reel) slot?.playing == true else Now.playing)) Box(Modifier.fillMaxSize().background(Color(0x73020C24))) {
                    Box(Modifier.align(Alignment.TopStart)) { Tap(Icons.Rounded.OpenInFull, "Buka besar", Color.White, 20.dp) { done(false) } }
                    Box(Modifier.align(Alignment.TopEnd)) { Tap(Icons.Rounded.Close, "Tutup", Color.White, 22.dp) { done(true) } }
                    val on = if (reel) slot?.going == true else Now.busy
                    Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                        if (reel) Tap(Icons.Rounded.SkipPrevious, "Shorts sebelumnya", Color.White, 30.dp) { Shown.step(-1) }
                        Tap(if (on) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Putar atau jeda", Color.White, 42.dp) { toggle() }
                        if (reel) Tap(Icons.Rounded.SkipNext, "Shorts berikutnya", Color.White, 30.dp) { Shown.step(1) }
                    }
                    val w = water
                    if (!reel) androidx.compose.foundation.Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(4.dp)) { drawRect(Color(0x59FFFFFF)); if (Now.length > 0) drawRect(w.flow, size = size.copy(width = size.width * (Now.at / Now.length).toFloat().coerceIn(0f, 1f))) }
                }
            }
        }
    }
}
