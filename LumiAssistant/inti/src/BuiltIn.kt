package lumi.assistant.inti

/** Ways of working that every project can use from the start */
object BuiltIn {
    val skills by lazy { listOf(BUILD, ANDROID, RELEASE, WINDOWS, WEB, MAKE).map { Plugins.skill(it.trim(), null, "bawaan") } }

    private const val BUILD = """
---
name: workflow-build
description: Membuat atau memperbaiki workflow GitHub Actions untuk membangun dan menguji proyek (Android, Windows, web, Node, Python, Kotlin, Rust). Pakai saat repo belum punya build atau build-nya gagal.
---
1. Kenali proyeknya dari filenya (build.gradle, package.json, pyproject.toml, Cargo.toml, *.csproj). Jangan mengganti alat build yang sudah ada.
2. Tulis `.github/workflows/build.yml` dengan `on: [push, workflow_dispatch]`, `permissions: contents: read`, `timeout-minutes`, dan `concurrency` yang membatalkan build lama.
3. Sematkan versi alat. Pakai action resmi: `actions/checkout`, `actions/setup-java`, `actions/setup-node`, `actions/setup-python`, `actions/upload-artifact`. Periksa versi terbarunya dengan cari_web.
4. Jalankan uji sebelum membuat hasil jadi. Unggah hasil jadi (APK, EXE, zip) sebagai artifact dengan nama yang jelas.
5. Rahasia hanya lewat `secrets.NAMA`. Jangan mencetaknya, dan jangan memberikannya ke langkah yang tidak perlu.
6. Setelah mengirim, pakai tunggu_build. Kalau gagal, baca catatannya dari galat pertama, bukan yang terakhir. Perbaiki sebabnya; jangan mematikan uji supaya lolos.
"""
    private const val ANDROID = """
---
name: uji-android
description: Menguji aplikasi Android di emulator, menekan tombolnya, mengambil foto layar, dan memeriksa galat. Pakai sebelum merilis APK atau saat tampilan berubah.
---
Di mode Cloud emulator berjalan di mesin ini. Di tempat lain, buat workflow dengan `reactivecircus/android-emulator-runner`.

1. Bangun APK debug atau yang sudah ditandatangani. `ANDROID_HOME` sudah ada di mesin Cloud.
2. Pasang gambar emulator dan nyalakan (perintah dengan latar=true):
   `yes | ${'$'}ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager "emulator" "platform-tools" "system-images;android-34;google_apis;x86_64"`
   `echo no | ${'$'}ANDROID_HOME/cmdline-tools/latest/bin/avdmanager create avd -n uji -k "system-images;android-34;google_apis;x86_64" -d pixel_6`
   `${'$'}ANDROID_HOME/emulator/emulator -avd uji -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect -no-snapshot`
3. Tunggu `adb shell getprop sys.boot_completed` menjadi 1, lalu `adb install -r app.apk` dan `adb shell am start -W -n paket/.Activity`.
4. Cari tombol dengan `adb shell uiautomator dump`, tekan dengan `adb shell input tap x y`. Jalankan alur utama dari awal sampai akhir, termasuk memutar layar, kembali, offline, dan membuka ulang.
5. Foto: `adb exec-out screencap -p > uji/nama.png`, lihat dengan baca_file, dan taruh yang penting di laporan dengan laporkan_foto. Folder `uji/` masuk .gitignore.
6. Periksa `adb logcat -d -b crash`. Laporkan apa yang tidak bisa diuji di emulator (kamera, akun, merek HP tertentu).
"""
    private const val RELEASE = """
---
name: rilis
description: Merilis versi baru aplikasi di GitHub Releases, termasuk menandatangani APK Android. Pakai saat pekerjaan selesai dan build lolos.
---
1. Naikkan nomor versi di tempat proyek menyimpannya (`versionCode` dan `versionName`, `package.json`, dan seterusnya) dan tulis bagian barunya di CHANGELOG bila ada.
2. **APK:** tandatangani dengan kunci yang sama di setiap versi; dengan kunci lain HP menolak pembaruan. Kuncinya hanya ada sebagai GitHub Secret (biasanya `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`). Tandatangani di dalam workflow: tulis keystore dari secret ke `${'$'}RUNNER_TEMP`, pakai lewat environment, lalu hapus. Kalau secretnya belum ada, jangan membuat kunci baru diam-diam: rilis tidak bisa dilanjutkan, dan sebutkan itu di laporan beserta nama secret yang perlu diisi di layar proyek, bagian Rahasia.
3. Kirim, tunggu_build sampai lolos, ambil hasilnya dengan ambil_hasil ke folder yang diabaikan .gitignore, lalu rilis dengan file itu.
4. Catatan rilis untuk pengguna biasa: apa yang baru dan apa yang diperbaiki, tanpa istilah kode.
5. Rilis masuk saluran coba (prerelease). Pengguna yang menaikkannya ke stabil dari aplikasi.
"""
    private const val WINDOWS = """
---
name: uji-windows
description: Membangun dan menguji aplikasi Windows (EXE, pemasang) lewat GitHub Actions dengan foto layar. Pakai untuk proyek desktop Windows.
---
1. Build dan uji di job `runs-on: windows-latest`; mesin Cloud ini Linux.
2. Jalankan aplikasinya di sana, ambil foto layar dengan PowerShell (`System.Drawing` dan `System.Windows.Forms`: `CopyFromScreen`), lalu unggah sebagai artifact.
3. Uji pemasangnya: pasang diam-diam, buka, perbarui dari versi lama, copot.
4. Ambil fotonya dengan ambil_hasil, lihat dengan baca_file, dan taruh yang penting di laporan.
5. Tanpa sertifikat, Windows SmartScreen bisa memperingatkan saat dibuka pertama kali. Sebutkan itu di laporan.
"""
    private const val WEB = """
---
name: uji-web
description: Menguji situs atau aplikasi web dengan browser sungguhan dan foto layar. Pakai saat tampilan atau alur web berubah.
---
1. Jalankan servernya dengan latar=true.
2. `npx playwright install --with-deps chromium`, lalu tulis skrip Playwright pendek yang membuka halaman, menjalankan alur utama, dan mengambil foto pada lebar 390 dan 1440.
3. Catat galat console dan permintaan yang gagal. Lihat fotonya dengan baca_file; periksa teks terpotong, tumpang tindih, dan tema gelap.
4. Taruh foto yang penting di laporan dengan laporkan_foto.
"""
    private const val MAKE = """
---
name: buat-skill
description: Menulis skill baru untuk LumiAssistant dari pekerjaan yang sering diulang. Pakai saat pengguna minta dibuatkan skill.
---
Skill adalah folder berisi `SKILL.md`: kepala YAML dengan `name` (huruf kecil dan tanda hubung) dan `description` (apa gunanya dan kapan dipakai, satu atau dua kalimat), lalu langkah-langkahnya.
Tulis yang tidak bisa ditebak: urutan, nama file, perintah persis, dan kesalahan yang pernah terjadi. Pendek lebih baik. Jangan menaruh kunci atau kata sandi.
Tunjukkan isinya ke pengguna; ia menempelkannya di halaman Plugin, bagian Skill saya.
"""
}
