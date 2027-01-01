#!/bin/bash
# The same on a television, with the remote alone.
set -x
P=com.vickvam.lumitube.tv; mkdir -p shots; N=0; D=20; U_=19; L=21; R=22; OK=23; B=4
k() { for i in "$@"; do adb shell input keyevent $i; sleep 0.45; done; }
shot() { sleep "${2:-2}"; N=$((N+1)); adb exec-out screencap -p > "shots/$(printf %02d $N)-$1.png"; }
said() { adb logcat -d | grep -oE "PEMUTAR [^\"]*" | tail -1; }
uji() { local r=$(said); echo "$r" | grep -qE "$2" && echo "RESMI LOLOS $1: $r" || echo "RESMI GAGAL $1: $r"; }
buka() { adb shell am start -W -n $P/com.vickvam.lumitube.MainActivity -a android.intent.action.VIEW -d "$1" >/dev/null; }
adb root; sleep 3; adb wait-for-device; adb install -r "$1"; adb shell settings put global hide_error_dialogs 1; adb shell dumpsys package com.google.android.webview com.android.webview | grep versionName | head -3
adb shell am start -W -n $P/com.vickvam.lumitube.MainActivity; sleep 15
U=$(adb shell stat -c %u /data/data/$P); adb shell am force-stop $P; echo > kosong.js; adb push kosong.js /data/data/$P/files/pemutar.js; adb shell chown $U:$U /data/data/$P/files/pemutar.js; adb shell am start -W -n $P/com.vickvam.lumitube.MainActivity; sleep 10
buka "https://www.youtube.com/watch?v=dQw4w9WgXcQ"; shot resmi_asli 35; adb logcat -d | grep -E "LumiTube|chromium" | tail -30
U=$(adb shell stat -c %u /data/data/$P); adb shell am force-stop $P
adb push tools/pemutar-uji.js /data/data/$P/files/pemutar.js; adb shell chown $U:$U /data/data/$P/files/pemutar.js
adb logcat -c; adb shell am start -W -n $P/com.vickvam.lumitube.MainActivity; sleep 10
buka "https://www.youtube.com/watch?v=aqz-KE-bpKQ"; shot resmi_putar 14; uji "diputar" "aqz-KE-bpKQ keadaan 1"
k $OK; sleep 1; uji "OK menjeda" "keadaan 2"; k $OK; sleep 1; uji "OK melanjutkan" "keadaan 1"
k $D; shot resmi_tombol 2; k $R; shot resmi_tombol2 1; k $U_; shot resmi_penuh_lagi 1; uji "tetap diputar" "keadaan 1"
k $D; sleep 1; k $R $OK; shot resmi_berikutnya 6; echo "berikutnya: $(said)"
k $B; sleep 2; shot resmi_keluar 1
buka "https://www.youtube.com/watch?v=TERTUTUP123"; shot resmi_tertutup 8; k $B; sleep 1
buka "https://www.youtube.com/shorts/tPEE9ZwTmy0"; shot resmi_shorts 12; uji "Shorts diputar" "keadaan 1"; k $OK; sleep 1; uji "Shorts dijeda" "keadaan 2"; k $OK $D; shot resmi_shorts2 6; echo "Shorts berikutnya: $(said)"; k $B
adb logcat -d -b events | grep -E "am_proc_died|am_kill|am_crash|am_anr" | grep -E "$P|webview|launcher" | sed "s/^/MATI /" | tail -12; adb logcat -d | grep -iE "lowmemorykiller.*$P|Fatal signal|has died.*$P|$P.*has died" | tail -8
adb logcat -d -b crash > shots/crash.txt; grep -A12 "$P" shots/crash.txt | head -40; adb logcat -d | grep -E "PEMUTAR|LumiTube" | tail -80 > shots/resmi.txt
true
