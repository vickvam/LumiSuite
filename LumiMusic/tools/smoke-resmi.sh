#!/bin/bash
# YouTube refuses the addresses: its own player takes over. First YouTube's real one, as far as it answers a test server, then one that stands for it.
set -x
P=com.vickvam.lumimusic; mkdir -p shots; N=0
shot() { sleep "${2:-2}"; N=$((N+1)); adb exec-out screencap -p > "shots/$(printf %02d $N)-$1.png"; }
ui() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml; }
tap() { local b i; for i in 1 2 3; do b=$(ui | grep -oE "(text|content-desc)=\"$1\"[^>]*bounds=\"\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]\"" | tail -1 | grep -oE '[0-9]+' | tail -4 | tr '\n' ' '); [ -n "$b" ] && break; sleep 1; done
  [ -z "$b" ] && { echo "TIDAK KETEMU: $1"; return; }; set -- $b; adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)); }
said() { adb logcat -d | grep -oE "PEMUTAR [^\"]*" | tail -1; }
uji() { local r=$(said); echo "$r" | grep -qE "$2" && echo "RESMI LOLOS $1: $r" || echo "RESMI GAGAL $1: $r"; }
buka() { adb shell am start -W -n $P/.MainActivity -a android.intent.action.VIEW -d "$1" >/dev/null; }
S=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); W=${S%x*}; H=${S#*x}
# Play Services of a fresh emulator start over once, and take along whatever app uses them
sleep 100; adb root; sleep 3; adb wait-for-device; adb install -r "$1"; adb shell pm grant $P android.permission.POST_NOTIFICATIONS; adb shell settings put global hide_error_dialogs 1
adb shell am start -W -n $P/.MainActivity; sleep 12
U=$(adb shell stat -c %u /data/data/$P); adb shell am force-stop $P; echo > kosong.js; adb push kosong.js /data/data/$P/files/pemutar.js; adb shell chown $U:$U /data/data/$P/files/pemutar.js; adb shell am start -W -n $P/.MainActivity; sleep 10
buka "https://music.youtube.com/watch?v=dQw4w9WgXcQ"; shot resmi_asli 30; shot resmi_asli2 8; adb logcat -d | grep -E "LumiMusic|chromium" | tail -30
U=$(adb shell stat -c %u /data/data/$P); adb shell am force-stop $P
adb push tools/pemutar-uji.js /data/data/$P/files/pemutar.js; adb shell chown $U:$U /data/data/$P/files/pemutar.js
adb logcat -c; adb shell am start -W -n $P/.MainActivity; sleep 8
buka "https://music.youtube.com/watch?v=jNQXAC9IVRw"; shot resmi_putar 16; uji "diputar" "jNQXAC9IVRw keadaan 1"; ui | grep -oE 'text="[^"]{3,}"' | head -30
tap Jeda; sleep 1; uji "dijeda" "keadaan 2"; tap Putar; sleep 1; uji "dilanjutkan" "keadaan 1"
tap Lirik; shot resmi_lirik 3; uji "tetap diputar di lirik" "keadaan 1"; adb shell input keyevent BACK; sleep 1
tap "Kecilkan pemutar"; shot resmi_kecil 2; uji "tetap diputar sambil menjelajah" "keadaan 1"; tap Koleksi; shot resmi_koleksi 2
adb shell input keyevent HOME; sleep 3; uji "berhenti di luar aplikasi" "keadaan 2"; echo "jendela kecil, harus 0: $(adb shell dumpsys activity activities | grep -c mode=pinned)"
adb shell am start -n $P/.MainActivity >/dev/null; sleep 3; uji "lanjut saat kembali" "keadaan 1"
sleep 38; echo "sesudah habis, lagu lain: $(said)"; shot resmi_lanjut 1
tap Berikutnya; sleep 6; echo "berikutnya: $(said)"; tap "Tutup pemutar"; sleep 1
buka "https://music.youtube.com/watch?v=TERTUTUP123"; shot resmi_tertutup 14; adb logcat -d | grep "pemutar resmi" | tail -5
adb logcat -d -b events | grep -E "am_proc_died|am_kill|am_crash|am_anr" | grep -E "$P|webview|launcher" | sed "s/^/MATI /" | tail -12; adb logcat -d | grep -iE "lowmemorykiller.*$P|Fatal signal|has died.*$P|$P.*has died" | tail -8
adb logcat -d -b crash > shots/crash.txt; grep -A12 "$P" shots/crash.txt | head -40; adb logcat -d | grep -E "PEMUTAR|LumiMusic" | tail -80 > shots/resmi.txt
true
