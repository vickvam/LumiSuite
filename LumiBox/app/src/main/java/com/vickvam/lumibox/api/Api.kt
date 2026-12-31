package com.vickvam.lumibox.api

import com.vickvam.lumibox.*

class Api : Source {
    override val name = "Katalog saya"

    // Beranda: poster besar di atas, lalu baris-baris di bawahnya
    override suspend fun home() = Home(heroes = listOf(Film("uji", "Film dari Api", about = "Katalog sendiri", minutes = 3)), shelves = listOf(Shelf("Sedang ramai", listOf(Film("uji", "Film dari Api", about = "Katalog sendiri", minutes = 3)), RowStyle.Ranked)))

    // Tombol "Kategori"
    override suspend fun genres() = listOf("Aksi", "Drama")
    override suspend fun genre(name: String): List<Film> = TODO()

    // Halaman "Baru & Populer"
    override suspend fun fresh(): List<Shelf> = emptyList()

    // Halaman cari: sebelum dan sesudah mengetik
    override suspend fun popular(): List<Film> = listOf(Film("uji", "Film dari Api", about = "Katalog sendiri", minutes = 3))
    override suspend fun search(words: String): List<Film> = TODO()

    // Halaman film. Untuk serial, isi juga seasons
    override suspend fun details(id: String): Details = Details(Film("uji", "Film dari Api", about = "Katalog sendiri", minutes = 3))

    // Alamat videonya, diminta tepat sebelum diputar atau diunduh
    override suspend fun stream(id: String, episode: String?) = Stream(
        videos = listOf(Video("https://archive.org/download/coffee-run/Coffee%20Run.mp4", 1080), Video("https://…/480.mp4", 480)),   // atau satu HLS: Video("https://…/master.m3u8")
        subtitles = listOf(Subtitle("https://…/id.srt", "id", "Indonesia")),
        intro = Part(35.0, 92.0),      // memunculkan "Lewati Intro"
        credits = 2580.0,              // memunculkan "Episode Berikutnya"
    )
}
