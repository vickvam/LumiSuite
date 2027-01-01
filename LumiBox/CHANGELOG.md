# Riwayat perubahan LumiBox

## 1.2.0

- Video tidak lagi ditolak dengan "Server menolak video ini": alamat yang sudah lama dari server MovieBox diminta ulang sampai baru, dan video VIP ikut diputar
- Subtitle bahasa Indonesia sekarang diminta dan dipilih sendiri sejak awal, termasuk subtitle yang diberi kode `in_id` oleh MovieBox
- Judul topik, judul film, deskripsi, genre, dan suasana tampil dalam bahasa Indonesia
- Beranda punya topik "Film Trending di Indonesia"; semua judul topik bisa ditekan untuk membuka daftar filmnya
- Topik "Karena Anda menyukai …" dibuat dari film yang Anda sukai; film yang dinilai "Bukan seleraku" beserta film bergenre serupa tidak lagi muncul di saran dan daftar serupa
- Film dan serial 18+ tidak ditampilkan lagi
- Tab Klip serta Baru & Populer dihapus; sekarang hanya Beranda dan Saya
- Halaman pencarian tidak lagi menampilkan "Paling banyak dicari"

## 1.1.1

- Alamat video sekarang diminta lewat beberapa host MovieBox; kalau satu host diblokir atau tidak menjawab di jaringan Anda, host lain dicoba sendiri
- Katalog juga pindah host sendiri bila host biasanya tidak menjawab
- Permintaan video diulang sekali secara otomatis, jadi gangguan sesaat tidak lagi memunculkan "MovieBox belum memberi video. Coba lagi."
- Klip memuat dan memutar videonya sendiri, dengan satu percobaan ulang otomatis; kalau tetap gagal ada keterangan dan ketukan untuk mencoba lagi
- Permintaan cuplikan yang dibatalkan tidak lagi bisa mengganggu pemutaran film yang dipilih

## 1.1.0

Katalog bawaan sekarang memakai MovieBox.

- Beranda, kategori, Baru & Populer, pencarian, halaman film dan serial mengambil katalog MovieBox
- Video diambil lewat play/v2 terenkripsi MovieBox: MP4 penuh sampai 1080p, bukan klip contoh, dengan subtitel SRT berbahasa Indonesia dan bahasa lain
- Permintaan memakai mode samaran: token pengunjung dibuat sendiri, header dan sidik jari mengikuti aplikasi resmi, dan alamat video diminta tepat sebelum diputar
- Katalog sendiri tetap bisa dipasang dengan mengganti `api/Api.kt`; 21 film bebas tetap tersedia lewat `free/FreeFilms.kt`

## 1.0.0

Rilis pertama.

- Beranda, Klip, Baru & Populer, pencarian, kategori, halaman film dan serial
- Pemutar layar penuh dengan gestur, kunci layar, kecepatan, kualitas, audio dan subtitel, lewati intro, dan episode berikutnya
- Jendela kecil, unduhan, profil dengan PIN, dan profil anak
- Botol hanyut: satu film sesuai waktu dan suasana
- 21 film dan serial bebas sebagai isi awal; katalog sendiri dipasang lewat folder `api`
