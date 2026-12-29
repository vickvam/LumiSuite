# Perilaku aplikasi Lumi

Untuk Claude: semua butir di sini berasal dari revisi pemilik di LumiTube dan LumiMusic. **Penuhi sejak versi pertama, jangan menunggu pemilik menemukannya lagi.** Lewati butir yang memang tidak ada fungsinya di aplikasi itu. Desain ada di `DESAIN.md`; berkas ini tentang cara aplikasi bekerja.

Inti keinginan pemilik: aplikasi terasa seperti aplikasi aslinya, halus, tidak pernah macet tanpa penjelasan, dan benar-benar berhenti saat ditutup.

## Buka, tutup, dan latar belakang

- Dibersihkan dari aplikasi terbaru berarti selesai. Dibuka lagi, aplikasi mulai bersih di halaman pertama paling atas, tanpa isi yang dijeda sebelumnya.
- Video berhenti saat aplikasi dibersihkan, dan notifikasinya hilang. Musik yang sedang berputar boleh lanjut, tetapi harus ada pengaturan untuk mematikannya. Yang dijeda selalu ikut hilang.
- Menekan Home tidak menghapus apa pun. Kalau sistem sendiri yang mematikan proses, isi yang dijeda dipulihkan.
- Menutup jendela kecil (PiP) menghentikan pemutaran dan menutup aplikasi, dengan pengaturan untuk mematikannya.
- Suara pratinjau dan video pendek berhenti saat hal lain dibuka atau aplikasi diminimalkan. Tidak boleh ada dua suara bersamaan.

*Sebab teknis:* Android bisa mematikan layanan saat aplikasi dijeda lama, sehingga `onTaskRemoved` tidak dipanggil padahal prosesnya masih hidup dan objek global masih berisi. Karena itu, periksa juga di `onCreate`: jendela baru (`savedInstanceState == null`), dibuka dari peluncur, dan tidak ada yang berputar berarti kosongkan isi dan kembalikan posisi gulir.

## Navigasi dan daftar

- Berpindah tab utama membuka halaman dari paling atas. Kembali dari halaman dalam (hasil pencarian, channel, album) mengembalikan posisi semula.
- Kategori bisa diganti dengan menggeser ke kiri atau kanan. Kategori baru mulai dari paling atas.
- Tarik ke bawah memberi isi yang berbeda dari sebelumnya.
- Daftar menyamping selalu berhenti rapi pada satu kartu.
- Halaman yang sering dibuka dimuat lebih dulu, supaya tidak kosong saat pertama dibuka.
- Gestur tidak boleh bentrok dengan gestur sistem di tepi layar.
- Papan ketik tidak menutupi kolom yang sedang diisi.
- Daftar punya pengurutan (terbaru, terpopuler, terlama) dan pencarian bila isinya bisa panjang.

## Playlist, antrean, dan pengulangan

- Saat playlist diputar, yang muncul hanya isi playlist itu. Rekomendasi atau radio tidak pernah menyelinap masuk.
- Playlist lanjut sendiri ke isi berikutnya, apa pun setelan "Putar otomatis". Setelan itu hanya untuk yang diputar satuan.
- Ulangi semua: setelah yang terakhir, kembali ke yang pertama. Tanpa ulangi, berhenti di akhir.
- Memutar satu isi saja: tombol ulangi hanya "mati" dan "ulangi ini".
- Playlist panjang diputar seluruhnya, bukan hanya bagian yang sudah termuat.
- Daftar putar terlihat dan bisa dibuka: posisi (1/2), ulangi, acak, dan geser "=" untuk mengubah urutan. Mematikan acak mengembalikan urutan asal.
- Menu titik tiga di dalam playlist berisi "Hapus dari playlist".
- Yang dihapus pemilik tidak muncul lagi setelah sinkronisasi.

## Unduhan dan file

- Hasil unduhan juga tersimpan di tempat umum (galeri untuk video, `Music/` untuk lagu) supaya bisa dibuka aplikasi lain, lengkap dengan judul, artis, dan sampul. Bisa dimatikan di Pengaturan.
- Ada mode pilih: centang beberapa atau semua untuk diunduh, dihapus, atau disimpan.
- Unduhan bisa dibatalkan, dan kemajuannya terlihat.
- Batas simpanan sementara bisa dipilih sampai besar (20 GB). Jangan memasang batas kecil tanpa pilihan.

## Jaringan dan galat

- Tidak ada yang memuat tanpa akhir. Selalu ada batas waktu, percobaan lain secara otomatis, lalu pesan yang jelas dengan tombol "Coba lagi" yang benar-benar mencoba cara baru.
- Alamat yang ditolak (403) dicarikan jalur lain sendiri dan dilanjutkan dari posisi yang sama. Identitas yang ditolak dibuang, jangan disimpan dan dipakai ulang.
- Satu isi yang gagal tidak menghambat isi lain.
- Saat offline ada tanda kecil, juga di jendela kecil. Isi dimuat lagi sendiri saat internet kembali.
- Kalau jaringan atau HP kewalahan, kualitas turun sendiri; pemutaran tidak tersendat.

## Gambar, teks, dan gerak

- Gambar diminta sesuai ukuran tampilnya. Jangan memperbesar gambar kecil, dan jangan menarik gambar dari rasio aslinya.
- Animasi yang berjalan terus (ombak, cahaya lirik) tidak pernah mulai dari nol saat dijeda, diputar lagi, layarnya berganti, atau panelnya ditutup.
- Perubahan keadaan melandai, tidak meloncat. Animasi harus halus di HP biasa.
- Tidak ada sisa garis atau kotak abu-abu di belakang animasi, dan tidak ada kilatan gambar di awal pemutaran.
- Bagian yang diam (tab, bilah kategori) menyatu dengan warna latar di belakangnya.
- Setiap tombol yang tampak harus bisa ditekan dan berfungsi. Kalau belum berfungsi, jangan ditampilkan.
- Fitur yang namanya kurang jelas diberi keterangan singkat.

## Akun, update, dan pengaturan

- Masuk akun lewat halaman resmi dengan sinkronisasi otomatis setiap aplikasi dibuka; jangan meminta impor file.
- Versi baru dicek saat aplikasi dibuka, dengan pilihan pasang atau lain kali.
- Tautan dari layanan aslinya bisa dibuka di aplikasi Lumi lewat pengaturan.
- Fitur yang mengubah kebiasaan (PiP, salinan ke galeri, putar otomatis, main di latar) punya saklar di Pengaturan.
- Fitur yang sudah ada di satu aplikasi Lumi dan cocok di aplikasi lain dibuat dengan perilaku yang sama, misalnya Nonton bersama dan Dengar bersama.

## TV dan remote

- Semua bisa dicapai dengan tombol arah, OK, dan kembali. Fokus tidak pernah hilang.
- Berganti kategori mulai dari paling atas dan paling kiri.
- Halaman cari langsung membuka papan ketik dan mulai kosong.
- Isi mulai dimuat saat remote berhenti di atasnya.

## Periksa sebelum rilis

Uji di emulator, bukan hanya membaca kode. Tulis di laporan mana yang tidak bisa diuji.

1. Putar, jeda, bersihkan dari aplikasi terbaru, buka lagi: bersih di halaman pertama paling atas.
2. Ulangi langkah 1 setelah layanan dimatikan sistem, dan dengan proses yang masih hidup (`tools/smoke-reopen.sh`).
3. Putar, tekan Home, buka lagi: isinya masih ada.
4. Tutup PiP: suara berhenti dan aplikasi tertutup.
5. Playlist: lanjut sendiri dengan "Putar otomatis" mati, berhenti di akhir, kembali ke awal saat ulangi semua, dan tidak ada isi dari luar.
6. Jeda, putar, layar penuh, buka dan tutup panel: animasi melanjutkan.
7. Matikan internet lalu nyalakan lagi: ada keterangan, dan isi dimuat sendiri.
8. Tekan setiap tombol di halaman baru: semuanya berfungsi.
9. Tema gelap dan terang, mode Performa dan Seimbang.
10. Uji lama tetap lolos, supaya perbaikan baru tidak merusak yang sudah benar.

## Menambah catatan

Setiap kali pemilik memberi revisi yang bisa terulang di aplikasi lain, tambahkan aturannya di sini (perilaku) atau di `DESAIN.md` (tampilan) dalam rilis yang sama. Tulis sebagai aturan umum, bukan cerita kejadian. Periksa juga apakah aplikasi Lumi lain punya masalah yang sama, lalu laporkan.
