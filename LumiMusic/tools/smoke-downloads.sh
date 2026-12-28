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
echo '{"mode":"Balance","floating":true,"copyToMusic":false}' > s.json; adb push s.json /data/data/$P/files/settings.json; adb shell chown $U:$U /data/data/$P/files/settings.json
adb shell am start -W -n $P/.MainActivity; sleep 9
sudo apt-get install -y ffmpeg >/dev/null 2>&1
ffmpeg -v error -y -f lavfi -i "sine=440:d=60" -c:a aac -b:a 64k -movflags +frag_keyframe+empty_moov+default_base_moof -frag_duration 5000000 -f mp4 aac.audio; adb push aac.audio $D/qrnJL6P-QqQ.audio; adb shell chown -R $U:ext_data_rw $D
tap Koleksi; sleep 1; tap Pengaturan; sleep 1; for i in 1 2 3; do adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/3)) 400; sleep 1; done; shot setelan 1; tap "Simpan juga ke folder Musik"; shot setelan2 12
adb shell ls -la /sdcard/Music/LumiMusic | sed "s/^/UKUR /"; adb shell content query --uri content://media/external/audio/media --projection _display_name:title:artist:album:duration:mime_type:is_music | sed "s/^/UKUR /"
adb pull /sdcard/Music/LumiMusic salinan; for f in salinan/*; do echo "UKUR == $f"; ffprobe -v warning -show_entries format=format_name,duration:format_tags=title,artist,album:stream=codec_name,width:stream_tags=title,artist,album -of compact "$f" 2>&1 | sed "s/^/UKUR /"; ffmpeg -v error -i "$f" -f null - 2>&1 | head -3 | sed "s/^/UKUR galat /"; done
adb shell pm grant $P android.permission.READ_MEDIA_AUDIO; adb shell input keyevent BACK; sleep 1; tap "File di HP"; shot file_hp 4; adb shell input keyevent BACK; sleep 1; tap Unduhan; sleep 1; tap "Jatuh Suka"; sleep 4; bunyi aac; shot unduhan 0
tap Pilih; sleep 1; shot pilih 0; tap "Teh Hijau"; tap "Hati-Hati di Jalan" tail; shot pilih2 1; tap "Hapus 2 unduhan"; shot pilih3 1; tap Hapus tail; shot pilih4 3; adb shell ls /sdcard/Music/LumiMusic $D | sed "s/^/UKUR sisa /"
adb shell input keyevent BACK; sleep 1; adb shell am start -n $P/.MainActivity -a android.intent.action.VIEW -d "https://music.youtube.com/browse/MPREb_7FNmIeIV9kf"; shot album 8; tap Pilih; sleep 1; tap "Tujuh Belas"; tap Kelana; shot album_pilih 1; tap "Pilih semua"; shot album_semua 1; tap "Unduh [0-9]* lagu"; shot album_unduh 3; tap Koleksi; sleep 1; shot koleksi_akhir 1
kill $PANTAU; adb logcat -d -b crash > shots/crash.txt; adb logcat -d | grep -E "lumimusic|LumiMusic|AndroidRuntime|ExoPlayer" | tail -400 > shots/log.txt; adb shell dumpsys meminfo $P | head -40 > shots/mem.txt
true
