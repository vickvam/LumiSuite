#!/bin/bash
# Walks through the app on an emulator and keeps a picture of every step in shots/.
set -x
P=com.vickvam.lumitube; mkdir -p shots; N=0
shot() { sleep "${2:-2}"; N=$((N+1)); adb exec-out screencap -p > "shots/$(printf %02d $N)-$1.png"; }
ui() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml; }
tap() { # by text or description
  local b i
  for i in 1 2; do b=$(ui | grep -oE "(text|content-desc)=\"$1\"[^>]*bounds=\"\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]\"" | head -1 | grep -oE '[0-9]+' | tail -4 | tr '\n' ' '); [ -n "$b" ] && break; sleep 1; done
  [ -z "$b" ] && { echo "TIDAK KETEMU: $1"; return; }
  set -- $b; adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)); }
tabs() { # the tab with this name: the lowest place it stands
  local b=$(ui | grep -oE "text=\"$1\"[^>]*bounds=\"\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]\"" | tail -1 | grep -oE '[0-9]+' | tail -4 | tr '\n' ' '); [ -z "$b" ] && { echo "TIDAK KETEMU tab: $1"; return; }; set -- $b; adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)); }
adb shell settings put global hide_error_dialogs 1; sleep 25; tap Wait; tap "Close app"
adb install -r "$1"; adb root; sleep 3; adb wait-for-device
adb shell pm grant $P android.permission.POST_NOTIFICATIONS
adb shell settings put global hide_error_dialogs 1
adb shell settings put secure immersive_mode_confirmations confirmed
adb logcat -c
adb shell am start -W -n $P/.MainActivity; sleep 8; adb shell am force-stop $P
D=/sdcard/Android/data/$P/files/unduhan; U=$(adb shell stat -c %u /data/data/$P); adb shell mkdir -p $D
for i in tPEE9ZwTmy0 dQw4w9WgXcQ jNQXAC9IVRw; do adb push tools/tall.video $D/$i.video; adb push tools/tall.audio $D/$i.audio; done; adb shell chown -R $U:ext_data_rw $D
put() { adb push $1 /data/data/$P/files/$2; adb shell chown $U:$U /data/data/$P/files/$2; }
c() { echo '{"id":"'$1'","title":"'$2'","channel":"Adhitia","length":20.0}'; }
A=$(c tPEE9ZwTmy0 "Lagu-Satu"); B=$(c dQw4w9WgXcQ "Lagu-Dua"); C=$(c jNQXAC9IVRw "Lagu-Tiga")
echo "[{\"clip\":$A,\"height\":720,\"done\":true,\"bytes\":6400000},{\"clip\":$B,\"height\":720,\"done\":true,\"bytes\":6400000},{\"clip\":$C,\"height\":720,\"done\":true,\"bytes\":6400000}]" > d.json; put d.json downloads.json
echo "{\"playlists\":[{\"id\":\"sore\",\"name\":\"Sore\",\"clips\":[$A,$B,$C]}]}" > l.json; put l.json library.json
echo '{"autoplay":false,"pip":false}' > s.json; put s.json settings.json
kini() { echo "KINI $1: $(adb shell dumpsys media_session | grep -A25 "$P" | grep -oE 'state=(PLAYING|PAUSED|STOPPED|NONE|BUFFERING)\([0-9]\)|state=[0-9], position=[0-9]+|description=[^,]*' | head -3 | tr '\n' ' ') notif=$(adb shell dumpsys notification --noredact | grep -c "NotificationRecord.*$P") layanan=$(adb shell dumpsys activity services $P | grep -c 'ServiceRecord.*PlaybackService') bunyi=$(adb shell dumpsys audio | grep -E "u/pid:$U/" | grep -c state:started) daftar=$(ui | grep -oE 'text="Sore  ·  [0-9/]+"' | head -1)"; }
S=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); W=${S%x*}; H=${S#*x}
adb shell am start -W -n $P/.MainActivity; sleep 6; tap Koleksi; sleep 2; adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/2)) 300; sleep 1; tap Sore; shot daftar 2
tap "Putar semua"; sleep 4; adb shell input tap $((W/2)) $((W*9/16)); sleep 1; tap "Ulangi: mati"; sleep 1; tap "Ulangi: semua"; sleep 1
tap "Acak: mati"; shot acak 1; tap "Acak: aktif"; shot acak_mati 1; tap "Ulangi: video ini"; sleep 1
R=$(ui | grep -oE 'content-desc="Geser untuk mengubah urutan"[^>]*bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | grep -oE '\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]' | tr '[],' '   '); set -- $R
adb shell input swipe $((($1+$3)/2)) $((($2+$4)/2)) $((($1+$3)/2)) $((${10}+(${12}-${10})*8/10)) 1800; shot urut 1
buang() { adb shell input keyevent KEYCODE_APP_SWITCH; shot terbaru_$1 3; adb shell input swipe $((W/2)) $((H/2)) $((W/2)) 60 150; shot dihapus_$1 3; kini "sesudah dihapus $1"; echo "TUGAS: $(adb shell dumpsys activity recents | grep 'Recent #' | grep -c $P)"; }
tap "Lagu-Satu"; sleep 2; adb shell input keyevent HOME; sleep 3; kini "di latar"; buang jalan
adb shell cmd statusbar expand-notifications; shot notifikasi 2; adb shell cmd statusbar collapse
adb shell am start -W -n $P/.MainActivity; shot buka_lagi 6; kini "dibuka lagi"
tap Koleksi; sleep 2; adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/2)) 300; sleep 1; tap Sore; sleep 2; tap "Lagu-Tiga"; sleep 25; kini "selesai"; adb shell input keyevent HOME; sleep 2; buang selesai
adb logcat -d -b crash > shots/crash.txt
