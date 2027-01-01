# Folder api: tempat katalog Anda sendiri

Folder ini berisi `Api.kt` bawaan yang memakai MovieBox (`h5-api.aoneroom.com` dan play/v2 di `officialmoviebox.com`). Selama ada kelas `Api` di sini, seluruh aplikasi (beranda, cari, detail, pemutar, unduhan) memakai katalog itu. Ganti isinya dengan katalog Anda sendiri; kalau folder ini dikosongkan, LumiBox kembali memakai film bebas dari `../free/`. Tidak ada berkas lain yang perlu diubah.

Isi hanya dengan sumber yang berhak Anda pakai: film milik sendiri, server pribadi, atau layanan yang memberi Anda izin dan kunci API.

## Langkahnya

1. Buat `Api.kt` di folder ini.
2. Isi kedelapan fungsinya. Bentuk datanya ada di [`../Catalog.kt`](../Catalog.kt), contoh jadinya di [`../free/FreeFilms.kt`](../free/FreeFilms.kt).
3. Bangun ulang aplikasinya.

```kotlin
package com.vickvam.lumibox.api

import com.vickvam.lumibox.*

class Api : Source {
    override val name = "Katalog saya"

    // Beranda: poster besar di atas, lalu baris-baris di bawahnya
    override suspend fun home() = Home(heroes = listOf(/* Film */), shelves = listOf(Shelf("Sedang ramai", listOf(/* Film */), RowStyle.Ranked)))

    // Tombol "Kategori"
    override suspend fun genres() = listOf("Aksi", "Drama")
    override suspend fun genre(name: String): List<Film> = TODO()

    // Halaman "Baru & Populer"
    override suspend fun fresh(): List<Shelf> = TODO()

    // Halaman cari: sebelum dan sesudah mengetik
    override suspend fun popular(): List<Film> = TODO()
    override suspend fun search(words: String): List<Film> = TODO()

    // Halaman film. Untuk serial, isi juga seasons
    override suspend fun details(id: String): Details = TODO()

    // Alamat videonya, diminta tepat sebelum diputar atau diunduh
    override suspend fun stream(id: String, episode: String?) = Stream(
        videos = listOf(Video("https://…/1080.mp4", 1080), Video("https://…/480.mp4", 480)),   // atau satu HLS: Video("https://…/master.m3u8")
        subtitles = listOf(Subtitle("https://…/id.srt", "id", "Indonesia")),
        intro = Part(35.0, 92.0),      // memunculkan "Lewati Intro"
        credits = 2580.0,              // memunculkan "Episode Berikutnya"
    )
}
```

## Yang perlu diketahui

- Semua fungsi boleh memanggil jaringan. `open(url)` di `../Net.kt` sudah siap dipakai, lengkap dengan batas waktu; jalankan di `withContext(Dispatchers.IO)`.
- Kalau gagal, lempar `IOException("kalimat untuk pengguna")`. Kalimat itu tampil dengan tombol "Coba lagi".
- `Film.id` dan `Episode.id` harus tetap sama dari waktu ke waktu. Daftar Saya, Lanjutkan Menonton, dan unduhan memakainya.
- `Film.age` menentukan yang tampil di profil anak (sampai 7).
- Unduhan hanya untuk berkas utuh (MP4, WebM, MKV). HLS dan DASH bisa diputar, tetapi belum bisa diunduh.
- Hanya `https`. Video berpengaman DRM tidak didukung.
- **Repo ini publik.** Kunci API jangan ditulis di sini. Simpan di luar repo, lalu masukkan saat membangun (misalnya lewat variabel lingkungan dan `buildConfigField`).
