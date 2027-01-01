#!/bin/bash
# YouTube refuses the addresses: its own player takes over. First YouTube's real one, as far as it answers a test server, then one that stands for it.
set -x
P=com.vickvam.lumitube; mkdir -p shots; adb wait-for-device; adb shell settings put global hide_error_dialogs 1; sleep 25; adb shell am force-stop com.google.android.apps.nexuslauncher; N=${N:-0}
shot() { sleep "${2:-2}"; N=$((N+1)); adb exec-out screencap -p > "shots/$(printf %02d $N)-$1.png"; }
ui() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml; }
tap() { local b i; for i in 1 2 3; do b=$(ui | grep -oE "(text|content-desc)=\"$1\"[^>]*bounds=\"\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]\"" | head -1 | grep -oE '[0-9]+' | tail -4 | tr '\n' ' '); [ -n "$b" ] && break; sleep 1; done
  [ -z "$b" ] && { echo "TIDAK KETEMU: $1"; return; }; set -- $b; adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)); }
said() { adb logcat -d | grep -oE "PEMUTAR [^\"]*" | grep -v halaman | tail -1; }
uji() { local r=$(said); echo "$r" | grep -qE "$2" && echo "RESMI LOLOS $1: $r" || echo "RESMI GAGAL $1: $r"; }
buka() { adb shell am start -W -n $P/.MainActivity -a android.intent.action.VIEW -d "$1" >/dev/null; }
S=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); W=${S%x*}; H=${S#*x}
adb root; sleep 3; adb wait-for-device; adb install -r "$1"; adb shell pm grant $P android.permission.POST_NOTIFICATIONS; adb shell settings put global hide_error_dialogs 1
adb shell am start -W -n $P/.MainActivity; sleep 12
U=$(adb shell stat -c %u /data/data/$P); adb shell am force-stop $P; echo > kosong.js; adb push kosong.js /data/data/$P/files/pemutar.js; adb shell chown $U:$U /data/data/$P/files/pemutar.js; adb shell am start -W -n $P/.MainActivity; sleep 10
buka "https://www.youtube.com/watch?v=dQw4w9WgXcQ"; shot resmi_asli 30; shot resmi_asli2 10
adb logcat -d | grep -E "LumiTube|chromium" | tail -30
U=$(adb shell stat -c %u /data/data/$P); adb shell am force-stop $P
adb push tools/pemutar-uji.js /data/data/$P/files/pemutar.js; adb shell chown $U:$U /data/data/$P/files/pemutar.js
echo '{"autoplay":true,"background":true,"pip":true}' > s.json; adb push s.json /data/data/$P/files/settings.json; adb shell chown $U:$U /data/data/$P/files/settings.json
adb logcat -c; adb shell am start -W -n $P/.MainActivity; sleep 8
buka "https://www.youtube.com/watch?v=aqz-KE-bpKQ"; shot resmi_putar 14; uji "diputar" "aqz-KE-bpKQ keadaan 1"
ui | grep -oE 'text="[^"]{3,}"' | head -40
adb shell input tap $((W/2)) $((W*9/32+80)); sleep 2; uji "dijeda lewat tombolnya sendiri" "keadaan 2"
adb shell input tap $((W/2)) $((W*9/32+80)); sleep 2; uji "lanjut lewat tombolnya sendiri" "keadaan 1"
tap Perkecil; shot resmi_kecil 2; echo "diperkecil, halamannya ditutup: $(said)"
adb shell input tap $((W/3)) $((H-280)); shot resmi_besar_lagi 4; uji "lanjut dari tempat yang sama" "keadaan 1 detik ([3-9]|[12][0-9])"
adb shell input keyevent HOME; sleep 3; uji "berhenti di luar aplikasi" "keadaan 2"; echo "jendela kecil, harus 0: $(adb shell dumpsys activity activities | grep -c mode=pinned)"
adb shell am start -n $P/.MainActivity >/dev/null; sleep 3; uji "lanjut saat kembali" "keadaan 1"
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; shot resmi_mendatar 4; adb shell settings put system user_rotation 0; sleep 3
tap Berikutnya; shot resmi_berikutnya 5; echo "berikutnya: $(said)"
sleep 42; echo "sesudah habis, video lain: $(said)"; shot resmi_otomatis 1
adb shell input keyevent BACK; sleep 1; tap "Tutup player"; sleep 1
buka "https://www.youtube.com/watch?v=TERTUTUP123"; shot resmi_tertutup 8
adb shell input keyevent BACK; sleep 1; tap "Tutup player"; sleep 1
buka "https://www.youtube.com/shorts/tPEE9ZwTmy0"; shot resmi_shorts 12; uji "Shorts diputar" "keadaan 1"
adb shell input swipe $((W/2)) $((H*6/10)) $((W/2)) $((H*25/100)) 200; shot resmi_shorts2 6; echo "Shorts berikutnya: $(said)"
adb shell input swipe $((W/2)) $((H*3/10)) $((W/2)) $((H*65/100)) 200; sleep 5; uji "Shorts kembali" "tPEE9ZwTmy0 keadaan 1"
tap Komentar; shot resmi_shorts_komentar 4; adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 1; adb shell am start -n $P/.MainActivity >/dev/null; sleep 2
b=$(ui | grep -oE "text=\"Shorts\"[^>]*bounds=\"\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]\"" | tail -1 | grep -oE "[0-9]+" | tail -4 | tr "\n" " "); set -- $b; adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)); sleep 14; A=$(said); shot resmi_tab_shorts 1; adb shell input swipe $((W/2)) $((H*6/10)) $((W/2)) $((H*25/100)) 200; sleep 6; C=$(said); shot resmi_tab_shorts2 1; [ "$(echo $A | cut -d' ' -f2)" != "$(echo $C | cut -d' ' -f2)" ] && echo "RESMI LOLOS geser ke Short lain: $A -> $C" || echo "RESMI GAGAL geser ke Short lain: $A -> $C"
adb shell svc wifi disable; adb shell svc data disable; sleep 4; adb shell input keyevent BACK; sleep 1; buka "https://www.youtube.com/watch?v=jNQXAC9IVRw"; shot resmi_offline 8; adb shell svc wifi enable; adb shell svc data enable
adb logcat -d -b events | grep -E "am_proc_died|am_kill|am_crash|am_anr" | grep -E "$P|webview|launcher" | sed "s/^/MATI /" | tail -12; adb logcat -d | grep -iE "lowmemorykiller.*$P|Fatal signal|has died.*$P|$P.*has died" | tail -8
adb logcat -d | grep -oE "^.{18}|PEMUTAR (halaman|[^ ]* siap).*" | grep -B1 PEMUTAR | tail -40; adb logcat -d -b crash > shots/crash.txt; grep -A12 "$P" shots/crash.txt | head -40; adb logcat -d | grep -E "PEMUTAR|LumiTube" | tail -80 > shots/resmi.txt
true
