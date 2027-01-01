package lumi.desk

import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

// The small part of Android's own classes that the shared sources use, as Windows has it.

val isWindows = System.getProperty("os.name").startsWith("Windows")

/** Over a file that's already there too, and never half. */
fun File.moveOver(to: File): Boolean {
    // a virus scanner may hold the old one for a moment
    repeat(6) { n -> runCatching { Files.move(toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING) }.onSuccess { return true }; Thread.sleep(30L * (n + 1)) }
    return false
}

class Context(val packageName: String, val filesDir: File, val cacheDir: File) {
    init { filesDir.mkdirs(); cacheDir.mkdirs() }
    val applicationContext get() = this
    fun getExternalFilesDir(kind: String?): File? = filesDir
    @Suppress("UNCHECKED_CAST") fun <T> getSystemService(c: Class<T>): T = when (c) { ActivityManager::class.java -> ActivityManager; ConnectivityManager::class.java -> ConnectivityManager; else -> error("$c") } as T
    private val prefs = HashMap<String, Prefs>()
    fun getSharedPreferences(name: String, mode: Int): Prefs = synchronized(prefs) { prefs.getOrPut(name) { Prefs(File(filesDir, "$name.properties")) } }
    /** What an app does itself for a screen of its own, like the sign-in */
    val screens = HashMap<Class<*>, () -> Unit>()
    fun startActivity(i: Intent) {
        val i1 = i.inner ?: i
        i1.screen?.let { screens[it]?.invoke(); return }
        when (i1.action) {
            Intent.ACTION_SEND -> { copyText(i1.extras[Intent.EXTRA_TEXT].orEmpty()); Toast.say("Tautan disalin") }
            Intent.ACTION_VIEW -> openWeb(i1.data?.toString() ?: return)
        }
    }
}

fun copyText(t: String) { runCatching { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(t), null) } }
fun pastedText(): String? = runCatching { Toolkit.getDefaultToolkit().systemClipboard.getData(java.awt.datatransfer.DataFlavor.stringFlavor) as? String }.getOrNull()
fun openWeb(url: String) { if (url.startsWith("https://") || url.startsWith("http://")) thread { runCatching { Desktop.getDesktop().browse(URI(url)) } } }
fun showFile(f: File) { thread { runCatching { if (isWindows) ProcessBuilder("explorer.exe", if (f.isDirectory) f.path else "/select,${f.path}").start() else Desktop.getDesktop().open(f.parentFile) } } }

class Intent(val action: String? = null, val data: Uri? = null) {
    var screen: Class<*>? = null; var inner: Intent? = null
    val extras = HashMap<String, String>()
    constructor(ctx: Context, screen: Class<*>) : this() { this.screen = screen }
    fun setType(t: String) = this
    fun putExtra(k: String, v: String) = apply { extras[k] = v }
    fun addFlags(f: Int) = this
    companion object {
        const val ACTION_SEND = "send"; const val ACTION_VIEW = "view"; const val EXTRA_TEXT = "text"; const val FLAG_ACTIVITY_NEW_TASK = 0
        fun createChooser(i: Intent, title: String) = Intent().apply { inner = i }
    }
}

class Prefs(private val f: File) {
    private val p = Properties().apply { runCatching { f.inputStream().use(::load) } }
    @Synchronized fun getString(k: String, none: String?): String? = p.getProperty(k) ?: none
    @Synchronized fun getLong(k: String, none: Long) = p.getProperty(k)?.toLongOrNull() ?: none
    fun edit() = Edit()
    inner class Edit {
        private val new = LinkedHashMap<String, String?>(); private var wipe = false
        fun putString(k: String, v: String?) = apply { new[k] = v }
        fun putLong(k: String, v: Long) = apply { new[k] = "$v" }
        fun clear() = apply { wipe = true }
        fun apply() { synchronized(this@Prefs) { if (wipe) p.clear(); new.forEach { (k, v) -> if (v == null) p.remove(k) else p.setProperty(k, v) }; runCatching { val n = File(f.path + ".new"); n.outputStream().use { p.store(it, null) }; n.moveOver(f) } } }
    }
}

object Log {
    @Volatile var file: File? = null
    fun i(tag: String, text: String) = w(tag, text)
    fun w(tag: String, text: String, e: Throwable? = null): Int {
        val line = "${java.time.LocalTime.now().withNano(0)} $tag $text" + if (e != null) "  $e" else ""
        System.err.println(line)
        file?.let { f -> runCatching { synchronized(this) { if (f.length() > 600_000) f.delete(); f.appendText(line + "\n") } } }
        return 0
    }
}

class Uri private constructor(private val all: String) {
    val scheme: String? = all.substringBefore(':', "").ifEmpty { null }
    private val rest = all.substringAfter(':')
    private val after = if (rest.startsWith("//")) rest.drop(2) else rest
    val host: String? = if (rest.startsWith("//")) after.substringBefore('/').substringBefore('?').substringBefore('#').substringAfter('@').substringBefore(':') else null
    private val raw = (if (host != null) after.substringBefore('?').substringBefore('#').let { val i = it.indexOf('/'); if (i < 0) "" else it.substring(i) } else after.substringBefore('?'))
    val path: String? get() = decode(raw)
    val pathSegments: List<String> get() = raw.split('/').filter { it.isNotEmpty() }.map(::decode)
    val lastPathSegment: String? get() = pathSegments.lastOrNull()
    fun getQueryParameter(k: String): String? = all.substringBefore('#').substringAfter('?', "").split('&').firstOrNull { it.substringBefore('=') == k }?.let { URLDecoder.decode(it.substringAfter('=', ""), "UTF-8") }
    override fun toString() = all
    override fun equals(other: Any?) = other is Uri && other.all == all
    override fun hashCode() = all.hashCode()
    companion object {
        private fun decode(s: String) = runCatching { URLDecoder.decode(s.replace("+", "%2B"), "UTF-8") }.getOrDefault(s)
        fun parse(s: String?) = Uri(s.orEmpty())
        fun encode(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
        fun fromFile(f: File) = Uri(f.toURI().toString().replaceFirst(Regex("^file:/+"), "file:///"))
    }
}

object ActivityManager {
    class MemoryInfo { var totalMem = 0L }
    val isLowRamDevice = false
    fun getMemoryInfo(m: MemoryInfo) { m.totalMem = runCatching { (java.lang.management.ManagementFactory.getOperatingSystemMXBean() as com.sun.management.OperatingSystemMXBean).totalMemorySize }.getOrDefault(8_000_000_000L) }
}

object Network
class NetworkCapabilities(private val there: Boolean) {
    fun hasTransport(n: Int) = true
    fun hasCapability(n: Int) = there
    companion object { const val TRANSPORT_WIFI = 1; const val TRANSPORT_ETHERNET = 3; const val NET_CAPABILITY_INTERNET = 12; const val NET_CAPABILITY_VALIDATED = 16 }
}

/** Looks now and then whether YouTube can be reached at all: Windows says "connected" also when nothing gets through. */
object ConnectivityManager {
    open class NetworkCallback { open fun onCapabilitiesChanged(n: Network, c: NetworkCapabilities) {}; open fun onLost(n: Network) {} }
    val activeNetwork get() = Network
    @Volatile private var on = true
    private val all = CopyOnWriteArrayList<NetworkCallback>()
    fun getNetworkCapabilities(n: Network) = NetworkCapabilities(on)
    /** A file with this name in the app's folder plays being offline, for the tests */
    @Volatile var pretend: File? = null

    fun reaches(): Boolean {
        if (pretend?.exists() == true) return false
        if (runCatching { NetworkInterface.getNetworkInterfaces().asSequence().none { it.isUp && !it.isLoopback && it.inetAddresses.hasMoreElements() } }.getOrDefault(false)) return false
        return listOf("www.youtube.com" to 443, "www.google.com" to 443, "1.1.1.1" to 443).any { (h, p) -> runCatching { Socket().use { it.connect(InetSocketAddress(h, p), 3500) } }.isSuccess }
    }
    fun registerDefaultNetworkCallback(c: NetworkCallback) {
        all += c
        if (all.size > 1) return
        thread(isDaemon = true, name = "jaringan") {
            var bad = 0
            while (true) {
                val now = reaches()
                bad = if (now) 0 else bad + 1
                val say = now || bad < 2
                if (say != on) { on = say; all.forEach { if (say) it.onCapabilitiesChanged(Network, NetworkCapabilities(true)) else it.onLost(Network) } }
                Thread.sleep(if (now) 12_000 else 2_500)
            }
        }
    }
}

/** The session of the sign-in, locked with the key of your Windows account (DPAPI): another account or computer can't read it. */
class CookieManager private constructor() {
    fun getCookie(url: String): String? = now
    fun removeAllCookies(x: Any?) { now = null; file?.delete(); Web.forget() }
    fun flush() {}
    companion object {
        private val one = CookieManager()
        @Volatile private var now: String? = null
        private var file: File? = null
        fun getInstance() = one
        fun start(f: File) { file = f; now = runCatching { if (f.exists()) String(Lock.open(f.readBytes())) else null }.getOrNull() }
        fun keep(cookies: String) { now = cookies; file?.let { f -> runCatching { val n = File(f.path + ".new"); n.writeBytes(Lock.close(cookies.toByteArray())); n.moveOver(f) } } }
    }
}

object Lock {
    fun close(b: ByteArray): ByteArray = if (isWindows) com.sun.jna.platform.win32.Crypt32Util.cryptProtectData(b) else b
    fun open(b: ByteArray): ByteArray = if (isWindows) com.sun.jna.platform.win32.Crypt32Util.cryptUnprotectData(b) else b
}

/** Keeps the screen on while a video plays. */
object Awake {
    @Volatile var wanted: () -> Boolean = { false }
    fun start() { if (isWindows) thread(isDaemon = true, name = "layar") { var was = false; while (true) {
        val now = runCatching { wanted() }.getOrDefault(false)
        // said again and again it lasts; said once without, it's over
        if (now || was) runCatching { com.sun.jna.platform.win32.Kernel32.INSTANCE.SetThreadExecutionState(if (now) 0x80000000.toInt() or 1 or 2 else 0x80000000.toInt()) }
        was = now; Thread.sleep(5000)
    } } }
}
