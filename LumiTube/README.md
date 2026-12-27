<p align="center"><img src="brand/lumitube-icon.svg" width="120" alt="Logo LumiTube"></p>
<h1 align="center">LumiTube</h1>
<p align="center">Menonton yang mengalir seperti air: tanpa iklan, bisa offline, untuk Android 8.0 ke atas.</p>

**Unduh:** [`release/LumiTube.apk`](release/LumiTube.apk), atau lewat [GitHub Releases](https://github.com/vickvam/LumiSuite/releases).

## Fitur

- Beranda, pencarian, langganan, komentar, bab, subtitle, dan **Riak** untuk video pendek
- Unduhan video atau suara saja, bisa dijeda dan diputar tanpa internet
- Masuk ke YouTube lewat WebView, lalu langganan, riwayat, video disukai, Tonton Nanti, dan playlist tersinkron otomatis (hanya dibaca, tidak mengubah akun)
- Mode **Performa** untuk HP low-end dan **Seimbang** untuk tampilan penuh
- Putar di latar belakang, gambar dalam gambar, timer tidur, kecepatan 0,25× sampai 2×
- Cek dan unduh pembaruan langsung dari aplikasi

## Gestur player

| Gestur | Hasil |
| --- | --- |
| Ketuk dua kali di kiri atau kanan | Mundur atau maju 5 sampai 60 detik, bisa beruntun |
| Tahan | 2×; tarik ke bawah untuk mengunci |
| Geser mendatar di video | Cari posisi |
| Geser garis waktu | Pratinjau; tarik ke atas untuk presisi, kembali ke titik awal untuk batal |
| Usap ke bawah / ke atas | Perkecil / layar penuh |
| Cubit | Zoom sampai 8× |

## Merilis versi baru

1. Naikkan `versionName` dan `versionCode` di `version.properties`.
2. Simpan sekali saja dua secret di *Settings > Secrets and variables > Actions*: `LUMITUBE_KEYSTORE_BASE64` (isi file keystore dalam base64) dan `LUMITUBE_KEYSTORE_PASSWORD`.
3. Jalankan workflow **LumiTube release** dari tab Actions. APK dibangun, ditandatangani, lalu dirilis dengan tag `lumitube-v<versi>`, yang dibaca tombol **Cek update**.

Selalu pakai keystore yang sama. Android menolak pembaruan yang ditandatangani kunci lain.

## Catatan

Aplikasi tidak resmi dan tidak terkait dengan YouTube atau Google. Pemutaran tanpa iklan dan pengunduhan tidak sesuai dengan Ketentuan Layanan YouTube; gunakan dengan tanggung jawab sendiri dan hormati hak pembuat konten. Lisensi: GPL-3.0, lihat [`THIRD_PARTY.md`](THIRD_PARTY.md).
