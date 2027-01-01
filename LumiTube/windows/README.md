<img src="../brand/lumitube-icon.svg" width="96" alt="Logo LumiTube">

Mulai 1.1.1, video dan Shorts tetap memakai pemutar LumiTube saat alamat media ditolak. Gunakan Coba lagi untuk memuat ulang.

# LumiTube untuk Windows

YouTube tanpa iklan di komputer, saudara dari [LumiTube di HP](../).

## Memasang

1. Unduh `LumiTube-Windows-….exe` dari [GitHub Releases](https://github.com/vickvam/LumiSuite/releases) (tag `lumitube-windows-v…`), lalu buka. Tidak perlu izin administrator.
2. Windows bisa menampilkan "Windows protected your PC", karena pemasangnya belum bersertifikat berbayar. Pilih **More info**, lalu **Run anyway**. Sidik jari SHA-256 tiap versi ada di [`release/SHA256.txt`](release/SHA256.txt).

Untuk Windows 10 versi 1809 ke atas, 64-bit. Masuk ke akun memakai WebView2, yang sudah ada di Windows 11 dan umumnya di Windows 10.

Versi baru dicek saat aplikasi dibuka. Data tetap ada setelah diperbarui.

## Yang bisa dilakukan

- Beranda, Shorts, langganan, channel, pencarian, dan komentar
- Video sampai kualitas aslinya, subtitle, kecepatan, bab, lewati segmen sponsor, dan timer tidur
- Playlist: lanjut sendiri, ulangi semua atau satu, acak, dan geser "=" untuk mengubah urutan
- Jendela kecil yang muncul sendiri saat Anda membuka aplikasi lain, juga untuk Shorts; mode lebar, dan layar penuh
- Unduhan yang bisa ditonton offline, dengan salinan MP4 di folder `Video\LumiTube`
- Masuk lewat halaman Google dengan sinkronisasi, atau dipakai tanpa akun
- Nonton bersama, juga dengan HP
- Mode Performa dan Seimbang, tema gelap dan terang

## Pintasan

| Tombol | Yang terjadi |
| --- | --- |
| Spasi atau K | Putar atau jeda |
| ← → / J L | Lompat 5 / 10 detik |
| ↑ ↓ | Volume; di Shorts: sebelumnya dan berikutnya |
| 0 sampai 9 | Lompat ke 0% sampai 90% |
| F atau F11 | Layar penuh |
| T | Mode lebar |
| P | Jendela kecil |
| C | Subtitle |
| M | Bisu |
| Shift+N, Shift+P | Video berikutnya, sebelumnya |
| Shift+, dan Shift+. | Lebih lambat, lebih cepat |
| / atau Ctrl+F | Cari |
| Ctrl+V | Buka tautan YouTube yang disalin |
| Esc atau Alt+← | Kembali |
| F5 | Muat ulang |
| Klik kanan | Menu video |

## Yang berbeda dari versi HP

Tautan YouTube tidak bisa otomatis terbuka di LumiTube, karena Windows menyerahkannya ke browser. Salin tautannya lalu tekan Ctrl+V. Pencarian suara, sambungan ke TV, dan lewati bagian hening belum ada.

## Data

Pengaturan, histori, unduhan, dan sesi masuk ada di `%LOCALAPPDATA%\LumiTube`. Sesinya dikunci dengan akun Windows Anda.

## Membangun

Dari `LumiTube/windows`, di Windows, dengan JetBrains Runtime 21 dan Inno Setup: `bash tools/siapkan.sh`, lalu `bash tools/kemas.sh`. LumiTube dan LumiMusic dibangun bersama karena dasarnya sama (`dasar/`). Logika aplikasi diambil dari kode Android saat dibangun, lalu disesuaikan dengan aturan di `build.gradle.kts`; kalau kode Android berubah dan sebuah aturan tidak cocok lagi, pembangunan berhenti dan menyebutkannya.

Lisensi GPL-3.0; komponen lain ada di [PIHAK-KETIGA.md](tools/PIHAK-KETIGA.md). LumiTube tidak dibuat atau didukung oleh Google.
