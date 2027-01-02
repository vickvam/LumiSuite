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
# straight to another app, without Home: by the recent ones, twice their button, and a swipe along the edge
pinned() { adb shell dumpsys activity activities | grep -c "mode=pinned" ; }
atas() { adb shell dumpsys activity activities | grep -m1 topResumedActivity | grep -oE "com\.[a-z.]+/" ; }
layar() { # the screen's own time is 10 seconds: on while it plays, large and small, and off again once it's paused
  bangun() { echo "LAYAR $1, $2: $(adb shell dumpsys power | grep -m1 -oE 'mWakefulness=[A-Za-z]+')"; }
  adb shell svc power stayon false; T0=$(adb shell settings get system screen_off_timeout | tr -d '\r'); adb shell settings put system screen_off_timeout 10000; adb shell am start -n $P/.MainActivity >/dev/null; sleep 28; bangun $1 "diputar, harus Awake"
  adb shell input keyevent HOME; sleep 28; bangun $1 "jendela kecil, harus Awake"; adb shell am start -n $P/.MainActivity >/dev/null; sleep 3
  adb shell cmd media_session dispatch pause; sleep 28; bangun $1 "dijeda, harus Asleep"; adb shell settings put system screen_off_timeout ${T0:-1800000}; adb shell input keyevent WAKEUP; sleep 1; adb shell wm dismiss-keyguard; sleep 2; adb shell am start -n $P/.MainActivity >/dev/null; sleep 2; adb shell cmd media_session dispatch play; sleep 3; bangun $1 "selesai"; }
ganti() { # what plays
  back() { adb shell am start -n $P/.MainActivity >/dev/null; sleep 3; [ "$(pinned)" = 0 ] || echo "PINDAH $1: masih kecil"; }
  nav() { adb shell cmd overlay enable com.android.internal.systemui.navbar.$1; sleep 5; }
  adb shell am start -n com.android.settings/.Settings >/dev/null; sleep 3; echo "PINDAH $1, aplikasi lain dibuka: $(pinned)"; back
  adb shell am start -n $P/.MainActivity >/dev/null; sleep 2; echo "PINDAH $1, dipanggil saat tampil, harus 0: $(pinned)"
  nav gestural; adb shell "cmd input motionevent DOWN $((W/2)) $((H-8)); for y in 100 250 400 550 650 700 702; do cmd input motionevent MOVE $((W/2)) \$(($H-y)); done; sleep 0.4; cmd input motionevent MOVE $((W/2)) $((H-703)); cmd input motionevent UP $((W/2)) $((H-703))"; shot "tahan1_$1" 0.3; shot "tahan2_$1" 2
  adb shell input tap $((W/2)) $((H/3)); shot "pindah_tahan_$1" 3; echo "PINDAH $1, geser tahan lalu pilih: $(pinned) $(atas)"; back
  adb shell input swipe $((W/5)) $((H-12)) $((W*9/10)) $((H-12)) 200; shot "pindah_gestur_$1" 3; echo "PINDAH $1, geser di tepi: $(pinned) $(atas)"; back
  nav threebutton
  adb shell input keyevent APP_SWITCH; shot "terkini_$1" 2.5; adb shell input tap $((W/2)) $((H/3)); shot "pindah_terkini_$1" 3; echo "PINDAH $1, dari aplikasi terbaru: $(pinned) $(atas)"; back
  adb shell input keyevent APP_SWITCH; sleep 1; adb shell input keyevent APP_SWITCH; sleep 3; echo "PINDAH $1, tombol dua kali: $(pinned) $(atas)"; back
  adb shell input keyevent HOME; sleep 3; echo "PINDAH $1, Home: $(pinned)"; back
  # as HyperOS does it: told a moment before the recent apps come
  adb shell "cmd activity broadcast -a com.miui.fullscreen_state_change --es state taskSnapshot >/dev/null; cmd input keyevent APP_SWITCH"; shot "poco_terkini_$1" 2.5; echo "PINDAH $1, cara HyperOS, di aplikasi terbaru: $(pinned)"; adb shell input tap $((W/2)) $((H/3)); shot "poco_pindah_$1" 3; echo "PINDAH $1, cara HyperOS: $(pinned) $(atas)"; back
  for k in 1 2 3 4 5 6; do [ "$(pinned)" = 0 ] && { adb shell input keyevent BACK; sleep 1.5; }; done; shot "pindah_kembali_$1" 1; echo "PINDAH $1, Kembali sampai keluar: $(pinned) $(atas)"; back; }
adb shell settings put global hide_error_dialogs 1; sleep 20; tap Wait; tap "Close app"
adb install -r "$1"; adb root; sleep 3; adb wait-for-device
adb shell pm grant $P android.permission.POST_NOTIFICATIONS; adb logcat -c
S=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); W=${S%x*}; H=${S#*x}
(adb shell screenrecord --time-limit 9 /sdcard/buka.mp4 &); sleep 1; adb shell am start -W -n $P/.MainActivity; sleep 9; adb pull /sdcard/buka.mp4 shots/buka.mp4
shot beranda 5; echo "BAWAAN $(adb shell cat /data/data/$P/files/settings.json)"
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
echo '{"mode":"Balance","floating":true}' > s.json; adb push s.json /data/data/$P/files/settings.json; adb shell chown $U:$U /data/data/$P/files/settings.json
adb shell am start -W -n $P/.MainActivity; sleep 9
# only the way to another app, while working on it
[ -f tools/fokus ] && { tap Koleksi; sleep 1; tap Unduhan; sleep 1; tap "Teh Hijau"; shot putar 5; ganti lagu; adb shell settings put global lumi_uji 1;  adb shell cmd statusbar expand-notifications; sleep 4; echo "PINDAH panel notifikasi, harus 0: $(pinned)"; adb shell cmd statusbar collapse; sleep 2; adb shell cmd statusbar expand-settings; sleep 4; echo "PINDAH panel kontrol, harus 0: $(pinned)"; adb shell cmd statusbar collapse; sleep 2; adb logcat -d | grep -iE "Lumi  |jendela kecil|enterPictureInPicture|PipTask" | tail -40; adb logcat -d -b crash > shots/crash.txt; kill $PANTAU; exit 0; }
shot beranda_seimbang 1; adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/4)) 400; shot beranda2 3; adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/4)) 400; shot beranda3 4; adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/4)) 400; shot beranda4 5
tap Koleksi; shot koleksi 2; tap "Sore di tepi pantai"; shot playlist_sendiri 2; adb shell input keyevent BACK; sleep 1; tap Unduhan; shot unduhan 2
tap "Teh Hijau"; shot mini 4; bunyi "putar unduhan"
adb shell input swipe $((W*3/4)) $((H-330)) $((W/5)) $((H-330)) 180; shot mini_geser 3; bunyi "geser mini"
adb shell input swipe $((W/2)) $((H-330)) $((W/2)) $((H/5)) 250; shot pemutar 3
adb shell input swipe $((W/5)) $((H*2/5)) $((W*4/5)) $((H*2/5)) 200; shot sampul_geser 0; shot sampul_geser2 3; bunyi "geser sampul"
adb shell "input tap $((W*3/4)) $((H*2/5)) & sleep 0.12; input tap $((W*3/4)) $((H*2/5))"; shot lompat 0.6
tap Lirik; shot lirik 5; shot lirik2 5; tap "Baris ketujuh"; shot lirik_ketuk 2; bunyi "ketuk lirik"
tap Terkait; shot terkait 7; tap Berikutnya tail; shot antrean 3
R=$(ui | grep -oE 'content-desc="Geser untuk mengubah urutan"[^>]*bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | grep -oE '\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]' | tr '[],' '   '); set -- $R
[ $# -ge 12 ] && adb shell input swipe $((($1+$3)/2)) $((($2+$4)/2)) $((($1+$3)/2)) $((${10}+(${12}-${10})*8/10)) 1500; shot antrean_urut 1
adb shell input swipe $((W/2)) $((H/8)) $((W/2)) $((H*4/5)) 250; shot panel_tutup 2
tap "Menu lagu"; shot menu_pemutar 2; tap "Timer tidur"; shot timer 1; tap "15 menit"; sleep 1; tap "Menu lagu"; sleep 1; tap "Tempo dan nada"; shot tempo 1; adb shell input keyevent BACK; sleep 1
tap "Menu lagu"; sleep 1; tap Equalizer; shot equalizer 2; tap Bass; shot equalizer_bass 1; adb shell input keyevent BACK; sleep 1
adb shell input keyevent HOME; sleep 3; bunyi "di latar belakang"; adb shell cmd statusbar expand-notifications; shot notifikasi 2; adb shell cmd statusbar collapse; adb shell am start -n $P/.MainActivity; sleep 2; adb shell input keyevent BACK; sleep 1; adb shell am start -n $P/.MainActivity; sleep 2
tap Beranda tail; sleep 1; tap Cari; sleep 1; adb shell input text tulus; shot saran 4; adb shell input keyevent ENTER; shot hasil 7; tap Album; shot hasil_album 5; tap Video; shot hasil_video 5; adb shell am start -n $P/.MainActivity -a android.intent.action.VIEW -d "https://music.youtube.com/channel/UC_DHlXllTSMB8pTC38_leFg"; shot artis 9; adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/4)) 400; shot artis2 3
adb shell am start -n $P/.MainActivity -a android.intent.action.VIEW -d "https://music.youtube.com/browse/MPREb_7FNmIeIV9kf"; shot album 8; adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/3)) 400; shot album2 2
tap Menu; shot menu_lagu 2; tap "Simpan ke playlist"; shot simpan 2; tap "Buat playlist baru"; sleep 1; adb shell input text Favorit; sleep 1; tap Simpan tail; shot simpan2 2
adb shell am start -n $P/.MainActivity -a android.intent.action.VIEW -d "https://music.youtube.com/watch?v=E7kHvjvU6JY"; shot tautan 8; bunyi tautan; for i in 1 2 3; do ui | grep -oE 'content-desc="Ulangi[^"]*"' | sed "s/^/UKUR /"; tap "Ulangi[^\"]*"; sleep 1; done; tap "Ulangi satu lagu"; shot sampul_tajam 1; adb shell input keyevent BACK; sleep 1
tap Jelajah; shot jelajah 7; tap "Suasana &amp; genre"; shot suasana 5; adb shell input keyevent BACK; sleep 1; tap "Tangga lagu"; shot tangga 6
echo "LAMA $(adb shell cat /data/data/$P/files/settings.json)"; tap Koleksi; sleep 1; tap Pengaturan; sleep 1; for i in 1 2 3 4 5; do adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/4)) 300; done; sleep 1; tap "Atur ke default"; shot atur_default 1; tap "Atur ke default" tail; sleep 1; echo "DIATUR $(adb shell cat /data/data/$P/files/settings.json)"; tap "Atur ke default"; shot sudah_default 1; tap Tutup; sleep 1; adb shell input keyevent BACK; sleep 1; tap Pengaturan; shot pengaturan 2; adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/4)) 400; shot pengaturan2 2; adb shell input swipe $((W/2)) $((H/4)) $((W/2)) $((H*3/4)) 200; adb shell input swipe $((W/2)) $((H/4)) $((W/2)) $((H*3/4)) 200; sleep 1; tap Tema; sleep 1; tap "Permukaan .terang."; shot terang 1; tap Beranda tail; shot terang_beranda 3; adb shell input swipe $((W/2)) $((H-330)) $((W/2)) $((H/5)) 250; shot terang_pemutar 3; adb shell input keyevent BACK; sleep 1
adb shell svc wifi disable; adb shell svc data disable; sleep 5; adb shell am start -n $P/.MainActivity; sleep 2; tap Koleksi; sleep 1; tap Unduhan; sleep 1; tap "Jatuh Suka"; shot offline 4; bunyi offline; shot antrean_habis 62; bunyi "antrean habis"; tap Putar; sleep 3; bunyi "putar lagi"; adb shell svc wifi enable; adb shell svc data enable; sleep 6
adb shell input swipe $((W/2)) $((H-330)) $((W/2)) $((H-60)) 120; shot tutup 2; bunyi "ditutup"
for x in audio video; do adb push tools/sample.$x $D/uji.$x; done; adb shell chown -R $U:ext_data_rw $D
tap Koleksi; sleep 1; tap Unduhan; tap "Hati-Hati di Jalan"; sleep 3; adb shell input swipe $((W/2)) $((H-330)) $((W/2)) $((H/5)) 250; sleep 2; tap Video; shot video 8; bunyi "video"; tap Lagu; shot lagu_lagi 4
tap "Ulangi semua"; ganti lagu; layar lagu; adb shell input keyevent HOME; shot pip 3; shot pip2 1; bunyi "dalam pip"
B=$(adb shell dumpsys activity activities | tr -d '\r' | grep -A12 'mode=pinned' | grep -oE 'mBounds=Rect\([0-9]+, [0-9]+ - [0-9]+, [0-9]+' | head -1 | grep -oE '[0-9]+' | tr '\n' ' '); [ -z "$B" ] && B=$(adb shell dumpsys activity activities | grep -oE 'pinned.*[Bb]ounds=.?Rect\([0-9]+, [0-9]+ - [0-9]+, [0-9]+|mBounds=Rect\([1-9][0-9]*, [0-9]+ - [0-9]+, [0-9]+' | head -1 | grep -oE '[0-9]+, [0-9]+ - [0-9]+, [0-9]+' | grep -oE '[0-9]+' | tr '\n' ' '); echo "UKUR pip $B"
set -- $B; adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)); sleep 1; adb shell input tap $(($3-64)) $(($2+64)); shot pip_tutup 3; bunyi "pip ditutup"; echo "UKUR tugas $(adb shell dumpsys activity recents | grep -c "A=.*$P")"
adb shell am start -n $P/.MainActivity; shot buka_lagi 6; bunyi "buka lagi, diam"; tap Putar tail; sleep 4; bunyi "buka lagi"
tap "Tutup pemutar"; sleep 1; bunyi "tombol tutup"
pip install -q --break-system-packages paho-mqtt cryptography
tap Beranda tail; sleep 1; tap "Dengar bersama"; sleep 3; adb shell input tap $((W/3)) $((H*515/1000)); sleep 2; adb shell input text ABCD2345; sleep 1; shot kode 0
(python3 tools/party.py ABCD2345 host 50 &); adb shell input keyevent ENTER; shot tamu 10; bunyi "tamu: putar"; sleep 9; bunyi "tamu: jeda"; shot tamu2 0; sleep 8; bunyi "tamu: lanjut dari 40"; sleep 12; bunyi "tamu: lagu lain"; shot tamu3 1
tap Keluar; sleep 2; tap "Buat ruang baru"; shot ruang 10; K=$(ui | tr '>' '\n' | grep -oE 'text="[A-Z0-9]{4} [A-Z0-9]{4}"' | grep -oE '[A-Z0-9]{4} [A-Z0-9]{4}' | tr -d ' '); echo "UKUR kode $K"
(python3 tools/party.py $K tamu 34 &); sleep 6; shot tuan 0; tap Koleksi; sleep 1; tap Unduhan; sleep 1; tap "Teh Hijau"; sleep 5; tap Jeda; sleep 4; tap Putar; sleep 5; shot tuan2 0; sleep 14
kill $PANTAU; adb logcat -d -b crash > shots/crash.txt; adb logcat -d -b all | grep "ANR in $P" > shots/macet.txt; adb logcat -d | grep -E "lumimusic|LumiMusic|AndroidRuntime|ExoPlayer" | tail -400 > shots/log.txt; adb shell dumpsys meminfo $P | head -40 > shots/mem.txt
# closed by itself, or stuck: that fails the run, and isn't only written down
if grep -q "Process: $P" shots/crash.txt || [ -s shots/macet.txt ]; then echo "::error::aplikasi tertutup sendiri atau macet"; grep -A12 "Process: $P" shots/crash.txt; cat shots/macet.txt; exit 1; fi
