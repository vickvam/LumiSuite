#!/bin/bash
# Walks through the app on an emulator and keeps a picture of every step in shots/.
set -x
P=com.vickvam.lumitube; mkdir -p shots; N=0
shot() { sleep "${2:-2}"; N=$((N+1)); adb exec-out screencap -p > "shots/$(printf %02d $N)-$1.png"; }
ui() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml; }
tap() { # by text or description
  local b; b=$(ui | grep -oE "(text|content-desc)=\"$1\"[^>]*bounds=\"\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]\"" | head -1 | grep -oE '[0-9]+' | tail -4 | tr '\n' ' ')
  set -- $b; [ -n "$4" ] && adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)) || echo "TIDAK KETEMU: $1"; }
adb install -r "$1"; adb root; sleep 3; adb wait-for-device
adb shell pm grant $P android.permission.POST_NOTIFICATIONS
adb shell settings put secure immersive_mode_confirmations confirmed
adb logcat -c
adb shell am start -W -n $P/.MainActivity
shot beranda 14
# a finished download, to test offline playback without YouTube
D=/sdcard/Android/data/$P/files/unduhan
adb shell am force-stop $P
adb shell mkdir -p $D; adb push tools/sample.video $D/aqz-KE-bpKQ.video; adb push tools/sample.audio $D/aqz-KE-bpKQ.audio; adb push tools/sample.jpg $D/aqz-KE-bpKQ.jpg
U=$(adb shell stat -c %u /data/data/$P); adb shell chown -R $U:ext_data_rw $D
echo '[{"clip":{"id":"aqz-KE-bpKQ","title":"Uji pemutaran offline LumiTube","channel":"LumiTube","length":60.0,"views":"1.2M views","age":"3 days ago"},"height":720,"done":true,"bytes":6400000}]' > d.json
adb push d.json /data/data/$P/files/downloads.json; adb shell chown $U:$U /data/data/$P/files/downloads.json
adb shell am start -W -n $P/.MainActivity; sleep 6
S=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); W=${S%x*}; H=${S#*x}
tap Koleksi; shot koleksi
tap Unduhan; shot unduhan
tap "Uji pemutaran offline LumiTube"; shot putar 5
V=$((W*9/32+80))
adb shell input tap $((W/2)) $V; shot kontrol 1; sleep 4
adb shell input swipe $((W/2)) $V $((W/2)) $V 5000 & shot tahan2x 2.5; wait
adb shell input tap $((W/4)) $V; sleep 1
adb shell input swipe $((W/2)) $V $((W/2)) $((H*7/10)) 250; shot mini 2
adb shell input tap $((W/2)) $((H-280)); shot buka 2
adb shell input swipe $((W/2)) $V $((W/2)) $((H*7/10)) 2000 & shot seret 0.9; wait; sleep 1
adb shell input tap $((W/2)) $((H-280)); sleep 2
adb shell "input tap $((W*9/10)) $V & sleep 0.12; input tap $((W*9/10)) $V"; shot lompat 0; sleep 2
adb shell input tap $((W/2)) $V; sleep 0.4; adb shell input tap $((W*94/100)) $((W*9/16+30)); shot penuh 4
adb shell input keyevent BACK; shot kembali 3
adb shell input keyevent HOME; shot pip 4
adb shell dumpsys media_session | grep -E "state=PlaybackState|description=" | head -4
adb shell am start -n $P/.MainActivity; sleep 3; adb shell input keyevent BACK; sleep 1; shot mini2 1; tap "Tutup player"; sleep 1
tap Riak; shot riak 9
tap Langganan; shot langganan 3
tap Beranda; sleep 1; tap Cari; sleep 1; adb shell input text "resep%snasi"; shot saran 4
adb shell input keyevent ENTER; shot hasil 9
adb shell input keyevent BACK; sleep 1
tap Koleksi; sleep 1; tap Pengaturan; shot pengaturan 2
tap Seimbang; shot seimbang 1
tap "Cek update"; shot update 5
adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/4)) 300; shot pengaturan2 1
tap Tema; sleep 1; tap "Permukaan .terang."; sleep 1
adb shell input keyevent BACK; sleep 1; tap Beranda; shot beranda_terang 4
adb shell am start -W -n $P/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT https://youtu.be/aqz-KE-bpKQ; shot tautan 4; adb shell input keyevent BACK; sleep 1; tap "Tutup player"; sleep 1
tap Koleksi; sleep 1; tap Unduhan; sleep 1; tap "Uji pemutaran offline LumiTube"; shot putar_terang 5
adb shell input swipe $((W/4)) $((W*9/16+80)) $((W*6/10)) $((W*9/16+80)) 2500 & shot geser 1.3; wait
adb shell input keyevent BACK; sleep 1; tap "Tutup player"
tap Koleksi; sleep 1; tap "Masuk ke YouTube"; shot login 14
adb logcat -d -b crash > shots/crash.txt
adb logcat -d | grep -E "lumitube|AndroidRuntime|ExoPlayer|MediaCodec" | tail -400 > shots/log.txt
adb shell dumpsys meminfo $P | head -40 > shots/mem.txt
true
