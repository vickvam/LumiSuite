# LumiSuite

Kumpulan aplikasi "Lumi" milik vickvam. Setiap aplikasi punya folder sendiri. Berkas ini untuk Claude; baca sampai habis sebelum mulai.

## Desain

**Wajib baca `DESAIN.md` sebelum membuat atau mengubah tampilan apa pun, termasuk di aplikasi baru.** Pemilik sangat menyukai desain yang ada dan ingin semua aplikasi Lumi terasa satu keluarga. Jangan mendesain ulang tanpa diminta.

## Perilaku

**Wajib baca `PERILAKU.md` sebelum membuat aplikasi atau fitur baru.** Isinya revisi pemilik yang dijadikan aturan umum, dan daftar periksa sebelum rilis. Bagian A berlaku untuk aplikasi tentang apa pun; bagian B khusus video dan audio.

## Aplikasi

| Folder | Isi | Tag rilis |
| --- | --- | --- |
| `LumiTube/app` | YouTube untuk HP Android | `lumitube-v…` |
| `LumiTube/tv` | YouTube untuk Android TV 9 ke atas | `lumitube-tv-v…` |
| `LumiTube/core` | Kode bersama HP dan TV | – |
| `LumiTube/windows` | YouTube untuk Windows 10 dan 11, serta dasar bersama aplikasi Windows (`dasar/`) | `lumitube-windows-v…` |
| `LumiMusic` | YouTube Music untuk HP Android | `lumimusic-v…` |
| `LumiBox` | Film dan serial untuk HP Android; katalognya dipasang lewat folder `api` | `lumibox-v…` |
| `LumiMusic/windows` | YouTube Music untuk Windows; dibangun dari `LumiTube/windows` | `lumimusic-windows-v…` |
| `LumiAssistant` | Tim AI yang mengerjakan proyek sampai push, build, dan rilis, untuk HP Android | `lumiassistant-v…` |
| `LumiAssistant/windows` | Yang sama untuk Windows; inti dan halamannya dipakai bersama HP | `lumiassistant-windows-v…` |
| `LumiAssistant/mesin` | Program mode Cloud yang berjalan di GitHub Actions | `lumiassistant-mesin-v…` |

Versi terakhir ada di `version.properties` dan `CHANGELOG.md` tiap aplikasi.

LumiTube (HP, TV, Windows) dan LumiMusic (HP, Windows) bernomor mulai dari 2.0.0. Pembaruan berikutnya 2.0.1, 2.0.2, dan seterusnya (`versionCode` 20001, 20002, …).

## Perangkat pemilik

- HP: POCO F8 Pro, HyperOS 4, Android 17, navigasi tiga tombol.
- Komputer: laptop Windows 10, layar 1920×1080.

HP teman-temannya bermacam merek dan versi Android. Jangan mengandalkan perilaku satu versi Android saja.

## Cara kerja

- Balas dalam bahasa Indonesia, ringkas, dan jujur tentang yang belum bisa diuji.
- Perbaikan dan fitur aplikasi yang sudah ada: kerjakan, uji, rilis, kirim filenya di chat, lalu laporkan, tanpa bertanya dulu.
- Aplikasi baru juga langsung dikerjakan sampai rilis. Kalau ada yang belum jelas, pilih sendiri yang paling sesuai dengan LumiTube dan LumiMusic, lalu laporkan pilihannya. Bertanya hanya untuk hal yang tidak bisa dibatalkan.
- Revisi yang bisa terulang di aplikasi lain langsung dicatat di `PERILAKU.md` atau `DESAIN.md` dalam rilis yang sama, tanpa menunggu diminta.
- Masukan biasanya berupa foto layar bernomor. "Seperti LumiTube" berarti samakan dengan perilaku LumiTube.
- Aplikasi baru: folder baru di akar repo dengan `README.md`, `CHANGELOG.md`, `version.properties`, `brand/` untuk logo, dan `release/` untuk hasil jadinya, seperti `LumiMusic`. Tambahkan juga ke tabel di atas.
- Kode dari proyek lain hanya untuk ide; tulis sendiri. Lisensi repo ini GPL-3.0.

## Memulai aplikasi baru

Aplikasi berikutnya **bukan tentang YouTube**. LumiTube dan LumiMusic adalah contoh rasa, gerak, dan cara kerja; isinya tidak ikut.

1. Tentukan nama (`Lumi…`), fungsi utama, aplikasi acuan, dan ciri khasnya. Kalau pemilik tidak menyebutnya, pilih sendiri dan laporkan.
2. Buat folder `Lumi…` di akar repo. Android: `applicationId` `com.vickvam.lumi…`, minSdk 26, targetSdk sama dengan LumiMusic, versi pertama 1.0.0.
3. **Dipakai lagi dari LumiMusic** (`LumiMusic/app/src/main/java/com/vickvam/lumimusic/`), nama paketnya diganti:
   - `ui/Theme.kt`, `ui/Intro.kt`, `res/font`: apa adanya.
   - `ui/Parts.kt`: komponen umum saja (`Header`, `Pill`, `Segments`, `Empty`, `Ghosts`, `Sheet`, `Line`, `NameDialog`, `Load`). Buang yang tentang lagu (`SongRow`, `Tile`, `VideoTile`, `CardRow`).
   - `ui/Setup.kt`: susunan pengaturan dan `ResetRow`.
   - `Store.kt`: cara menyimpan (`settingsOf`, `before`, `reset`). `before` mulai kosong. Isi `Settings` ditulis baru.
   - `Updater.kt`: ganti `TAG`, `FILE`, nama APK, dan alamat `version.properties`. Pembantunya (`open`, `whyNot`, `objects`) ada di paket `yt`; pindahkan yang dipakai saja.
4. **Jangan ikut terbawa:** `yt/`, `Player.kt`, `LoginActivity`, layanan pemutar, serta izin, `intent-filter` YouTube, dan `supportsPictureInPicture` di manifes. Minta hanya izin yang dipakai.
5. **Data pengguna:** LumiMusic mematikan cadangan Android (`allowBackup`) karena menyimpan sesi masuk. Aplikasi yang menyimpan karya atau catatan pengguna perlu cara mencadangkan: ekspor dan impor file, dan cadangan Android kalau tidak ada sesi masuk atau rahasia di dalamnya.
6. **Windows:** pakai lagi `LumiTube/windows/dasar` (`Shell`, `Calm`, `Ui`, `System`, `Installer`, `Files`), tanpa `media/` dan `Web.kt` kecuali memang perlu, supaya pemasangnya kecil. Buat proyek dan workflow sendiri, jangan ditumpangkan ke `lumi-windows.yml`.
7. **Android TV:** contoh fokus remote ada di `LumiTube/tv` (`Spot.kt`). **Web:** ikuti bagian Web di `DESAIN.md`.
8. Buat workflow uji dan rilisnya, serta `tools/smoke.sh` yang menjalankan fungsi utamanya. Pemeriksaan minimalnya ada di `PERILAKU.md`, bagian "Periksa sebelum rilis".
9. Tambahkan aplikasinya ke tabel di atas.

## Wajib ada di setiap aplikasi Lumi

1. Intro pembuka seperti LumiTube dan LumiMusic, dengan logo aplikasinya sendiri (`DESAIN.md`, bagian Gerak).
2. Warna biru yang sama, tema gelap dan terang.
3. Mode Performa dan Seimbang.
4. Cek update di dalam aplikasi, dari GitHub Releases repo ini.
5. Bisa dipakai offline sejauh fungsinya memungkinkan, dengan keterangan yang jelas saat offline.
6. Satu atau dua ciri khas yang kreatif dan sesuai fungsinya (`DESAIN.md`, bagian "Satu keluarga, dengan ciri sendiri").
7. Setelah dibersihkan dari aplikasi terbaru, aplikasi terbuka bersih di halaman pertama paling atas. Data dan pekerjaan pengguna tidak pernah ikut hilang.
8. Tombol "Atur ke default" di Pengaturan, dan nilai bawaan baru yang tidak mengubah pilihan pengguna lama.
9. Semua aturan di `PERILAKU.md` yang sesuai dengan fungsinya, sejak versi pertama.

Berlaku di semua platform: Android, TV, Windows, web, dan lainnya. Kalau salah satunya tidak masuk akal di platform tertentu, sebutkan alasannya di laporan.

## Keamanan

- Repo ini publik. Kunci tanda tangan, kata sandi, token, dan sesi akun tidak pernah di-commit, ditulis di log, atau disebut di balasan. Periksa isi commit sebelum push.
- Semua aplikasi Android memakai kunci yang sama. SHA-256 sertifikat: `391c3d408f9d78642f1f825173bd61a79d1de932d32f177ab3c371e8d89046b0`. Dengan kunci lain, HP menolak pembaruan.
- Kuncinya ada di paket serah terima milik pemilik (`LumiSuite-serah-terima.zip`). Kalau belum dilampirkan saat mau merilis, minta paket itu. Jangan membuat kunci baru.

## Membangun, menguji, merilis

- Build dan emulator berjalan di GitHub Actions (`.github/workflows/`). Alur uji di `tools/smoke.sh` tiap aplikasi.
- Uji dulu di branch terpisah (`lumitube-app`, `lumimusic-app`, atau `<aplikasi>-app`), jangan langsung di `main`. Tiap perbaikan diuji dengan skenario yang dilaporkan pemilik, lalu uji lengkap sebelum rilis. Skenario yang berguna disimpan sebagai `tools/smoke-<nama>.sh`.
- Uji di emulator meniru keadaan pemilik: arah layar, ukuran layar, mode, dan **versi Android** yang sama. Hal yang bergantung pada sistem (jendela kecil, notifikasi, izin, latar belakang) diuji di Android 14 dan 17 (`api-level: "37.0"`); lulus di satu versi bukan bukti untuk yang lain.
- Uji singkat: berkas kosong `tools/fokus` membuat `smoke.sh` hanya menjalankan bagian yang sedang dikerjakan (blok `[ -f tools/fokus ]`). Hapus sebelum uji lengkap dan rilis.
- **Tidak bisa ditiru di emulator** (HyperOS dan merek lain): jangan menebak berulang. Buat aplikasi mencatat tanda dari sistem, minta pemilik menyalinnya, lalu perbaiki dari catatan itu. Contohnya `Notes.kt` dan "Catatan PiP" di Pengaturan, bagian Tentang.
- Rilis: naikkan `version.properties`, tambahkan bagian versi di `CHANGELOG.md`, taruh APK bertanda tangan di `release/`, lalu push ke `main`. Workflow rilis membuat GitHub Release; cocokkan SHA-256-nya dengan APK yang dikirim.
- **TV:** versinya di `LumiTube/tv/version.properties` dan `tv/CHANGELOG.md`, APK-nya `LumiTube/release/LumiTube-TV.apk`. Uji dengan tombol remote di `tools/smoke-tv.sh` (Android TV 9). Kode di `LumiTube/core` dipakai bersama: perbaikan di sana dicatat juga di bagian "Berikutnya" pada `tv/CHANGELOG.md` sampai TV dirilis.
- Kunci Android tidak dipakai untuk Windows. Aplikasi Windows tanpa sertifikat bisa memunculkan peringatan SmartScreen; sampaikan ini ke pemilik.
- **Windows:** kerjakan di cabang `windows-…`. `lumi-windows.yml` membangun, menjalankan kedua aplikasi (`Jalan.kt`), menguji pemasang, lalu menaruh pemasang dan foto layar di cabang `windows-build`. Kalau semua lolos: tulis SHA-256 pemasangnya di `LumiTube/windows/release/SHA256.txt` dan `LumiMusic/windows/release/SHA256.txt`, naikkan versi dan `CHANGELOG.md`, lalu gabungkan ke `main`. `lumi-windows-release.yml` menerbitkan pemasang yang sama persis. Pemasang tidak disimpan di `main` karena besarnya sekitar 75 MB.
- Commit bertanda `[laju]` di cabang `windows-…` hanya mengukur kelancaran (`Laju.kt`). Server uji tidak punya kartu grafis, jadi angkanya untuk membandingkan sebelum dan sesudah. Di komputer pemilik, waktu buka dan penggambarnya tercatat di `%LOCALAPPDATA%\LumiTube\catatan.txt` (baris "laju").
- Kode Android dipakai lagi oleh versi Windows lewat aturan di `build.gradle.kts`-nya. Setelah mengubah kode Android, jalankan juga workflow Windows; ia **tidak** berjalan sendiri kalau yang berubah hanya kode Android. Kalau sebuah aturan tidak cocok lagi, pembangunannya berhenti dan menyebutkannya.
- Aplikasi baru perlu workflow uji dan rilisnya sendiri; contoh dari `lumimusic.yml` dan `lumimusic-release.yml`.
- YouTube menolak pemutaran dari server CI. Pakai berkas contoh di `tools/`, dan sampaikan bahwa streaming, login, dan sinkronisasi harus dicoba di HP pemilik.
