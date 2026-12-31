<p align="center"><img src="brand/lumitube-icon.svg" width="120" alt="Logo LumiTube"></p>
<h1 align="center">LumiTube</h1>
<p align="center">Menonton yang mengalir seperti air: tanpa iklan, bisa offline, untuk HP dan TV dengan Android 8.0 ke atas.</p>

**Unduh untuk HP:** [`release/LumiTube.apk`](release/LumiTube.apk)<br>**Unduh untuk Android TV:** [`release/LumiTube-TV.apk`](release/LumiTube-TV.apk)<br>Atau lewat [GitHub Releases](https://github.com/vickvam/LumiSuite/releases).

## Fitur

- Beranda, pencarian, halaman channel, langganan, komentar, segmen, transkrip, dan **Shorts**
- Suara asli selalu dipakai, dan subtitle bisa diterjemahkan otomatis ke Indonesia
- **Nonton bersama** lewat kode ruang, lengkap dengan obrolan
- Siaran langsung dengan obrolan live, bisa direkam dari awal atau dari detik itu
- Playlist sendiri yang bisa diurutkan, dengan saran di bawahnya
- Unduhan video, suara saja, atau satu playlist sekaligus, yang masuk juga ke galeri, bisa dijeda dan diputar tanpa internet
- Masuk ke YouTube lewat WebView, lalu langganan, riwayat, video disukai, Tonton Nanti, dan playlist tersinkron otomatis (hanya dibaca, tidak mengubah akun)
- Mode **Performa** untuk HP low-end dan **Seimbang** untuk tampilan penuh
- Gambar dalam gambar saat pindah aplikasi, termasuk untuk Shorts, dan layar yang tetap menyala selama memutar
- Putar di latar belakang, timer tidur, kecepatan 0,25× sampai 2×
- Cek dan unduh pembaruan langsung dari aplikasi
- Tombol **Atur ke default** di Pengaturan

Versi komputer ada di [`windows/`](windows).

## Gestur player

| Gestur | Hasil |
| --- | --- |
| Ketuk dua kali di kiri atau kanan | Mundur atau maju 5 sampai 60 detik, bisa beruntun |
| Tahan | 2×; tarik ke bawah untuk mengunci |
| Geser mendatar di video | Cari posisi |
| Geser garis waktu | Pratinjau; tarik ke atas untuk presisi, kembali ke titik awal untuk batal |
| Usap ke bawah / ke atas | Perkecil / layar penuh |
| Cubit | Zoom sampai 8× |

## LumiTube TV

Isinya sama dengan versi HP, dengan tampilan untuk layar besar dan remote. Untuk Android TV dan Google TV, termasuk Android 9. TV Samsung (Tizen) dan LG (webOS) tidak bisa memasang APK.

| Tombol remote | Hasil |
| --- | --- |
| Arah dan OK | Pindah dan pilih. Tahan OK di atas video untuk membuka menunya |
| Kiri / kanan saat menonton | Mundur atau maju; tahan untuk makin cepat |
| Bawah saat menonton | Tombol player, lalu video selanjutnya |
| Atas / bawah di Shorts | Short lain; kanan untuk suka, simpan, dan komentar |
| Kembali | Menutup panel, lalu halaman, lalu ke menu samping |

**Masuk ke YouTube tanpa mengetik:** di TV buka *Koleksi > Masuk ke YouTube*. Di HP buka *Pengaturan > Masuk di TV*, pilih TV Anda, lalu cocokkan enam angkanya. Sesi dikirim langsung lewat Wi-Fi rumah dalam keadaan terenkripsi.

## Susunan folder

`app/` versi HP, `tv/` versi TV, `core/` kode yang dipakai keduanya, `release/` APK yang sudah jadi.

## Membuka tautan YouTube di LumiTube

Android hanya mengizinkan pemilik sebuah situs membuka tautannya secara otomatis, jadi pilihan ini harus Anda aktifkan sendiri sekali saja:

1. Di LumiTube, buka **Pengaturan > Buka tautan YouTube di LumiTube**.
2. Aktifkan *Buka tautan yang didukung*, lalu *Tambahkan link* dan centang semuanya.
3. Kalau alamatnya tidak bisa dicentang, buka info aplikasi YouTube, pilih *Buka secara default*, dan matikan tautannya di sana.

Tautan juga selalu bisa dibuka lewat **Bagikan > LumiTube**.

## Merilis versi baru

1. Naikkan `versionName` dan `versionCode` di `version.properties` (HP) atau `tv/version.properties` (TV).
2. Simpan sekali saja dua secret di *Settings > Secrets and variables > Actions*: `LUMITUBE_KEYSTORE_BASE64` (isi file keystore dalam base64) dan `LUMITUBE_KEYSTORE_PASSWORD`.
3. Jalankan workflow **LumiTube release** dari tab Actions dan pilih `phone` atau `tv`. APK dibangun, ditandatangani, lalu dirilis dengan tag `lumitube-v<versi>` atau `lumitube-tv-v<versi>`, yang dibaca tombol **Cek update**.

Selalu pakai keystore yang sama. Android menolak pembaruan yang ditandatangani kunci lain.

## Catatan

Aplikasi tidak resmi dan tidak terkait dengan YouTube atau Google. Pemutaran tanpa iklan dan pengunduhan tidak sesuai dengan Ketentuan Layanan YouTube; gunakan dengan tanggung jawab sendiri dan hormati hak pembuat konten. Lisensi: GPL-3.0, lihat [`THIRD_PARTY.md`](THIRD_PARTY.md).
