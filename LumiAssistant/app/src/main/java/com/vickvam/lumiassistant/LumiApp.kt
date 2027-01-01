package com.vickvam.lumiassistant

import android.app.*
import android.app.job.*
import android.content.*
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import lumi.assistant.inti.*
import lumi.assistant.ui.App
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object AndroidWire : Wire {
    override fun send(r: Req): Res {
        val c = URL(r.url).openConnection() as HttpURLConnection
        c.instanceFollowRedirects = false; c.connectTimeout = 20_000; c.readTimeout = r.timeoutMs; c.requestMethod = r.method; c.useCaches = false
        // an answer that comes in pieces mustn't wait to be unpacked
        if (r.headers.keys.none { it.equals("accept-encoding", true) }) c.setRequestProperty("Accept-Encoding", "identity")
        r.headers.forEach { (k, v) -> c.setRequestProperty(k, v.filter { it >= ' ' }) }
        r.body?.let { b -> c.doOutput = true; c.setFixedLengthStreamingMode(b.size); c.outputStream.use { it.write(b) } }
        val code = c.responseCode; val i = (if (code >= 400) c.errorStream else runCatching { c.inputStream }.getOrNull()) ?: ByteArray(0).inputStream()
        val s = object : java.io.FilterInputStream(i) { override fun close() { runCatching { super.close() }; if (r.timeoutMs > 200_000) c.disconnect() } }
        return Res(code, c.headerFields.filterKeys { it != null }.entries.associate { it.key.lowercase() to it.value.joinToString(", ") }, s)
    }
}

/** A key that never leaves the phone's own keeper */
private object Safe {
    private val key: SecretKey by lazy {
        val s = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (s.getKey("lumi", null) as? SecretKey) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run { init(KeyGenParameterSpec.Builder("lumi", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build()); generateKey() }
    }
    fun close(b: ByteArray): ByteArray = Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.ENCRYPT_MODE, key); byteArrayOf(iv.size.toByte()) + iv + doFinal(b) }
    fun open(b: ByteArray): ByteArray { val n = b[0].toInt(); return Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, b, 1, n)); doFinal(b, 1 + n, b.size - 1 - n) } }
}

class LumiApp : Application() {
    companion object { lateinit var it: LumiApp; const val WORK = "kerja"; const val NEWS = "kabar"; val smoke get() = BuildConfig.BUILD_TYPE == "smoke" }
    @Volatile var working: String? = null
    private val ground = object : Ground {
        override val home get() = File(filesDir, "lumi"); override val wire = AndroidWire
        override fun lock(b: ByteArray) = Safe.close(b); override fun unlock(b: ByteArray) = Safe.open(b)
        override val shell = null; override val starter = null; override val claude = null
        override val unpack by lazy { opener(File(cacheDir, "arsip")) }; override val place = "HP ini"
        override val looks get() = if (Build.VERSION.SDK_INT >= 30) android.os.Environment.isExternalStorageManager() else checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED
        override fun small(b: ByteArray) = lumi.assistant.ui.small(b)
        override fun notify(id: String, title: String, text: String) = this@LumiApp.tell(id, title, text)
        override fun open(url: String) { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        override fun busy(what: String?) { if (working == what) return; working = what; if (what != null) runCatching { startForegroundService(Intent(this@LumiApp, WorkService::class.java)) } else stopService(Intent(this@LumiApp, WorkService::class.java)) }
        override val machine = BuildConfig.MACHINE to BuildConfig.MACHINE_SUM
    }
    override fun onCreate() {
        super.onCreate(); it = this
        // the tests put the address of a stand-in for GitHub here
        if (smoke) runCatching { System.setProperty("lumi.github", File(filesDir, "github.txt").readText().trim()) }
        getSystemService(NotificationManager::class.java).run { createNotificationChannel(NotificationChannel(WORK, "Sedang bekerja", NotificationManager.IMPORTANCE_LOW)); createNotificationChannel(NotificationChannel(NEWS, "Kabar proyek", NotificationManager.IMPORTANCE_DEFAULT)) }
        App.weak = getSystemService(ActivityManager::class.java).let { a -> a.isLowRamDevice || ActivityManager.MemoryInfo().also(a::getMemoryInfo).totalMem < 3_600_000_000L }
        App.start(Keeper(ground))
        val c = getSystemService(ConnectivityManager::class.java)
        runCatching { c.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() { override fun onCapabilitiesChanged(n: Network, k: NetworkCapabilities) { val on = k.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET); App.k.scope.launch(Dispatchers.Main) { App.online = on } }; override fun onLost(n: Network) { App.k.scope.launch(Dispatchers.Main) { App.online = false } } }) }
        // cloud projects are looked after when the app is closed too; Android allows this every quarter of an hour
        getSystemService(JobScheduler::class.java).run { if (getPendingJob(1) == null) schedule(JobInfo.Builder(1, ComponentName(this@LumiApp, GlanceService::class.java)).setPeriodic(15 * 60_000L).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build()) }
    }
    fun open(id: String?): PendingIntent = PendingIntent.getActivity(this, (id ?: "").hashCode(), Intent(this, MainActivity::class.java).apply { if (id != null) putExtra("proyek", id) }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun tell(id: String, title: String, text: String) {
        // on screen already
        if (MainActivity.seen && (App.places.lastOrNull() as? lumi.assistant.ui.Place.Work)?.id == id) return
        runCatching { getSystemService(NotificationManager::class.java).notify(id.hashCode(), Notification.Builder(this, NEWS).setSmallIcon(R.drawable.ic_stat).setContentTitle(title).setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).setAutoCancel(true).setContentIntent(open(id)).setColor(0xFF1F7BFF.toInt()).build()) }
    }
}

/** While a project is worked on here Android lets the app go on, and shows that it does. */
class WorkService : Service() {
    private var lock: PowerManager.WakeLock? = null; private var job: Job? = null
    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        if (i?.action == "henti") { App.projects.filter { it.busy && it.place != "cloud" }.forEach { App.k.live(it.id)?.tell("henti") }; return START_NOT_STICKY }
        val n = Notification.Builder(this, LumiApp.WORK).setSmallIcon(R.drawable.ic_stat).setContentTitle("LumiAssistant bekerja").setContentText(LumiApp.it.working ?: "Menyelesaikan").setOngoing(true).setContentIntent(LumiApp.it.open(null)).setColor(0xFF1F7BFF.toInt())
            .addAction(Notification.Action.Builder(null, "Hentikan", PendingIntent.getService(this, 1, Intent(this, WorkService::class.java).setAction("henti"), PendingIntent.FLAG_IMMUTABLE)).build()).build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(1, n)
        if (lock == null && App.settings.awake) lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "lumi:kerja").apply { acquire(6 * 3600_000L) }
        if (job == null) job = App.k.scope.launch { delay(4000); while (LumiApp.it.working != null) delay(1500); stopSelf() }
        return START_NOT_STICKY
    }
    override fun onDestroy() { job?.cancel(); lock?.let { if (it.isHeld) it.release() }; super.onDestroy() }
}

class GlanceService : JobService() {
    private var job: Job? = null
    override fun onStartJob(p: JobParameters): Boolean { job = CoroutineScope(Dispatchers.Default).launch { withTimeoutOrNull(60_000) { App.k.glance() }; jobFinished(p, false) }; return true }
    override fun onStopJob(p: JobParameters): Boolean { job?.cancel(); return false }
}
