# Komponen pihak ketiga

LumiTube dirilis di bawah GPL-3.0 (lihat `LICENSE`) karena memakai NewPipeExtractor.

| Komponen | Lisensi | Dipakai untuk |
| --- | --- | --- |
| [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) | GPL-3.0 | Jalur cadangan untuk alamat stream |
| [Sonavelt](https://github.com/Agapenordev/sonavelt) | MIT | Dasar `yt/Videos.kt`, `yt/YouTube.kt`, `yt/Subtitles.kt`, dan kelas `Parts` |
| [yt-dlp/ejs](https://github.com/yt-dlp/ejs) 0.9.0 | Unlicense | Membuka kunci alamat stream di WebView (`assets/solver-*.js`) |
| [meriyah](https://github.com/meriyah/meriyah), [astring](https://github.com/davidbonnet/astring) | ISC, MIT | Bagian dari `assets/solver-lib.js` |
| AndroidX, Jetpack Compose, Media3 | Apache-2.0 | Antarmuka dan pemutar |
| Kotlin, kotlinx.serialization, Coil, OkHttp | Apache-2.0 | Bahasa, penyimpanan, gambar |
| Plus Jakarta Sans | SIL OFL 1.1 | Font |

[Flow](https://github.com/Flow-Tube/Flow) dan [OpenTubeX](https://github.com/OpenTubeX/OpenTubeX) hanya menjadi referensi ide, antara lain kolam pemutar Shorts dan jalur pemutaran cadangan. Tidak ada kode, logo, ikon, atau font YouTube di dalam LumiTube.

`yt/PoTokens.kt` dan `assets/po-token.js` (PO Token, bukti asal yang diminta YouTube sebelum alamat video diberikan) ditulis sendiri untuk LumiTube. Idenya dari [Flow](https://github.com/Flow-Tube/Flow), [Metrolist](https://github.com/MetrolistGroup/Metrolist), dan [bgutils-js](https://github.com/LuanRT/BgUtils): menjalankan BotGuard di WebView, menukar hasilnya dengan integrity token, lalu mencetak token untuk video dan untuk visitor. Tidak ada kode mereka yang disalin. Kunci layanan attestation tidak ditulis di repo: dibaca dari kode pemutar YouTube yang memang sudah diunduh `Solver`.

## Sonavelt

```
MIT License

Copyright (c) 2026 Agapenordev

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## meriyah

```
ISC License

Copyright (c) 2019 and later, KFlash and others.

Permission to use, copy, modify, and/or distribute this software for any purpose with or without fee is hereby granted, provided that the above copyright notice and this permission notice appear in all copies.

THE SOFTWARE IS PROVIDED "AS IS" AND THE AUTHOR DISCLAIMS ALL WARRANTIES WITH REGARD TO THIS SOFTWARE INCLUDING ALL IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS. IN NO EVENT SHALL THE AUTHOR BE LIABLE FOR ANY SPECIAL, DIRECT, INDIRECT, OR CONSEQUENTIAL DAMAGES OR ANY DAMAGES WHATSOEVER RESULTING FROM LOSS OF USE, DATA OR PROFITS, WHETHER IN AN ACTION OF CONTRACT, NEGLIGENCE OR OTHER TORTIOUS ACTION, ARISING OUT OF OR IN CONNECTION WITH THE USE OR PERFORMANCE OF THIS SOFTWARE.
```

## astring

```
Copyright (c) 2015, David Bonnet <david@bonnet.cc>

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in
all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
THE SOFTWARE.
```
