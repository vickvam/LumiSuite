# Perubahan

## 2.0.3 — 2 Januari 2027

- Aplikasi tidak lagi membeku saat video ditekan atau saat YouTube menolak alamat video (403): token dibuat dan dibuang tanpa menahan layar
- Shorts tidak lagi menutup aplikasi (NoSuchFieldError `$stable`)
- Akun YouTube tidak lagi ikut keluar saat token diganti
- Pembuatan token dibatasi waktunya; lewat dari itu, video dicari lewat jalur lain

## 2.0.2 — 2 Januari 2027

- PO Token kini memakai kode Flow apa adanya (GPL-3.0): token pemutar dibuat dari tantangan halaman YouTube sendiri (terikat visitor dan versi klien halaman), token streaming diikat ke 11 karakter visitor id. Inilah yang membuat video dan lagu diputar sampai habis tanpa galat 403
- Shorts tidak lagi menutup paksa aplikasi: WebView pemecah kini menangani renderer yang mati, jadi aplikasi tetap jalan dan memakai jalur lain

## 2.0.1 — 2 Januari 2027

- Pemutaran tidak lagi ditolak YouTube di tengah jalan. Aplikasi kini membuat PO Token (bukti asal) di WebView-nya sendiri, dari tantangan YouTube, lalu meminta alamat video lewat pemutar web YouTube dengan token itu. Inilah yang membuat video tidak berhenti dengan galat 403 setelah semenit
- Token dipakai ulang sampai kedaluwarsa; kalau YouTube menolaknya, token baru dibuat dan alamat dicari lagi dari tempat terakhir
- Jalur lama (visionOS, TV, embedded, NewPipe) tetap ada sebagai cadangan, jadi video yang tadinya bisa diputar tetap bisa

## 2.0.0

- Dikembalikan ke kode sebelum perubahan 2 Januari 2027, yaitu seperti versi 1.3.9. Semua aplikasi LumiTube dan LumiMusic sekarang bernomor sama, mulai dari 2.0.0. Bisa dipasang menimpa versi yang ada tanpa menghapus data

## 1.4.1 — 2 Januari 2027

- Video dan Shorts tetap di pemutar bawaan LumiTube, termasuk saat alamat media ditolak.
- Saat akses ditolak (403), pemutar memberi jeda sebelum mencoba kembali. Dalam mode otomatis, video bisa turun kualitas. Shorts yang gagal dimuat sebelumnya dicoba lagi saat dibuka.
- Jika percobaan ulang gagal, aplikasi menampilkan pesan tanpa membuka pemutar lain.

## 1.3.9

- Gambar dalam gambar saat membuka aplikasi terbaru di HP Xiaomi, POCO, dan Redmi: diminta sebelum HyperOS menjeda aplikasi

## 1.3.8

- Gambar dalam gambar muncul begitu aplikasi terbaru dibuka, juga di Android 17 dan merek HP yang tidak mengirim tandanya
- Gambar dalam gambar juga muncul saat keluar dengan tombol Kembali, dan saat video ada di pemutar kecil
- "Catatan PiP" di Pengaturan, bagian Tentang: salin dan kirim kalau jendela kecil tidak muncul di HP Anda

## 1.3.7

- Layar HP tetap menyala selama video atau Shorts diputar, juga di jendela kecil. Kalau dijeda, HP kembali memakai waktu layarnya sendiri. Bisa dimatikan di Pengaturan: "Layar tetap menyala"

## 1.3.6

- Gambar dalam gambar muncul juga saat pindah langsung ke aplikasi lain, lewat aplikasi terbaru atau geseran di tepi bawah, tanpa menekan Home dulu
- Pengaturan bawaan baru untuk pemasangan baru: 720p juga di data seluler, dan menutup jendela kecil ikut menutup aplikasi. Pengaturan yang sudah ada tidak berubah
- Tombol "Atur ke default" di Pengaturan, dengan daftar yang akan berubah. Akun, koleksi, histori, dan unduhan tidak ikut berubah
- Aplikasi tidak lagi bisa tertutup sendiri saat pindah ke mode Performa sementara gambar pengganti sedang tampil

## 1.3.5

- Layar penuh: menu pengaturan jadi kecil di sisi kanan. Semua isinya terlihat tanpa menggulir, dan bilah HP tidak ikut muncul. Pilihan kualitas, kecepatan, timer, dan unduh juga ringkas

## 1.3.4

- Video yang dijeda tidak muncul lagi setelah LumiTube dibersihkan dari aplikasi terbaru lalu dibuka kembali; yang tampil adalah Beranda paling atas
- Ombak di garis waktu tidak lagi mulai dari awal saat dijeda, diputar lagi, atau keluar dari layar penuh; ombaknya melandai lalu melanjutkan

## 1.3.3

- Playlist lanjut sendiri ke video berikutnya, juga saat "Putar otomatis" dimatikan
- Daftar putar di bawah video seperti di YouTube: posisi video, ulangi (semua atau satu video), acak, dan geser "=" untuk mengubah urutan
- Selama playlist diputar, yang muncul hanya video dari playlist itu. Setelah video terakhir, pemutaran berhenti atau kembali ke awal bila ulangi menyala
- Menutup LumiTube dari daftar aplikasi terbaru sekarang menghentikan video dan menghapus notifikasinya

## 1.3.2

- Komentar Shorts terbuka di bawah video: videonya mengecil ke atas dan tetap berputar. Tarik ke bawah untuk menutupnya
- Halaman channel: Video, Shorts, Live, dan bagian lain bisa diurutkan dari yang terbaru, terpopuler, atau terlama
- Pencarian di dalam channel, dengan pilihan Video, Shorts, Live, atau Playlist
- Video yang alamatnya ditolak YouTube (403) dicarikan alamat lain dengan sendirinya
- Animasi pembuka tanpa tulisan
- Shorts bisa diputar di jendela kecil saat Anda keluar dari aplikasi, dengan tombol jeda serta Short sebelumnya dan berikutnya

## 1.3.1

- Layar penuh: usapan dari tepi layar untuk notifikasi atau tombol navigasi HP tidak lagi menggeser waktu atau menutup layar penuh
- Tarik ke bawah di Beranda dan Shorts memberi video yang berbeda dari sebelumnya
- Shorts bisa diperbesar dan diperkecil dengan dua jari
- Kolom pesan di Nonton bersama tidak lagi tertutup menu
- Langganan dan Shorts langsung tampil saat aplikasi baru dibuka

## 1.3.0

- Masuk di TV: kirim sesi YouTube Anda ke LumiTube di TV lewat Wi-Fi yang sama, tanpa mengetik

## 1.2.2

- Layar penuh pada siaran langsung punya tombol untuk membuka obrolan live di samping video
- Animasi pembuka: garis abu-abu tidak lagi tampak di belakang ombak

## 1.2.1

- Animasi pembuka: tetes air yang mengalir menjadi ombak
- Titik tiga pada video di dalam playlist sekarang berisi "Hapus dari playlist"
- Akun YouTube disinkronkan setiap kali aplikasi dibuka. Yang Anda hapus di LumiTube tidak muncul lagi
- Versi baru dicek setiap kali aplikasi dibuka, dan Anda bisa memilih memasangnya atau lain kali
- Suara pratinjau dan Shorts berhenti saat video lain dibuka atau aplikasi diminimalkan

## 1.2.0

**Shorts**
- Gambar tampil dalam ukuran aslinya, tidak ditarik
- Garis waktu bisa digeser, dan bergelombang di mode Seimbang
- Hapus layar punya tombol untuk kembali; ketukan di layar menjeda dan memutar
- Shorts yang macet dimuat ulang sendiri, dan foto profil lebih jarang kosong
- Tagar bisa ditekan
- Menu Laporkan dihapus

**Memutar video**
- Mulai lebih cepat, tanpa kilatan thumbnail di awal
- Siaran langsung memakai jalur baru, lengkap dengan obrolan live
- Pilihan unduh siaran dari awal atau dari detik ini
- Gambar segmen yang tajam
- Waktu dan judul segmen di deskripsi sejajar

**Playlist dan unduhan**
- Simpan video dan Shorts ke playlist, atau buat playlist baru
- Ubah urutan dengan menahan dan menggeser tombol "="
- Saran dan playlist terkait terpisah di bawah daftar
- Pilih semua atau centang beberapa untuk diunduh, dihapus, atau dikeluarkan
- Unduhan bisa dibatalkan
- Hasil unduhan masuk juga ke galeri (bisa dimatikan di Pengaturan)

**Lainnya**
- Beranda, Langganan, dan Koleksi terbuka dari paling atas setiap kali tabnya ditekan
- Geser ke kiri atau kanan untuk berpindah kategori di beranda, pencarian, dan channel
- Tanda LIVE di foto profil channel yang sedang siaran
- Tanda kecil saat offline, juga di jendela kecil, dan semuanya dimuat lagi sendiri saat internet kembali
- Pencarian mengulang sendiri kalau ditolak YouTube
- Baris tab channel menyatu dengan latarnya

## 1.1.0

**Menonton**
- Pemutaran lebih tahan sendat: cadangan video lebih besar, dan kualitas turun sendiri kalau jaringan atau HP kewalahan
- Selalu memakai suara asli, bukan sulih suara
- Terjemahan otomatis ke Indonesia untuk video yang tidak punya subtitle Indonesia
- Jalur pemutaran baru untuk video anak-anak
- Siaran langsung bertanda LIVE dan bisa direkam, dari awal atau dari detik itu
- Deskripsi dan komentar terbuka di bawah video, lengkap dengan segmen bergambar, transkrip, dan garis balasan
- Garis abu-abu tidak lagi tampil di bawah ombak

**Shorts** (dulu Riak)
- Beberapa Shorts disiapkan lebih dulu supaya usapan langsung main
- Menu titik tiga: deskripsi, hapus layar, teks, kualitas, tidak tertarik, jangan rekomendasikan channel, laporkan, dan kirim masukan
- Rak Shorts di beranda, pencarian, channel, dan histori

**Menjelajah**
- Video di beranda dan pencarian main tanpa suara saat Anda berhenti menggulir
- Halaman channel dengan Beranda, Video, Shorts, Live, Playlist, dan Postingan, serta tautan bio yang bisa dibuka
- Pencarian dengan pilihan jenis, segmen, playlist, dan channel. Kembali dari channel membuka lagi hasil pencarian
- Histori per hari dengan pencarian dan pilihan jenis
- Tab Langganan menampilkan video terbaru lagi
- Tanda "Khusus pelanggan" pada video khusus anggota
- Unduh semua untuk playlist

**Baru**
- Cek update tetap jalan saat GitHub membatasi permintaan dari jaringan seluler
- Nonton bersama lewat kode ruang, dengan obrolan
- Tautan YouTube bisa dibuka langsung di LumiTube (aktifkan di Pengaturan)
- Pilihan menutup aplikasi bersama jendela kecil
- Ikon yang lebih rapi

## 1.0.0

- Rilis pertama LumiTube
- Menonton tanpa iklan, unduhan offline, dan Riak untuk video pendek
- Masuk ke YouTube lewat WebView dengan sinkronisasi otomatis
- Mode Performa dan Seimbang
- Cek update langsung dari pengaturan
