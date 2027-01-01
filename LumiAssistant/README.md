# LumiAssistant

Tim AI yang mengerjakan proyek dari permintaan sampai push, build, dan rilis. Untuk HP Android dan Windows, dengan riwayat yang terpisah. GPL-3.0.

## Bagian

| Folder | Isi |
| --- | --- |
| `inti/src` | Semua logika, Kotlin murni tanpa Android atau Compose. Dipakai HP, Windows, dan mesin cloud |
| `inti/uji` | Uji inti terhadap tiruan AI dan GitHub |
| `tampilan/src` | Semua halaman (Compose), sama untuk HP dan Windows |
| `app` | HP: `Sys.kt` berisi hal yang khusus Android |
| `windows/pc` | Windows: `Sys.kt` dan `Main.kt`. Jendela dan dasarnya dari `LumiTube/windows/dasar` |
| `mesin` | Program yang berjalan di GitHub Actions |
| `jvm` | Sambungan internet untuk Windows dan mesin |
| `tools/tiruan.py` | Tiruan penyedia AI, GitHub, dan mesinnya, untuk uji tanpa akun |

Berkas inti: `Crew.kt` tim, papan, dan alat · `Brain.kt` bicara dengan model · `ClaudeCode.kt` menjalankan Claude Code · `Space.kt` file, titik balik, dan penggabungan · `Hub.kt` GitHub · `Cloud.kt` titipan ke mesin · `Guard.kt` penjaga rahasia dan izin · `Keeper.kt` proyek, kunci, dan pengaturan · `Plugins.kt`, `Mcp.kt` plugin.

## Mode Cloud

Aplikasi memasang `.github/workflows/lumi-cloud.yml` di repo proyek dan tiga secret: `LUMI_KUNCI`, `LUMI_AI`, dan `LUMI_GITHUB`. Percakapan dan kemajuannya disimpan terkunci (AES-256-GCM) di cabang `lumi/masuk-…` dan `lumi/keluar-…`; catatan Actions tidak memuat isinya. Perintah AI berjalan sebagai pengguna `kerja` tanpa sudo dan tidak bisa membaca kunci. Sebelum 6 jam, mesin berikutnya mengambil alih dari titik terakhir.

Program mesin diambil dari rilis `lumiassistant-mesin-v…` dan dicocokkan dengan `sha256` di `mesin/mesin.properties`. **Mengubah `inti/` atau `mesin/` berarti program baru:** naikkan `versi`, bangun `:mesin:sejar`, salin ke `release/LumiMesin.jar`, dan catat `sha256`-nya sebelum merilis aplikasi.

## Akun

- **Claude:** langganan hanya lewat Claude Code resmi yang tidak diubah dan dimasuki sendiri oleh pengguna. Aplikasi tidak meminta, membaca, atau menyimpan sesi Claude; ketentuan Anthropic melarangnya. Jangan menambahkan login Claude ke aplikasi.
- **ChatGPT:** lewat "Sign in with ChatGPT" untuk aplikasi open source, dengan kembali ke `127.0.0.1`.
- **GitHub:** token pribadi dengan izin `repo` dan `workflow`.

## Uji

```
cd windows && ./gradlew :mesin:testClasses :mesin:sejar
MESIN="java -Dlumi.github=http://127.0.0.1:8077 -jar ../mesin/build/LumiMesin.jar" python3 ../tools/tiruan.py 8077 /tmp/tiruan &
java -cp "$(./gradlew -q :mesin:jalur | sed -n 's/^JALUR //p')" lumi.assistant.uji.UjiKt 8077 /tmp/lumi-uji /tmp/tiruan
```

`lumiassistant.yml` menjalankannya, lalu berjalan di emulator Android 14 dan 17 (`tools/smoke.sh`) dan di Windows (`windows/pc/test/Jalan.kt`). `lumiassistant-cloud-uji.yml` mencoba langkah cloud di mesin GitHub sungguhan (cabang `asisten-…`).

## Arsip dan folder perangkat

- ZIP dibuka langsung. RAR, 7z, tar, dan lainnya dibuka oleh libarchive: di HP lewat [libarchive-android](https://github.com/zhanghai/libarchive-android), di Windows lewat `tar.exe` bawaan. Arsip berkata sandi tidak bisa dibuka.
- Di proyek Cloud, mesin meminta file lewat `Wish`, lalu perangkat memutuskan dan mengirimnya terkunci (`Afar.serve` di `inti/src/Keeper.kt`). File besar dipecah per 10 MB.
- AI hanya melihat folder yang dipilih di Pengaturan, dan alatnya hanya bisa membaca (`inti/src/Pack.kt`, kelas `Peek`).
