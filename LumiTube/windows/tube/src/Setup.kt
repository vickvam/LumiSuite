package com.vickvam.lumitube.ui

import androidx.compose.foundation.background
import lumi.desk.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.vickvam.lumitube.BuildConfig
import com.vickvam.lumitube.Downloads
import com.vickvam.lumitube.Gallery
import com.vickvam.lumitube.Look
import com.vickvam.lumitube.Mode
import com.vickvam.lumitube.Previews
import com.vickvam.lumitube.Settings
import com.vickvam.lumitube.Store
import com.vickvam.lumitube.Updater
import lumi.desk.openWeb
import lumi.desk.showFile

val KEYS = listOf("Spasi atau K" to "Putar atau jeda", "J  /  L" to "Mundur atau maju 10 detik", "←  /  →" to "Mundur atau maju 5 detik", "↑  /  ↓" to "Volume", "M" to "Bisukan", "F atau F11" to "Layar penuh", "T" to "Mode lebar", "P" to "Jendela kecil", "C" to "Subtitle", "0 sampai 9" to "Lompat ke 0% sampai 90%",
    "Shift + N  /  P" to "Video berikutnya atau sebelumnya", "<  /  >" to "Lebih lambat atau lebih cepat", "/  atau Ctrl + F" to "Cari", "Ctrl + V" to "Buka tautan YouTube yang disalin", "Esc atau Alt + ←" to "Kembali", "F5" to "Muat ulang halaman")

@Composable
fun SettingsPage(nav: Nav) {
    val s = Store.settings
    var pick by remember { mutableStateOf<Triple<String, List<Pair<String, Settings>>, Settings>?>(null) }
    val heights = listOf(144, 240, 360, 480, 720, 1080, 1440)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
            Header("Pengaturan", nav.back)
            AccountCard()
            Group("Mode tampilan dan kinerja") {
                Column(Modifier.padding(14.dp)) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(water.glass).padding(4.dp)) {
                        for ((m, name) in listOf(Mode.Performance to "Performa", Mode.Balance to "Seimbang")) {
                            val on = Store.fast == (m == Mode.Performance)
                            Box(Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(13.dp)).then(if (on) Modifier.background(water.flow) else Modifier).clickable { Store.set { it.copy(mode = m) } }, Alignment.Center) { Text(name, color = if (on) Color.White else water.soft, style = Type.action) }
                        }
                    }
                    Text(if (Store.fast) "Paling ringan untuk komputer lama: animasi mati, gambar lebih kecil, dan video streaming maksimal 720p dengan codec yang ringan." else "Animasi air aktif, gambar lebih tajam, dan kualitas video mengikuti pilihan Anda.", Modifier.padding(top = 10.dp), water.soft, style = Type.small)
                }
            }
            Group("Pembaruan") { UpdateRow(); Toggle("Cek otomatis saat dibuka", "Anda ditanya dulu kalau ada versi baru: pasang sekarang atau lain kali", s.updateOnStart) { v -> Store.set { it.copy(updateOnStart = v) } } }
            Group("Tampilan") { Pick("Tema", when (s.look) { Look.Dark -> "Laut dalam (gelap)"; Look.Light -> "Permukaan (terang)"; Look.System -> "Ikuti Windows" }) { pick = Triple("Tema", listOf("Laut dalam (gelap)" to s.copy(look = Look.Dark), "Permukaan (terang)" to s.copy(look = Look.Light), "Ikuti Windows" to s.copy(look = Look.System)), s) } }
            Group("Pemutaran") {
                Pick("Kualitas video", "${s.wifiQuality}p, turun sendiri kalau jaringan lambat") { pick = Triple("Kualitas video", heights.map { "${it}p" to s.copy(wifiQuality = it) }, s) }
                Toggle("Putar otomatis", "Lanjut ke video berikutnya. Playlist selalu lanjut", s.autoplay) { v -> Store.set { it.copy(autoplay = v) } }
                Toggle("Jendela kecil saat berpindah aplikasi", "Video dan Shorts pindah ke jendela kecil saat Anda membuka aplikasi lain atau mengecilkan LumiTube", s.pip) { v -> Store.set { it.copy(pip = v) } }
                Toggle("Tetap putar suara saat diminimalkan", "Berlaku kalau jendela kecil mati. Kalau ini juga mati, video dijeda. Bergantian dengan pilihan di bawah: salah satu selalu aktif", s.background) { v -> Store.set { it.copy(background = v, closeWithPip = !v) } }
                Toggle("Tutup aplikasi bersama jendela kecil", "Menutup jendela kecil juga menutup LumiTube. Bergantian dengan pilihan di atas", s.closeWithPip) { v -> Store.set { it.copy(closeWithPip = v, background = !v) } }
                Toggle("Pratinjau saat ditunjuk", "Video diputar tanpa suara di kartunya selama mouse berada di atasnya", Store.previews) { v -> Store.set { it.copy(previews = v) }; if (!v) Previews.stop() }
            }
            Group("Unduhan") {
                Pick("Kualitas yang disarankan", "${s.downloadQuality}p") { pick = Triple("Kualitas unduhan", heights.map { "${it}p" to s.copy(downloadQuality = it) }, s) }
                Toggle("Simpan juga sebagai file biasa", "MP4 di folder ${Gallery.folder.path}, jadi memakai ruang dua kali. Di atas 1080p hanya tersimpan di LumiTube", s.toGallery) { v -> Store.set { it.copy(toGallery = v) }; Gallery.go() }
                Pick("Buka folder unduhan", Gallery.folder.path) { showFile(Gallery.folder.apply { mkdirs() }) }
            }
            Group("Privasi dan wilayah") {
                Toggle("Simpan riwayat tontonan", "Hanya di komputer ini", s.keepHistory) { v -> Store.set { it.copy(keepHistory = v) } }
                if (Store.lib.hidden.isNotEmpty()) Pick("Yang disembunyikan", "${Store.lib.hidden.size} video dan channel. Klik untuk menampilkan semua lagi") { Store.update { it.copy(hidden = emptyList()) } }
                val regions = listOf("ID" to "Indonesia", "MY" to "Malaysia", "SG" to "Singapura", "US" to "Amerika Serikat", "GB" to "Inggris", "JP" to "Jepang", "KR" to "Korea Selatan", "IN" to "India")
                Pick("Wilayah konten", regions.firstOrNull { it.first == s.region }?.second ?: s.region) { pick = Triple("Wilayah konten", regions.map { it.second to s.copy(region = it.first) }, s) }
            }
            Group("Pengaturan bawaan") {
                fun told(s: Settings) = listOf("Mode" to if ((s.mode ?: Store.usual) == Mode.Performance) "Performa" else "Seimbang", "Cek pembaruan otomatis" to onOff(s.updateOnStart), "Tema" to when (s.look) { Look.Dark -> "Laut dalam (gelap)"; Look.Light -> "Permukaan (terang)"; Look.System -> "Ikuti Windows" },
                    "Kualitas video" to "${s.wifiQuality}p", "Putar otomatis" to onOff(s.autoplay), "Jendela kecil saat berpindah aplikasi" to onOff(s.pip), "Tetap putar suara saat diminimalkan" to onOff(s.background), "Tutup aplikasi bersama jendela kecil" to onOff(s.closeWithPip), "Pratinjau saat ditunjuk" to onOff(s.previews ?: ((s.mode ?: Store.usual) != Mode.Performance)),
                    "Kualitas unduhan" to "${s.downloadQuality}p", "Simpan juga sebagai file biasa" to onOff(s.toGallery), "Simpan riwayat tontonan" to onOff(s.keepHistory), "Wilayah konten" to s.region)
                ResetRow(told(s), told(Settings()), null) { Store.reset(); if (!Store.previews) Previews.stop(); Gallery.go() }
            }
            Group("Pintasan keyboard") { Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(7.dp)) { KEYS.forEach { (k, what) -> Row { Text(k, Modifier.weight(0.4f), water.accent, style = Type.action); Text(what, Modifier.weight(0.6f), water.text, style = Type.body) } } } }
            Group("Tentang") {
                Pick("LumiTube ${BuildConfig.VERSION_NAME} untuk Windows", "Mengalir seperti air. Aplikasi tidak resmi, tidak terkait dengan YouTube atau Google") {}
                Pick("Kode sumber dan lisensi", "GPL-3.0  ·  github.com/${Updater.REPO}") { openWeb("https://github.com/${Updater.REPO}/tree/main/LumiTube/windows") }
            }
            Spacer(Modifier.height(130.dp))
        }
    }
    pick?.let { (title, all, now) -> Sheet({ pick = null }, title) { all.forEach { (name, new) -> Line(null, name, on = new == now) { Store.set { new }; pick = null; if (new.downloadWifiOnly != now.downloadWifiOnly) Downloads.go() } } } }
}
