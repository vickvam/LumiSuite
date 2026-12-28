<img src="brand/lumimusic-icon.svg" width="96" alt="Logo LumiMusic">

# LumiMusic

Pemutar YouTube Music tanpa iklan untuk HP Android 8.0 ke atas, saudara dari [LumiTube](../LumiTube). Unduh APK terbaru dari [`release/LumiMusic.apk`](release/LumiMusic.apk) atau [GitHub Releases](https://github.com/vickvam/LumiSuite/releases) (tag `lumimusic-v…`).

## Yang bisa dilakukan

- Beranda, suasana, tangga lagu, genre, podcast, dan pencarian YouTube Music
- Radio dari lagu apa pun; lagu serupa menyusul saat antrean habis
- Lirik bertempo dari LRCLIB, dengan cadangan dari YouTube Music
- Beralih antara lagu dan video musiknya
- Unduhan dengan sampul dan lirik, lagu yang baru didengar tersimpan sementara, dan musik dari HP
- Lagu disukai, playlist, album, dan artis di HP, dengan atau tanpa akun
- Equalizer, timer tidur, tempo dan nada, volume disamakan, transisi halus, lewati hening
- Mode Performa dan Seimbang, tema gelap dan terang

## Gestur

| Gestur | Yang terjadi |
| --- | --- |
| Geser pemutar kecil ke samping | Lagu berikutnya atau sebelumnya |
| Tarik pemutar kecil ke atas / ke bawah | Membuka pemutar / menutup musik |
| Geser sampul ke samping | Ganti lagu |
| Ketuk dua kali sisi sampul | Lompat 10 detik |
| Tarik pemutar atau panel ke bawah | Mengecilkan atau menutupnya |
| Ketuk satu baris lirik | Lagu lompat ke baris itu |
| Geser lagu di daftar ke kanan / kiri | Diputar setelah ini / masuk antrean |
| Tahan lagu, album, atau artis | Menu |
| Tarik ≡ atau geser lagu di antrean | Mengubah urutan atau menghapus |

## Privasi

Akun YouTube Music hanya dibaca dan tidak pernah diubah. Sesi masuk, histori, dan koleksi tersimpan di HP ini saja. Judul dan artis lagu dikirim ke LRCLIB saat lirik dibuka atau lagu diunduh.

## Membangun

`./gradlew :app:assembleRelease` dengan JDK 21. Lisensi GPL-3.0; komponen lain ada di [THIRD_PARTY.md](THIRD_PARTY.md). LumiMusic tidak dibuat atau didukung oleh Google.
