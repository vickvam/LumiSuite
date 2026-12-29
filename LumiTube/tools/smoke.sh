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
adb shell wm density 470
adb push tools/sample.video $D/tPEE9ZwTmy0.video; adb push tools/sample.audio $D/tPEE9ZwTmy0.audio; adb shell chown -R $U:ext_data_rw $D
adb shell am start -W -n $P/.MainActivity; sleep 6; tap Koleksi; sleep 2; adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/3)) 300; sleep 1; tap Sore; sleep 2; tap "Lagu-Satu"; sleep 4
adb shell input keyevent KEYCODE_MEDIA_PAUSE; sleep 1; ui | grep -q 'Layar penuh' || adb shell input tap $((W/2)) $((W*5/16)); sleep 1; tap "Layar penuh"; sleep 3; shot penuh 0
buka() { ui | grep -q 'Pengaturan player' || adb shell input tap $((H/2)) $((W/2)); sleep 1; tap "Pengaturan player"; sleep 1; }
bilah() { echo "UKUR $1: bilah=$(adb shell dumpsys window | grep -oE 'type=(statusBars|navigationBars)[^}]*visible=(true|false)' | grep -oE '(statusBars|navigationBars)|visible=[a-z]+' | sort | uniq -c | tr '\n' ' ') isi=$(ui | grep -oE 'text="(Kualitas|Kecepatan putar|Subtitle|Putar berulang|Timer tidur|Unduh)"' | wc -l)"; }
buka; shot menu 0; bilah menu; tap "Kecepatan putar"; shot kecepatan 1; tap "1,5×"; sleep 1; buka; shot menu_kecepatan 0; tap "Timer tidur"; shot timer 1; adb shell input keyevent BACK; sleep 1; shot sesudah_kembali 0
buka; tap Kualitas; shot kualitas 1; adb shell input keyevent BACK; sleep 1; buka; tap Subtitle; shot subtitle 1; adb shell input tap 200 500; sleep 1; shot ditutup_sentuhan 0
buka; tap Unduh; shot unduh 6; bilah unduh; adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 2
ui | grep -q 'Pengaturan player' || adb shell input tap $((W/2)) $((W*5/16)); sleep 1; tap "Pengaturan player"; shot menu_tegak 2
adb logcat -d -b crash > shots/crash.txt
