# Riwayat LumiAssistant (HP)

## 1.0.5

- **Halaman Perubahan ditata ulang.** File yang belum dikirim dan semua kiriman ke GitHub sejak proyek dimulai, lengkap dengan isi perubahannya. Yang terakhir dilihat langsung tampil.
- Langkah build menyebut yang sedang ditunggu dan sudah berapa menit, misalnya uji di emulator setelah rilisnya terbit.
- Mesin cloud selalu memakai versi terbaru. Sebelumnya bisa terpanggil sebelum pembaruannya terpasang.
- Nama AI tetap tampil saat ia sedang mengerjakan langkah.
- Windows: kedipan ikon di bilah tugas langsung dihentikan, dan sebabnya dicatat.

## 1.0.4

- **Lampiran tanpa batas ukuran.** Yang membatasi hanya ruang penyimpanan. Beberapa file bisa dipilih sekaligus, dan file panjang dibaca AI bagian demi bagian.
- **Folder perangkat juga terbaca di proyek Cloud**, selama aplikasi terbuka. Di PC, menyebut path seperti `D:\Contoh` langsung menawarkan izin membaca foldernya.
- **Pesan di Work bisa diedit.** Pilih file proyeknya tetap, atau ikut kembali ke sebelum pesan itu.
- Nama AI tampil sekali untuk pesan yang berurutan.
- Langkah build menampilkan kemajuan dan hasilnya, tidak lagi tertulis menunggu setelah selesai. Mesin cloud yang terputus dipanggil lagi.
- Perintah yang berjalan tetapi berakhir dengan kode selain 0 tidak lagi ditandai gagal, dan judulnya menjelaskan isinya. Skrip panjang di Windows bisa dijalankan.

## 1.0.3

- **ZIP, RAR, 7z, dan tar terbaca.** Lampirkan, dan AI langsung melihat isinya dan membaca file di dalamnya. Di Work bisa juga dibongkar ke proyek. Word, Excel, dan PowerPoint ikut terbaca.
- **Folder perangkat.** Pilih folder HP atau PC yang boleh dibaca AI, di Pengaturan atau lewat tombol +. Hanya membaca: isinya tidak bisa diubah, dipindah, atau dihapus.
- Chat baru selalu mulai kosong saat aplikasi dibuka.
- Chat dan proyek yang dihapus langsung hilang dan tidak muncul lagi.

## 1.0.2

- **Ulangi jawaban**, dengan model yang sama atau model lain.
- **Edit pesan** yang sudah dikirim, lalu AI menjawab ulang dari situ.
- **Pencarian web lebih kuat.** Pencarian bawaan penyedia dicoba dulu, juga untuk penyedia lain. Cadangannya Bing dan Google News, tanpa kunci.
- Kalau pencarian gagal, AI bilang gagal dan tidak menyimpulkan "tidak ada". Saran memasang Tavily muncul di chat.
- Pemakaian token terlihat di menu chat, dan nama chat atau proyek bisa diganti dari dalamnya.
- Tombol model tidak lagi mepet dengan tombol kirim. Nama yang panjang dipotong di tengah, dan tertulis utuh di atas chat.
- Hasil langkah turun ke baris berikutnya, tidak terpotong.

## 1.0.1

- **Chat dan Work terpisah.** Aplikasi langsung terbuka di Chat: obrolan biasa yang santai, tanpa GitHub. Work untuk proyek sampai rilis. Riwayat Tanya pindah ke Chat.
- **Ganti model di tengah chat**, dan obrolannya tetap nyambung. Nama model tertulis di tiap jawaban.
- **Lanjutkan di Work** mengubah obrolan menjadi proyek, dengan isinya ikut dibawa.
- **Ganti model anggota tim** di tengah proyek, lewat Tim dan pemakaian.
- **Menu /** di kolom pesan untuk memanggil plugin atau skill, misalnya /rea.
- Tiap skill punya saklar, termasuk yang bawaan. Halaman Plugin lebih jelas dan ringkas.
- AI tahu nama modelnya sendiri, dan nama itu terlihat di Work.
- Tombol ke bawah tidak lagi menutupi jawaban, dan logo di halaman kosong sama tinggi di semua tab.
- Penjelasan langganan Claude lebih mudah dipahami.

## 1.0.0

Versi pertama.

- **Tim AI** sampai 5 model per proyek. Ketua wajib, peran lain bebas. Tiap model punya effort dan instruksi `.md` sendiri; susunannya bisa disimpan sebagai template.
- **Papan tugas** dibuat Ketua. Rekan bekerja bersamaan di salinan proyek masing-masing, lalu hasilnya digabung.
- **Mode Cloud:** proyek dikerjakan mesin GitHub Actions di repo Anda dan tetap jalan saat HP mati.
- **Push, build, dan rilis** otomatis. Build yang gagal dibaca dan diperbaiki. Rilis masuk saluran coba, bisa dijadikan stabil atau ditarik.
- **AI apa pun:** API key Claude, OpenAI, DeepSeek, Gemini, OpenRouter, dan lainnya, atau langganan ChatGPT. Langganan Claude lewat mode Cloud.
- Jenis masukan dan keluaran tiap model terdeteksi: teks, gambar, atau file.
- Mode rencana, titik balik, sela di tengah jalan, dan pesan ke AI tertentu.
- Lampiran foto, file, dan kamera, dengan coretan bernomor.
- Skill, server MCP lewat alamat, dan plugin dari GitHub.
- Tanya cepat, pencarian dan ekspor riwayat, laporan akhir dengan foto hasil uji.
- Penjaga rahasia menahan push yang berisi kunci atau kata sandi.
