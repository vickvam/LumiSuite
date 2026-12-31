package com.vickvam.lumibox.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import com.vickvam.lumibox.*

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
    Column(Modifier.fillMaxSize()) {
        Header("Pengaturan", nav.back)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp).padding(bottom = BELOW)) {
            Panel(Modifier.fillMaxWidth()) { Row(Modifier.clickable { nav.go(Place.People) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Face(Store.me, 48.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text(Store.me.name, color = water.text, style = Type.head); Text(if (Store.people.all.size == 1) "Tambah profil untuk anggota keluarga" else "${Store.people.all.size} profil  ·  kelola", color = water.soft, style = Type.small) }
                Sym(Icons.Rounded.ChevronRight, null, 22.dp, water.soft)
            } }
            Group("Tampilan") {
                Column(Modifier.padding(14.dp)) {
                    Segments(listOf("Performa", "Seimbang"), if (Store.fast) 0 else 1) { i -> Store.set { it.copy(mode = if (i == 0) Mode.Performance else Mode.Balance) } }
                    Text("Performa: gambar ringan, tanpa cuplikan otomatis dan tanpa animasi air. Seimbang: poster memantul di air yang bergerak.", Modifier.padding(top = 8.dp), water.soft, style = Type.small)
                }
                Ask("Tema", look(s.look)) { choosing = "look" }
            }
            Group("Pemutaran") {
                Ask("Kualitas di Wi-Fi", s.wifi.label) { choosing = "wifi" }
                Ask("Kualitas di data seluler", s.mobile.label) { choosing = "mobile" }
                Toggle("Putar episode berikutnya otomatis", "Dengan beberapa detik untuk membatalkan", s.follow) { v -> Store.set { it.copy(follow = v) } }
                Toggle("Tanya \"Masih menonton?\"", "Setelah beberapa episode tanpa disentuh, supaya tidak berjalan semalaman", s.askStill) { v -> Store.set { it.copy(askStill = v) } }
                Toggle("Cuplikan di halaman film", "Satu adegan berjalan tanpa suara. Tidak dipakai di mode Performa", s.previews) { v -> Store.set { it.copy(previews = v) } }
                Ask("Lompatan ketuk dua kali", "${s.skip} detik") { choosing = "skip" }
                Toggle("Layar tetap menyala", "Selama film diputar di layar atau di jendela kecil, HP tidak meredup dan tidak terkunci sendiri", s.awake) { v -> Store.set { it.copy(awake = v) } }
                Toggle("Jendela kecil (PiP)", "Film berlanjut di jendela kecil saat Anda pindah ke aplikasi lain", s.floating) { v ->
                    Store.set { it.copy(floating = v) }
                    if (v && !mayFloat(ctx)) { Now.say("Izinkan jendela kecil untuk LumiBox"); runCatching { ctx.startActivity(Intent("android.settings.PICTURE_IN_PICTURE_SETTINGS", android.net.Uri.parse("package:" + ctx.packageName))) } }
                }
                if (s.floating) Toggle("Tutup aplikasi saat PiP ditutup", "Tanda silang di jendela kecil menghentikan film dan menutup LumiBox", s.closeWithPip) { v -> Store.set { it.copy(closeWithPip = v) } }
            }
            Group("Subtitel") {
                Column(Modifier.padding(14.dp)) {
                    Box(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(14.dp)).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF0A2E93), Color(0xFF2F8BFF)))), Alignment.BottomCenter) { Caption("Beginilah subtitel Anda", Modifier.padding(bottom = 12.dp)) }
                    Segments(Words.entries.map { it.label }, s.words.ordinal, Modifier.padding(top = 12.dp)) { i -> Store.set { it.copy(words = Words.entries[i]) } }
                }
                Toggle("Latar gelap di belakang teks", null, s.wordsBox) { v -> Store.set { it.copy(wordsBox = v) } }
            }
            Group("Unduhan") {
                Ask("Kualitas unduhan", s.download.label + ", " + s.download.sub.lowercase()) { choosing = "download" }
                Toggle("Hanya lewat Wi-Fi", "Satu film bisa memakai ratusan MB", s.downloadWifiOnly) { v -> Store.set { it.copy(downloadWifiOnly = v) }; Downloads.again() }
                Toggle("Unduhan pintar", "Episode unduhan yang selesai ditonton dihapus, dan episode berikutnya diunduh", s.smart) { v -> Store.set { it.copy(smart = v) } }
                if (Gallery.can) Toggle("Simpan juga ke galeri", "Salinan di folder Movies/LumiBox untuk aplikasi lain, jadi memakai ruang dua kali", s.copyToGallery) { v -> Store.set { it.copy(copyToGallery = v) } }
                Text("Unduhan memakai ${bytes(Downloads.used)}", Modifier.padding(start = 14.dp, top = 4.dp, bottom = 12.dp), water.soft, style = Type.small)
            }
            Group("Pembaruan") {
                UpdateRow()
                Toggle("Cek otomatis saat dibuka", "Rilis baru di GitHub ditanyakan dulu sebelum diunduh", s.updateOnStart) { v -> Store.set { it.copy(updateOnStart = v) } }
            }
            Group("Pengaturan bawaan") {
                fun told(s: Settings) = listOf("Mode" to if ((s.mode ?: Store.usual) == Mode.Performance) "Performa" else "Seimbang", "Tema" to look(s.look), "Kualitas di Wi-Fi" to s.wifi.label, "Kualitas di data seluler" to s.mobile.label, "Putar episode berikutnya otomatis" to onOff(s.follow), "Tanya \"Masih menonton?\"" to onOff(s.askStill), "Cuplikan di halaman film" to onOff(s.previews), "Lompatan ketuk dua kali" to "${s.skip} detik",
                    "Layar tetap menyala" to onOff(s.awake), "Jendela kecil (PiP)" to onOff(s.floating), "Tutup aplikasi saat PiP ditutup" to onOff(s.closeWithPip), "Ukuran subtitel" to s.words.label, "Latar gelap di belakang teks" to onOff(s.wordsBox), "Kualitas unduhan" to s.download.label, "Unduh hanya lewat Wi-Fi" to onOff(s.downloadWifiOnly), "Unduhan pintar" to onOff(s.smart), "Simpan juga ke galeri" to onOff(s.copyToGallery), "Cek pembaruan otomatis" to onOff(s.updateOnStart))
                ResetRow(told(s), told(Settings()), null) { Store.reset() }
            }
            Group("Tentang") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp)) { Text("Katalog", color = water.text, style = Type.body); Text(Catalog.source.name + if (Catalog.free) "  ·  film terbuka Blender Studio (CC BY) dan film domain publik, dari Wikimedia Commons dan Internet Archive" else "", color = water.soft, style = Type.small) }
                Ask("Catatan PiP", "Kalau jendela kecil tidak muncul di HP Anda: ketuk untuk menyalin, lalu kirim. Isinya hanya tanda dari sistem HP") { ctx.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("PiP", Notes.text())); Now.say("Tersalin") }
                Ask("Kode sumber", "github.com/vickvam/LumiSuite") { runCatching { uri.openUri("https://github.com/${Updater.REPO}") } }
            }
        }
    }
    val close = { choosing = null }
    fun quality(now: Quality, set: (Quality) -> Unit) = @Composable { Quality.entries.forEach { q -> Line(null, q.label, q.sub, now == q) { set(q); close() } } }
    when (choosing) {
        "look" -> Sheet(close, "Tema") { listOf(Look.Dark, Look.Light, Look.System).forEach { l -> Line(null, look(l), on = s.look == l) { Store.set { it.copy(look = l) }; close() } } }
        "wifi" -> Sheet(close, "Kualitas di Wi-Fi") { quality(s.wifi) { q -> Store.set { it.copy(wifi = q) } }() }
        "mobile" -> Sheet(close, "Kualitas di data seluler") { quality(s.mobile) { q -> Store.set { it.copy(mobile = q) } }() }
        "download" -> Sheet(close, "Kualitas unduhan") { quality(s.download) { q -> Store.set { it.copy(download = q) } }() }
        "skip" -> Sheet(close, "Lompatan ketuk dua kali") { listOf(5, 10, 15, 30).forEach { n -> Line(null, "$n detik", on = s.skip == n) { Store.set { it.copy(skip = n) }; close() } } }
    }
}
private fun look(l: Look) = when (l) { Look.Dark -> "Laut dalam (gelap)"; Look.Light -> "Permukaan (terang)"; else -> "Ikuti HP" }

/** Whether the phone lets this app have a small window. */
private fun mayFloat(ctx: android.content.Context) = runCatching {
    @Suppress("DEPRECATION")
    ctx.getSystemService(android.app.AppOpsManager::class.java).checkOpNoThrow(android.app.AppOpsManager.OPSTR_PICTURE_IN_PICTURE, android.os.Process.myUid(), ctx.packageName) == android.app.AppOpsManager.MODE_ALLOWED
}.getOrDefault(true)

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
                Text("Profil, Daftar Saya, riwayat, dan unduhan tidak berubah." + note?.let { " $it" }.orEmpty(), Modifier.padding(top = 14.dp), water.soft, style = Type.small)
            }
        }
    }, confirmButton = { TextButton({ asking = false; if (other.isNotEmpty()) reset() }) { Text(if (other.isEmpty()) "Tutup" else "Atur ke default") } },
        dismissButton = { if (other.isNotEmpty()) TextButton({ asking = false }) { Text("Batal") } }, containerColor = water.panel)
}
internal fun onOff(on: Boolean) = if (on) "Aktif" else "Mati"


@Composable
private fun UpdateRow() {
    val ctx = LocalContext.current
    val u = Updater.state
    Column(Modifier.fillMaxWidth().padding(14.dp)) {
        Text(when (u) {
            is Updater.State.Idle -> "Versi terpasang ${BuildConfig.VERSION_NAME}"; is Updater.State.Checking -> "Memeriksa rilis di GitHub…"; is Updater.State.Latest -> "LumiBox ${BuildConfig.VERSION_NAME} sudah versi terbaru"
            is Updater.State.Available -> "LumiBox ${u.release.version} tersedia"; is Updater.State.Loading -> "Mengunduh LumiBox ${u.release.version}  ·  ${(u.progress * 100).toInt()}%"; is Updater.State.Ready -> "LumiBox ${u.release.version} siap dipasang"; is Updater.State.Failed -> u.why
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
    AlertDialog(later, title = { Text(if (r == null) "Pembaruan belum terpasang" else "LumiBox ${r.version} tersedia") }, text = {
        Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) { when (u) {
            is Updater.State.Loading -> { Text("Mengunduh ${(u.progress * 100).toInt()}%", color = water.text, style = Type.body); Fill(u.progress, Modifier.padding(top = 10.dp)) }
            is Updater.State.Ready -> Text("Sudah terunduh. Kalau Android meminta izin memasang aplikasi, izinkan LumiBox, lalu tekan Pasang lagi.", color = water.text, style = Type.body)
            is Updater.State.Failed -> Text(u.why, color = water.text, style = Type.body)
            else -> { Text("Mau dipasang sekarang? Data dan unduhan Anda tetap ada." + if ((r?.size ?: 0) > 0) "  Ukuran ${bytes(r!!.size)}." else "", color = water.text, style = Type.body); if (!r?.notes.isNullOrEmpty()) Text(r!!.notes.replace("**", ""), Modifier.padding(top = 12.dp), water.soft, style = Type.small) }
        } }
    }, confirmButton = { when (u) { is Updater.State.Available -> TextButton({ Updater.get(u.release, ctx) }) { Text("Unduh dan pasang") }; is Updater.State.Ready -> TextButton({ Updater.install(ctx, u.file) }) { Text("Pasang") }; is Updater.State.Failed -> TextButton({ Updater.check() }) { Text("Coba lagi") }; else -> {} } },
        dismissButton = { TextButton(later) { Text(if (u is Updater.State.Loading) "Sembunyikan" else "Lain kali") } }, containerColor = water.panel)
}
