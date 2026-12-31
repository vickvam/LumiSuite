<img src="../brand/lumimusic-icon.svg" width="96" alt="Logo LumiMusic">

# LumiMusic untuk Windows

YouTube Music tanpa iklan di komputer, saudara dari [LumiMusic di HP](../).

## Memasang

1. Unduh `LumiMusic-Windows-….exe` dari [GitHub Releases](https://github.com/vickvam/LumiSuite/releases) (tag `lumimusic-windows-v…`), lalu buka. Tidak perlu izin administrator.
2. Windows bisa menampilkan "Windows protected your PC", karena pemasangnya belum bersertifikat berbayar. Pilih **More info**, lalu **Run anyway**. Sidik jari SHA-256 tiap versi ada di [`release/SHA256.txt`](release/SHA256.txt).

Untuk Windows 10 versi 1809 ke atas, 64-bit. Masuk ke akun memakai WebView2, yang sudah ada di Windows 11 dan umumnya di Windows 10.

Versi baru dicek saat aplikasi dibuka. Data tetap ada setelah diperbarui.

## Yang bisa dilakukan

- Beranda, suasana, tangga lagu, genre, podcast, artis, dan pencarian
- Antrean, radio, ulangi, dan acak seperti di HP
- Lirik per kata, juga di jendela kecil yang muncul sendiri saat Anda membuka aplikasi lain
- Beralih antara lagu dan videonya
- Unduhan dengan sampul dan lirik, dengan salinan di folder `Musik\LumiMusic`. Lagu yang baru didengar tersimpan sementara
- Lagu dari folder Musik komputer
- Equalizer, bass, tempo dan nada, volume disamakan, transisi halus, dan timer tidur
- Masuk lewat halaman Google; akun hanya dibaca
- Dengar bersama, juga dengan HP
- Mode Performa dan Seimbang, tema gelap dan terang

## Pintasan

| Tombol | Yang terjadi |
| --- | --- |
| Spasi atau K | Putar atau jeda |
| ← → | Lompat 5 detik |
| Ctrl+← Ctrl+→ | Lagu sebelumnya, berikutnya |
| ↑ ↓ | Volume |
| N | Buka atau kecilkan pemutar |
| Y | Lirik |
| L | Suka |
| S, R, M | Acak, ulangi, bisu |
| / atau Ctrl+F | Cari |
| Ctrl+V | Buka tautan YouTube Music yang disalin |
| Esc atau Alt+← | Kembali |
| F5 | Muat ulang |
| Klik kanan | Menu lagu, album, atau artis |

## Yang berbeda dari versi HP

Tautan YouTube Music tidak bisa otomatis terbuka di LumiMusic; salin lalu tekan Ctrl+V. Pencarian suara dan lewati hening belum ada.

## Data

Pengaturan, koleksi, unduhan, dan sesi masuk ada di `%LOCALAPPDATA%\LumiMusic`. Sesinya dikunci dengan akun Windows Anda. Judul, artis, album, dan durasi dikirim ke BetterLyrics dan LRCLIB saat lirik dibuka.

## Membangun

Dari `LumiTube/windows`, di Windows, dengan JetBrains Runtime 21 dan Inno Setup: `bash tools/siapkan.sh`, lalu `bash tools/kemas.sh`. LumiTube dan LumiMusic dibangun bersama karena dasarnya sama (`dasar/`). Logika aplikasi diambil dari kode Android saat dibangun, lalu disesuaikan dengan aturan di `build.gradle.kts`; kalau kode Android berubah dan sebuah aturan tidak cocok lagi, pembangunan berhenti dan menyebutkannya.

Lisensi GPL-3.0; komponen lain ada di [PIHAK-KETIGA.md](../../LumiTube/windows/tools/PIHAK-KETIGA.md). LumiMusic tidak dibuat atau didukung oleh Google.
