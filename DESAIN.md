# Panduan desain LumiSuite

Untuk Claude: pemilik sangat menyukai desain ini dan ingin aplikasi berikutnya terasa satu keluarga. **Pertahankan. Jangan mendesain ulang tanpa diminta.** Sebelum mengubah atau membuat tampilan, baca kode di "Sumber kode". Nilai di bawah diambil dari kode di repo; kalau berbeda, ikuti repo.

## Acuan

- Logo: `LumiTube/brand/lumitube-icon.svg` dan `LumiMusic/brand/lumimusic-icon.svg`.
- Tampilan jadi: kode di bagian "Sumber kode". Foto layar tidak disimpan di repo ini; pemilik punya folder `desain/` di paket serah terimanya dan bisa melampirkannya.

## Gagasan utama

**Air.** Terang di permukaan, biru pekat di kedalaman. Yang sedang berjalan mengalir seperti ombak, yang dijeda menjadi tenang. Air dipakai untuk menyampaikan keadaan, bukan hiasan di semua tempat.

- Latar setiap halaman adalah gradasi vertikal tiga warna, dengan ombak sangat lambat di dekat atas pada mode Seimbang.
- Garis waktu yang sudah diputar bergelombang saat berjalan dan lurus saat dijeda.
- Tanda "terpilih" adalah tetes air. Ikon Shorts juga tetes air. Bilah penyimpanan terisi seperti air.
- Di LumiMusic, permukaan air di pemutar naik mengikuti kemajuan lagu.
- Halaman kosong di tab yang bersebelahan memakai `Empty` langsung tanpa jarak tambahan, supaya logonya sama tinggi saat pindah tab.
- Nama panjang yang bedanya di ujung (nama model, versi) dipotong di tengah, dan tertulis utuh di satu tempat. Tombol dalam satu baris berjarak paling sedikit 8 dp.
- Tombol melayang tidak menutupi teks. Taruh di baris kolom pesan atau bilah yang sudah ada.
- Di LumiAssistant, tim AI adalah sungai: aliran Ketua di tengah, bercabang saat tugas dibagi, dan menyatu lagi saat hasilnya digabung. Yang bekerja mengalir, yang menunggu tenang (`River.kt`).
- Di LumiBox, poster besar memantul di air, kecerahan dan volume terisi seperti gelas, dan botol hanyut memilihkan film.

## Satu keluarga, dengan ciri sendiri

Apa pun tujuan dan platformnya, setiap aplikasi Lumi harus langsung terasa satu keluarga.

**Tetap sama:** warna, huruf, bentuk, komponen, intro, gaya logo, dan gagasan air.

**Boleh kreatif:** beri setiap aplikasi satu atau dua ciri khas yang lahir dari fungsinya dan tetap memakai gagasan air. Contoh yang disukai pemilik: di LumiMusic, permukaan air di pemutar naik mengikuti lagu. Syaratnya:

- Menyampaikan sesuatu (kemajuan, keadaan, hasil), bukan sekadar hiasan.
- Memakai warna yang sudah ada, dan tidak mengganggu isi atau keterbacaan.
- Tenang saat tidak ada yang berjalan, dan mati di mode Performa.

**Gagasan air di luar video dan musik.** Pakai arti yang sama untuk fungsi yang berbeda:

| Arti | Contoh |
| --- | --- |
| Terisi | target tabungan, penyimpanan, tugas yang selesai |
| Mengalir | proses yang sedang berjalan: menyalin, menyinkronkan, merekam |
| Tenang | dijeda, selesai, atau tidak ada yang berjalan |
| Riak | satu tindakan berhasil: tersimpan, terkirim |
| Tetes | pilihan yang aktif, penanda |

Contoh di atas adalah ide, bukan daftar wajib. Pilih yang paling cocok dengan fungsinya.

## Warna

Semua aplikasi Lumi memakai warna biru yang sama di bawah ini. Jangan membuat warna khas per aplikasi; pembedanya adalah logo dan isinya.

| Peran | Gelap | Terang |
| --- | --- | --- |
| `top` (atas latar) | `#0B3C8C` | `#A9E0FF` |
| `mid` | `#07225A` | `#DDF2FF` |
| `deep` (bawah latar) | `#030F2C` | `#F5FBFF` |
| `text` | `#F0F8FF` | `#05214D` |
| `soft` (teks kedua) | `#A6C1E4` | `#456287` |
| `accent` | `#52CDFF` | `#0A5FE0` |
| `panel` (lembar, dialog) | `#0A2354` | `#EFF8FF` |
| `glass` (kartu, tombol) | `#9CD0FF` alfa 12% | putih alfa 70% |
| `line` (garis tipis) | `#9CD0FF` alfa 18% | `#0B4FD8` alfa 20% |

- **`flow`**, gradasi untuk tombol utama, pilihan aktif, dan kemajuan: `#16B8F3` → `#1F7BFF` → `#2A4FE6`. Teks di atasnya putih.
- LIVE: `#FF4D6D`. Cincin avatar yang sedang live: `#FF3B5C` → `#E1009E`. Merah dan merah muda hanya untuk ini.
- Tidak ada abu-abu netral atau hitam polos di halaman; semuanya kebiruan. Latar pemutar video boleh hitam.

## Huruf

Plus Jakarta Sans, sudah ada di `res/font`.

| Gaya | Ukuran / baris | Tebal |
| --- | --- | --- |
| `big` | 24 / 30, spasi -0,3 | ExtraBold |
| `title` | 18 / 24 | Bold |
| `head` | 15 / 20 | SemiBold |
| `body` | 14 / 20 | Regular |
| `action` | 13 / 18 | SemiBold |
| `small` | 12 / 16 | Regular |
| `tiny` | 11 / 14 | SemiBold |

## Bentuk dan komponen

- **Sudut:** kartu besar dan panel 18 dp, gambar kecil 12 dp, gambar video 12 sampai 18 dp, lembar bawah 26 dp di atas, label durasi 6 dp, avatar bulat.
- **`Pill`:** tombol lonjong tinggi 38 dp. Utama memakai `flow`, lainnya `glass`. `Choice` adalah Pill untuk deretan pilihan.
- **`Segments`:** beberapa pilihan dalam satu wadah, misalnya Lagu/Video.
- **`Panel`:** kaca dengan garis tepi 1 dp, dipakai untuk kelompok pengaturan.
- **`Sheet` dan `Line`:** semua menu berupa lembar dari bawah dengan baris minimal 50 dp; judul baris, keterangan kecil di bawahnya bila perlu.
- **Menu di layar mendatar (layar penuh):** panel kecil 330 dp di sisi kanan, bukan lembar dari bawah. Baris 42 dp, nilainya di kanan, pilihan pendek dua kolom, dan semua isi terlihat tanpa menggulir. Digambar di atas isi, bukan jendela baru, supaya bilah HP tidak muncul (`LocalFloating` di `Parts.kt` LumiTube).
- **Dialog "Atur ke default":** daftar yang berubah, tiap baris nama setelan dan `nilai lama  →  nilai baru` berwarna `accent` (`ResetRow`).
- **`Ghosts`:** saat memuat, bentuk kartu yang akan muncul, bukan layar kosong.
- **`Empty`:** logo, judul singkat, satu kalimat, dan satu tombol. Dipakai untuk kosong, galat, dan offline.
- **Header** 56 dp. Jarak samping halaman 14 sampai 16 dp.
- **Tab bawah** menyatu dengan latar tanpa garis pemisah. Tab aktif berupa lonjong `flow` di belakang ikon.
- **Pemutar kecil** 62 sampai 64 dp di atas tab, dengan garis kemajuan dan tombol tutup.
- Pakai `backdropHere()` untuk bagian yang diam di atas halaman yang bergulir, supaya warnanya menyatu dan tepinya tidak terlihat.
- Ikon Material Rounded.

## Logo

- Kotak membulat dengan gradasi `#0B4FD8` → `#0A2E93` → `#061748`. Di tengah, satu bentuk putih kebiruan (`#F3FDFF` → `#A9ECFF`) yang terisi ombak biru.
- LumiTube: tetes air rebah yang sekaligus terbaca sebagai tombol putar. LumiMusic: not musik dari bahan yang sama.
- Aplikasi baru: satu bentuk sederhana yang mewakili fungsinya, terisi air, dengan latar dan warna yang sama. Tanpa huruf, dan tidak menyerupai logo merek lain.

## Gerak

- Ombak tidak pernah mulai dari awal. Saat dijeda ia melandai, saat berjalan lagi ia naik dan melanjutkan dari posisi terakhir, juga setelah layar penuh atau panel ditutup (`Current` di `Theme.kt`).
- **Setiap aplikasi Lumi wajib punya pembuka ini**, di platform apa pun, dengan logo aplikasinya sendiri dan gerakan yang sama.
- **Pembuka** sekitar 1 detik, tanpa teks: logo muncul besar di tengah, meluncur ke kiri sambil mengecil, lalu gelombang mengalir keluar darinya sampai penuh. Beranda dimuat di belakangnya. Garis abu-abu tidak boleh tampak di bawah gelombang.
- Panel naik atau turun sekitar 280 ms dengan `FastOutSlowInEasing`. Pemutar mengikuti jari, lalu mengendap ke posisi terdekat.
- Daftar yang digeser ke samping harus mengendap rapi pada satu kartu.
- Lirik per kata: cahaya lembut mengalir tanpa henti melewati huruf, dengan gelombang rendah dan lebar yang ikut berjalan. Bukan lingkaran cahaya dan tidak melompat per kata.
- Gerak memakai `graphicsLayer` dan jam bingkai, bukan menyusun ulang tampilan tiap langkah.
- **Mode Performa** mematikan ombak dan animasi, dan memperkecil gambar. **Mode Seimbang** memakai semuanya. Setiap animasi baru wajib punya versi untuk kedua mode (`Store.fast`).

## TV

- Dibaca dari jauh dan dikendalikan remote. Menu di kiri hanya ikon, lalu melebar saat remote masuk. Video empat per baris.
- Yang terfokus sedikit membesar (140 ms) dan bergaris tepi terang `#DDF6FF`; di tema terang `#0A5FE0`. Tombol dan baris terfokus berlatar `#E2F6FF` dengan teks `#04204E`; di tema terang `#0B3C8C` dengan teks putih.
- Menu muncul sebagai panel di kanan, 380 dp. Fokus selalu kembali ke tempat semula.

## Windows dan desktop

- Anjuran: Compose Multiplatform, supaya `Theme.kt`, komponen, dan intro dari LumiMusic bisa dipakai lagi. Bagian yang khusus Android (font dari `R`, `Context`, WebView, Media3) perlu diganti.
- Menu di kiri seperti LumiTube TV: ikon saja di jendela sempit, dengan nama di jendela lebar. Yang aktif memakai `flow`.
- Isi dalam kisi yang jumlah kolomnya mengikuti lebar jendela. Teks panjang tidak melebar penuh.
- Bilah judul menyatu dengan latar gradasi, bukan bilah putih atau abu-abu bawaan.
- Pemutar kecil, bila ada, memanjang di bawah.
- Gestur geser diganti klik, klik kanan untuk menu, roda mouse, dan pintasan keyboard. Menu klik kanan memakai `panel` dan baris yang sama dengan `Line`.
- Yang ditunjuk mouse sedikit lebih terang; yang terfokus lewat keyboard bergaris tepi seperti di TV.
- Lembar bawah menjadi menu kecil di dekat mouse, dialog di tengah, atau panel di kanan.
- **Bilah judul** (LumiTube 68 dp, LumiMusic 56 dp) memuat tombol kembali, logo, kolom cari di tengah, dan pengaturan. Kolom cari tidak menempel ke tepi atas atau ke isi di bawahnya. Nama aplikasi selalu satu baris.
- **Halaman pemutar:** isi utama di kiri, panel bertab di kanan (Berikutnya, Lirik, Komentar). Di jendela sempit panelnya turun ke bawah.
- Di bawah video hanya judul, channel, dan tombol. Segmen ada di Deskripsi. Ruang yang tersisa dibagi ke atas, supaya video tidak menempel ke atas.
- **Jendela kecil:** isi memenuhi jendela, kendali hanya muncul saat ditunjuk mouse. Shorts tampil tegak dengan tombol sebelumnya dan berikutnya.
- **Kepala daftar** (playlist, album, unduhan): sampul di kiri, judul dan tombol di sampingnya, bukan ditumpuk di tengah seperti di HP.
- Deretan ke samping punya panah di tepi saat ditunjuk mouse. Volume dan garis waktu bisa digeser dan diputar dengan roda mouse.
- Latar dan ombak dipakai lewat `Calm.kt`, yang menggabungkannya menjadi satu gambar jadi. Jangan menggambar gradasi atau ombak selebar jendela langsung di tiap gambar.
- Layar penuh menutup seluruh layar tanpa sisa tepi; kendali dan penunjuk mouse hilang saat diam.
- Contoh jadinya: `LumiTube/windows/dasar` (bilah judul, menu, dialog) dan `tube/src`, `LumiMusic/windows/src`.

## Web

- Nilai warna, huruf, sudut, dan durasi menjadi variabel CSS dengan nama yang sama (`top`, `mid`, `deep`, `accent`, `glass`, `flow`, dan seterusnya).
- Layar sempit mengikuti tata letak HP, layar lebar mengikuti bagian Windows.
- Hormati `prefers-reduced-motion`: perlakukan seperti mode Performa.

## Bahasa di layar

Indonesia yang singkat dan sehari-hari: "Belum bisa dimuat", "Anda sedang offline", "Unduh", "Koleksi". Huruf besar hanya di awal kalimat. Galat menjelaskan apa yang terjadi dan apa yang bisa dilakukan.

## Yang pernah ditolak pemilik

- Isi yang sama di dua tempat, misalnya deretan segmen di bawah video padahal sudah ada di Deskripsi.
- Tanda tarik-untuk-memuat-ulang di Windows.
- Bilah judul ganda di Windows.
- Garis abu-abu di bawah garis waktu bergelombang atau di animasi pembuka.
- Warna deretan tab yang berbeda dari latar halamannya.
- Animasi lirik yang patah-patah atau bercahaya lonjong.
- Sampul buram karena gambar kecil diperbesar. Minta gambar sesuai ukuran tampilnya.
- Daftar samping yang berhenti di tengah kartu.
- Tata letak atau gestur yang berbeda dari kebiasaan aplikasi acuannya (YouTube untuk LumiTube, YouTube Music untuk LumiMusic). Aplikasi lain mengikuti acuan yang diberikan pemilik, atau aplikasi sejenis yang lazim. Warna, bentuk, dan geraknya tetap milik LumiSuite.

## Sumber kode

| Bagian | LumiTube | LumiMusic |
| --- | --- | --- |
| Warna, huruf, latar, ombak | `core/…/ui/Theme.kt` | `ui/Theme.kt` |
| Komponen | `core/…/ui/Parts.kt`, `Cards.kt` | `ui/Parts.kt` |
| Pembuka | `core/…/ui/Intro.kt` | `ui/Intro.kt` |
| Pemutar | `app/…/ui/Watch.kt` | `ui/PlayerView.kt`, `Verses.kt` |
| TV | `tv/…/tv/Spot.kt`, `Cards.kt` | – |

## Membuat aplikasi baru

1. **Android:** salin `Theme.kt`, `Parts.kt`, `Intro.kt`, dan huruf dari LumiMusic. Sesuaikan isinya, jangan ubah warna dan ukurannya. Berkas mana yang dipakai dan apa yang dibuang ada di `CLAUDE.md`, bagian "Memulai aplikasi baru".
2. **Web atau Windows:** ikuti bagian platformnya di atas. Bila kode Compose tidak bisa dipakai lagi, pindahkan nilai di atas apa adanya (warna, huruf, sudut, durasi) ke variabel tema, lalu buat ulang komponen dengan nama dan perilaku yang sama.
3. Buat logo menurut bagian Logo dan simpan di `brand/`.
4. Pakai komponen di atas dulu; buat yang baru hanya kalau memang belum ada.
5. Susunan halaman mengikuti fungsi aplikasinya, bukan susunan LumiTube atau LumiMusic: tab, pemutar kecil, dan deretan kartu hanya dipakai kalau memang cocok. Rasa, warna, dan geraknya tetap LumiSuite.
6. Uji tema gelap dan terang serta mode Performa dan Seimbang, lalu bandingkan dengan LumiTube dan LumiMusic.
