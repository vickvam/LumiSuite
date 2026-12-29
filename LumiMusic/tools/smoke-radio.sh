#!/bin/bash
# Walks through the app on an emulator and keeps a picture of every step in shots/.
set -x
P=com.vickvam.lumimusic; mkdir -p shots; N=0
shot() { sleep "${2:-2}"; adb get-state >/dev/null 2>&1 || { echo "EMULATOR MATI: $1"; free -m; sudo dmesg | tail -15; cat shots/top.txt | tail -60; pkill -f qemu-system; exit 0; }; N=$((N+1)); adb exec-out screencap -p > "shots/$(printf %02d $N)-$1.png"; }
ui() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml; }
tap() { # by text or description
  local b i
  for i in 1 2; do b=$(ui | grep -oE "(text|content-desc)=\"$1\"[^>]*bounds=\"\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]\"" | ${2:-head} -1 | grep -oE '[0-9]+' | tail -4 | tr '\n' ' '); [ -n "$b" ] && break; sleep 1; done
  [ -z "$b" ] && { echo "TIDAK KETEMU: $1"; return; }
  set -- $b; adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)); }
bunyi() { echo "SUARA $1: $(adb shell dumpsys audio | grep -E "u/pid:$U/" | grep -c "state:started") $(adb shell dumpsys media_session | grep -A12 "$P" | grep -oE 'state=[A-Z]+\([0-9]\), position=[0-9]+|description=[^,]*' | head -2 | tr '\n' ' ')"; }
adb shell settings put global hide_error_dialogs 1; sleep 20; tap Wait; tap "Close app"
adb install -r "$1"; adb root; sleep 3; adb wait-for-device
adb shell pm grant $P android.permission.POST_NOTIFICATIONS; adb logcat -c
S=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); W=${S%x*}; H=${S#*x}
(adb shell screenrecord --time-limit 9 /sdcard/buka.mp4 &); sleep 1; adb shell am start -W -n $P/.MainActivity; sleep 9; adb pull /sdcard/buka.mp4 shots/buka.mp4
shot beranda 5
(while sleep 4; do echo "$(date +%T) host $(free -m | awk 'NR==2{print $7}')MB qemu $(ps -eo rss,args | awk '/qemu-system/&&!/awk/{print int($1/1024)}' | sort -n | tail -1)MB app $(timeout 4 adb shell dumpsys meminfo -s $P | grep -oE '(TOTAL PSS|Graphics): +[0-9]+' | tr -s ' \n' ' ')"; done > shots/top.txt 2>/dev/null) &
PANTAU=$!
adb shell am force-stop $P; U=$(adb shell stat -c %u /data/data/$P); D=/sdcard/Android/data/$P/files/unduhan
# finished downloads, to test playing without YouTube's player, which refuses the test servers
adb shell mkdir -p $D
cat > d.json <<J
[{"song":{"id":"E7kHvjvU6JY","title":"Hati-Hati di Jalan","artists":[{"name":"Tulus","id":"UC_DHlXllTSMB8pTC38_leFg"}],"album":{"name":"Manusia","id":"MPREb_7FNmIeIV9kf"},"cover":"https://yt3.googleusercontent.com/0LkNos-al_3gRdfeVnsoULGEInj8_1uQkE4p9nT_6heSYKzO2emQrqm-XcexNEhl_sfTueS-gT45yoQ=w120-h120-l90-rj","length":242.0},"done":true,"bytes":1900000,"added":3},
{"song":{"id":"5F28ye50-Kc","title":"Teh Hijau","artists":[{"name":"Tulus","id":"UC_DHlXllTSMB8pTC38_leFg"}],"cover":"https://yt3.googleusercontent.com/xrGDyYO3umAVFdsdyIM2G451xiAxCD6haJkCQel6TQlqE-XsEUCGsj_Q5Er4YjFpjWqv-_Ze-VaPPL0j=w120-h120-l90-rj","length":213.0},"done":true,"bytes":1900000,"added":2},
{"song":{"id":"qrnJL6P-QqQ","title":"Jatuh Suka","artists":[{"name":"Tulus","id":"UC_DHlXllTSMB8pTC38_leFg"}],"cover":"https://yt3.googleusercontent.com/0LkNos-al_3gRdfeVnsoULGEInj8_1uQkE4p9nT_6heSYKzO2emQrqm-XcexNEhl_sfTueS-gT45yoQ=w120-h120-l90-rj","length":235.0},"done":true,"bytes":1900000,"added":1}]
J
for i in E7kHvjvU6JY 5F28ye50-Kc qrnJL6P-QqQ; do adb push tools/sample.audio $D/$i.audio; done
printf '[00:00.50]Baris pertama uji\n[00:03.00]Baris kedua uji\n[00:06.00]Baris ketiga uji\n[00:10.00]Baris keempat yang cukup panjang untuk dua baris\n[00:14.00]Baris kelima uji\n[00:18.00]Baris keenam\n[00:24.00]Baris ketujuh\n[00:30.00]Baris kedelapan\n[00:40.00]Baris terakhir\n' > w.lrc; adb push w.lrc $D/5F28ye50-Kc.lrc
adb shell chown -R $U:ext_data_rw $D; adb push d.json /data/data/$P/files/downloads.json; adb shell chown $U:$U /data/data/$P/files/downloads.json
python3 - <<'Y'
import json
d=[x['song'] for x in json.load(open('d.json'))]
json.dump({"history":[dict(s,at=1) for s in d]+[dict(d[0],id=str(i)*11,title="Lagu %d"%i) for i in range(8)],"liked":d[:2],"counts":{d[0]['id']:5,d[1]['id']:3},"playlists":[{"id":"own1","name":"Sore di tepi pantai","songs":d}]},open('l.json','w'))
Y
adb push l.json /data/data/$P/files/library.json; adb shell chown $U:$U /data/data/$P/files/library.json
echo '{"mode":"Balance","floating":false}' > s.json; adb push s.json /data/data/$P/files/settings.json; adb shell chown $U:$U /data/data/$P/files/settings.json
adb push tools/sample.audio $D/uji.audio; adb shell chown -R $U:ext_data_rw $D
adb shell am start -W -n $P/.MainActivity; sleep 9
antre() { echo "UKUR $1: $(adb shell dumpsys media_session | grep -A40 "$P" | grep -oE 'size=[0-9]+' | head -1) $(adb shell dumpsys media_session | grep -A14 "$P" | grep -oE 'description=[^,]*|state=[A-Z]+|position=[0-9]+' | tr '\n' ' ')"; }
atas() { adb shell input swipe $((W/2)) $((H/3)) $((W/2)) $((H*3/4)) 200; sleep 1; }
besar() { adb shell input swipe $((W/2)) $((H-330)) $((W/2)) $((H/5)) 250; sleep 2; }
radio() { tap Beranda; sleep 1; tap Pengaturan; sleep 2; ui | grep -q "$1" || { adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/3)) 400; sleep 1; }; tap "$1"; sleep 1; shot setelan 0; }
tap Beranda; atas; tap "Teh Hijau"; sleep 9; antre "satu lagu, radio hidup"; besar; shot pemutar 0; ui | grep -c 'text="Radio"' | sed 's/^/UKUR tombol radio: /'
tap "Menu lagu"; shot menu 1; adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 1
radio "Radio setelah satu lagu"; antre "radio satu lagu dimatikan"; adb shell input keyevent BACK; sleep 1; besar; tap Berikutnya tail; shot antrean_mati 2; adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK
sleep 55; antre "sesudah lagu habis"; sleep 12; antre "tetap berhenti"; shot berhenti 0
tap Beranda; atas; tap "Hati-Hati di Jalan"; sleep 8; antre "satu lagu, radio mati"
tap Koleksi; sleep 1; tap "Sore di tepi pantai"; sleep 2; tap "Jatuh Suka"; sleep 8; antre "lagu terakhir playlist, radio mati"; sleep 62; antre "playlist habis"
radio "Radio setelah playlist"; antre "radio playlist dinyalakan saat berhenti"; adb shell input keyevent BACK; sleep 1
tap Koleksi; sleep 1; tap "Sore di tepi pantai"; sleep 2; tap "Jatuh Suka"; sleep 12; antre "lagu terakhir playlist, radio hidup"; sleep 60; antre "lanjut ke lagu serupa"
tap Beranda; atas; tap "Lagu 1"; sleep 6; besar; tap Unduh; for i in 1 2 3 4 5 6 7 8 9; do sleep 1; echo "UKUR tombol unduh: $(ui | grep -oE 'text="([0-9]+%|Unduh|Terunduh)"' | tr '\n' ' ')"; [ $i = 2 ] && shot mengunduh 0; done; shot terunduh 0
tap Terunduh; sleep 1; shot menu_terunduh 0; tap "Hapus unduhan"; sleep 2; echo "UKUR setelah dihapus: $(ui | grep -oE 'text="([0-9]+%|Unduh|Terunduh)"' | tr '\n' ' ')"; shot dihapus 0
tap Unduh; sleep 2; tap "[0-9]+%"; sleep 1; shot menu_batal 0; tap "Batalkan unduhan"; sleep 2; echo "UKUR setelah dibatalkan: $(ui | grep -oE 'text="([0-9]+%|Unduh|Terunduh)"' | tr '\n' ' ')"; sleep 9; echo "UKUR tetap batal: $(ui | grep -oE 'text="([0-9]+%|Unduh|Terunduh)"' | tr '\n' ' ')"
kill $PANTAU; adb logcat -d -b crash > shots/crash.txt; adb logcat -d | grep -E "lumimusic|LumiMusic|AndroidRuntime|ExoPlayer" | tail -400 > shots/log.txt
true
