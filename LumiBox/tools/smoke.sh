#!/bin/bash
# Walks through the app on an emulator and keeps a picture of every step in shots/. The films come from MovieBox, as on a phone.
# smoke.sh <apk> [film|serial|halaman|bersih]: only that part
set -x
P=com.vickvam.lumibox; mkdir -p shots; N=0
shot() { sleep "${2:-2}"; adb get-state >/dev/null 2>&1 || { echo "EMULATOR MATI: $1"; pkill -f qemu-system; exit 0; }; N=$((N+1)); adb exec-out screencap -p > "shots/$(printf %02d $N)-$1.png"; }
ui() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml; }
tap() { # by text or description
  local b i
  for i in 1 2 3; do b=$(ui | grep -oE "(text|content-desc)=\"$1\"[^>]*bounds=\"\[-?[0-9]+,-?[0-9]+\]\[[0-9]+,[0-9]+\]\"" | ${2:-head} -1 | grep -oE '[0-9]+' | tail -4 | tr '\n' ' '); [ -n "$b" ] && break; sleep 1; done
  [ -z "$b" ] && { echo "TIDAK KETEMU: $1"; return; }
  set -- $b; adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)); }
putar() { echo "PUTAR $1: $(adb shell dumpsys media_session | grep -A14 "$P" | grep -oE 'state=[A-Z]+\([0-9]\), position=[0-9]+|description=[^,]*' | head -2 | tr '\n' ' ')"; }
pos() { adb shell dumpsys media_session | grep -A14 "$P" | grep -oE 'position=[0-9]+' | head -1 | tr -dc 0-9; }
main() { local i; for i in $(seq 1 ${1:-40}); do adb shell dumpsys media_session | grep -A14 "$P" | grep -q 'state=PLAYING' && return; sleep 1; done; echo "BELUM PUTAR setelah ${1:-40} detik"; }
buka() { adb shell am start -n $P/.MainActivity >/dev/null; }
tulis() { adb shell am force-stop $P; echo "$2" > x.json; adb push x.json /data/data/$P/files/$1 >/dev/null; adb shell chown $U:$U /data/data/$P/files/$1; }
# The player lies on its side: H is its width. Paused, its buttons stay, so they can be found.
kendali() { local i; adb shell cmd media_session dispatch pause; sleep 1; for i in 1 2 3; do ui | grep -q "Audio &amp; Subtitel" && return; adb shell input tap $((H/2)) $((W/5)); sleep 0.8; done; echo "TIDAK ADA KENDALI"; }
lanjut() { adb shell cmd media_session dispatch play; sleep ${1:-1}; }
tutup() { local i; for i in 1 2 3 4; do adb shell dumpsys media_session | grep -A14 "$P" | grep -qE 'state=(PLAYING|PAUSED|BUFFERING)' || return; adb shell input keyevent BACK; sleep 1.5; done; echo "PEMUTAR TIDAK TERTUTUP"; }
pinned() { adb shell dumpsys activity activities | grep -c "mode=pinned" ; }
atas() { adb shell dumpsys activity activities | grep -m1 topResumedActivity | grep -oE "com\.[a-z.]+/" ; }
bangun() { echo "LAYAR $1: $(adb shell dumpsys power | grep -m1 -oE 'mWakefulness=[A-Za-z]+')"; }

adb shell settings put secure immersive_mode_confirmations confirmed; adb shell settings put global hide_error_dialogs 1; sleep 20; tap Wait; tap "Close app"
adb install -r "$1"; adb root; sleep 3; adb wait-for-device; adb shell pm grant $P android.permission.POST_NOTIFICATIONS; adb logcat -c
S=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); W=${S%x*}; H=${S#*x}
(adb shell screenrecord --time-limit 8 /sdcard/buka.mp4 &); sleep 1; adb shell am start -W -n $P/.MainActivity; sleep 9; adb pull /sdcard/buka.mp4 shots/buka.mp4
U=$(adb shell stat -c %u /data/data/$P)
shot beranda 3; echo "BAWAAN $(adb shell cat /data/data/$P/files/settings.json)"
SET='{"mode":"Balance","downloadWifiOnly":false}'; tulis settings.json "$SET"; adb shell am start -W -n $P/.MainActivity; sleep 7

# ---- the player ----
player() {
  tap Cari; sleep 2; adb shell input text sintel; shot cari_hasil 3; tap Sintel tail; shot detail 4; shot detail_cuplikan 14
  tap Putar; shot muat 1.2; main; sleep 5; putar "Sintel"; shot film 0; adb shell input tap $((H/2)) $((W/5)); shot kendali 0.8; kendali; ui | grep -oE '(text|content-desc)="[^"]+"' | sort -u | tr '\n' ' '
  lanjut; adb shell input tap $((H/2)) $((W/5)); sleep 1; A=$(pos); adb shell "input tap $((H*4/5)) $((W/2)) & sleep 0.12; input tap $((H*4/5)) $((W/2))"; shot lompat 0.4; sleep 3; echo "LOMPAT: $A -> $(pos)"
  adb shell input swipe $((H/5)) $((W*2/3)) $((H/5)) $((W/3)) 500; shot terang 0.1; adb shell input swipe $((H*4/5)) $((W*2/3)) $((H*4/5)) $((W/2)) 500; shot suara 0.1
  A=$(pos); adb shell input swipe $((H*2/5)) $((W/2)) $((H*3/5)) $((W/2)) 500; sleep 4; echo "GESER WAKTU: $A -> $(pos)"
  (adb shell input swipe $((H/2)) $((W*2/5)) $((H/2)) $((W*2/5)) 2600 &); shot tahan_2x 1.4; sleep 2
  kendali; B=$(ui | grep -oE 'content-desc="Garis waktu"[^>]*bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | grep -oE '[0-9]+' | tail -4 | tr '\n' ' '); set -- $B; echo "GARIS $B"
  [ $# = 4 ] && { (adb shell input swipe $(($1+($3-$1)/4)) $((($2+$4)/2)) $(($1+($3-$1)/2)) $((($2+$4)/2)) 7000 &); shot garis_waktu 5; sleep 4; putar "setelah garis waktu"; }
  kendali; tap "Kecepatan [^\"]*"; shot kecepatan 1; tap "1,5×"; sleep 1; shot kecepatan15 0.3; tap "Kecepatan [^\"]*"; sleep 1; tap "1×"; sleep 1; tap "Kualitas [^\"]*"; shot kualitas 1; tap 240p; sleep 6; lanjut 4; putar "240p"; kendali; tap "Audio &amp; Subtitel"; shot audio 1; adb shell input keyevent BACK; sleep 1; tap "Timer tidur"; shot timer 1; adb shell input keyevent BACK; sleep 1
  tap Kunci; lanjut; adb shell input keyevent BACK; shot kunci 0.5; adb shell input tap $((H/2)) $((W/2)); sleep 0.5; adb shell "input tap $((H*4/5)) $((W/2)) & sleep 0.12; input tap $((H*4/5)) $((W/2))"; sleep 0.8; putar "terkunci"; adb shell cmd media_session dispatch pause; adb shell input tap $((H/2)) $((W/2)); sleep 0.4; adb shell input tap $((H/2)) $((W*4/5)); shot kunci2 0.4; adb shell input tap $((H/2)) $((W*4/5)); shot kunci_buka 0.6; lanjut
  # the small window: every way out of the app
  main 20; for k in gestural threebutton; do adb shell cmd overlay enable com.android.internal.systemui.navbar.$k; sleep 5; buka; sleep 4; main 20; adb shell input keyevent HOME; sleep 3; echo "PIP $k, Home: $(pinned)"; [ $k = gestural ] && shot pip 1; buka; sleep 4; echo "PIP $k, kembali besar, harus 0: $(pinned)"; done
  adb shell input keyevent APP_SWITCH; sleep 3; echo "PIP aplikasi terbaru: $(pinned)"; adb shell input tap $((H/2)) $((W/2)); sleep 3; echo "PIP setelah memilih: $(pinned) $(atas)"; buka; sleep 4; main 20
  adb shell "cmd activity broadcast -a com.miui.fullscreen_state_change --es state taskSnapshot >/dev/null; cmd input keyevent APP_SWITCH"; sleep 3; echo "PIP cara HyperOS: $(pinned)"; buka; sleep 4; main 20
  adb shell am start -n com.android.settings/.Settings >/dev/null; sleep 4; echo "PIP aplikasi lain: $(pinned)"; buka; sleep 4
  adb shell cmd statusbar expand-notifications; sleep 4; echo "PIP panel notifikasi, harus 0: $(pinned)"; adb shell cmd statusbar collapse; sleep 2; shot kembali_pip 1
  # the screen stays on while it plays and goes off when it's paused
  main 20; adb shell svc power stayon false; T0=$(adb shell settings get system screen_off_timeout | tr -d '\r'); adb shell settings put system screen_off_timeout 10000; sleep 26; bangun "diputar, harus Awake"; adb shell input keyevent HOME; sleep 26; bangun "jendela kecil, harus Awake"; buka; sleep 3; adb shell cmd media_session dispatch pause; sleep 28; bangun "dijeda, harus Asleep"; adb shell settings put system screen_off_timeout ${T0:-1800000}; adb shell input keyevent WAKEUP; sleep 1; adb shell wm dismiss-keyguard; sleep 2; buka; sleep 2
  adb shell input swipe $((H/2)) $((W/4)) $((H/2)) $((W*3/4)) 400; shot tarik_tutup 3; putar "setelah ditarik, harus NONE"; tutup; shot detail_lanjut 1; tap Kembali; sleep 1; tap Beranda tail; shot lanjutkan 3; }
[ "${2:-film}" = film ] && player
# the end of a film, and what follows
serial() {
  buka; sleep 2; tap Cari; sleep 2; adb shell input text avatar; sleep 4; tap "Avatar: The Last Airbender S1-S2" tail; shot serial 4; adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/3)) 400; shot episode 2; tap "1. Episode 1"; main; sleep 1; kendali; shot intro 0.3; tap Episode; shot daftar_episode 1.5; adb shell input keyevent BACK; lanjut
  sleep 1; adb shell input swipe $((H*2/5)) $((W/2)) $((H*3/5)) $((W/2)) 400; sleep 1; for i in 1 2 3 4; do [ "$(pos)" -gt 62000 ] 2>/dev/null && break; adb shell input swipe $((H*2/5)) $((W/2)) $((H*3/5)) $((W/2)) 400; sleep 3; done
  for i in $(seq 1 30); do [ "$(pos)" -gt 76300 ] 2>/dev/null && break; sleep 0.7; done; shot berikutnya 0.2; shot berikutnya2 0.6; shot berikutnya3 0.6; putar "di kredit"; sleep 11; main; putar "episode kedua"; shot episode2 1; kendali; tap "Episode Berikutnya"; sleep 3; main; putar "episode ketiga"; for i in $(seq 1 12); do [ "$(pos)" -gt 125000 ] 2>/dev/null && break; adb shell input swipe $((H*2/5)) $((W/2)) $((H*3/5)) $((W/2)) 400; sleep 2.5; done; sleep 30; shot selesai 2; tutup; shot serial_kembali 3; }
[ "${2:-serial}" = serial ] && serial
# without internet: what was downloaded plays
unduh() {
  adb shell input keyevent BACK; sleep 1; tap Beranda tail; sleep 1; tap Cari; sleep 2; adb shell input text sintel; sleep 3; tap Sintel tail; sleep 3; tap Download; shot unduh 3; for i in $(seq 1 60); do ui | grep -q Terunduh && break; sleep 2; done; shot terunduh 0; tap Kembali; adb shell input keyevent BACK; sleep 1; tap Unduhan; shot unduhan 2
  adb shell svc wifi disable; adb shell svc data disable; sleep 6; shot offline 1; tap Sintel; main 15; sleep 3; putar "tanpa internet"; shot offline_putar 1; tutup; tap Beranda tail; shot offline_beranda 2; tap Sintel; sleep 3; tap Putar; shot offline_galat 5; adb shell input keyevent BACK; sleep 1; tutup
  adb shell svc wifi enable; adb shell svc data enable; sleep 12; tap Kembali; sleep 1; }
[ "${2:-serial}" = serial ] && unduh
# all pages
halaman() { # name of the look
  buka; sleep 3; tap Beranda tail; sleep 1; tap Beranda tail; shot beranda_$1 3; for i in 1 2 3 4; do adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/4)) 500; shot beranda_$1$i 1.5; done; tap Beranda tail; sleep 1; tap Serial; shot serial_$1 2; tap "Tampilkan semua"; sleep 1; tap Kategori; shot kategori_$1 2; tap Horror; shot horor_$1 2; tap Kembali; sleep 1
  adb shell input swipe $((W*3/4)) $((H/3)) $((W/4)) $((H/3)) 250; shot pahlawan_$1 1; adb shell input swipe $((W/2)) $((H/3)) $((W/2)) $((H/3)) 900; shot menu_$1 1.5; adb shell input keyevent BACK; sleep 1
  tap Klip; shot klip_$1 9; adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/5)) 400; shot klip2_$1 9; tap "Baru &amp; Populer" tail; shot baru_$1 2; tap "10 Film Teratas"; shot teratas_$1 2; tap Saya tail; shot saya_$1 2; tap Pengaturan; shot atur_$1 1.5; for i in 1 2 3; do adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/5)) 500; shot atur_$1$i 1; done; tap "Atur ke default"; shot atur_ulang_$1 1; tap Batal; tap Kembali; sleep 1; }
semua() {
halaman gelap
tap Beranda tail; sleep 1; tap Beranda tail; sleep 1; for i in 1 2 3 4; do ui | grep -q "Bingung mau" && break; adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/2)) 500; sleep 1; done; adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/2)) 600; sleep 1; tap "Bingung mau nonton apa."; shot botol 2; tap "15 menit"; tap "Ambil botolnya"; shot botol_isi 2; tap "Lempar lagi"; shot botol_lagi 2; adb shell input keyevent BACK; sleep 1
tap Saya tail; sleep 1; tap "Ganti profil"; shot ganti_profil 1.5; tap "Kelola profil"; shot profil 1; tap Tambah; sleep 1; tap Nama; adb shell input text Adik; tap "Profil anak"; shot profil_baru 1; tap Simpan; shot profil_dua 1.5; adb shell am force-stop $P; adb shell am start -W -n $P/.MainActivity; shot siapa 6; tap Adik; shot beranda_anak 3; tap Saya tail; shot saya_anak 2
echo "GALAT $(adb logcat -d -b crash | head -40)"
adb shell am force-stop $P; tulis people.json '{"all":[{"id":"p1","name":"Vick"}],"now":"p1"}'; tulis settings.json '{"mode":"Balance","look":"Light","downloadWifiOnly":false}'; adb shell am start -W -n $P/.MainActivity; sleep 8; halaman terang; tap Beranda tail; tap Cari; shot cari_terang 2; adb shell input keyevent BACK; adb shell input keyevent BACK
tulis settings.json '{"mode":"Performance","downloadWifiOnly":false}'; adb shell am start -W -n $P/.MainActivity; shot performa 6
}
[ "${2:-halaman}" = halaman ] && semua
# cleared away from the recent apps while the process lives on: clean again, and nothing is lost
buang() { adb shell input keyevent HOME; sleep 2; for k in 1 2 3; do adb shell input keyevent KEYCODE_APP_SWITCH; sleep 3; adb shell input swipe $((W/2)) $((H/2)) $((W/2)) 60 150; sleep 3; [ "$(adb shell dumpsys activity recents | grep 'Recent #' | grep -c $P)" = 0 ] && break; adb shell input keyevent HOME; sleep 2; done; I=$(adb shell am stack list | grep $P | grep -oE "taskId=[0-9]+" | head -1 | cut -d= -f2); [ -n "$I" ] && { echo "DIBUANG LEWAT PERINTAH $I"; adb shell am stack remove $I; sleep 2; }; adb shell input keyevent HOME; sleep 1; echo "TERSISA DI TERBARU: $(adb shell dumpsys activity recents | grep 'Recent #' | grep -c $P)"; }
bersih() {
  tulis settings.json '{"mode":"Balance","floating":false}'; buka; sleep 8; tap Cari; sleep 2; adb shell input text sintel; sleep 3; tap Sintel tail; sleep 4; tap "Daftar Saya"; tap Putar; main; sleep 14; putar "sebelum dibersihkan"; buang; putar "sudah dibersihkan, harus bukan PLAYING"; buka; shot dibersihkan 7; putar "dibuka lagi, harus NONE"; tap Saya tail; shot data_utuh 2
  tap Pengaturan; sleep 1; buang; adb shell am kill $P; buka; shot dibersihkan2 7
  tulis settings.json '{"mode":"Balance"}'; buka; sleep 7; tap Cari; sleep 2; adb shell input text sintel; sleep 3; tap Sintel tail; sleep 4; tap "Lanjutkan"; main; sleep 5; putar "dilanjutkan"; adb shell input keyevent HOME; sleep 3; shot pip_kecil 0; echo "PIP: $(pinned)"
  B=$(adb shell am stack list | grep "$P" | grep -oE 'bounds=\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]' | head -1 | grep -oE '[0-9]+' | tr '\n' ' '); set -- $B; echo "KOTAK $B"; [ $# = 4 ] && { adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)); shot pip_tombol 1; adb shell input tap $(($3-40)) $(($2+40)); sleep 3; echo "PIP ditutup: $(pinned)"; putar "PiP ditutup, harus bukan PLAYING"; buka; shot setelah_pip 6; }; }
[ "${2:-bersih}" = bersih ] && bersih
echo "GALAT $(adb logcat -d -b crash | head -60)"; adb logcat -d | grep -iE "ANR in|FATAL" | head; adb logcat -d -s Lumi:I | tail -60 > shots/lumi.txt; adb logcat -d | grep -E "ExoPlayer|lumibox" | tail -300 > shots/log.txt; true
