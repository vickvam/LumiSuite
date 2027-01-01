package lumi.assistant.pc

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lumi.assistant.inti.*
import lumi.assistant.ui.*
import lumi.desk.*
import java.io.File
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/** Programs as Windows finds them: npx and npm are scripts there, which only cmd can start */
private object Programs {
    private val seen = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, File?>>()
    fun find(n: String): File? { val s = seen[n]; if (s != null && System.currentTimeMillis() - s.first < 15_000) return s.second
        val home = System.getProperty("user.home"); val dirs = System.getenv().entries.firstOrNull { it.key.equals("PATH", true) }?.value.orEmpty().split(File.pathSeparator).filter { it.isNotBlank() } + listOfNotNull("$home/.local/bin", System.getenv("APPDATA")?.let { "$it/npm" }, System.getenv("ProgramFiles")?.let { "$it/nodejs" })
        val f = dirs.asSequence().flatMap { d -> (if (isWindows) listOf(".exe", ".cmd", ".bat") else listOf("")).asSequence().map { File(d.trim('"'), n + it) } }.firstOrNull { it.isFile }; seen[n] = System.currentTimeMillis() to f; return f }
    fun start(c: List<String>): ProcessBuilder { val f = if (File(c[0]).isAbsolute) File(c[0]) else find(c[0]); return ProcessBuilder(if (f == null) c else if (f.extension.lowercase() in listOf("cmd", "bat")) listOf("cmd.exe", "/d", "/c", f.path) + c.drop(1) else listOf(f.path) + c.drop(1)) }
}

object Desk : Ground {
    val data = File(System.getProperty("lumi.data") ?: (System.getenv("LOCALAPPDATA")?.let { "$it/LumiAssistant" } ?: (System.getProperty("user.home") + "/.lumiassistant")))
    override val home = File(data, "data"); override val wire = JvmWire
    override fun lock(b: ByteArray) = Lock.close(b); override fun unlock(b: ByteArray) = Lock.open(b)
    override val shell = if (isWindows) Shell("Windows, PowerShell", mapOf("PYTHONIOENCODING" to "utf-8", "PYTHONUTF8" to "1")) { c ->
        // handed over packed, so no quote in it gets lost on the way
        val s = "\$ProgressPreference='SilentlyContinue'; [Console]::OutputEncoding=[Text.UTF8Encoding]::new(\$false); \$OutputEncoding=[Text.UTF8Encoding]::new(\$false)\n$c\nif (\$null -ne \$LASTEXITCODE) { exit \$LASTEXITCODE } elseif (-not \$?) { exit 1 }"
        val how = listOf("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-OutputFormat", "Text")
        // Windows takes no line longer than 32,767 letters; a long script goes by way of a file
        if (s.length < 10_000) how + listOf("-EncodedCommand", b64(s.toByteArray(Charsets.UTF_16LE)))
        else how + listOf("-File", File.createTempFile("lumi", ".ps1").apply { deleteOnExit(); writeBytes(byteArrayOf(-17, -69, -65) + s.toByteArray()) }.path)
    } else Shell("bash") { listOf("bash", "-c", it) }
    override val starter = { c: List<String>, e: Map<String, String> -> Programs.start(c).also { it.environment().putAll(e) } }
    private val code by lazy { ClaudeCode(File(home, "claude")) { Programs.start(it) } }
    override val claude get() = if (Programs.find("claude") != null) code else null
    /** The tar that comes with Windows opens RAR and 7z as well. What it unpacks is gone again right after */
    override val unpack: Unpack = { f, each ->
        val to = java.nio.file.Files.createTempDirectory("lumi-arsip").toFile()
        try {
            val tar = File(System.getenv("SystemRoot") ?: "C:\\Windows", "System32/tar.exe").takeIf { it.isFile }?.path ?: if (isWindows) throw Trouble("Windows ini belum punya pembuka arsip. Perbarui Windows, atau ubah arsipnya ke ZIP") else "bsdtar"
            val p = ProcessBuilder(tar, "-xf", f.path, "-C", to.path).redirectErrorStream(true).start(); p.outputStream.close(); val said = StringBuilder(); val r = thread(isDaemon = true) { runCatching { p.inputStream.bufferedReader().use { b -> while (true) { val c = b.read(); if (c < 0) break; if (said.length < 4000) said.append(c.toChar()) } } } }
            try { if (!p.waitFor(90, java.util.concurrent.TimeUnit.MINUTES)) throw Trouble("Arsip ini terlalu lama dibuka") } finally { p.destroyForcibly() }; r.join(1000)
            if (p.exitValue() != 0) throw Trouble(if (Regex("(?i)encrypt|passphrase|password").containsMatchIn(said)) "Arsip ini dikunci kata sandi" else "Arsip ini rusak atau jenisnya tidak didukung Windows")
            fun walk(d: File, at: String) { for (x in d.listFiles().orEmpty()) { if (java.nio.file.Files.isSymbolicLink(x.toPath())) continue; if (x.isDirectory) walk(x, "$at${x.name}/") else x.inputStream().use { each(at + x.name, it) } } }
            walk(to, "")
        } finally { to.wipe() }
    }
    override val place = "PC ini"
    override fun small(b: ByteArray): ByteArray? = runCatching { val i = org.jetbrains.skia.Image.makeFromEncoded(b); val k = minOf(1f, 2000f / maxOf(i.width, i.height)); val s = org.jetbrains.skia.Surface.makeRasterN32Premul((i.width * k).toInt(), (i.height * k).toInt()); s.canvas.clear(-1); s.canvas.drawImageRect(i, org.jetbrains.skia.Rect.makeWH(i.width * k, i.height * k)); s.makeImageSnapshot().encodeToData(org.jetbrains.skia.EncodedImageFormat.JPEG, 88)!!.bytes }.getOrNull()
    val news = mutableStateListOf<Triple<String, String, String>>()
    @Volatile var toldAt = 0L
    override fun notify(id: String, title: String, text: String) { toldAt = System.currentTimeMillis(); javax.swing.SwingUtilities.invokeLater { news += Triple(id, title, text) } }
    override fun open(url: String) = openWeb(url)
    @Volatile var working: String? = null
    override fun busy(what: String?) { working = what }
    override val machine = Built.MACHINE to Built.SUM
}

object Win {
    var hidden by mutableStateOf(false); var front by mutableIntStateOf(0); var focused by mutableStateOf(true)
    var leave: () -> Unit = { exitProcess(0) }
}

fun main(args: Array<String>) = begin(args)
fun begin(args: Array<String>) {
    val packing = args.firstOrNull() == "--siapkan"; if (packing) System.setProperty("lumi.data", args[1])
    if (!Single.start(Desk.data, args) { Win.hidden = false; Win.front++ }) exitProcess(0)
    Log.file = File(Desk.data, "catatan.txt"); Thread.setDefaultUncaughtExceptionHandler { t, e -> Log.w("LumiAssistant", "galat di ${t.name}: ${e.stackTraceToString().take(1500)}") }
    Calm.ahead(); theContext = Context("lumi.assistant", File(Desk.data, "data"), File(Desk.data, "cache")); runCatching { javax.swing.UIManager.setLookAndFeel(javax.swing.UIManager.getSystemLookAndFeelClassName()) }
    App.start(Keeper(Desk)); still = { App.fast }; Calm.mark("data siap")
    ConnectivityManager.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() { override fun onCapabilitiesChanged(n: Network, c: NetworkCapabilities) { javax.swing.SwingUtilities.invokeLater { App.online = true } }; override fun onLost(n: Network) { javax.swing.SwingUtilities.invokeLater { App.online = false } } })
    // the computer doesn't fall asleep while it works; the screen may
    if (isWindows) thread(isDaemon = true, name = "terjaga") { var was = false; while (true) { val on = Desk.working != null && App.settings.awake; if (on || was) runCatching { com.sun.jna.platform.win32.Kernel32.INSTANCE.SetThreadExecutionState(if (on) 0x80000000.toInt() or 1 else 0x80000000.toInt()) }; was = on; Thread.sleep(20_000) } }
    if (packing) rehearse(listOf({ App.open(1) }, { App.open(2) }, { App.open(3) }, { App.go(lumi.assistant.ui.Place.Keys("github")) }, { App.open(1); App.go(lumi.assistant.ui.Place.New()) }, { App.fresh() }), { vanish(); exitProcess(0) }) else Updater.opened()
    application { CompositionLocalProvider(LocalWindowExceptionHandlerFactory provides WindowExceptionHandlerFactory { WindowExceptionHandler { oops("LumiAssistant", it) { vanish(); exitProcess(1) } } }) { Whole() } }
}

@Composable
private fun ApplicationScope.Whole() {
    val place = remember { lumi.desk.Place(theContext.getSharedPreferences("jendela", 0), 1280, 820) }; val state = place.state; val icon = androidx.compose.ui.res.painterResource("lumiassistant.png")
    var intro by remember { mutableStateOf(true) }; var built by remember { mutableStateOf(false) }; val tray = rememberTrayState()
    LaunchedEffect(Unit) { snapshotFlow { state.isMinimized || Win.hidden }.collect { Calm.away = it } }
    val exit = { place.keep(); vanish(); runCatching { Desk.shell.endAll() }; exitProcess(0) }
    LaunchedEffect(Unit) { Win.leave = exit; Installer.leave = exit }
    // work of your own goes on without the window, and says so beside the clock
    val close = { if (Desk.working != null) { Win.hidden = true; App.empty(); tray.sendNotification(Notification("LumiAssistant tetap bekerja", "${Desk.working}. Buka atau hentikan lewat ikon di sebelah jam.")) } else exit() }
    LaunchedEffect(Win.hidden) { while (Win.hidden) { delay(5000); if (Desk.working == null && Desk.news.isEmpty()) { delay(60_000); if (Win.hidden && Desk.working == null) exit() } } }
    LaunchedEffect(Unit) { snapshotFlow { Desk.news.toList() }.collect { l -> l.forEach { (id, t, s) -> Desk.news.removeAll { it.first == id && it.third == s }; if (!Win.focused || Win.hidden || (App.places.lastOrNull() as? lumi.assistant.ui.Place.Work)?.id != id) tray.sendNotification(Notification(t, s)) } } }
    Tray(icon, tray, Desk.working?.let { "LumiAssistant: $it".take(60) } ?: "LumiAssistant", onAction = { Win.hidden = false; Win.front++ }, menu = {
        val l = App.projects.filter { it.busy && it.place != "cloud" }; l.forEach { p -> Item("Hentikan ${p.title.take(40)}") { App.k.live(p.id)?.tell("henti") } }; if (l.isNotEmpty()) Separator()
        Item("Buka LumiAssistant") { Win.hidden = false; Win.front++ }; Item("Keluar") { exit() } })
    Window(close, state, !Win.hidden, "LumiAssistant", icon, onKeyEvent = { e -> if (e.type != KeyEventType.KeyDown) false else when { e.key == Key.Escape || e.key == Key.DirectionLeft && e.isAltPressed -> { Back.go(); true }; e.key == Key.N && e.isCtrlPressed -> { if (App.tab == 0) App.open(0) else App.go(lumi.assistant.ui.Place.New()); true }; e.isCtrlPressed && e.key in listOf(Key.One, Key.Two, Key.Three, Key.Four) -> { App.open(listOf(Key.One, Key.Two, Key.Three, Key.Four).indexOf(e.key)); true }; else -> false } }) {
        val bar = remember { TitleBar(window) }
        LaunchedEffect(Win.front) { state.isMinimized = false; window.rise() }; LaunchedEffect(Unit) { window.minimumSize = java.awt.Dimension(760, 560); Calmly.watch(window) { "halaman ${App.places.lastOrNull()?.javaClass?.simpleName ?: App.tab}, diperkecil ${state.isMinimized}, kabar terakhir ${(System.currentTimeMillis() - Desk.toldAt) / 1000} dtk lalu, ${App.projects.count { it.busy }} proyek bekerja" } }
        DisposableEffect(window) { val l = object : java.awt.event.WindowAdapter() { override fun windowActivated(e: java.awt.event.WindowEvent) { Win.focused = true }; override fun windowDeactivated(e: java.awt.event.WindowEvent) { Win.focused = false } }; window.addWindowListener(l); onDispose { window.removeWindowListener(l) } }
        LumiTheme { val dark = isDark(); LaunchedEffect(dark) { bar.show(44f, dark, true) }
            Box(Modifier.fillMaxSize().backdrop(App.places.isEmpty() && App.tab == 0).followed().onPointerEvent(PointerEventType.Press) { if (it.button == PointerButton.Back) Back.go() }) {
                if (built) Column(Modifier.fillMaxSize()) { Row(Modifier.fillMaxWidth().height(44.dp).grip(bar), verticalAlignment = Alignment.CenterVertically) { Spacer(Modifier.width(18.dp)); Logo(22.dp); Text("LumiAssistant", Modifier.padding(start = 10.dp).weight(1f), water.text, style = Type.action, maxLines = 1); WindowButtons(bar, window, water.text) }; Box(Modifier.weight(1f)) { Shell(false) } }
                if (built && !intro) UpdateDialog()
                if (intro) Intro({ Calm.opened(window, "pembuka selesai"); built = true }) { intro = false }
            } }
    }
}
