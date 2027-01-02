# Perilaku aplikasi Lumi

Untuk Claude: semua butir di sini berasal dari revisi pemilik di LumiTube dan LumiMusic, lalu dijadikan aturan umum. **Aplikasi Lumi berikutnya bisa tentang apa saja** (catatan, keuangan, file, alat kerja, dan lain-lain), jadi terapkan maksudnya, bukan contohnya. Penuhi sejak versi pertama; jangan menunggu pemilik menemukannya lagi.

- **Bagian A** berlaku untuk semua aplikasi, di semua platform.
- **Bagian B** hanya untuk aplikasi yang memutar video atau audio.
- Desain ada di `DESAIN.md`; berkas ini tentang cara aplikasi bekerja.

Inti keinginan pemilik: aplikasi terasa akrab sejak pertama dibuka, halus, tidak pernah macet tanpa penjelasan, dan benar-benar berhenti saat ditutup.

# Bagian A: semua aplikasi

## Mengikuti kebiasaan yang sudah dikenal

- Kalau pemilik memberi aplikasi acuan, pelajari dulu tata letak, gestur, dan urutan langkahnya, lalu ikuti. Warna, bentuk, dan geraknya tetap LumiSuite.
- Kalau tidak ada acuan, ikuti kebiasaan umum aplikasi sejenis di platform itu. Jangan menciptakan cara baru untuk hal yang sudah lazim.
- Fitur yang sudah ada di aplikasi Lumi lain dibuat dengan perilaku yang sama.

## Buka, tutup, dan latar belakang

- Ditutup atau dibersihkan berarti selesai: proses, suara, dan notifikasinya berhenti. Yang memang harus lanjut (unduhan, pencadangan, timer) terlihat di notifikasi dan bisa dihentikan dari sana.
- Dibuka lagi setelah dibersihkan, aplikasi mulai di halaman pertama paling atas.
- **Pekerjaan pengguna tidak pernah hilang.** Tulisan, isian, dan perubahan disimpan otomatis. Mulai bersih berarti halamannya kembali ke awal, bukan datanya terhapus. Draf yang belum selesai mudah ditemukan lagi.
- Yang sedang berjalan dan perlu dilihat tanpa disentuh (timer, panduan langkah, pemutaran) menahan layar tetap menyala, dengan saklar di Pengaturan. Begitu dijeda atau selesai, waktu layar kembali mengikuti perangkat. Halaman biasa tidak menahan layar.
- Kembali di halaman pertama keluar dari aplikasi seperti lazimnya, tanpa menghilangkan yang sedang berjalan atau sedang ditulis.
- Berpindah aplikasi sebentar tidak mengubah apa pun: halaman, isian, dan posisi tetap sama, juga bila sistem sendiri yang mematikan prosesnya.

*Sebab teknis:* Android bisa mematikan layanan saat aplikasi lama tidak dipakai, sehingga `onTaskRemoved` tidak dipanggil padahal prosesnya masih hidup dan objek global masih berisi. Karena itu, periksa juga di `onCreate`: jendela baru (`savedInstanceState == null`), dibuka dari peluncur, dan tidak ada yang sedang berjalan berarti kosongkan keadaan sementara dan kembalikan posisi gulir.

## Navigasi dan daftar

- Berpindah menu utama membuka halaman dari paling atas. Kembali dari halaman dalam mengembalikan posisi semula.
- Kategori atau tab yang sejajar bisa diganti dengan menggeser ke samping.
- Daftar menyamping selalu berhenti rapi pada satu kartu.
- Daftar yang bisa panjang punya pencarian, pengurutan, dan saringan.
- Daftar punya mode pilih: centang beberapa atau semua, lalu hapus, pindahkan, atau bagikan sekaligus.
- Urutan yang boleh diatur sendiri diubah dengan menahan dan menggeser "=".
- Setiap isi punya menu titik tiga dengan tindakan yang sesuai tempatnya, misalnya "Hapus dari daftar ini".
- Tindakan yang berlaku untuk "semua" benar-benar mengenai semuanya, bukan hanya yang sudah termuat di layar.
- Halaman yang sering dibuka disiapkan lebih dulu, supaya tidak kosong saat pertama dibuka.
- Gestur tidak bentrok dengan gestur sistem di tepi layar. Papan ketik tidak menutupi kolom yang sedang diisi. Tombol kembali menutup papan ketik dulu, baru meninggalkan halaman, dan papan ketik tidak ikut terbawa ke halaman lain.

## Pilihan pengguna dihormati

- Yang tampil hanya yang diminta. Jangan menyelipkan isi, saran, atau langkah yang tidak dipilih pengguna ke dalam sesuatu yang ia susun sendiri.
- Tombol hanya menawarkan pilihan yang masuk akal saat itu. Contoh: "ulangi semua" tidak muncul bila isinya hanya satu.
- Yang dihapus pengguna tidak muncul lagi setelah sinkronisasi atau dibuka ulang.
- Tindakan yang tidak bisa dibatalkan meminta konfirmasi, atau memberi "Urungkan".
- Satu pilihan ada di satu tempat. Isi yang sudah ada di panel lain (misalnya segmen video di Deskripsi) juga tidak ditampilkan dua kali. Yang sudah diatur di Pengaturan tidak diulang sebagai tombol di layar utama.
- Pengaturan punya tombol "Atur ke default" yang menyebut dulu apa saja yang akan berubah, dari nilai apa ke nilai apa. Akun, koleksi, histori, dan unduhan tidak ikut.
- Nilai bawaan yang diganti di versi baru hanya berlaku untuk pemasangan baru. Pilihan pengguna lama tidak berubah diam-diam (tulis semua nilai ke berkas, dan isi yang tidak tertulis dengan bawaan versi lama).
- Dua saklar yang saling meniadakan bergantian sendiri: satu dinyalakan, yang lain mati. Keterangannya menyebut hal itu.
- Mengubah setelan langsung berlaku, tetapi tidak memulai sesuatu yang tidak diminta (misalnya tiba-tiba memutar musik).
- Fitur yang mengubah kebiasaan punya saklar di Pengaturan. Batas (ukuran, jumlah, waktu) bisa dipilih, bukan dipatok kecil tanpa penjelasan.

## Data dan file

- Hasil kerja bisa dibuka di luar aplikasi: disimpan di tempat umum yang wajar (galeri, Dokumen, Unduhan, Musik) atau bisa diekspor dalam format umum, dengan nama dan keterangan yang benar.
- Proses panjang menampilkan kemajuan, bisa dibatalkan, dan lanjut setelah terputus.
- Masuk akun, bila perlu, lewat halaman resminya dengan sinkronisasi otomatis. Aplikasi tetap berguna tanpa masuk akun sejauh fungsinya memungkinkan.
- Data pribadi tetap di perangkat kecuali pengguna memilih lain. Tidak ada iklan atau pelacakan.

## Perangkat yang berbeda-beda

- Lulus di emulator bukan bukti untuk semua HP. Merek (terutama Xiaomi, POCO, Oppo, Vivo, dan Samsung) dan versi Android bisa berbeda dalam menjeda, membatasi latar belakang, dan mengirim tanda sistem.
- Jangan bergantung pada satu tanda dari sistem. Sediakan cara lain untuk mengenali keadaan yang sama.
- Kalau sebuah masalah hanya ada di HP tertentu, buat aplikasi mencatat tanda dari sistem dan sediakan tombol untuk menyalinnya. Isinya tanpa data pribadi.

## Memuat, jaringan, dan galat

- Thread utama tidak pernah menunggu: tanpa `runBlocking`, `await`, atau kunci (`@Synchronized`) yang juga dipegang pekerjaan jaringan atau WebView. WebView sendiri memerlukan thread utama, jadi menunggunya dari sana membekukan aplikasi selamanya.
- Cookie WebView berisi sesi masuk pengguna. Jangan dihapus kecuali pengguna menekan Keluar.
- Kode yang diambil dari proyek lain diperiksa anggapannya (misalnya "aplikasi ini tidak punya akun") sebelum dipakai.
- Tidak ada yang memuat tanpa akhir. Selalu ada batas waktu, percobaan lain secara otomatis, lalu pesan yang jelas dengan tombol "Coba lagi" yang benar-benar mencoba ulang.
- Kalau satu jalur ditolak, coba jalur lain sendiri dan lanjutkan dari titik terakhir. Jangan menyimpan dan memakai ulang sesuatu yang sudah ditolak.
- Satu bagian yang gagal tidak menghambat bagian lain.
- Saat offline ada tanda kecil, dan yang tersimpan tetap bisa dipakai. Isi dimuat lagi sendiri saat internet kembali.
- Di perangkat atau jaringan yang lemah, mutu turun sendiri dan aplikasi tetap lancar.

## Gambar, teks, dan gerak

- Gambar diminta sesuai ukuran tampilnya. Jangan memperbesar gambar kecil, dan jangan menarik gambar dari rasio aslinya.
- Animasi yang berjalan terus tidak pernah mulai dari nol saat dijeda, dilanjutkan, layarnya berganti, atau panelnya ditutup.
- Perubahan keadaan melandai, tidak meloncat. Animasi halus di perangkat biasa.
- Tidak ada sisa garis atau kotak abu-abu di belakang animasi, dan tidak ada kilatan saat halaman dibuka.
- Bagian yang diam (tab, bilah kategori) menyatu dengan warna latar di belakangnya.
- Tombol dan label selalu menunjukkan keadaan sebenarnya saat itu juga: kemajuan saat berjalan, selesai saat selesai, dan kembali semula saat dibatalkan atau dihapus, tanpa menutup halaman. Data yang ditampilkan harus berupa state yang diamati (Compose: `mutableStateOf`), bukan variabel biasa.
- Setiap tombol yang tampak harus berfungsi. Kalau belum berfungsi, jangan ditampilkan.
- Fitur yang namanya kurang jelas diberi keterangan singkat.

## Update

- Versi baru dicek saat aplikasi dibuka, dengan pilihan pasang atau lain kali. Data dan pengaturan tetap ada setelah diperbarui.

## Aplikasi yang bekerja sendiri (AI, otomatisasi)

Contoh jadinya: `LumiAssistant`.

- Yang biasa berjalan tanpa bertanya, termasuk push dan rilis kalau pengguna memintanya begitu. Izin hanya untuk yang sulit dibatalkan: menghapus repo atau rilis, menimpa riwayat Git, mengubah sistem, dan menghapus di luar folder proyek.
- Setiap permintaan didahului titik balik yang mengembalikan file dan percakapan.
- Pengguna bisa menyela kapan saja, dan Berhenti berlaku seketika.
- Rilis baru terlihat setelah semua filenya terunggah. Kalau unggahannya gagal, tidak ada rilis setengah jadi yang tertinggal.
- Kunci dan kata sandi tidak pernah diberikan ke AI, ke perintah yang dijalankannya, ke catatan, atau ke repo. Yang akan dikirim diperiksa dulu.
- Yang gagal diulang boleh terus dicoba, dengan peringatan. Langkah yang sama persis dengan hasil yang sama dihentikan.
- Obrolan biasa dan pekerjaan dipisah. Obrolan langsung bisa diketik tanpa pengaturan, dengan gaya santai; pekerjaan punya alat, laporan, dan sambungannya sendiri.
- Yang gagal dicari dikatakan gagal, bukan "tidak ada". Kalau cara gratisnya lemah, tawarkan yang lebih pasti di tempat gagalnya, dan sarannya bisa ditutup.
- Jawaban bisa diulang dan pesan bisa diedit. Yang akan terhapus karenanya dikatakan dulu.
- Membaca file di perangkat selalu pilihan pengguna: tertutup dari awal, per folder, hanya baca, dan tempat kunci serta kata sandi dilewati. Halamannya menjelaskan ke mana isinya terkirim.
- Lampiran tidak dibatasi ukurannya. Salin dan kirim bertahap dengan kemajuannya, jangan memuat seluruh file ke memori.
- Tulisan langkah mengikuti keadaannya: "Menunggu" hanya selama benar-benar menunggu, lalu diganti hasilnya. Warna merah hanya untuk yang sungguh gagal.
- Saat menunggu, sebut apa yang ditunggu dan sudah berapa lama.
- Setiap halaman harus berguna sejak dibuka: tampilkan yang terakhir diketahui, muat yang baru di belakang, dan jangan hanya berisi "tidak ada".
- Windows: aplikasi di belakang tidak pernah meminta perhatian (ikon berkedip) hanya karena isinya berubah.
- Fitur yang ada di satu tab (misalnya edit pesan di Chat) juga ada di tab lain yang sejenis.
- AI yang tidak bisa melihat sesuatu harus bilang belum punya akses dan cara memberinya, bukan bilang filenya tidak ada.
- File yang dilampirkan harus terbaca isinya, termasuk arsip dan dokumen Office. Kalau tidak bisa, sebutkan alasannya.
- Kolom tulis di halaman pertama kosong setiap aplikasi dibuka. Tulisan di dalam proyek tetap tersimpan.
- Model bisa diganti kapan saja tanpa kehilangan percakapan. Kalau datanya jadi dikirim ke penyedia lain, katakan.
- Istilah teknis (plugin, skill, MCP) dijelaskan satu kalimat di tempatnya, dan yang bawaan bisa dimatikan.
- AI selalu diberi tahu nama model, penyedia, dan effort-nya sendiri. Tanpa itu ia menebak dan bisa mengaku sebagai model lain.
- Percakapan baru mulai dari nol. Yang dibaca hanya instruksi yang dipasang pengguna.
- Yang dijanjikan tetap jalan saat perangkat mati harus benar-benar berjalan di tempat lain, dan disambung sendiri kalau mesinnya berganti.
- Akun langganan dipakai hanya lewat jalan yang diizinkan penyedianya. Kalau tidak ada, katakan, dan tawarkan API key.
- Yang dihapus langsung hilang dari layar dan tidak pernah kembali, walaupun masih ada pekerjaan yang sedang menulis. Tandai dulu sebagai terhapus, baru hentikan dan bersihkan.
- **Menghapus folder tidak pernah mengikuti tautan.** `deleteRecursively` dan `walk` di Kotlin mengikuti symlink dan junction, sehingga bisa menghapus file di luar folder. Pakai `File.wipe()` di `LumiAssistant/inti/src/Space.kt`.

# Bagian B: khusus video dan audio

- Video berhenti saat aplikasi dibersihkan. Musik yang sedang berputar boleh lanjut, dengan pengaturan untuk mematikannya. Yang dijeda selalu ikut hilang.
- Menutup jendela kecil (PiP) menghentikan pemutaran dan menutup aplikasi, dengan pengaturan untuk mematikannya.
- Jendela kecil muncul setiap kali pengguna meninggalkan aplikasi: lewat Home, aplikasi terbaru, geseran antaraplikasi, membuka aplikasi lain, atau Kembali sampai keluar. Berlaku juga saat videonya sedang di pemutar kecil. Menarik panel notifikasi atau membuka volume bukan meninggalkan aplikasi. Cara di Android ada di "Jendela kecil di Android" di bawah.
- Di komputer, jendela kecil muncul saat pengguna membuka aplikasi lain, tidak hanya saat jendela dikecilkan, dan hilang saat ia kembali. Berlaku untuk semua yang diputar, termasuk Shorts. Mengklik bilah tugas atau menu Mulai belum dihitung berpindah, dan jendela kecil tidak pernah mengambil papan ketik dari aplikasi yang sedang dipakai.
- Layar tidak meredup atau terkunci sendiri selama video atau musik diputar di layar, juga di jendela kecil. Saat dijeda, waktu layar kembali mengikuti perangkat. Ada saklarnya, bawaannya aktif.
- Menaikkan equalizer atau bass tidak pernah membuat lagu lebih pelan daripada tanpa equalizer. Jangan memakai `Equalizer` bawaan Android (ia menurunkan volume seluruh lagu saat slidernya naik) dan jangan memotong volume lebih dulu; tahan hanya puncak yang tidak muat. Contoh: `Tone.kt` di LumiMusic. Diukur, bukan didengar saja: `LoudTest.kt`.
- Tidak boleh ada dua suara bersamaan. Suara pratinjau berhenti saat hal lain dibuka.
- Saat playlist diputar, yang muncul hanya isi playlist itu. Rekomendasi atau radio tidak pernah menyelinap masuk.
- Playlist lanjut sendiri ke isi berikutnya, apa pun setelan "Putar otomatis". Setelan itu hanya untuk yang diputar satuan.
- Ulangi semua: setelah yang terakhir, kembali ke yang pertama. Tanpa ulangi, berhenti di akhir.
- Memutar satu isi saja: tombol ulangi hanya "mati" dan "ulangi ini".
- Playlist panjang diputar seluruhnya, bukan hanya bagian yang sudah termuat.
- Daftar putar terlihat dan bisa dibuka: posisi (1/2), ulangi, acak, dan geser "=" untuk mengubah urutan. Mematikan acak mengembalikan urutan asal.
- Menu titik tiga di dalam playlist berisi "Hapus dari playlist".
- Yang dihapus pemilik tidak muncul lagi setelah sinkronisasi.
- Unduhan juga tersimpan di galeri atau `Music/`, lengkap dengan judul, artis, dan sampul.
- Alamat yang ditolak (403) dicarikan jalur lain dan dilanjutkan dari posisi yang sama. Identitas pengunjung yang ditolak dibuang.
- Gunakan hanya pemutar bawaan untuk video, Shorts, dan musik. Jika percobaan ulang gagal, beri pesan yang jelas tanpa beralih ke pemutar lain.
- Batas simpanan lagu bisa dipilih sampai 20 GB.
- Tautan dari layanan aslinya bisa dibuka di aplikasi Lumi lewat pengaturan.
- Radio (isi serupa yang menyusul) punya dua setelan terpisah: setelah satu isi, dan setelah playlist. Kalau mati, pemutaran berhenti.

## Aplikasi katalog film

Contoh jadinya: `LumiBox`.

- Aplikasi hanya mengenal satu bentuk data (`Catalog.kt`). Katalog pemilik dipasang di folder `api/` tanpa mengubah berkas lain, dan selama kosong ada isi bebas supaya semua fitur bisa dipakai dan diuji.
- Isi bawaan hanya film yang bebas dibagikan, dengan pembuat dan ketentuannya di halaman film dan `THIRD_PARTY.md`.
- Pemutar selalu layar penuh. Kembali menutup film, bukan mengecilkannya; jendela kecil muncul saat pindah ke aplikasi lain.
- Posisi terakhir disimpan tiap 10 detik dan setiap kali berhenti, untuk film dan untuk tiap episode.
- Alamat video diminta tepat sebelum diputar. Kalau ditolak: minta alamat baru, lalu mutu lain, lalu pesan dengan "Coba lagi".
- Layar terkunci tidak bereaksi pada gestur apa pun, dan membukanya perlu dua ketukan.

## Jendela kecil di Android

Contoh jadinya: `MainActivity.kt` di LumiTube dan LumiMusic (`recents`, `look`, `behind`, `shrink`, `leave`).

- `setAutoEnterEnabled` hanya menangani Home. Yang lain harus diminta sendiri dengan `enterPictureInPictureMode`.
- **Sesudah aplikasi lain dipilih, Android menolaknya.** Jadi minta saat layar aplikasi terbaru terbuka, selagi aplikasi masih `RESUMED`.
- Tandanya berbeda-beda, jadi pakai semuanya:
  - siaran `CLOSE_SYSTEM_DIALOGS` dengan alasan `recentapps`: langsung minta, tanpa menunggu;
  - HyperOS menjeda aplikasi 14 md sesudah siaran itu, tetapi mengirim `com.miui.fullscreen_state_change` (`taskSnapshot`) 0,1 detik lebih awal;
  - fokus jendela hilang dan `getRunningTasks` menyebut tugas ini `isFocused=false`: tidak bergantung pada siaran, dan tidak terpicu oleh panel notifikasi;
  - `onTopResumedActivityChanged(false)`: tepat waktu di Android 14 sampai 16, terlambat di Android 17.
- Dengan navigasi gestur, tunggu sekitar 0,8 detik: kalau diminta selagi jari masih menahan, HP malah kembali ke Home.
- Kembali di halaman pertama: minta jendela kecil dulu; kalau ditolak, `moveTaskToBack`.
- Tautan atau ketukan notifikasi juga menjeda aplikasi sebentar. Periksa fokusnya supaya tidak ikut mengecil.
- Selama menjadi jendela kecil, kartunya tidak ada di aplikasi terbaru. Itu wajar.

# TV dan remote

- Semua bisa dicapai dengan tombol arah, OK, dan kembali. Fokus tidak pernah hilang.
- Berganti kategori mulai dari paling atas dan paling kiri.
- Halaman cari langsung membuka papan ketik dan mulai kosong.
- Isi mulai dimuat saat remote berhenti di atasnya.

# Windows dan desktop

- Menutup jendela berarti selesai: tidak ada proses, suara, atau ikon yang tertinggal. Kalau unduhan masih berjalan, aplikasi pindah ke ikon di samping jam sampai selesai, lalu berhenti sendiri.
- Kecilkan, perbesar, tutup, dan geser jendela diuji dengan mouse sungguhan, bukan lewat perintah. Tombolnya digambar sendiri (`Shell.kt`), karena tombol bawaan komponennya tidak bisa diklik di Windows 10.
- Aplikasi tidak terbuka dua kali; membukanya lagi memunculkan jendela yang sudah ada. Ukuran dan letak jendela diingat.
- Pintasan mengikuti aplikasi acuannya, dan tidak pernah bekerja saat pengguna sedang mengetik.
- Esc hanya menutup yang paling atas: menu dulu, lalu layar penuh, lalu halaman.
- Klik kanan membuka menu yang sama dengan titik tiga, di semua daftar.
- Penunjuk mouse menjadi tangan di atas semua yang bisa diklik atau digeser, dan garis tulis di kolom teks.
- **Ringan:** saat tidak disentuh, aplikasi tidak menggambar apa pun. Animasi yang berjalan terus dibatasi, tidak mengikuti laju layar, dan berhenti saat jendela tertutup, diperkecil, atau tidak dipakai. Yang tertutup halaman lain tidak digambar. Kelancaran diukur dengan `Laju.kt` sebelum rilis, bukan dikira-kira.
- Slider volume aplikasi adalah volume komputernya, dua arah, jadi angkanya selalu sama. Aplikasi tidak pernah mengubah volume sendiri; hanya saat pengguna menggesernya.
- Gerakan khusus jari (tarik untuk memuat ulang, geser ke samping) tidak dibawa ke desktop; gantinya tombol dan pintasan.
- Suara diuji sungguhan sebelum rilis: diputar tanpa dibisukan dan diukur di pengukur suara Windows (`Suara.kt`). Posisi lagu yang berjalan bukan bukti suaranya keluar.
- Pemasang tidak meminta izin administrator, menunggu aplikasi lama benar-benar berhenti sebelum mengganti berkasnya, lalu membukanya lagi. Menghapus aplikasi menanyakan dulu apakah datanya ikut dihapus.

# Periksa sebelum rilis

Uji sungguhan di emulator atau perangkat targetnya, bukan hanya membaca kode. Tulis di laporan mana yang tidak bisa diuji.

**Semua aplikasi**

1. Pakai fitur utamanya, tutup dan bersihkan, buka lagi: halaman pertama paling atas, dan data pengguna masih lengkap.
2. Ulangi langkah 1 setelah layanan dimatikan sistem, dan dengan proses yang masih hidup.
3. Isi sesuatu setengah jalan, pindah ke aplikasi lain, kembali: isian masih ada.
4. Matikan internet lalu nyalakan lagi: ada keterangan, yang tersimpan tetap terbuka, dan isi dimuat sendiri.
5. Coba dengan data kosong, satu isi, dan sangat banyak isi.
6. Tekan setiap tombol di halaman baru: semuanya berfungsi.
7. Jalankan dan hentikan animasi, buka dan tutup panel: animasi melanjutkan.
8. Tema gelap dan terang, mode Performa dan Seimbang.
9. Pasang di atas versi lama: data dan pengaturan masih ada.
10. Uji lama tetap lolos, supaya perbaikan baru tidak merusak yang sudah benar.
11. Pasang baru: nilai bawaannya sesuai. Pasang di atas versi lama: pilihannya tetap. "Atur ke default" menyebut perubahannya dengan benar.

**Tambahan untuk video dan audio**

12. Putar, jeda, bersihkan, buka lagi: bersih. Contoh uji: `tools/smoke-reopen.sh` di LumiTube dan LumiMusic.
13. Tutup PiP: suara berhenti dan aplikasi tertutup.
14. PiP muncul lewat Home, aplikasi terbaru, tekan dua kali aplikasi terbaru, aplikasi lain, dan Kembali; tidak muncul saat panel notifikasi ditarik. Di Android 14 dan 17 (`ganti` di `tools/smoke.sh`).
15. Layar tetap menyala saat memutar dan di PiP, lalu mati sendiri setelah dijeda (`layar` di `tools/smoke.sh`).
16. Playlist: lanjut sendiri, berhenti di akhir, kembali ke awal saat ulangi semua, dan tidak ada isi dari luar.

# Menambah catatan

Setiap kali pemilik memberi revisi yang bisa terulang di aplikasi lain, tambahkan aturannya di sini (perilaku) atau di `DESAIN.md` (tampilan) dalam rilis yang sama. Tulis sebagai aturan umum, bukan cerita kejadian. Periksa juga apakah aplikasi Lumi lain punya masalah yang sama, lalu laporkan.
