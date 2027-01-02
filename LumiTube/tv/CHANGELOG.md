# Perubahan LumiTube TV

## Berikutnya

- LumiTube 2.0.1 di HP membuat PO Token (bukti asal YouTube) di WebView. Android TV tidak punya WebView bawaan, jadi TV tetap memakai jalur lama sampai ada caranya di sana
- Perbaikan di `core`: penolakan (403) tidak pernah menahan layar, juga di TV yang punya WebView; kolom `$stable` tidak lagi dibuang R8

## 2.0.0

- Dikembalikan ke kode sebelum perubahan 2 Januari 2027, yaitu seperti versi 1.0.2. Semua aplikasi LumiTube dan LumiMusic sekarang bernomor sama, mulai dari 2.0.0. Bisa dipasang menimpa versi yang ada tanpa menghapus data

## 1.1.1 — 2 Januari 2027

- Video dan Shorts tetap di pemutar bawaan LumiTube, termasuk saat alamat media ditolak.
- Saat akses ditolak (403), pemutar memberi jeda sebelum mencoba kembali. Dalam mode otomatis, video bisa turun kualitas. Shorts yang gagal dimuat sebelumnya dicoba lagi saat dibuka.
- Jika percobaan ulang gagal, aplikasi menampilkan pesan tanpa membuka pemutar lain.

## 1.1.0

- Aplikasi tidak lagi bisa tertutup sendiri saat pindah ke mode Performa sementara gambar pengganti sedang tampil
- Ombak di garis waktu tidak lagi mulai dari awal saat dijeda dan dilanjutkan
- Dibersihkan dari daftar aplikasi terbaru, video benar-benar berhenti

## 1.0.2

- Video yang alamatnya ditolak YouTube (403) dicarikan alamat lain dengan sendirinya; "Coba lagi" sekarang benar-benar mencoba alamat baru
- Satu video yang ditolak tidak lagi membuat video lain lama dimuat
- Halaman channel: Video, Shorts, Live, dan bagian lain bisa diurutkan dari yang terbaru, terpopuler, atau terlama
- Pencarian di dalam channel, dengan pilihan Video, Shorts, Live, atau Playlist
- Logo di layar utama TV digeser ke tengah; animasi pembuka tanpa tulisan

## 1.0.1

- Video dan Shorts mulai lebih cepat: isinya sudah dimuat saat remote berhenti di atasnya
- Shorts dan Langganan langsung tampil saat aplikasi baru dibuka, dan Shorts lanjut dari yang terakhir
- Ganti kategori selalu mulai dari paling atas dan paling kiri
- Cari langsung membuka keyboard dan selalu mulai kosong
- Tekan Beranda sekali lagi untuk video yang berbeda

## 1.0.0

Versi pertama untuk Android TV dan Google TV, mulai Android 8 (termasuk Android 9).

- Semua bisa diatur dengan remote: tombol arah, OK, dan kembali. Tahan OK untuk menu video
- Beranda, pencarian (juga dengan suara), Shorts, Langganan, Koleksi, dan halaman channel
- Pemutar layar penuh: geser waktu dengan gambar, kualitas sampai 4K, subtitle, segmen, komentar, dan live chat
- Masuk ke YouTube lewat LumiTube di HP tanpa mengetik, atau langsung di TV
- Nonton bersama dengan HP dan TV lain
- Unduhan, mode Performa dan Seimbang, dan cek update otomatis
