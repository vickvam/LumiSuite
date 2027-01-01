<img src="brand/lumibox-icon.svg" width="96" alt="Logo LumiBox">

# LumiBox

Tempat menonton film dan serial untuk HP Android 8.0 ke atas, saudara dari [LumiTube](../LumiTube) dan [LumiMusic](../LumiMusic). Unduh APK terbaru dari [`release/LumiBox.apk`](release/LumiBox.apk) atau [GitHub Releases](https://github.com/vickvam/LumiSuite/releases) (tag `lumibox-v…`).

LumiBox adalah tampilan, pemutar, dan pengelola koleksi. **Katalog bawaannya memakai MovieBox** lewat [`api/Api.kt`](app/src/main/java/com/vickvam/lumibox/api/Api.kt): beranda, kategori, pencarian, halaman film, episode, dan video MP4 lengkap dengan subtitel. Katalog sendiri bisa dipasang dengan mengganti isi folder [`api`](app/src/main/java/com/vickvam/lumibox/api); selama folder itu kosong, aplikasi memakai 21 film bebas di `free/`.

## Yang bisa dilakukan

- Beranda dengan poster besar, Lanjutkan Menonton, 10 Teratas, kategori, dan topik yang mengikuti selera (termasuk Film Trending di Indonesia); judul topik bisa ditekan untuk melihat semua filmnya
- Topik "Karena Anda menyukai …" dari film yang disukai; film 18+ disembunyikan dan film yang dinilai "Bukan seleraku" beserta yang serupa tidak muncul di saran
- Pencarian, Daftar Saya, penilaian, dan riwayat
- Bahasa Indonesia untuk topik, judul, deskripsi, genre, suasana, dan subtitle yang dipilih sendiri sejak awal
- Halaman film dengan cuplikan tanpa suara, musim, episode, dan film serupa
- Pemutar layar penuh: kecerahan, volume, kecepatan, kualitas, audio dan subtitel, kunci layar, timer tidur, lewati intro, dan episode berikutnya otomatis
- Jendela kecil saat pindah ke aplikasi lain
- Unduhan untuk ditonton tanpa internet, dengan unduhan pintar untuk serial
- Beberapa profil, profil anak, dan kunci PIN
- Video dari penyimpanan HP, dan berkas subtitel sendiri (SRT, VTT, ASS)
- Mode Performa dan Seimbang, tema gelap dan terang

Ciri khasnya: poster memantul di air, kecerahan dan volume yang diisi seperti gelas, dan **Botol hanyut** yang memilihkan satu film sesuai waktu dan suasana.

## Gestur

| Gestur | Yang terjadi |
| --- | --- |
| Tahan poster | Ringkasan film dan pilihannya |
| Tarik halaman film ke bawah | Menutupnya |
| Geser Klip ke atas | Adegan berikutnya (bila katalog menyediakan Klip) |
| Ketuk layar film | Menampilkan atau menyembunyikan tombol |
| Ketuk dua kali di kiri / kanan | Mundur / maju 10 detik, ketuk lagi untuk menambah |
| Geser naik turun di kiri / kanan | Kecerahan / volume |
| Geser ke samping | Mencari posisi |
| Tahan layar | Kecepatan 2× selama ditahan |
| Cubit | Memenuhi layar atau ukuran asli |
| Tarik ke bawah di tengah | Menutup film |
| Tarik garis waktu, lalu jari ke atas | Gambar pada detik itu, lalu gerakan yang lebih halus |

## Memasang katalog sendiri

Ganti isi `Api.kt` di folder `app/src/main/java/com/vickvam/lumibox/api/` dengan kelas `Api` Anda, lalu bangun ulang. Langkah dan contohnya ada di [`api/README.md`](app/src/main/java/com/vickvam/lumibox/api/README.md), bentuk datanya di [`Catalog.kt`](app/src/main/java/com/vickvam/lumibox/Catalog.kt). Pakai hanya sumber yang berhak Anda gunakan.

## Privasi

Profil, daftar, riwayat, dan penilaian hanya tersimpan di HP ini. Aplikasi tidak punya akun atau pelacakan sendiri; katalog MovieBox meminta daftar film dan alamat video ke server MovieBox. PIN menjaga profil dari anggota keluarga lain, bukan enkripsi.

## Membangun

`./gradlew :app:assembleRelease` dengan JDK 21. Lisensi GPL-3.0; komponen dan film ada di [THIRD_PARTY.md](THIRD_PARTY.md).
