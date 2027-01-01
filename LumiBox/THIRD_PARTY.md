# Komponen pihak ketiga

LumiBox dirilis di bawah GPL-3.0 (lihat `LICENSE`).

| Komponen | Lisensi | Dipakai untuk |
| --- | --- | --- |
| AndroidX, Jetpack Compose, Media3 | Apache-2.0 | Antarmuka dan pemutar |
| Kotlin, kotlinx.serialization, Coil, OkHttp | Apache-2.0 | Bahasa, penyimpanan, gambar |
| Plus Jakarta Sans | SIL OFL 1.1 | Font |

Tata letak dan gesturnya mengikuti kebiasaan aplikasi menonton pada umumnya. Tidak ada kode, logo, ikon, gambar, atau font aplikasi lain di dalam LumiBox.

## Katalog MovieBox

Sejak versi 1.1.0 katalog bawaan mengambil daftar film, gambar poster, dan alamat video dari layanan MovieBox (API publik `h5-api.aoneroom.com` dan `officialmoviebox.com`). LumiBox bukan buatan MovieBox dan tidak berafiliasi dengannya; film dan gambarnya milik pembuat dan penyedia masing-masing. Sumber tiap judul ditampilkan di halaman film. Katalog sendiri bisa dipasang lewat folder `api`.

## Film

Filmnya tidak ada di dalam aplikasi; diputar dari Internet Archive. Gambar di `app/src/main/assets/films/` adalah bingkai dari film itu sendiri yang dipotong dan diperkecil, dengan ketentuan yang sama seperti filmnya.

| Film | Tahun | Pembuat | Ketentuan |
| --- | --- | --- | --- |
| Big Buck Bunny | 2008 | Sacha Goedegebure / Blender Studio | CC BY 3.0. |
| Sintel | 2010 | Colin Levy / Blender Studio | CC BY 3.0. |
| Spring | 2019 | Andy Goralczyk / Blender Studio | CC BY 4.0. |
| Sprite Fright | 2021 | Matthew Luhn, Hjalti Hjálmarsson / Blender Studio | CC BY 4.0. |
| Cosmos Laundromat | 2015 | Mathieu Auvray / Blender Studio | CC BY 4.0. |
| Charge | 2022 | Hjalti Hjálmarsson / Blender Studio | CC BY 4.0. |
| Tears of Steel | 2012 | Ian Hubert / Blender Studio | CC BY 3.0. |
| Wing It! | 2023 | Rik Schutte / Blender Studio | CC BY 4.0. |
| Coffee Run | 2020 | Hjalti Hjálmarsson / Blender Studio | CC BY 4.0. |
| Glass Half | 2015 | Beorn Leonard / Blender Studio | CC BY 4.0. |
| Elephants Dream | 2006 | Bassam Kurdali / Blender Studio | CC BY 2.5. |
| The General | 1926 | Buster Keaton, Clyde Bruckman | Domain publik |
| Sherlock Jr. | 1924 | Buster Keaton | Domain publik |
| Safety Last! | 1923 | Fred C. Newmeyer, Sam Taylor | Domain publik |
| Steamboat Bill, Jr. | 1928 | Charles Reisner | Domain publik |
| Nosferatu | 1922 | F. W. Murnau | Domain publik |
| Night of the Living Dead | 1968 | George A. Romero | Domain publik |
| The Lost World | 1925 | Harry O. Hoyt | Domain publik |
| Perjalanan ke Bulan | 1902 | Georges Méliès | Domain publik |
| Caminandes | 2013 | Pablo Vázquez / Blender Studio | CC BY 3.0. |
| Chaplin: Masa Mutual | 1916 | Charlie Chaplin | Domain publik |

CC BY: <https://creativecommons.org/licenses/by/4.0/>. Film Blender: <https://studio.blender.org/films/>.
