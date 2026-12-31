#!/bin/bash
# Walks through the app on an emulator and keeps a picture of every step in shots/. The films come from the Internet Archive, as on a phone.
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
tap "Film dari Api"; shot api_detail 5; tap Putar; main; sleep 3; putar api; shot api_putar 1; adb logcat -d -b crash | head -30
