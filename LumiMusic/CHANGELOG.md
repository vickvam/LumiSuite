# Perubahan

## 2.0.3 — 2 Januari 2027

- Aplikasi tidak lagi membeku saat lagu ditekan atau lama memuat: token dibuat dan dibuang tanpa menahan layar
- Akun YouTube tidak lagi ikut keluar saat token diganti
- Pembuatan token dibatasi waktunya; lewat dari itu, lagu dicari lewat jalur lain

## 2.0.2 — 2 Januari 2027

- PO Token kini memakai kode Flow apa adanya (GPL-3.0), sama seperti LumiTube 2.0.2: token pemutar dari tantangan halaman YouTube sendiri, token streaming diikat ke 11 karakter visitor id. Lagu diputar sampai habis tanpa galat 403

## 2.0.1 — 2 Januari 2027

- Lagu tidak lagi ditolak YouTube di tengah jalan. Aplikasi kini membuat PO Token (bukti asal) di WebView-nya sendiri dari tantangan YouTube, lalu meminta alamat lagu lewat pemutar web YouTube dengan token itu
- Kalau YouTube menolak tokennya, token baru dibuat dan alamat dicari lagi dari tempat terakhir
- Jalur lama (visionOS, TV, embedded, NewPipe) tetap ada sebagai cadangan

## 2.0.0

- Dikembalikan ke kode sebelum perubahan 2 Januari 2027, yaitu seperti versi 1.1.10. Semua aplikasi LumiTube dan LumiMusic sekarang bernomor sama, mulai dari 2.0.0. Bisa dipasang menimpa versi yang ada tanpa menghapus data

## 1.2.1 — 2 Januari 2027

- Lagu dan video musik tetap di pemutar bawaan LumiMusic, termasuk saat alamat media ditolak.
- Jika percobaan ulang gagal, aplikasi menampilkan pesan tanpa membuka pemutar lain.

## 1.1.10

- Equalizer yang dinaikkan sekarang benar-benar menambah kencang. Sebelumnya memakai equalizer bawaan Android, yang menurunkan volume seluruh lagu saat slidernya dinaikkan
- Hasil equalizer sama di semua merek HP, dan menggeser slider tidak menimbulkan bunyi klik
- Pengaturan equalizer Anda tetap; suaranya bisa terdengar lebih kencang dari sebelumnya

## 1.1.9

- Lirik mengambang saat membuka aplikasi terbaru di HP Xiaomi, POCO, dan Redmi: diminta sebelum HyperOS menjeda aplikasi

## 1.1.8

- Lirik mengambang muncul begitu aplikasi terbaru dibuka, juga di Android 17 dan merek HP yang tidak mengirim tandanya
- Lirik mengambang juga muncul saat keluar dengan tombol Kembali
- "Catatan PiP" di Pengaturan, bagian Tentang: salin dan kirim kalau jendela kecil tidak muncul di HP Anda

## 1.1.7

- Layar HP tetap menyala selama lagu diputar, juga di jendela kecil. Kalau dijeda, HP kembali memakai waktu layarnya sendiri. Bisa dimatikan di Pengaturan: "Layar tetap menyala"

## 1.1.6

- Lirik mengambang muncul juga saat pindah langsung ke aplikasi lain, lewat aplikasi terbaru atau geseran di tepi bawah, tanpa menekan Home dulu
- Pengaturan bawaan baru untuk pemasangan baru: radio setelah playlist dan lirik mengambang aktif. Pengaturan yang sudah ada tidak berubah
- Tombol "Atur ke default" di Pengaturan, dengan daftar yang akan berubah. Akun, koleksi, histori, dan unduhan tidak ikut berubah

## 1.1.5

- Radio diatur dari Pengaturan saja, dengan dua pilihan: setelah satu lagu, dan setelah playlist atau album. Kalau mati, musik berhenti setelah lagu terakhir. Tombol Radio di pemutar dihapus
- Tombol Unduh menampilkan kemajuan, dan langsung berubah menjadi Terunduh atau kembali ke Unduh saat dihapus. Unduhan yang sedang berjalan bisa dibatalkan

## 1.1.4

- Lagu yang dijeda tidak muncul lagi setelah LumiMusic dibersihkan dari aplikasi terbaru atau ditutup lewat jendela kecil, lalu dibuka kembali; yang tampil adalah Beranda paling atas
- Ombak di pemutar tidak lagi mulai dari awal saat dijeda, diputar lagi, atau setelah menutup lirik; ombaknya melandai lalu melanjutkan

## 1.1.3

- Ulangi semua: setelah lagu terakhir, playlist atau album kembali ke lagu pertama. Radio tidak lagi menambah lagu selama pengulangan menyala, dan lagu tambahannya dikeluarkan dari antrean
- Playlist panjang diputar dan diulang seluruhnya, bukan hanya bagian yang sudah termuat

## 1.1.2

- Lagu unduhan juga disimpan di folder Music/LumiMusic: muncul di manajer file dan bisa diputar aplikasi lain, lengkap dengan judul, artis, sampul, dan lirik. Bisa dimatikan di Pengaturan
- Tombol Pilih di album dan daftar: centang beberapa lagu untuk diunduh, dihapus unduhannya, atau disimpan ke playlist

## 1.1.1

- Animasi lirik baru: cahaya mengalir halus dari huruf ke huruf, tanpa lingkaran di belakang kata
- Menutup jendela kecil (PiP) menghentikan musik dan menutup aplikasi; bisa dimatikan di Pengaturan
- Sampul di pemutar selalu tajam
- Saat memutar satu lagu, tombol ulangi hanya punya dua pilihan: mati dan ulangi lagu ini

## 1.1.0

- Lagu yang ditolak YouTube (403) atau memuat terus dicarikan jalur lain dengan sendirinya, juga di tengah lagu
- Tombol Video di pemutar berfungsi
- Lirik bergerak per kata, dan bisa mengambang di jendela kecil saat Anda membuka aplikasi lain (nyalakan di Pengaturan)
- Dengar bersama: satu ruang, lagu yang sama, dengan obrolan
- Beranda: kategori "Untuk Anda", dan geser ke samping untuk berpindah kategori
- Daftar yang digeser ke samping selalu berhenti rapi
- Tombol tutup di pemutar kecil
- Pengaturan baru: buka tautan YouTube Music di LumiMusic, dan batas simpanan lagu yang didengar sampai 20 GB

## 1.0.0

Rilis pertama LumiMusic: YouTube Music tanpa iklan, dengan gaya air LumiTube.

- Beranda dengan suasana, Sering Anda putar, Jelajah, tangga lagu, dan genre
- Cari lagu, video, album, artis, dan playlist, juga dengan suara atau tautan
- Pemutar yang airnya naik mengikuti lagu, dengan antrean, lirik bertempo, lagu terkait, dan pilihan Lagu atau Video
- Radio otomatis, unduhan untuk offline, musik dari HP, dan playlist sendiri
- Equalizer, timer tidur, tempo dan nada, volume yang disamakan, dan transisi halus
- Masuk ke YouTube Music untuk membawa koleksi Anda; akun hanya dibaca
- Cek update dari GitHub
