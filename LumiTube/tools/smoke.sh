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
# straight to another app, without Home: by the recent ones, twice their button, and a swipe along the edge
pinned() { adb shell dumpsys activity activities | grep -c "mode=pinned" ; }
atas() { adb shell dumpsys activity activities | grep -m1 topResumedActivity | grep -oE "com\.[a-z.]+/" ; }
layar() { # the screen's own time is 10 seconds: on while it plays, large and small, and off again once it's paused
  bangun() { echo "LAYAR $1, $2: $(adb shell dumpsys power | grep -m1 -oE 'mWakefulness=[A-Za-z]+')"; }
  adb shell svc power stayon false; T0=$(adb shell settings get system screen_off_timeout | tr -d '\r'); adb shell settings put system screen_off_timeout 10000; adb shell am start -n $P/.MainActivity >/dev/null; sleep 28; bangun $1 "diputar, harus Awake"
  adb shell input keyevent HOME; sleep 28; bangun $1 "jendela kecil, harus Awake"; adb shell am start -n $P/.MainActivity >/dev/null; sleep 3
  adb shell cmd media_session dispatch pause; sleep 28; bangun $1 "dijeda, harus Asleep"; adb shell settings put system screen_off_timeout ${T0:-1800000}; adb shell input keyevent WAKEUP; sleep 1; adb shell wm dismiss-keyguard; sleep 2; adb shell am start -n $P/.MainActivity >/dev/null; sleep 2; adb shell cmd media_session dispatch play; sleep 3; bangun $1 "selesai"; }
ganti() { # what plays
  back() { adb shell am start -n $P/.MainActivity >/dev/null; sleep 3; for r in 1 2 3; do adb shell cmd media_session dispatch rewind; done; sleep 1; [ "$(pinned)" = 0 ] || echo "PINDAH $1: masih kecil"; }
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
adb shell settings put global hide_error_dialogs 1; sleep 25; tap Wait; tap "Close app"
adb install -r "$1"; adb root; sleep 3; adb wait-for-device
adb shell pm grant $P android.permission.POST_NOTIFICATIONS
adb shell settings put global hide_error_dialogs 1
adb shell settings put secure immersive_mode_confirmations confirmed
adb logcat -c
adb shell am start -W -n $P/.MainActivity
shot beranda 14; echo "BAWAAN $(adb shell cat /data/data/$P/files/settings.json)"
adb shell am force-stop $P; U=$(adb shell stat -c %u /data/data/$P); echo '{"mode":"Balance"}' > s.json; adb push s.json /data/data/$P/files/settings.json; adb shell chown $U:$U /data/data/$P/files/settings.json; (adb shell screenrecord --time-limit 22 --bit-rate 6000000 /sdcard/buka.mp4 &) ; sleep 1.5; adb shell am start -n $P/.MainActivity; sleep 24; adb pull /sdcard/buka.mp4 shots/buka.mp4
# a finished download, to test offline playback without YouTube
D=/sdcard/Android/data/$P/files/unduhan
adb shell am force-stop $P
adb shell mkdir -p $D; adb push tools/sample.video $D/aqz-KE-bpKQ.video; adb push tools/sample.audio $D/aqz-KE-bpKQ.audio; adb push tools/sample.jpg $D/aqz-KE-bpKQ.jpg
for i in tPEE9ZwTmy0 dQw4w9WgXcQ; do adb push tools/tall.video $D/$i.video; adb push tools/tall.audio $D/$i.audio; done
U=$(adb shell stat -c %u /data/data/$P); adb shell chown -R $U:ext_data_rw $D
# plays from the phone, but its page is that of a broadcast going on now: the chat without YouTube's player
LV=$(curl -s -X POST 'https://www.youtube.com/youtubei/v1/search?prettyPrint=false' -H 'Content-Type: application/json' -d '{"context":{"client":{"clientName":"WEB","clientVersion":"2.20261201.00.00","hl":"en","gl":"ID"}},"query":"live cricket","params":"EgJAAQ=="}' | grep -oE '"videoRenderer":\{"videoId":"[^"]{11}' | head -1 | tail -c 12); echo "SIARAN $LV"
adb push tools/sample.video $D/$LV.video; adb push tools/sample.audio $D/$LV.audio; adb shell chown -R $U:ext_data_rw $D
echo '[{"clip":{"id":"'$LV'","title":"Siaran uji","channel":"LumiTube","length":60.0},"height":720,"done":true,"bytes":6400000},{"clip":{"id":"aqz-KE-bpKQ","title":"Uji pemutaran offline LumiTube","channel":"LumiTube","length":60.0,"views":"1.2M views","age":"3 days ago"},"height":720,"done":true,"bytes":6400000},{"clip":{"id":"tPEE9ZwTmy0","title":"Shorts satu","channel":"A","length":20.0,"short":true},"height":720,"done":true,"bytes":6400000},{"clip":{"id":"dQw4w9WgXcQ","title":"Shorts dua","channel":"B","length":20.0,"short":true},"height":720,"done":true,"bytes":6400000}]' > d.json
adb push d.json /data/data/$P/files/downloads.json; adb shell chown $U:$U /data/data/$P/files/downloads.json
NOW=$(date +%s)
cat > l.json <<J
{"history":[{"id":"aqz-KE-bpKQ","title":"Big Buck Bunny 60fps 4K","channel":"Blender","length":635.0,"views":"23M views","stopped":0.0,"seen":$NOW},{"id":"jNQXAC9IVRw","title":"Me at the zoo","channel":"jawed","length":19.0,"views":"300M views","stopped":10.0,"seen":$((NOW-60))},{"id":"tPEE9ZwTmy0","title":"Shorts satu","channel":"A","length":20.0,"short":true,"seen":$((NOW-90))},{"id":"dQw4w9WgXcQ","title":"Shorts dua","channel":"Rick","length":20.0,"short":true,"seen":$((NOW-95))},{"id":"XqZsoesa55w","title":"Baby Shark Dance","channel":"Pinkfong","length":136.0,"seen":$((NOW-400000))}],"playlists":[{"id":"uji","name":"Daftar uji","clips":[{"id":"aqz-KE-bpKQ","title":"Satu","channel":"Blender","length":635.0},{"id":"jNQXAC9IVRw","title":"Dua","channel":"jawed","length":19.0},{"id":"dQw4w9WgXcQ","title":"Tiga","channel":"Rick","length":213.0},{"id":"XqZsoesa55w","title":"Empat","channel":"Pinkfong","length":136.0}]}]}
J
adb push l.json /data/data/$P/files/library.json; adb shell chown $U:$U /data/data/$P/files/library.json
echo '{"previews":true,"closeWithPip":true}' > s.json; adb push s.json /data/data/$P/files/settings.json; adb shell chown $U:$U /data/data/$P/files/settings.json
adb shell am start -W -n $P/.MainActivity; sleep 6
S=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); W=${S%x*}; H=${S#*x}
# only the way to another app, while working on it
[ -f tools/fokus ] && { tap Koleksi; sleep 1; tap Unduhan; sleep 1; tap "Uji pemutaran offline LumiTube"; shot putar 5; ganti video; adb shell settings put global lumi_uji 1;  adb shell cmd statusbar expand-notifications; sleep 4; echo "PINDAH panel notifikasi, harus 0: $(pinned)"; adb shell cmd statusbar collapse; sleep 2; adb shell cmd statusbar expand-settings; sleep 4; echo "PINDAH panel kontrol, harus 0: $(pinned)"; adb shell cmd statusbar collapse; sleep 2; adb logcat -d | grep -iE "Lumi  |jendela kecil|enterPictureInPicture|PipTask" | tail -120; adb logcat -d -b crash > shots/crash.txt; exit 0; }
tap Koleksi; shot koleksi
adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/2)) 300; sleep 1; tap "Daftar uji"; shot daftar 8
R=$(ui | grep -oE 'content-desc="Geser untuk mengubah urutan"[^>]*bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | grep -oE '\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]' | tr '[],' '   '); set -- $R
adb shell input swipe $((($1+$3)/2)) $((($2+$4)/2)) $((($1+$3)/2)) $((${10}+(${12}-${10})*8/10)) 1800 & shot daftar_geser 1.4; wait; shot daftar_urut 1
tap Menu; shot daftar_menu 1; tap "Hapus dari playlist"; shot daftar_hapus 1
adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/4)) 300; shot daftar_saran 2; adb shell input keyevent BACK; sleep 1
tap Unduhan; shot unduhan
adb shell content query --uri content://media/external/video/media --projection _display_name:mime_type:duration:_size:relative_path:is_pending
tap Pilih; sleep 1; tap "Pilih semua"; shot unduhan_pilih 1; tap "Selesai memilih"; sleep 1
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
penuh() { ui | grep -c 'bounds="\[0,0\]\['"$H"; }
LANDSCAPE() { adb shell dumpsys window displays | grep -oE 'cur=[0-9]+x[0-9]+' | head -1; }
adb shell dumpsys media_session | grep -oE 'position=[0-9]+' | head -1; echo "TEPI sebelum $(LANDSCAPE)"
adb shell input swipe $((H/3)) 4 $((H/3)) $((W*6/10)) 250; shot tepi_atas 1; echo "TEPI sesudah atas $(LANDSCAPE)"; adb shell cmd statusbar collapse; sleep 1
adb shell dumpsys media_session | grep -oE 'position=[0-9]+' | head -1; adb shell input swipe $((H-6)) $((W/2)) $((H/2)) $((W/2)) 250; shot tepi_kanan 0; adb shell dumpsys media_session | grep -oE 'position=[0-9]+' | head -1; echo "TEPI sesudah kanan $(LANDSCAPE)"; sleep 3
adb shell input keyevent BACK; sleep 1; [ "$(LANDSCAPE)" = "cur=${W}x$H" ] || adb shell input keyevent BACK; shot kembali 3
adb shell input keyevent HOME; shot pip 4
adb shell dumpsys activity activities | grep -m3 -E "mResumed|pinned|topResumed" || true
adb shell dumpsys media_session | grep -E "state=PlaybackState|description=" | head -4
adb shell am start -n $P/.MainActivity; sleep 3; adb shell input keyevent BACK; sleep 1; shot mini2 1; tap "Tutup player"; sleep 1
adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/5)) 500; sleep 1; adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/3)) 500; shot beranda_shorts 4
adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/3)) 500; shot beranda_diam 6
adb shell input swipe $((W*3/4)) $((H*7/8)) $((W/8)) $((H*7/8)) 200; adb shell input swipe $((W*9/10)) $((H/3)) $((W/10)) $((H/3)) 250; shot geser_topik 6
tap Beranda; sleep 2; judul() { ui | grep -oE 'text="[^"]{18,}"' | sort -u; }
judul > a.txt; adb shell input swipe $((W/2)) $((H/3)) $((W/2)) $((H*4/5)) 500; shot segar_tarik 0; shot segar 9; judul > b.txt; echo "SEGAR beranda: $(wc -l < a.txt) lalu $(wc -l < b.txt), sama $(comm -12 a.txt b.txt | wc -l)"
tabs Shorts; shot shorts 9; judul > a.txt; adb shell input swipe $((W/2)) $((H/3)) $((W/2)) $((H*4/5)) 500; shot shorts_tarik 0; shot shorts_segar 7; judul > b.txt; echo "SEGAR shorts: sama $(comm -12 a.txt b.txt | wc -l)"
adb shell am force-stop $P; adb shell am start -W -n $P/.MainActivity; sleep 3; tabs Shorts; shot shorts_dingin 0; sleep 4
adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/5)) 200; shot shorts2 3
tap Lainnya; shot shorts_menu 2; tap Deskripsi; shot shorts_deskripsi 4; adb shell input keyevent BACK; sleep 1
tap Langganan; shot langganan 3
tap Beranda; sleep 1; tap Cari; sleep 1; adb shell input text gadgetin; shot saran 4
adb shell input keyevent ENTER; shot hasil 9
adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/3)) 500; shot hasil2 2; adb shell input swipe $((W/2)) $((H/3)) $((W/2)) $((H*3/4)) 200; adb shell input swipe $((W/2)) $((H/3)) $((W/2)) $((H*3/4)) 200; sleep 2
adb shell am start -W -n $P/.MainActivity -a android.intent.action.VIEW -d "https://www.youtube.com/@GadgetIn"; shot channel 9
tap Selengkapnya; shot channel_info 5; adb shell input keyevent BACK; sleep 1
for t in Video Shorts Playlist Postingan; do tap $t; shot channel_$t 6; done
adb shell input keyevent BACK; shot kembali_ke_hasil 2
adb shell input keyevent BACK; sleep 1
adb shell am start -W -n $P/.MainActivity -a android.intent.action.VIEW -d "https://www.youtube.com/watch?v=xpP57cI4Tmo"; shot video 8
tap Deskripsi; adb shell input tap $((W/2)) $((W*9/16+330)); shot deskripsi 3
adb shell input swipe $((W/2)) $((H*4/5)) $((W/2)) $((H/2)) 400; shot deskripsi2 2; tap Tutup; sleep 1
C=$(ui | grep -oE 'text="Komentar[^"]*"' | head -1 | sed 's/text="//;s/"//'); tap "$C"; sleep 6; B=$(ui | grep -oE 'text="[0-9,]+ balasan"' | head -1 | sed 's/text="//;s/"//'); tap "$B"; shot komentar 5
adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 1; tap "Tutup player"
adb shell am start -W -n $P/.MainActivity -a android.intent.action.VIEW -d "https://www.youtube.com/playlist?list=PLrAXtmErZgOeiKm4sgNOknGvNjby9efdf"; shot playlist 7; tap "Unduh semua"; shot unduh_semua 2; adb shell input keyevent BACK; sleep 1; tap Pilih; sleep 1; tap "Pilih semua"; shot playlist_pilih 1; tap "Selesai memilih"; sleep 1; adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/4)) 300; shot playlist_saran 6; adb shell input keyevent BACK; sleep 1
tap Beranda; sleep 1; tap "Nonton bersama"; shot bersama 2; tap "Buat ruang baru"; shot ruang 9; adb shell input tap $((W*35/100)) $((H*857/1000)); shot ruang_ketik 2; adb shell input keyevent BACK; sleep 1; adb shell input tap $((W*17/100)) $((H*296/1000)); sleep 2; adb shell input keyevent BACK; sleep 1; adb shell am start -W -n $P/.MainActivity; sleep 2
tap Beranda; sleep 1; tap Cari; sleep 4; adb shell input text "big%sbuck%sbunny%s60fps%s4k"; sleep 3; adb shell input keyevent ENTER; sleep 6; tap Video; shot pratinjau 9; tap "Suara pratinjau"; sleep 1
bunyi() { echo "SUARA $1: $(adb shell dumpsys audio | grep -E "u/pid:$U/" | grep -c "state:started")"; }
bunyi pratinjau; adb shell input keyevent HOME; sleep 4; bunyi "sesudah HOME"; adb shell am start -W -n $P/.MainActivity; sleep 4; bunyi kembali; adb shell input keyevent BACK; sleep 1
tap Koleksi; sleep 1; tap Seimbang; tap Pengaturan; sleep 1; tap Seimbang; adb shell input keyevent BACK; sleep 1
tap Histori; sleep 1; tap Shorts; shot histori 3; adb shell input swipe $((W*4/5)) $((H*5/12)) $((W/5)) $((H*5/12)) 400; sleep 1; tap "Shorts satu"; shot geser_shorts 3; adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/5)) 150; shot geser_shorts_cepat 0; shot geser_shorts2 2
L=$(ui | grep -oE 'content-desc="Garis waktu"[^>]*bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | head -1 | grep -oE '[0-9]+' | tail -1); adb shell input swipe $((W/5)) $((L-20)) $((W*7/10)) $((L-20)) 2500 & shot shorts_garis 1.6; wait
# the comments of a Short: the video moves up and plays on
tap Komentar; shot komentar_naik 0; shot shorts_komentar 6; bunyi "Short dengan komentar"; shot shorts_komentar_jalan 1
tap "Urutkan komentar"; shot shorts_urutkan 1; tap Terbaru; shot shorts_terbaru 6; tap "Urutkan komentar"; sleep 1; tap Teratas; sleep 5
B=$(ui | grep -oE 'text="[0-9,.]+ balasan"' | head -1 | sed 's/text="//;s/"//'); tap "$B"; shot shorts_balasan 5
adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/2)) 300; shot shorts_komentar_gulir 1
adb shell input swipe $((W/2)) $((H*36/100)) $((W/2)) $((H*60/100)) 3000 & shot shorts_komentar_tarik 1.6; wait; shot shorts_komentar_tutup 1
tap Komentar; sleep 3; adb shell input swipe $((W/2)) $((H/2)) $((W/2)) $((H*9/10)) 200; shot shorts_komentar_tutup2 1
tap Komentar; sleep 2; tap "Tutup komentar"; shot shorts_komentar_tutup3 1; tap Komentar; sleep 2; adb shell input keyevent BACK; shot shorts_komentar_back 1
# leaving the app: the Short goes on in a small window
adb shell input keyevent HOME; shot shorts_pip 4; bunyi "Short di PIP"; echo "PIP SHORTS: $(adb shell dumpsys activity activities | grep -oE 'mode=pinned.*' | head -1)"
pipmid() { set -- $(adb shell dumpsys activity activities | grep -oE "mBounds=Rect\([0-9]+, [0-9]+ - [0-9]+, [0-9]+\)" | grep -v "(0, 0" | head -1 | grep -oE "[0-9]+" | tr "\n" " "); X=$((($1+$3)/2)); Y=$((($2+$4)/2)); }
pipmid; adb shell input tap $X $Y; shot shorts_pip_tombol 0
langkah() { adb shell am broadcast -a com.vickvam.lumitube.STEP -p $P --ei by $1 >/dev/null; }
langkah 0; sleep 1; bunyi "Short dijeda di PIP"; shot shorts_pip_jeda 0
langkah 0; sleep 1; langkah -1; sleep 3; bunyi "Short lain di PIP"; shot shorts_pip_lain 0
adb shell am start -n $P/.MainActivity; shot shorts_pip_kembali 3; bunyi "Short besar lagi"
tap Lainnya; shot shorts_menu2 1; tap "Hapus layar"; shot shorts_bersih 1; adb shell input tap $((W/2)) $((H/2)); shot shorts_jeda 1; tap "Tampilkan lagi tombolnya"; sleep 1
tap Simpan; shot simpan 1; tap "Buat playlist baru"; sleep 1; adb shell input text Favorit; sleep 1; tap Simpan; shot simpan2 1; adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 1
tap Koleksi; shot koleksi2 1
V=$(curl -s -X POST 'https://www.youtube.com/youtubei/v1/search?prettyPrint=false' -H 'Content-Type: application/json' -d '{"context":{"client":{"clientName":"WEB","clientVersion":"2.20261201.00.00","hl":"en","gl":"ID"}},"query":"berita live streaming","params":"EgJAAQ=="}' | grep -oE '"videoRenderer":\{"videoId":"[^"]{11}' | head -1 | tail -c 12)
adb shell am start -W -n $P/.MainActivity -a android.intent.action.VIEW -d "https://www.youtube.com/watch?v=$V"; shot live 12; tap Tutup; sleep 1; tap Unduh; shot live_unduh 3; adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 1; tap "Tutup player"
tap Koleksi; sleep 1; tap Unduhan; sleep 1; tap "Siaran uji"; sleep 6; Y=$((W*9/32+80)); adb shell input tap $((W/2)) $Y; sleep 1; adb shell input tap $((W/2)) $Y; shot obrolan_biasa 2
tap "Layar penuh"; shot obrolan_penuh 3; tap "Obrolan live"; shot obrolan_samping 0; shot obrolan_samping2 8
adb shell input tap $((H/4)) $((W/3)); shot obrolan_kendali 1; tap "Tutup obrolan"; shot obrolan_tutup 2
adb shell input tap $((H/4)) $((W/3)); sleep 1; tap "Obrolan live"; sleep 2; adb shell input keyevent BACK; shot obrolan_back 2; adb shell input keyevent BACK; shot obrolan_keluar 3
adb shell input keyevent BACK; sleep 1; tap "Tutup player"; adb shell input keyevent BACK; sleep 1
tap Koleksi; sleep 1; tap Pengaturan; shot pengaturan 2
shot seimbang 1
tap "Cek update"; shot update 5
adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/4)) 300; shot pengaturan2 1
tap Tema; sleep 1; tap "Permukaan .terang."; sleep 1
adb shell input keyevent BACK; sleep 1; tap Beranda; shot beranda_terang 4
adb shell am start -W -n $P/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT https://youtu.be/aqz-KE-bpKQ; shot tautan 4; adb shell input keyevent BACK; sleep 1; tap "Tutup player"; sleep 1
tap Koleksi; sleep 1; tap Unduhan; sleep 1; tap "Uji pemutaran offline LumiTube"; shot putar_terang 5
adb shell input swipe $((W/4)) $((W*9/16+80)) $((W*6/10)) $((W*9/16+80)) 2500 & shot geser 1.3; wait
adb shell input keyevent BACK; sleep 1; tap "Tutup player"
tap Beranda; sleep 2; adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/4)) 300; sleep 1; tap Koleksi; sleep 1; tap Beranda; shot kembali_atas 1; adb shell svc wifi disable; adb shell svc data disable; sleep 5; tap Beranda; shot offline 2; tap Musik; shot offline_topik 4; adb shell svc wifi enable; adb shell svc data enable; shot online 9
tap Koleksi; sleep 1; tap Pengaturan; sleep 1; adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/3)) 400; sleep 2; shot opsi_pip 1; adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/4)) 400; shot opsi2 2; echo "LAMA $(adb shell cat /data/data/$P/files/settings.json)"; for i in 1 2 3 4 5; do adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/4)) 300; done; sleep 1; tap "Atur ke default"; shot atur_default 1; tap "Atur ke default"; sleep 1; echo "DIATUR $(adb shell cat /data/data/$P/files/settings.json)"; tap "Atur ke default"; shot sudah_default 1; tap Tutup; sleep 1; adb shell input keyevent BACK; sleep 1
tap Unduhan; sleep 1; tap "Uji pemutaran offline LumiTube"; sleep 4; ganti video; layar video; adb shell input keyevent HOME; sleep 4
B=$(adb shell dumpsys activity activities | grep -oE "mode=pinned.*" | head -1); echo "PIP: $B"
R=$(adb shell dumpsys activity activities | grep -oE "Bounds=Rect\([0-9]+, [0-9]+ - [0-9]+, [0-9]+\)|mBounds=Rect\([0-9]+, [0-9]+ - [0-9]+, [0-9]+\)" | grep -v "(0, 0" | head -1 | grep -oE "[0-9]+" | tr "\n" " "); : $(adb shell dumpsys window | grep -A40 "$P/.*MainActivity" | grep -oE "mFrame=\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]|frame=\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]" | head -1 | grep -oE '[0-9]+' | tr '\n' ' '); set -- $R; echo "BINGKAI $R"
X=$((($1+$3)/2)); Y=$((($2+$4)/2)); adb shell input draganddrop $X $Y $((W/2)) $((H-60)) 1500; shot pip_tutup 4
adb shell dumpsys media_session | grep -E "$P|state=PlaybackState" | head -4; echo "PROSES: $(adb shell dumpsys activity recents | grep -E "Recent #" | grep -c "$P")"
adb shell am start -W -n $P/.MainActivity; sleep 5; tap Koleksi; sleep 1; tap Histori; sleep 1; tap Shorts; sleep 1; tap "Shorts satu"; sleep 4; adb shell input keyevent HOME; sleep 4; bunyi "Short di PIP"; pipmid; adb shell input draganddrop $X $Y $((W/2)) $((H-60)) 1500; shot shorts_pip_tutup 4; bunyi "Short PIP ditutup"; echo "PROSES: $(adb shell dumpsys activity recents | grep -E "Recent #" | grep -c "$P")"
echo 1.0.0 > v.txt; adb push v.txt /data/data/$P/files/version.txt; adb shell chown $U:$U /data/data/$P/files/version.txt
adb shell am start -W -n $P/.MainActivity; shot pop_update 8; tap "Unduh dan pasang"; shot pop_unduh 1; shot pop_selesai 8; tap "Lain kali"; sleep 1
tap Koleksi; sleep 1; tap "Masuk ke YouTube"; shot login 14
adb logcat -d -b crash > shots/crash.txt; adb logcat -d -b all | grep "ANR in $P" > shots/macet.txt
adb logcat -d | grep -E "lumitube|LumiTube|AndroidRuntime|ExoPlayer|MediaCodec" | tail -400 > shots/log.txt
adb shell dumpsys meminfo $P | head -40 > shots/mem.txt

adb uninstall $P
chmod +x gradlew; timeout 900 ./gradlew --console=plain :app:connectedDebugAndroidTest 2>&1 | grep -vE "^> Task" | tail -60 > uji.txt; find app/build -name "logcat*Test*" -exec grep -h "LUMI" {} + >> uji.txt
grep -rhE "<testcase|<failure" app/build/outputs/androidTest-results --include=*.xml | cut -c1-240 >> uji.txt; cat uji.txt
cp uji.txt shots/ 2>/dev/null
# closed by itself, or stuck: that fails the run, and isn't only written down
if grep -q "Process: $P" shots/crash.txt || [ -s shots/macet.txt ] || ! grep -q 'name="refusalNeverHoldsTheScreen' uji.txt || grep -A1 'name="refusalNeverHoldsTheScreen' uji.txt | grep -q "<failure"; then echo "::error::aplikasi tertutup sendiri atau macet"; grep -A12 "Process: $P" shots/crash.txt; cat shots/macet.txt; exit 1; fi
