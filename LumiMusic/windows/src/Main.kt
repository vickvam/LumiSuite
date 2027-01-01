package com.vickvam.lumimusic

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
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
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.request.crossfade
import com.vickvam.lumimusic.ui.*
import com.vickvam.lumimusic.yt.Card
import com.vickvam.lumimusic.yt.Ideas
import com.vickvam.lumimusic.yt.Music
import com.vickvam.lumimusic.yt.Song
import com.vickvam.lumimusic.yt.YouTube
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
import lumi.desk.followed
import lumi.desk.grip
import lumi.desk.media.Loud
import lumi.desk.onBare
import lumi.desk.media.Mpv
import lumi.desk.pastedText
import lumi.desk.rise
import java.awt.KeyboardFocusManager
import java.io.File
import kotlin.system.exitProcess

object App {
    var icon: File? = null
    /** Another place than Windows' folder for music, for the tests */
    var media: File? = System.getProperty("lumi.media")?.let(::File)
    lateinit var ctx: Context
    val places = mutableStateListOf<Place>()
    var tab by mutableIntStateOf(0)
    var turn by mutableIntStateOf(0)
    var wanted by mutableStateOf<String?>(null)
    var hidden by mutableStateOf(false)
    var front by mutableIntStateOf(0)
    val find = FocusRequester()

    fun start(data: File, tools: File?) {
        Log.file = File(data, "catatan.txt")
        ctx = Context("com.vickvam.lumimusic", File(data, "data"), File(data, "cache"))
        lumi.desk.theContext = ctx
        ctx.screens[LoginActivity::class.java] = { LoginActivity.open() }
        tools?.let { Mpv.folder = it; Web.exe = File(it, "web/LumiWeb.exe"); icon = File(it, "lumimusic.ico").takeIf(File::exists) }
        Web.home = File(data, "web")
        CookieManager.start(File(ctx.filesDir, "sesi.bin"))
        if (BuildConfig.BUILD_TYPE == "smoke") ConnectivityManager.pretend = File(data, "offline")
        val prefs = ctx.getSharedPreferences("jendela", 0)
        Loud.start((prefs.getLong("volume", 100) / 100f).coerceIn(0f, 1f)); Loud.keep = { prefs.edit().putLong("volume", (it * 100).toLong()).apply() }
        Store.start(ctx)
        // one of these two, never both and never neither
        Store.settings.let { s -> if (s.afterClose == s.closeWithPip) Store.set { it.copy(afterClose = false, closeWithPip = true) } }
        Sources.start(ctx); Downloads.start(ctx); Now.start(ctx); Store.followNetwork()
        lumi.desk.still = { Store.fast }
        com.vickvam.lumimusic.yt.Solver.start(ctx)
        SingletonImageLoader.setSafe { c -> ImageLoader.Builder(c).decoderCoroutineContext(Dispatchers.IO.limitedParallelism(2)).fetcherCoroutineContext(Dispatchers.IO.limitedParallelism(8)).memoryCache { MemoryCache.Builder().maxSizeBytes(if (Store.fast) 50L shl 20 else 130L shl 20).build() }.crossfade(!Store.fast).build() }
        Store.scope.launch(Dispatchers.IO) { YouTube.warm() }
        Awake.wanted = { (Now.watching || Now.official != null) && Now.playing && !hidden }; Awake.start()
        Downloads.go(); Copies.go()
        Store.scope.launch {
            // Google changes the session's cookies now and then: fetched anew before they're used
            if (com.vickvam.lumimusic.yt.Account.signedIn) withContext(Dispatchers.IO) { runCatching { Web.renew() }.getOrNull() }?.let(CookieManager::keep)
            Sync.check()
        }
        Updater.opened()
    }

    fun link(args: List<String>) { args.firstOrNull { "youtu" in it }?.let { wanted = it.replace(Regex("^lumimusic:/*"), "").let { l -> if (l.startsWith("http")) l else "https://$l" } }; hidden = false; front++ }
    /** Everything is written down, then it's over: no sound, no process, no sign. */
    fun leave() { runCatching { runBlocking(Dispatchers.IO) { withTimeoutOrNull(3000) { Store.save() } } }; Web.close(); lumi.desk.vanish(); exitProcess(0) }
    fun go(p: Place) { if (p is Place.Find) { find.requestFocus(); if (p.words.isEmpty()) return }; if (places.lastOrNull() != p) places += p; Now.expanded = false }
    fun open(i: Int) { places.clear(); if (i == tab) Pages.top(); tab = i; turn++; Now.expanded = false }
}

fun main(args: Array<String>) = begin(args)

fun begin(args: Array<String>) {
    if (args.firstOrNull() == "--siapkan") { System.setProperty("lumi.data", args[1]); lumi.desk.rehearse(listOf({ App.open(1) }, { App.open(2) }, { App.go(Place.Setup) }, { App.go(Place.Find("musik")) }, { Now.play(listOf(com.vickvam.lumimusic.yt.Song("lYBUbBu4W08", "Never Gonna Give You Up", listOf(com.vickvam.lumimusic.yt.Link("Rick Astley")))), 0, "") }, { Now.expanded = true }, { Now.close(); App.open(0) }), App::leave) }
    val data = File(System.getProperty("lumi.data") ?: (System.getenv("LOCALAPPDATA")?.let { "$it/LumiMusic" } ?: (System.getProperty("user.home") + "/.lumimusic")))
    if (!Single.start(data, args) { App.link(it) }) exitProcess(0)
    Thread.setDefaultUncaughtExceptionHandler { t, e -> Log.w("LumiMusic", "galat di ${t.name}: ${e.stackTraceToString().take(1500)}") }
    lumi.desk.Calm.ahead()
    App.start(data, System.getProperty("compose.application.resources.dir")?.let(::File))
    lumi.desk.Calm.mark("data siap")
    if (args.isNotEmpty()) App.link(args.toList())
    application { CompositionLocalProvider(androidx.compose.ui.window.LocalWindowExceptionHandlerFactory provides androidx.compose.ui.window.WindowExceptionHandlerFactory { androidx.compose.ui.window.WindowExceptionHandler { lumi.desk.oops("LumiMusic", it, App::leave) } }) { Application() } }
}

@Composable
fun ApplicationScope.Application() {
    val place = remember { lumi.desk.Place(App.ctx.getSharedPreferences("jendela", 0), 1280, 820) }
    val state = place.state
    val icon = androidx.compose.ui.res.painterResource("lumimusic.png")
    var intro by remember { mutableStateOf(App.wanted == null) }
    // the page is built when the opening has come to rest, so it glides evenly
    var built by remember { mutableStateOf(!intro) }
    LaunchedEffect(Unit) { snapshotFlow { state.isMinimized || App.hidden }.collect { lumi.desk.Calm.away = it; if (it) Now.official?.halt() else Now.official?.wake() } }
    val exit = { place.keep(); App.leave() }
    LaunchedEffect(Unit) { Installer.leave = exit }
    // music that plays may go on without the window, and says so beside the clock; halted, it's over
    val stays = { Now.busy && Now.official == null && Store.settings.afterClose || DownloadService.line != null }
    val close = { if (stays()) { if (!Now.busy) Now.close(); Stage.floating = false; App.hidden = true } else { Now.close(); exit() } }
    LaunchedEffect(App.hidden, Now.busy, DownloadService.line == null) { if (App.hidden && !Now.busy && DownloadService.line == null) { delay(10 * 60_000L); if (App.hidden && !Now.busy) exit() } }
    val tray = androidx.compose.ui.window.rememberTrayState()
    LaunchedEffect(App.hidden) { if (App.hidden) tray.sendNotification(androidx.compose.ui.window.Notification("LumiMusic tetap berjalan", if (Now.busy) "Musik berlanjut. Buka atau hentikan lewat ikon di sebelah jam." else "Unduhan diselesaikan dulu, lalu LumiMusic menutup diri.")) }
    if (App.hidden) Tray(icon, tray, Now.song?.let { "${it.title} – ${it.by}".take(60) } ?: DownloadService.line ?: "LumiMusic", onAction = { App.hidden = false; App.front++ }, menu = {
        Now.song?.let { Item("${it.title} – ${it.by}".take(60), enabled = false) {}; Item(if (Now.going) "Jeda" else "Putar") { Now.toggle() }; Item("Berikutnya", enabled = Now.upNext != null) { Now.forward() }; Item("Sebelumnya") { Now.back() }; Separator() }
        DownloadService.line?.let { Item(it, enabled = false) {} }
        Item("Buka LumiMusic") { App.hidden = false; App.front++ }; Item("Keluar") { Now.close(); exit() }
    })

    Window(close, state, !App.hidden, "LumiMusic", icon, onPreviewKeyEvent = { it.key != Key.Escape && keys(it) }, onKeyEvent = { it.key == Key.Escape && keys(it) }) {
        val bar = remember { TitleBar(window) }
        LaunchedEffect(App.front) { if (App.front > 0) { state.isMinimized = false; window.rise() } }
        LaunchedEffect(Unit) { window.rise() }
        LaunchedEffect(Unit) { window.minimumSize = java.awt.Dimension(760, 560) }
        LaunchedEffect(Unit) { lumi.desk.Pane.window = window }
        LaunchedEffect(Now.song == null) { if (Now.song == null) Stage.floating = false }
        // you went to another program, or made the window small: the words go on in a small window over the others
        lumi.desk.Elsewhere.Follow(window)
        LaunchedEffect(Unit) {
            var mine = false; var out = false
            snapshotFlow { state.isMinimized to (!App.hidden && (state.isMinimized || lumi.desk.Elsewhere.out)) }.collect { (min, left) ->
                if (min) place.keep()
                if (left && !out) { Now.keep(); if (Now.busy && Store.settings.floating && !Stage.floating) { Stage.floating = true; mine = true } }
                if (!left && out && mine) { mine = false; Stage.floating = false }
                out = left
            }
        }
        LumiTheme {
            val dark = isDark()
            LaunchedEffect(dark) { bar.show(56f, dark, true) }
            Box(Modifier.fillMaxSize().followed().onPointerEvent(PointerEventType.Press) { if (it.button == PointerButton.Back) back() }) {
                if (built) Shell(bar, intro)
                if (intro) Intro({ lumi.desk.Calm.opened(window, "pembuka selesai meluncur"); built = true }) { intro = false; lumi.desk.Calm.opened(window, "beranda tampil") }
            }
        }
    }
    if (Stage.floating && Now.song != null) Small(icon) { gone -> Stage.floating = false; if (gone) { if (Store.settings.closeWithPip && (state.isMinimized || lumi.desk.Elsewhere.out || App.hidden)) { Now.close(); exit() } } else { state.isMinimized = false; App.hidden = false; App.front++ } }
}

fun back() { if (Back.over > 0) { Back.go(); return }; if (!Back.go()) { if (App.places.isNotEmpty()) App.places.removeAt(App.places.lastIndex) else if (App.tab != 0) App.open(0) } }

/** None of them while something is typed. */
fun keys(e: KeyEvent): Boolean {
    lumi.desk.Calm.touched = System.nanoTime()
    if (e.type != KeyEventType.KeyDown) return false
    val typing = KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner?.inputMethodRequests != null
    if (e.key == Key.Escape || e.isAltPressed && e.key == Key.DirectionLeft) { if (typing) return false; back(); return true }
    if (e.key == Key.F5) { Fresh.go?.invoke(); return true }
    if (e.isCtrlPressed && e.key == Key.F) { App.find.requestFocus(); return true }
    if (typing || e.isAltPressed) return false
    if (e.isCtrlPressed) { when (e.key) { Key.V -> pastedText()?.trim()?.takeIf { "youtu" in it }?.let { App.wanted = it }; Key.DirectionRight -> Now.forward(); Key.DirectionLeft -> Now.back(); else -> return false }; return true }
    if (e.key == Key.Slash) { App.find.requestFocus(); return true }
    val s = Now.song ?: return false
    when (e.key) {
        Key.Spacebar, Key.K -> Now.toggle()
        Key.DirectionRight -> Now.seek((Now.at + 5).coerceAtMost(Now.length)); Key.DirectionLeft -> Now.seek((Now.at - 5).coerceAtLeast(0.0))
        Key.DirectionUp, Key.DirectionDown -> Loud.set(Loud.level + if (e.key == Key.DirectionUp) 0.05f else -0.05f)
        Key.M -> Loud.mute(); Key.S -> Now.shuffle(); Key.R -> Now.turnRepeat(); Key.L -> Store.toggleLike(s); Key.N -> Now.expanded = !Now.expanded; Key.Y -> turn(1); Key.P -> Stage.floating = !Stage.floating
        else -> return false
    }
    return true
}

private class Door(val name: String, val icon: ImageVector, val on: () -> Boolean, val go: () -> Unit)

@Composable
private fun FrameWindowScope.Shell(bar: TitleBar, opening: Boolean) {
    val places = App.places
    var menu by remember { mutableStateOf<Pair<Song, String?>?>(null) }
    var card by remember { mutableStateOf<Card?>(null) }
    var saving by remember { mutableStateOf<List<Song>?>(null) }
    val keep = rememberSaveableStateHolder()
    val kept = remember { HashSet<String>() }
    LaunchedEffect(places.toList()) { val now = places.map { it.toString() }.toSet(); (kept - now).forEach(keep::removeState); kept.clear(); kept += now; Fresh.go = null }
    val nav = remember { Nav(App::go, { if (places.isNotEmpty()) places.removeAt(places.lastIndex) }, { s, l -> menu = s to l }, { card = it }, { saving = it }, { songs -> val n = Downloads.add(songs); Now.say(if (n == 0) "Sudah diunduh" else if (n == 1) "Mengunduh" else "Mengunduh $n lagu") }) }
    LaunchedEffect(App.wanted) { App.wanted?.let { App.wanted = null; if (!openLink(it, nav)) Now.say("Tautan ini tidak bisa dibuka di LumiMusic") } }
    val focus = LocalFocusManager.current
    var line by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Store.online) { if (!Store.online) { delay(1200); line = false } else if (line == false) { line = true; delay(2500); line = null } }
    val large = Now.expanded && Now.song != null
    val quick = Store.fast
    // once the large player stands over it, the page below needn't be drawn
    var covered by remember { mutableStateOf(false) }
    LaunchedEffect(large) { if (large) { delay(380); covered = true } else covered = false }
    Column(Modifier.fillMaxSize().backdrop(App.tab == 0 && places.isEmpty() && !large).onBare { focus.clearFocus() }) {
        Box(Modifier.weight(1f)) {
            Row(Modifier.fillMaxSize().padding(top = 56.dp).unseen { covered }) {
                Rail()
                val d = LocalDensity.current
                var wide by remember { mutableIntStateOf(1000) }
                Box(Modifier.weight(1f).fillMaxHeight().onSizeChanged { wide = (it.width / d.density).toInt(); Grid.tiles = (wide / 200).coerceIn(2, 8) }, Alignment.TopCenter) {
                    CompositionLocalProvider(lumi.desk.LocalConfiguration provides lumi.desk.Screen(wide)) {
                        val place = places.lastOrNull()
                        keep.SaveableStateProvider(place?.toString() ?: "tab${App.tab}-${App.turn}") {
                            when (place) {
                                null -> when (App.tab) { 0 -> Home(nav); 1 -> Explore(nav); else -> LibraryPage(nav) }
                                is Place.Of -> Wide { TracksPage(place, nav) }
                                is Place.Who -> ArtistPage(place, nav)
                                is Place.Pages -> AnyPage(place, nav)
                                is Place.Find -> FoundPage(place.words, nav)
                                is Place.Own -> Wide { OwnPage(place.list, nav) }
                                Place.Setup -> SetupPage(nav)
                                Place.Tone -> Wide { TonePage(nav) }
                                Place.Party -> Wide { PartyPage(nav) }
                            }
                        }
                    }
                }
            }
            androidx.compose.animation.AnimatedVisibility(large, Modifier.fillMaxSize().padding(top = 56.dp), slideInVertically(tween(if (quick) 0 else 320, easing = FastOutSlowInEasing)) { it }, slideOutVertically(tween(if (quick) 0 else 280, easing = FastOutSlowInEasing)) { it }) {
                Box(Modifier.fillMaxSize().backdropHere().onBare()) { NowPage(nav) }
            }
            Top(bar, nav)
            // YouTube's own player while you look around: it has to be seen
            Now.official?.takeIf { Now.problem == null && !Now.expanded }?.let { o -> com.vickvam.lumimusic.ui.OfficialView(o, Modifier.align(Alignment.BottomEnd).padding(14.dp).size(356.dp, 200.dp)) }
            val said = Now.notice ?: Toast.text
            var last by remember { mutableStateOf("") }
            LaunchedEffect(said) { if (said != null) { last = said; delay(2200); if (Now.notice == said) Now.notice = null; if (Toast.text == said) Toast.text = null } }
            androidx.compose.animation.AnimatedVisibility(said != null, Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp), fadeIn(), fadeOut()) { Text(said ?: last, Modifier.clip(CircleShape).background(Color(0xF20E3C8C)).padding(horizontal = 18.dp, vertical = 10.dp), Color.White, style = Type.action) }
        }
        PlayerBar(nav)
        line?.let { on -> Row(Modifier.fillMaxWidth().height(24.dp).background(if (on) Color(0xFF1F7BFF) else Color(0xFF26364F)), Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { Sym(if (on) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff, null, 14.dp, Color.White); Text(if (on) "Kembali online" else "Anda sedang offline", color = Color.White, style = Type.tiny) } }
        menu?.let { (s, l) -> SongMenu(s, l, nav, onClose = { menu = null }) }
        card?.let { c -> CardMenu(c, nav) { card = null } }
        saving?.let { s -> SaveSheet(s) { saving = null } }
        if (!opening) UpdateDialog()
    }
}

/** Text and rows never run over the whole width. */
@Composable
private fun Wide(content: @Composable () -> Unit) = Box(Modifier.widthIn(max = 960.dp).fillMaxSize()) { content() }

/** The way to everything, at the left: icons in a narrow window, with names in a wide one. */
@Composable
private fun Rail() {
    val names = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width / LocalDensity.current.density > 1040
    val at = App.places.lastOrNull()
    fun own(n: String, i: ImageVector, id: String) = Door(n, i, { at == Place.Own(id) }) { App.places.clear(); App.go(Place.Own(id)) }
    val doors = listOf("Beranda" to Icons.Rounded.Home, "Jelajah" to Icons.Rounded.Explore, "Koleksi" to Icons.Rounded.LibraryMusic).mapIndexed { i, (n, icon) -> Door(n, icon, { at == null && App.tab == i }) { App.open(i) } }
    val lists = listOf(own("Disukai", Icons.Rounded.Favorite, "liked"), own("Unduhan", Icons.Rounded.Download, "downloads"), own("Histori", Icons.Rounded.History, "history"), own("File", Icons.Rounded.Computer, "files"))
    Column(Modifier.width(if (names) 216.dp else 84.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp), Arrangement.spacedBy(3.dp)) {
        doors.forEach { One(it, names) }
        Box(Modifier.padding(vertical = 8.dp, horizontal = 12.dp).fillMaxWidth().height(1.dp).background(water.line))
        lists.forEach { One(it, names) }
        val all = Store.lib.playlists
        if (names && all.isNotEmpty()) {
            Box(Modifier.padding(vertical = 8.dp, horizontal = 12.dp).fillMaxWidth().height(1.dp).background(water.line))
            all.take(20).forEach { p -> val on = at == Place.Own(p.id); Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).then(if (on) Modifier.background(water.glass) else Modifier).clickable { App.places.clear(); App.go(Place.Own(p.id)) }.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { ListCover(p.id, p.songs, Modifier.size(32.dp)); Text(p.name, Modifier.padding(start = 12.dp), water.text, style = Type.action, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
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
@Composable
private fun FrameWindowScope.Top(bar: TitleBar, nav: Nav) = Row(Modifier.fillMaxWidth().height(56.dp).grip(bar).padding(start = 14.dp, end = if (bar.own) 0.dp else 6.dp), verticalAlignment = Alignment.CenterVertically) {
    Row(Modifier.width(216.dp), verticalAlignment = Alignment.CenterVertically) {
        val may = Now.expanded || App.places.isNotEmpty() || App.tab != 0
        Box(Modifier.client(bar)) { Tap(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali (Esc)", if (may) water.text else water.line, 22.dp) { back() } }
        Row(Modifier.client(bar).clip(RoundedCornerShape(14.dp)).clickable { App.open(0) }.padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) { Logo(28.dp); Text("LumiMusic", Modifier.padding(start = 7.dp), water.text, style = Type.title, maxLines = 1, softWrap = false) }
    }
    Box(Modifier.weight(1f), Alignment.Center) { Box(Modifier.widthIn(max = 560.dp).client(bar)) { SearchBox(nav) } }
    Row(Modifier.client(bar), verticalAlignment = Alignment.CenterVertically) {
        Tap(Icons.Rounded.Groups, "Dengar bersama", if (Party.code != null) water.accent else water.text, 25.dp) { nav.go(Place.Party) }
        val me = Store.lib.me
        if (Sync.signedIn && me != null) Box(Modifier.padding(horizontal = 8.dp).clip(CircleShape).clickable { nav.go(Place.Setup) }) { Cover(me.picture, Modifier.size(32.dp), CircleShape) } else Tap(Icons.Rounded.Settings, "Pengaturan") { nav.go(Place.Setup) }
    }
    if (bar.own) lumi.desk.WindowButtons(bar, window, water.text, Modifier.padding(start = 10.dp))
}

@Composable
private fun SearchBox(nav: Nav) {
    var typed by remember { mutableStateOf(TextFieldValue("")) }
    var open by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<Ideas?>(null) }
    var at by remember { mutableIntStateOf(-1) }
    val focus = LocalFocusManager.current
    val now = (App.places.lastOrNull() as? Place.Find)?.words
    LaunchedEffect(now) { typed = TextFieldValue(now.orEmpty(), TextRange(now.orEmpty().length)) }
    LaunchedEffect(typed.text, open) { at = -1; if (open && typed.text.isNotBlank() && typed.text != now) { delay(160); found = withContext(Dispatchers.IO) { runCatching { Music.ideas(typed.text) }.getOrNull() } } else found = null }
    fun ask(q: String) {
        val t = q.trim(); if (t.isEmpty()) return
        focus.clearFocus(true); open = false
        if ("youtu" in t && openLink(t, nav)) { typed = TextFieldValue(""); return }
        Store.searched(t)
        if (App.places.lastOrNull() is Place.Find) App.places.removeAt(App.places.lastIndex)
        nav.go(Place.Find(t))
    }
    val shown = if (typed.text.isBlank()) Store.lib.searches.take(10) else if (typed.text == now) emptyList() else found?.words.orEmpty().take(8)
    Box {
        Row(Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(20.dp)).background(water.glass).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Sym(Icons.Rounded.Search, null, 19.dp, water.soft)
            Box(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                if (typed.text.isEmpty()) Text("Cari lagu, artis, atau tempel tautan", color = water.soft, style = Type.body, maxLines = 1)
                BasicTextField(typed, { typed = it }, Modifier.fillMaxWidth().focusRequester(App.find).onFocusChanged { if (it.isFocused && !open) typed = typed.copy(selection = TextRange(0, typed.text.length)); open = it.isFocused }.onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (e.key) { Key.DirectionDown -> { at = (at + 1).coerceAtMost(shown.lastIndex); true }; Key.DirectionUp -> { at = (at - 1).coerceAtLeast(-1); true }; Key.Escape -> { focus.clearFocus(); true }; Key.Enter, Key.NumPadEnter -> { ask(shown.getOrNull(at) ?: typed.text); true }; else -> false }
                }, textStyle = Type.body.copy(color = water.text), cursorBrush = SolidColor(water.accent), singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions { ask(typed.text) })
            }
            if (typed.text.isNotEmpty()) Tap(Icons.Rounded.Close, "Hapus", water.soft, 18.dp) { typed = TextFieldValue(""); App.find.requestFocus() }
        }
        if (open && (shown.isNotEmpty() || found != null && typed.text != now)) androidx.compose.ui.window.Popup(Alignment.TopStart, androidx.compose.ui.unit.IntOffset(0, with(LocalDensity.current) { 46.dp.roundToPx() }), properties = androidx.compose.ui.window.PopupProperties(focusable = false)) {
            Column(Modifier.padding(6.dp).shadow(14.dp, RoundedCornerShape(18.dp)).width(540.dp).clip(RoundedCornerShape(18.dp)).background(water.panel).padding(vertical = 8.dp)) {
                shown.forEachIndexed { i, s -> Row(Modifier.fillMaxWidth().then(if (i == at) Modifier.background(water.glass) else Modifier).clickable { ask(s) }.padding(horizontal = 18.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Sym(if (typed.text.isBlank() || typed.text == now) Icons.Rounded.History else Icons.Rounded.Search, null, 18.dp, water.soft); Text(s, Modifier.weight(1f).padding(start = 14.dp), water.text, style = Type.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } }
                found?.let { f -> f.cards.take(2).forEach { CardRow(it, Nav({ p -> focus.clearFocus(); nav.go(p) }, nav.back, nav.menu, nav.card, nav.save, nav.download)) }; f.songs.take(4).forEach { x -> SongRow(x, nav) { focus.clearFocus(); Now.one(x) } } }
            }
        }
    }
}

/** The words in a small window over all others. It never takes the keyboard from the program you're in. */
@Composable
private fun Small(icon: androidx.compose.ui.graphics.painter.Painter, done: (Boolean) -> Unit) {
    val s = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
    val state = rememberWindowState(size = DpSize(400.dp, 250.dp), position = WindowPosition((s.x + s.width - 424).dp, (s.y + s.height - 274).dp))
    Window({ done(true) }, state, title = "Lirik LumiMusic", icon = icon, undecorated = true, resizable = true, focusable = false, alwaysOnTop = true) {
        LumiTheme {
            var over by remember { mutableStateOf(false) }
            Box(Modifier.fillMaxSize().onPointerEvent(PointerEventType.Enter) { over = true }.onPointerEvent(PointerEventType.Exit) { over = false }) {
                FloatingWords()
                WindowDraggableArea(Modifier.fillMaxSize()) { Box(Modifier.fillMaxSize()) }
                if (over) {
                    Box(Modifier.align(Alignment.TopStart)) { Tap(Icons.Rounded.OpenInFull, "Buka LumiMusic", size = 18.dp) { done(false) } }
                    Box(Modifier.align(Alignment.TopEnd)) { Tap(Icons.Rounded.Close, "Tutup jendela kecil", size = 20.dp) { done(true) } }
                    Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).clip(CircleShape).background(water.panel)) { Tap(Icons.Rounded.SkipPrevious, "Sebelumnya") { Now.back() }; Tap(if (Now.going) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Putar atau jeda") { Now.toggle() }; Tap(Icons.Rounded.SkipNext, "Berikutnya") { Now.forward() } }
                }
            }
        }
    }
}
