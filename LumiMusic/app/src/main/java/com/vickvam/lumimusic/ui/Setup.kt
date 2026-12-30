package com.vickvam.lumimusic.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.vickvam.lumimusic.Copies
import android.content.Intent
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vickvam.lumimusic.*

private val REGIONS = listOf("ID" to "Indonesia", "MY" to "Malaysia", "SG" to "Singapura", "TH" to "Thailand", "PH" to "Filipina", "JP" to "Jepang", "KR" to "Korea Selatan", "IN" to "India", "AU" to "Australia", "GB" to "Inggris", "US" to "Amerika Serikat")

@Composable
private fun Group(title: String, content: @Composable () -> Unit) = Column(Modifier.padding(top = 20.dp)) { Text(title, Modifier.padding(start = 6.dp, bottom = 8.dp), water.accent, style = Type.action); Panel(Modifier.fillMaxWidth()) { Column { content() } } }
@Composable
private fun Toggle(name: String, sub: String?, on: Boolean, set: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().clickable { set(!on) }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f).padding(end = 10.dp)) { Text(name, color = water.text, style = Type.body); if (sub != null) Text(sub, color = water.soft, style = Type.small) }; Switch(on, set) }
@Composable
private fun Ask(name: String, now: String, onClick: () -> Unit) = Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 11.dp)) { Text(name, color = water.text, style = Type.body); Text(now, color = water.accent, style = Type.small) }

@Composable
fun SetupPage(nav: Nav) {
    val s = Store.settings
    val ctx = LocalContext.current
    val uri = LocalUriHandler.current
    var choosing by remember { mutableStateOf<String?>(null) }
    var leaving by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Header("Pengaturan", nav.back)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp).padding(bottom = BELOW)) {
            Panel(Modifier.fillMaxWidth()) { Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                val me = Store.lib.me
                Cover(me?.picture, Modifier.size(52.dp), androidx.compose.foundation.shape.CircleShape)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(if (Sync.signedIn) me?.name?.ifEmpty { null } ?: "Akun YouTube Music" else "Belum masuk", color = water.text, style = Type.head)
                    Text(Sync.step ?: Sync.problem ?: if (Sync.signedIn) "Disinkronkan otomatis setiap aplikasi dibuka" else "Masuk untuk membawa koleksi Anda. Akun hanya dibaca.", color = water.soft, style = Type.small)
                }
                if (Sync.signedIn) { Tap(Icons.Rounded.Sync, "Sinkronkan sekarang", water.accent) { Sync.run() }; Tap(Icons.AutoMirrored.Rounded.Logout, "Keluar") { leaving = true } } else Pill("Masuk", strong = true) { ctx.startActivity(Intent(ctx, LoginActivity::class.java)) }
            } }
            Group("Tampilan") {
                Column(Modifier.padding(14.dp)) {
                    Segments(listOf("Performa", "Seimbang"), if (Store.fast) 0 else 1) { i -> Store.set { it.copy(mode = if (i == 0) Mode.Performance else Mode.Balance) } }
                    Text("Performa: gambar ringan dan tanpa animasi air. Seimbang: ombak bergerak mengikuti lagu.", Modifier.padding(top = 8.dp), water.soft, style = Type.small)
                }
                Ask("Tema", when (s.look) { Look.Dark -> "Laut dalam (gelap)"; Look.Light -> "Permukaan (terang)"; else -> "Ikuti HP" }) { choosing = "look" }
            }
            Group("Suara") {
                Ask("Kualitas di Wi-Fi", s.wifi.label) { choosing = "wifi" }
                Ask("Kualitas di data seluler", s.mobile.label) { choosing = "mobile" }
                Ask("Equalizer", if (s.equalizer) s.preset else "Mati") { nav.go(Place.Tone) }
                Toggle("Samakan volume", "Lagu keras dan pelan terdengar kurang lebih sama", s.even) { v -> Store.set { it.copy(even = v) } }
                Ask("Transisi halus", if (s.fade == 0) "Mati" else "${s.fade} detik di awal dan akhir lagu") { choosing = "fade" }
                Toggle("Lewati bagian hening", null, s.skipSilence) { Now.skipSilence(it) }
            }
            Group("Pemutaran") {
                Toggle("Radio setelah satu lagu", "Lagu serupa menyusul setelah lagu yang Anda pilih. Kalau mati, musik berhenti", s.radio) { v -> Store.set { it.copy(radio = v) }; Now.retune() }
                Toggle("Radio setelah playlist", "Lagu serupa menyusul setelah lagu terakhir di playlist atau album. Kalau mati, musik berhenti", s.radioList) { v -> Store.set { it.copy(radioList = v) }; Now.retune() }
                Toggle("Layar tetap menyala", "Selama lagu diputar di layar atau di jendela kecil, HP tidak meredup dan tidak terkunci sendiri", s.awake) { v -> Store.set { it.copy(awake = v) } }
                Toggle("Lirik mengambang (PiP)", "Saat Anda keluar dari aplikasi, animasi lirik berjalan di jendela kecil", s.floating) { v ->
                    Store.set { it.copy(floating = v) }
                    if (v && !mayFloat(ctx)) { Now.say("Izinkan jendela kecil untuk LumiMusic"); runCatching { ctx.startActivity(Intent("android.settings.PICTURE_IN_PICTURE_SETTINGS", android.net.Uri.parse("package:" + ctx.packageName))) } }
                }
                if (s.floating) Toggle("Tutup aplikasi saat PiP ditutup", "Tanda silang di jendela kecil menghentikan musik dan menutup LumiMusic", s.closeWithPip) { v -> Store.set { it.copy(closeWithPip = v) } }
                Toggle("Tetap memutar saat aplikasi ditutup", "Musik berlanjut walau LumiMusic digeser dari aplikasi terbaru", s.afterClose) { v -> Store.set { it.copy(afterClose = v) } }
                Toggle("Simpan histori", "Hanya di HP ini, untuk Sering diputar dan beranda", s.keepHistory) { v -> Store.set { it.copy(keepHistory = v) } }
                LinksRow()
                Ask("Wilayah musik", REGIONS.firstOrNull { it.first == s.region }?.second ?: s.region) { choosing = "region" }
            }
            Group("Unduhan") {
                Ask("Kualitas unduhan", s.download.label) { choosing = "download" }
                Toggle("Hanya lewat Wi-Fi", null, s.downloadWifiOnly) { v -> Store.set { it.copy(downloadWifiOnly = v) }; if (!v) Downloads.again() }
                val leave = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) Downloads.copyAgain() else { Store.set { it.copy(copyToMusic = false) }; Now.say("LumiMusic perlu izin penyimpanan untuk ini") } }
                val done = Downloads.done
                Toggle("Simpan juga ke folder Musik", if (!s.copyToMusic) "Salinannya ada di folder ${Copies.FOLDER} untuk aplikasi lain, jadi memakai ruang dua kali" else if (Copies.needsLeave) "Ketuk untuk memberi izin menyimpan di ${Copies.FOLDER}" else "${done.count { it.copy != null && it.copy != Copies.FAILED }} dari ${done.size} lagu ada di ${Copies.FOLDER}", s.copyToMusic && !Copies.needsLeave) { v ->
                    Store.set { it.copy(copyToMusic = v) }
                    if (v) { if (Copies.needsLeave) leave.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) else Downloads.copyAgain() }
                }
            }
            Group("Penyimpanan") {
                var kept by remember { mutableLongStateOf(Sources.kept) }
                Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text("Lagu yang baru didengar", color = water.text, style = Type.body); Text("${bytes(kept)} dari ${room(s.cache)}, diputar lagi tanpa kuota", color = water.soft, style = Type.small); Fill(kept / (s.cache * 1e6f), Modifier.padding(top = 8.dp, end = 10.dp)) }
                    TextButton({ Sources.forget(); kept = Sources.kept }) { Text("Hapus") }
                }
                Ask("Batas simpanan", "${room(s.cache)}. Kalau penuh, lagu yang paling lama tidak didengar terhapus sendiri. Unduhan tidak ikut terhapus") { choosing = "cache" }
                Text("Unduhan memakai ${bytes(Downloads.used)}", Modifier.padding(start = 14.dp, bottom = 12.dp), water.soft, style = Type.small)
            }
            Group("Pembaruan") {
                UpdateRow()
                Toggle("Cek otomatis saat dibuka", "Rilis baru di GitHub ditanyakan dulu sebelum diunduh", s.updateOnStart) { v -> Store.set { it.copy(updateOnStart = v) } }
            }
            Group("Pengaturan bawaan") {
                fun told(s: Settings) = listOf("Mode" to if ((s.mode ?: Store.usual) == Mode.Performance) "Performa" else "Seimbang", "Tema" to when (s.look) { Look.Dark -> "Laut dalam (gelap)"; Look.Light -> "Permukaan (terang)"; else -> "Ikuti HP" },
                    "Kualitas di Wi-Fi" to s.wifi.label, "Kualitas di data seluler" to s.mobile.label, "Equalizer" to if (s.equalizer) s.preset else "Mati", "Samakan volume" to onOff(s.even), "Transisi halus" to if (s.fade == 0) "Mati" else "${s.fade} detik", "Lewati bagian hening" to onOff(s.skipSilence), "Radio setelah satu lagu" to onOff(s.radio), "Radio setelah playlist" to onOff(s.radioList), "Layar tetap menyala" to onOff(s.awake), "Lirik mengambang (PiP)" to onOff(s.floating), "Tutup aplikasi saat PiP ditutup" to onOff(s.closeWithPip), "Tetap memutar saat aplikasi ditutup" to onOff(s.afterClose), "Simpan histori" to onOff(s.keepHistory),
                    "Wilayah musik" to (REGIONS.firstOrNull { it.first == s.region }?.second ?: s.region), "Kualitas unduhan" to s.download.label, "Unduh hanya lewat Wi-Fi" to onOff(s.downloadWifiOnly), "Simpan juga ke folder Musik" to onOff(s.copyToMusic), "Batas simpanan" to room(s.cache), "Cek pembaruan otomatis" to onOff(s.updateOnStart))
                ResetRow(told(s), told(Settings()), lets(s)) { afresh() }
            }
            Group("Tentang") {
                Ask("Catatan PiP", "Kalau jendela kecil tidak muncul di HP Anda: ketuk untuk menyalin, lalu kirim. Isinya hanya tanda dari sistem HP") { ctx.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("PiP", Notes.text())); Now.say("Tersalin") }
                Ask("Kode sumber", "github.com/vickvam/LumiSuite") { runCatching { uri.openUri("https://github.com/${Updater.REPO}") } }
                Text("LumiMusic tidak dibuat atau didukung oleh Google. Lirik bertempo dari BetterLyrics dan LRCLIB.", Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp), water.soft, style = Type.small)
            }
        }
    }
    val close = { choosing = null }
    when (val c = choosing) {
        "look" -> Sheet(close, "Tema") { listOf(Look.Dark to "Laut dalam (gelap)", Look.Light to "Permukaan (terang)", Look.System to "Ikuti HP").forEach { (l, n) -> Line(null, n, on = s.look == l) { Store.set { it.copy(look = l) }; close() } } }
        "wifi", "mobile", "download" -> Sheet(close, when (c) { "wifi" -> "Kualitas di Wi-Fi"; "mobile" -> "Kualitas di data seluler"; else -> "Kualitas unduhan" }) { Quality.entries.forEach { q -> Line(null, q.label, q.sub, (when (c) { "wifi" -> s.wifi; "mobile" -> s.mobile; else -> s.download }) == q) { Store.set { when (c) { "wifi" -> it.copy(wifi = q); "mobile" -> it.copy(mobile = q); else -> it.copy(download = q) } }; close() } } }
        "fade" -> Sheet(close, "Transisi halus") { listOf(0, 2, 4, 6, 8, 12).forEach { n -> Line(null, if (n == 0) "Mati" else "$n detik", on = s.fade == n) { Store.set { it.copy(fade = n) }; close() } } }
        "cache" -> Sheet(close, "Batas simpanan lagu yang didengar") { listOf(256, 512, 1024, 2048, 5120, 10240, 20480).forEach { n -> Line(null, room(n), "Sekitar ${n / 4} lagu kualitas tinggi", s.cache == n) { Store.set { it.copy(cache = n) }; Sources.resized(); close() } } }
        "region" -> Sheet(close, "Wilayah musik") { Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) { REGIONS.forEach { (k, n) -> Line(null, n, on = s.region == k) { if (s.region != k) { Store.set { it.copy(region = k) }; Pages.forget(); Load.forget() }; close() } } } }
    }
    if (leaving) AlertDialog({ leaving = false }, title = { Text("Keluar dari YouTube Music?") }, text = { Text("Koleksi yang sudah dibaca bisa tetap disimpan di HP ini.") }, confirmButton = { TextButton({ leaving = false; Sync.signOut(false); Pages.forget() }) { Text("Keluar, simpan koleksi") } }, dismissButton = { TextButton({ leaving = false; Sync.signOut(true); Pages.forget() }) { Text("Keluar dan hapus") } }, containerColor = water.panel)
}

private fun room(mb: Int) = if (mb >= 1024) "${mb / 1024} GB" else "$mb MB"

/** Whether links to YouTube Music open here, and the way to Android's own switch for it: only its owner can claim a website by itself. */
@Composable
private fun LinksRow() {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(opensLinks(ctx)) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { on = opensLinks(ctx); onPauseOrDispose {} }
    Ask("Buka tautan YouTube Music di LumiMusic", if (on) "Aktif. Tautan YouTube Music langsung terbuka di sini" else "Ketuk, aktifkan \"Buka tautan yang didukung\", lalu centang music.youtube.com") {
        val uri = android.net.Uri.parse("package:${ctx.packageName}")
        val i = if (android.os.Build.VERSION.SDK_INT >= 31) Intent(android.provider.Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, uri) else Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)
        runCatching { ctx.startActivity(i) }.onFailure { runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)) } }
    }
}
private fun opensLinks(ctx: android.content.Context): Boolean = if (android.os.Build.VERSION.SDK_INT >= 31) runCatching {
    val s = ctx.getSystemService(android.content.pm.verify.domain.DomainVerificationManager::class.java).getDomainVerificationUserState(ctx.packageName)
    s?.isLinkHandlingAllowed == true && s.hostToStateMap["music.youtube.com"].let { it == android.content.pm.verify.domain.DomainVerificationUserState.DOMAIN_STATE_SELECTED || it == android.content.pm.verify.domain.DomainVerificationUserState.DOMAIN_STATE_VERIFIED }
}.getOrDefault(false) else ctx.packageManager.resolveActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://music.youtube.com/watch?v=aqz-KE-bpKQ")), 0)?.activityInfo?.packageName == ctx.packageName

/** Whether the phone lets this app have a small window. */
private fun mayFloat(ctx: android.content.Context) = runCatching {
    @Suppress("DEPRECATION")
    ctx.getSystemService(android.app.AppOpsManager::class.java).checkOpNoThrow(android.app.AppOpsManager.OPSTR_PICTURE_IN_PICTURE, android.os.Process.myUid(), ctx.packageName) == android.app.AppOpsManager.MODE_ALLOWED
}.getOrDefault(true)

/** Presets by how high a band is: low, low-mid, mid, high-mid, high; in thousandths of what the phone allows. */
private val PRESETS = linkedMapOf("Datar" to listOf(0, 0, 0, 0, 0), "Bass" to listOf(500, 350, 0, 0, 100), "Pop" to listOf(-100, 150, 350, 150, -100), "Rock" to listOf(350, 150, -100, 200, 350), "Akustik" to listOf(250, 100, 100, 200, 200), "Vokal" to listOf(-200, 0, 350, 300, 50), "Dangdut" to listOf(400, 250, 100, 200, 250), "Elektronik" to listOf(400, 200, -50, 200, 350), "Malam" to listOf(-300, -100, 100, 50, -150))

/** Every setting back to how a new installation has it, after showing which ones that changes. */
@Composable
internal fun ResetRow(now: List<Pair<String, String>>, then: List<Pair<String, String>>, note: String?, reset: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    Ask("Atur ke default", "Kembalikan semua pengaturan seperti saat aplikasi baru dipasang") { asking = true }
    if (!asking) return
    val other = now.zip(then).filter { (a, b) -> a.second != b.second }
    AlertDialog({ asking = false }, title = { Text(if (other.isEmpty()) "Sudah sesuai default" else "Atur ke default?") }, text = {
        Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
            if (other.isEmpty()) Text("Semua pengaturan sama seperti saat aplikasi baru dipasang.", color = water.text, style = Type.body)
            else {
                Text("Yang akan berubah:", color = water.text, style = Type.body)
                other.forEach { (a, b) -> Column(Modifier.padding(top = 10.dp)) { Text(a.first, color = water.text, style = Type.action); Text("${a.second}  →  ${b.second}", color = water.accent, style = Type.small) } }
                Text("Akun, koleksi, histori, dan unduhan tidak berubah." + note?.let { " $it" }.orEmpty(), Modifier.padding(top = 14.dp), water.soft, style = Type.small)
            }
        }
    }, confirmButton = { TextButton({ asking = false; if (other.isNotEmpty()) reset() }) { Text(if (other.isEmpty()) "Tutup" else "Atur ke default") } },
        dismissButton = { if (other.isNotEmpty()) TextButton({ asking = false }) { Text("Batal") } }, containerColor = water.panel)
}
internal fun onOff(on: Boolean) = if (on) "Aktif" else "Mati"

/** What has to hear of it when all settings changed at once. */
internal fun afresh() {
    val was = Store.settings
    Store.reset()
    val s = Store.settings
    Now.equalize(); Now.retune(); Now.skipSilence(s.skipSilence); Sources.resized()
    if (was.region != s.region) { Pages.forget(); Load.forget() }
    if (!was.copyToMusic && !Copies.needsLeave) Downloads.copyAgain()
    Downloads.again()
}
/** The songs heard that no longer fit are let go. */
internal fun lets(s: Settings) = if (Sources.kept > Settings().cache * 1_000_000L) "Lagu yang baru didengar di atas ${room(Settings().cache)} terhapus dari simpanan." else null

@Composable
fun TonePage(nav: Nav) {
    val s = Store.settings
    val b = Now.bands
    fun set(f: (Settings) -> Settings) { Store.set(f); Now.equalize() }
    Column(Modifier.fillMaxSize()) {
        Header("Equalizer", nav.back) { Switch(s.equalizer, { v -> set { it.copy(equalizer = v) } }, Modifier.padding(end = 12.dp)) }
        if (b == null) { Empty("Tidak tersedia", "HP ini tidak menyediakan equalizer untuk aplikasi."); return }
        val now = List(b.names.size) { s.bands.getOrNull(it) ?: 0 }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(PRESETS.keys.toList()) { n -> Choice(n, s.preset == n) { val p = PRESETS.getValue(n); set { it.copy(equalizer = true, preset = n, bands = b.names.indices.map { i -> p[i * 4 / (b.names.size - 1).coerceAtLeast(1)] * b.high / 1000 }) } } } }
        val w = water
        Panel(Modifier.padding(16.dp).fillMaxWidth()) { Column(Modifier.padding(vertical = 18.dp, horizontal = 8.dp)) {
            // each band is a vessel, filled as high as it's loud
            Row(Modifier.fillMaxWidth().height(230.dp)) { now.forEachIndexed { i, v -> Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${if (v > 0) "+" else ""}${v / 100}", color = if (s.equalizer) w.accent else w.soft, style = Type.tiny)
                Canvas(Modifier.padding(vertical = 8.dp).weight(1f).width(34.dp).clip(RoundedCornerShape(17.dp)).background(w.glass).pointerInput(b) {
                    fun to(y: Float) { val x = (b.high - (y / size.height).coerceIn(0f, 1f) * (b.high - b.low)).toInt() / 100 * 100; val l = List(b.names.size) { Store.settings.bands.getOrNull(it) ?: 0 }.toMutableList(); l[i] = x; set { it.copy(equalizer = true, bands = l, preset = "Buatan sendiri") } }
                    awaitEachGesture { val d = awaitFirstDown(); d.consume(); to(d.position.y); while (true) { val e = awaitPointerEvent().changes.first(); if (!e.pressed) break; to(e.position.y); e.consume() } }
                }) { val part = (v - b.low).toFloat() / (b.high - b.low); val y = size.height * (1 - part); drawRect(w.flow, Offset(0f, y), Size(size.width, size.height - y), alpha = if (s.equalizer) 1f else 0.35f); drawLine(Color.White.copy(alpha = 0.5f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.dp.toPx()) }
                Text(b.names[i], color = w.soft, style = Type.tiny, textAlign = TextAlign.Center, maxLines = 1)
            } } }
            Row(Modifier.padding(start = 10.dp, end = 10.dp, top = 18.dp), verticalAlignment = Alignment.CenterVertically) { Text("Bass tambahan", color = w.text, style = Type.action); Slider(s.bass / 1000f, { v -> set { it.copy(equalizer = true, bass = (v * 1000).toInt()) } }, Modifier.weight(1f).padding(start = 14.dp)) }
        } }
        Text("Berlaku untuk musik dari LumiMusic saja.", Modifier.padding(horizontal = 20.dp), w.soft, style = Type.small)
    }
}

@Composable
private fun UpdateRow() {
    val ctx = LocalContext.current
    val u = Updater.state
    Column(Modifier.fillMaxWidth().padding(14.dp)) {
        Text(when (u) {
            is Updater.State.Idle -> "Versi terpasang ${BuildConfig.VERSION_NAME}"; is Updater.State.Checking -> "Memeriksa rilis di GitHub…"; is Updater.State.Latest -> "LumiMusic ${BuildConfig.VERSION_NAME} sudah versi terbaru"
            is Updater.State.Available -> "LumiMusic ${u.release.version} tersedia"; is Updater.State.Loading -> "Mengunduh LumiMusic ${u.release.version}  ·  ${(u.progress * 100).toInt()}%"; is Updater.State.Ready -> "LumiMusic ${u.release.version} siap dipasang"; is Updater.State.Failed -> u.why
        }, color = water.text, style = Type.head)
        if (u is Updater.State.Loading) Fill(u.progress, Modifier.padding(top = 10.dp))
        Row(Modifier.padding(top = 12.dp)) { if (u is Updater.State.Ready) Pill("Pasang sekarang", Icons.Rounded.SystemUpdate, true) { Updater.install(ctx, u.file) } else if (u is Updater.State.Available) Pill("Unduh dan pasang", Icons.Rounded.SystemUpdate, true) { Updater.asking = true; Updater.get(u.release, ctx) } else Pill("Cek update", Icons.Rounded.SystemUpdate, true) { Updater.check() } }
    }
}

@Composable
fun UpdateDialog() {
    val ctx = LocalContext.current
    val u = Updater.state
    val r = when (u) { is Updater.State.Available -> u.release; is Updater.State.Loading -> u.release; is Updater.State.Ready -> u.release; else -> null }
    if (!Updater.asking || r == null && u !is Updater.State.Failed) return
    val later = { Updater.asking = false }
    AlertDialog(later, title = { Text(if (r == null) "Pembaruan belum terpasang" else "LumiMusic ${r.version} tersedia") }, text = {
        Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) { when (u) {
            is Updater.State.Loading -> { Text("Mengunduh ${(u.progress * 100).toInt()}%", color = water.text, style = Type.body); Fill(u.progress, Modifier.padding(top = 10.dp)) }
            is Updater.State.Ready -> Text("Sudah terunduh. Kalau Android meminta izin memasang aplikasi, izinkan LumiMusic, lalu tekan Pasang lagi.", color = water.text, style = Type.body)
            is Updater.State.Failed -> Text(u.why, color = water.text, style = Type.body)
            else -> { Text("Mau dipasang sekarang? Data dan unduhan Anda tetap ada." + if ((r?.size ?: 0) > 0) "  Ukuran ${bytes(r!!.size)}." else "", color = water.text, style = Type.body); if (!r?.notes.isNullOrEmpty()) Text(r!!.notes.replace("**", ""), Modifier.padding(top = 12.dp), water.soft, style = Type.small) }
        } }
    }, confirmButton = { when (u) { is Updater.State.Available -> TextButton({ Updater.get(u.release, ctx) }) { Text("Unduh dan pasang") }; is Updater.State.Ready -> TextButton({ Updater.install(ctx, u.file) }) { Text("Pasang") }; is Updater.State.Failed -> TextButton({ Updater.check() }) { Text("Coba lagi") }; else -> {} } },
        dismissButton = { TextButton(later) { Text(if (u is Updater.State.Loading) "Sembunyikan" else "Lain kali") } }, containerColor = water.panel)
}
