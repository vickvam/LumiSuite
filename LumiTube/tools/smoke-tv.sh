#!/bin/bash
# Walks through the television app with nothing but the keys of a remote and keeps a picture of every step.
set -x
P=com.vickvam.lumitube.tv; mkdir -p shots; N=0
shot() { sleep "${2:-2}"; N=$((N+1)); adb exec-out screencap -p > "shots/$(printf %02d $N)-$1.png"; }
k() { for i in "$@"; do adb shell input keyevent $i; sleep 0.45; done; }
hold() { adb shell input keyevent --longpress $1; }
U_=19; D=20; L=21; R=22; OK=23; B=4
sleep 15; adb install -r "$1"; adb root; sleep 4; adb wait-for-device; adb logcat -c
adb shell cat /proc/meminfo | head -1; adb shell wm size; adb shell wm density
S=/sdcard/Android/data/$P/files/unduhan; U=$(adb shell stat -c %u /data/data/$P)
LV=$(curl -s -X POST 'https://www.youtube.com/youtubei/v1/search?prettyPrint=false' -H 'Content-Type: application/json' -d '{"context":{"client":{"clientName":"WEB","clientVersion":"2.20261201.00.00","hl":"en","gl":"ID"}},"query":"live cricket","params":"EgJAAQ=="}' | grep -oE '"videoRenderer":\{"videoId":"[^"]{11}' | head -1 | tail -c 12); echo "SIARAN $LV"
adb shell mkdir -p $S /data/data/$P/files
for i in aqz-KE-bpKQ $LV; do adb push tools/sample.video $S/$i.video; adb push tools/sample.audio $S/$i.audio; done; adb push tools/sample.jpg $S/aqz-KE-bpKQ.jpg
for i in tPEE9ZwTmy0 dQw4w9WgXcQ; do adb push tools/tall.video $S/$i.video; adb push tools/tall.audio $S/$i.audio; done
echo '[{"clip":{"id":"aqz-KE-bpKQ","title":"Big Buck Bunny 60fps 4K","channel":"Blender","length":60.0},"height":720,"done":true,"bytes":6400000},{"clip":{"id":"'$LV'","title":"Siaran uji","channel":"LumiTube","length":60.0},"height":720,"done":true,"bytes":6400000},{"clip":{"id":"tPEE9ZwTmy0","title":"Shorts satu","channel":"A","length":20.0,"short":true},"height":720,"done":true,"bytes":6400000},{"clip":{"id":"dQw4w9WgXcQ","title":"Shorts dua","channel":"B","length":20.0,"short":true},"height":720,"done":true,"bytes":6400000}]' > d.json; adb push d.json /data/data/$P/files/downloads.json
NOW=$(date +%s)
echo '{"history":[{"id":"aqz-KE-bpKQ","title":"Big Buck Bunny 60fps 4K","channel":"Blender","length":635.0,"views":"23M views","stopped":120.0,"seen":'$NOW'},{"id":"jNQXAC9IVRw","title":"Me at the zoo","channel":"jawed","length":19.0,"views":"300M views","seen":'$((NOW-60))'}],"playlists":[{"id":"uji","name":"Daftar uji","clips":[{"id":"aqz-KE-bpKQ","title":"Satu","channel":"Blender","length":635.0},{"id":"jNQXAC9IVRw","title":"Dua","channel":"jawed","length":19.0},{"id":"dQw4w9WgXcQ","title":"Tiga","channel":"Rick","length":213.0},{"id":"XqZsoesa55w","title":"Empat","channel":"Pinkfong","length":136.0},{"id":"tPEE9ZwTmy0","title":"Lima","channel":"A","length":90.0}]}]}' > l.json; adb push l.json /data/data/$P/files/library.json
echo '{"mode":"Balance"}' > s.json; adb push s.json /data/data/$P/files/settings.json
adb shell chown -R $U:$U /data/data/$P/files; adb shell chown -R $U /sdcard/Android/data/$P
adb shell getprop ro.build.version.release
(adb shell screenrecord --time-limit 25 --bit-rate 6000000 /sdcard/buka.mp4 &); sleep 1.5
adb shell am start -n $P/com.vickvam.lumitube.MainActivity; sleep 27; adb pull /sdcard/buka.mp4 shots/buka.mp4
shot beranda 1
k $R; shot kanan 1; k $U_ $R $R $OK; shot topik 8; k $D $D $R $R $R $R $R $R $R; shot topik_geser 1; k $U_ $U_ $R $OK; shot topik_ganti 8; k $L $L $L $L $L $OK; sleep 2; k $D; shot bawah 1; k $D $D; shot bawah2 2; k $D $D $D; shot bawah3 3
hold $OK; shot menu 1; k $D $D; shot menu2 1; k $B; shot menu_tutup 1
k $B; shot rel 1; k $U_; shot rel_atas 1; k $D $D; shot rel_shorts 1; k $OK; shot shorts 8
k $D; shot shorts2 5; k $R; shot shorts_panel 1; k $D $D $OK; shot shorts_komentar 5; k $B; shot shorts_kembali 1; k $B; shot shorts_keluar 1
k $D $OK; shot langganan 3; k $B $D $OK; shot koleksi 4; k $D $D; shot koleksi2 2; k $OK; shot putar 5
shot putar_diam 4; k $OK; shot kontrol 1; k $OK; sleep 4; k $R $R; shot geser 0; sleep 2; k $D; shot kontrol2 1; k $R $R $R $R $R; shot tombol 1
k $U_; shot garis 1; k $R $R $R $R; shot garis_geser 0; sleep 2; k $D; k $D; shot selanjutnya 2; k $B; shot selanjutnya_tutup 1
k $B; sleep 1; k $B; shot keluar_putar 2; k $B; shot keluar_putar2 2
adb shell am start -n $P/com.vickvam.lumitube.MainActivity -a android.intent.action.VIEW -d "https://www.youtube.com/watch?v=$LV"; shot siaran 6; k $OK; sleep 1; k $R $R $R $R $R $R; shot siaran_tombol 1
k $OK; shot siaran_obrolan 8; k $D; shot siaran_kontrol 1; k $B $B $B $B; sleep 1
adb shell am start -n $P/com.vickvam.lumitube.MainActivity -a android.intent.action.VIEW -d "https://www.youtube.com/@GadgetIn"; shot channel 9; k $R $OK; shot channel_cari 3; adb shell input text iphone; sleep 1; adb shell input keyevent 66; shot channel_cari_hasil 9; k $U_ $R $R $OK; shot channel_cari_shorts 6; k $B; shot channel_cari_tutup 2; k $D; shot channel_tab 1; k $L $L $L $L $OK; shot channel_video 6; k $D; shot channel_urutan 1; k $L $L $L; k $R $R $OK; shot channel_terlama 7; k $D; shot channel_video2 2; k $D $D; shot channel_video3 3; k $B; shot channel_keluar 2
adb shell am start -n $P/com.vickvam.lumitube.MainActivity -a android.intent.action.VIEW -d "https://www.youtube.com/playlist?list=PLrAXtmErZgOeiKm4sgNOknGvNjby9efdf"; shot playlist 8; k $D; shot playlist2 1; k $B; sleep 1
k $B; shot rel2 1; k $U_ $U_ $U_ $U_ $U_ $U_; shot rel3 1; k $OK; shot cari 4; adb shell input text gadgetin; shot cari_saran 4; adb shell input keyevent 66; shot hasil 9; k $D; shot hasil2 2; k $D $D; shot hasil3 3
k $B; k $D $OK; sleep 2; k $B; k $U_ $OK; shot cari_ulang 4; k $B; sleep 1; k $B; sleep 1
k $B; k $D $D $D $D $D $OK; shot bersama 3; k $OK; shot ruang 8; k $OK; shot pilih_video 3; k $B; k $D $D $D $D $OK; shot ruang_lagi 2; k $R $R $OK; shot ruang_keluar 2
k $B; k $D $OK; shot pengaturan 2; k $D; shot pengaturan2 1; k $OK; shot pilih_mode 1; k $B; k $D $D $D $D $D $D $D; shot pengaturan3 1
k $U_ $U_ $U_ $U_ $U_ $U_ $U_ $U_ $OK; shot masuk 4; k $OK; shot masuk_web 14; k $R $D $D; shot masuk_web2 1; k $OK; shot masuk_web3 4; k $B $B $B $B; sleep 1
echo 0.9.0 > v.txt; adb push v.txt /data/data/$P/files/version.txt; adb shell chown $U:$U /data/data/$P/files/version.txt
adb shell am force-stop $P; echo '{"mode":"Performance","look":"Light"}' > s.json; adb push s.json /data/data/$P/files/settings.json; adb shell chown $U:$U /data/data/$P/files/settings.json; adb shell am start -W -n $P/com.vickvam.lumitube.MainActivity; shot terang 14
adb shell input keyevent 3; shot layar_utama 4
adb uninstall $P; chmod +x gradlew; timeout 900 ./gradlew --console=plain :tv:connectedDebugAndroidTest 2>&1 | grep -vE "^> Task" | tail -40 > shots/uji.txt; find tv/build -name "logcat*Test*" -exec grep -h LUMI {} + >> shots/uji.txt; cat shots/uji.txt
adb logcat -d -b crash > shots/crash.txt; adb logcat -d -b all | grep "ANR in $P" > shots/macet.txt; adb logcat -d | grep -E "lumitube|LumiTube|AndroidRuntime|ExoPlayer|MediaCodec" | tail -400 > shots/log.txt; adb shell dumpsys meminfo $P | head -40 > shots/mem.txt
# closed by itself, or stuck: that fails the run, and isn't only written down
if grep -q "Process: $P" shots/crash.txt || [ -s shots/macet.txt ]; then echo "::error::aplikasi tertutup sendiri atau macet"; grep -A12 "Process: $P" shots/crash.txt; cat shots/macet.txt; exit 1; fi
