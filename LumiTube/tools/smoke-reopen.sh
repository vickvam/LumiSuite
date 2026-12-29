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
echo '{"autoplay":false,"pip":false,"mode":"Balance"}' > s.json; put s.json settings.json
kini() { echo "KINI $1: $(adb shell dumpsys media_session | grep -A25 "$P" | grep -oE 'state=(PLAYING|PAUSED|STOPPED|NONE|BUFFERING)\([0-9]\)|state=[0-9], position=[0-9]+|description=[^,]*' | head -3 | tr '\n' ' ') notif=$(adb shell dumpsys notification --noredact | grep -c "NotificationRecord.*$P") layanan=$(adb shell dumpsys activity services $P | grep -c 'ServiceRecord.*PlaybackService') bunyi=$(adb shell dumpsys audio | grep -E "u/pid:$U/" | grep -c state:started) daftar=$(ui | grep -oE 'text="Sore  ·  [0-9/]+"' | head -1)"; }
S=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); W=${S%x*}; H=${S#*x}
hidup() { echo "KINI $1: proses=$(adb shell pidof $P | wc -w) layanan=$(adb shell dumpsys activity services $P | grep -c 'ServiceRecord.*PlaybackService') tugas=$(adb shell dumpsys activity recents | grep 'Recent #' | grep -c $P) $(adb shell dumpsys media_session | grep -A25 "$P" | grep -oE 'state=(PLAYING|PAUSED|STOPPED|NONE|BUFFERING)|description=[^,]*' | head -2 | tr '\n' ' ') layar=$(ui | grep -oE 'text="(Lagu-[A-Z][a-z]+|Teh Hijau|Jatuh Suka|Hati-Hati di Jalan)"|content-desc="(Tutup pemutar|Tutup|Jeda|Putar)"' | sort -u | tr '\n' ' ')"; }
buang() { adb shell input keyevent HOME; sleep 2; for k in 1 2 3; do adb shell input keyevent KEYCODE_APP_SWITCH; sleep 3; adb shell input swipe $((W/2)) $((H/2)) $((W/2)) 60 150; sleep 3; [ "$(adb shell dumpsys activity recents | grep 'Recent #' | grep -c $P)" = 0 ] && break; adb shell input keyevent HOME; sleep 2; done; I=$(adb shell am stack list | grep $P | grep -oE 'taskId=[0-9]+' | head -1 | cut -d= -f2); [ -n "$I" ] && { echo "DIBUANG LEWAT PERINTAH $I"; adb shell am stack remove $I; sleep 3; }; }
# a new window in the same process, as when the system keeps the process after clearing
baru() { adb shell am start -W -f 0x10008000 -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n $P/.MainActivity; sleep 8; }
matikan() { adb shell input keyevent HOME; sleep 2; adb shell am make-uid-idle $P; adb shell am stopservice $P/.PlaybackService; sleep 3; }
buka() { adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n $P/.MainActivity; sleep 8; }
buka
gulir() { tap Beranda; sleep 1; adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/4)) 200; sleep 1; adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/4)) 200; sleep 1; }
putar() { tap Koleksi; sleep 2; adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/2)) 300; sleep 1; tap Sore; sleep 2; tap "$1"; sleep 4; }
jeda() { adb shell input keyevent KEYCODE_MEDIA_PAUSE; sleep 2; }
gulir; shot gulir 0; putar "Lagu-Satu"; jeda; hidup "dijeda"; shot dijeda 0; matikan; hidup "layanan mati"; buang; hidup "dibersihkan"; buka; hidup "A dibuka lagi"; shot A 0
putar "Lagu-Satu"; jeda; buang; buka; hidup "B dijeda, langsung dibersihkan"; shot B 0
putar "Lagu-Satu"; jeda; adb shell input keyevent HOME; sleep 2; buka; hidup "C hanya Home, harus tetap ada"; shot C 0
adb shell input keyevent KEYCODE_MEDIA_PLAY; sleep 2; adb shell input tap $((W/2)) $((W*9/16)); sleep 1; shot kontrol 0
(adb shell screenrecord --time-limit 14 --bit-rate 12000000 /sdcard/ombak.mp4 &); sleep 2; adb shell input tap $((W/2)) $((W*9/16)); sleep 1; adb shell input keyevent KEYCODE_MEDIA_PAUSE; sleep 2; adb shell input keyevent KEYCODE_MEDIA_PLAY; sleep 2; tap "Layar penuh"; sleep 2; adb shell input keyevent BACK; sleep 1; adb shell input tap $((W/2)) $((W*9/16)); sleep 7; adb pull /sdcard/ombak.mp4 shots/ombak.mp4
putar "Lagu-Satu"; jeda; matikan; baru; hidup "G proses hidup, jendela baru"; shot G 0
adb logcat -d -b crash > shots/crash.txt
