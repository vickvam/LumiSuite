#!/bin/bash
# Walks through the app on an emulator and keeps a picture of every step in shots/. tools/tiruan.py stands in for the AIs, GitHub and its machines.
# smoke.sh <apk>
set -x
P=com.vickvam.lumiassistant; mkdir -p shots; N=0; F=/data/data/$P/files
shot() { sleep "${2:-1.5}"; adb get-state >/dev/null 2>&1 || { echo "EMULATOR MATI: $1"; pkill -f qemu-system; exit 0; }; N=$((N+1)); adb exec-out screencap -p > "shots/$(printf %02d $N)-$1.png"; }
ui() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml; }
tap() { local b i; for i in 1 2 3; do b=$(ui | grep -oE "(text|content-desc)=\"$1\"[^>]*bounds=\"\[-?[0-9]+,-?[0-9]+\]\[[0-9]+,[0-9]+\]\"" | ${2:-head} -1 | grep -oE '[0-9]+' | tail -4 | tr '\n' ' '); [ -n "$b" ] && break; sleep 1; done; [ -z "$b" ] && { echo "TIDAK KETEMU: $1"; return; }; set -- $b; adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)); }
ada() { local i; for i in $(seq 1 ${2:-10}); do ui | grep -qE "$1" && { echo "LOLOS  $3"; return 0; }; sleep 1; done; echo "GAGAL  $3"; shot "gagal"; return 1; }
buka() { adb shell am start -W -n $P/.MainActivity >/dev/null; }
taruh() { echo "$2" > x.json; adb push x.json $F/$1 >/dev/null; adb shell chown $U:$U $F/$1; }
geser() { adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H*${1:-1}/4)) 400; sleep 0.8; }
adb shell settings put secure immersive_mode_confirmations confirmed; adb shell settings put global hide_error_dialogs 1; sleep 15; tap Wait
adb install -r "$1"; adb root; sleep 3; adb wait-for-device; adb logcat -c
S=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); W=${S%x*}; H=${S#*x}
(adb shell screenrecord --time-limit 7 /sdcard/buka.mp4 &); sleep 1; buka; sleep 8; adb pull /sdcard/buka.mp4 shots/buka.mp4; shot awal 0; ada "Hubungkan AI dulu" 5 "halaman pertama"
adb shell am force-stop $P; U=$(adb shell stat -c %u /data/data/$P); A=http://10.0.2.2:8077/ai/v1; M='[{"id":"lumi-besar","name":"Lumi Besar","efforts":["low","medium","high"],"seesImage":true,"seesFile":true},{"id":"lumi-kecil","name":"Lumi Kecil"}]'
taruh github.txt "http://10.0.2.2:8077"; taruh lumi/penyedia.json "[{\"id\":\"a\",\"name\":\"Penyedia A\",\"kind\":\"messages\",\"url\":\"$A\",\"models\":$M},{\"id\":\"b\",\"name\":\"Penyedia B\",\"kind\":\"responses\",\"url\":\"$A\",\"models\":$M},{\"id\":\"c\",\"name\":\"Penyedia C\",\"kind\":\"chat\",\"url\":\"$A\",\"models\":$M}]"
T='[{"id":"k","name":"Ketua","provider":"a","model":"lumi-besar","effort":"high","md":"Utamakan rapi.","lead":true},{"id":"p","name":"Penulis","role":"menulis catatan","provider":"b","model":"lumi-kecil"},{"id":"q","name":"Pemeriksa","role":"memeriksa hasil","provider":"c","model":"lumi-besar","effort":"low"}]'
taruh lumi/template.json "[{\"id\":\"t\",\"name\":\"Tim catatan\",\"team\":$T}]"
buka; sleep 5; ada "Mau ngobrol apa" 5 "langsung di Chat"; shot chat_kosong 0; tap Work tail; sleep 1; shot work_kosong; tap "Hubungkan GitHub"; sleep 1; shot github; tap "Tempel token"; sleep 1; adb shell input text uji; shot github_ketik 1; adb shell input keyevent BACK; sleep 1; tap "Simpan dan periksa"; ada "Terhubung sebagai" 12 "GitHub terhubung"; shot github_siap 0; tap Kembali
tap Pengaturan tail; sleep 1; shot atur; for i in 1 2 3 4 5; do geser; shot atur$i 0.5; done; tap "Atur ke default"; shot default 1; tap Tutup; tap Batal; tap Plugin tail; shot plugin; geser; tap "Lihat daftar skill"; sleep 1; shot plugin_skill; tap Work tail; sleep 1
baru() { # where
  tap "Proyek baru"; sleep 1.5; [ "$1" = Cloud ] && shot baru; tap "Pilih repo"; ada "coba/proyek" 12 "daftar repo"; shot repo 0.3; tap "coba/proyek"; sleep 1; tap "$1"; sleep 0.5; tap "Pakai template"; sleep 1; tap "Tim catatan"; sleep 1; shot baru_$1; geser; shot baru_$1_2 0.5; geser; geser; shot baru_$1_3 0.5; tap "Buat proyek"; ada "Apa yang mau dikerjakan" 15 "proyek $1 terbuka"; }
tutup() { adb shell dumpsys input_method | grep -q "mInputShown=true" && adb shell input keyevent BACK; sleep 1; } # the keyboard
kirim() { tap "Tulis pesan" tail; sleep 1; adb shell input text "$1"; sleep 0.5; tap Kirim tail; }
baru "Di HP ini"; shot kosong 0; kirim "Buatkan%scatatan"; sleep 1.2; tap Allow; tutup; shot kerja 0.3; adb shell dumpsys activity services $P | grep -qE "isForeground=true" && echo "LOLOS  notifikasi kerja" || echo "GAGAL  notifikasi kerja"; shot kerja2 2; tap "Papan[^\"]*"; shot papan 0.5; tap Chat
ada "dirilis di saluran coba|Laporan akhir" 60 "selesai sampai rilis di HP"; shot selesai 1; tap Laporan; shot laporan 1; tap "Jadikan stabil"; ada '"Stabil"' 10 "naik ke stabil"; tap Perubahan; ada "Tidak ada perubahan" 10 "tidak ada sisa"; tap Chat; tap "Menu proyek"; shot menu 1; tap "Tim dan pemakaian"; shot tim 1; tap "Ganti model Penulis"; sleep 1; shot ganti_model 0; tap "Lumi Besar"; sleep 1; ada "Lumi Besar · Penyedia" 5 "model anggota tim diganti"; adb shell input keyevent BACK; sleep 1
kirim HALO; ada "Proyeknya siap" 15 "percakapan lanjut"; tutup; ada "Tulis pesan" 3 "papan ketik tutup dulu"; tap Kembali; shot daftar 1
# the cloud asks for a key: typed in for each
for k in A B C; do tap Pengaturan tail; sleep 1; geser 2; for i in 1 2 3; do ui | grep -q "Penyedia $k" && break; geser 2; done; tap "Penyedia $k"; sleep 1; tap "Tempel kunci"; sleep 0.7; adb shell input text kunci-panjang-$k; sleep 0.5; tutup; sleep 0.7; tap "Simpan dan periksa"; ada "Hapus kunci" 10 "kunci $k"; [ $k = A ] && shot kunci 0; tap Kembali; sleep 0.7; done; tap Work tail; sleep 1
baru Cloud; kirim "Buatkan%scatatan"; tutup; shot cloud 1; ada "Penulis · tugas|langkah|Selesai" 60 "cloud bekerja"; shot cloud2 1
# the app is gone while the machine goes on
adb shell am force-stop $P; sleep 25; buka; sleep 5; shot cloud_kembali 0; ada "Mau ngobrol apa" 5 "dibuka lagi di halaman pertama"; tap Work tail; sleep 1; tap proyek; ada "Laporan akhir|Selesai" 40 "cloud selesai tanpa aplikasi"; shot cloud_selesai 1; tap Kembali; sleep 1
# away while it works here
tap proyek tail; sleep 1; kirim "LAMA%sPELAN"; adb shell input keyevent HOME; sleep 6; echo "SELAGI PERGI: $(adb shell dumpsys activity services $P | grep -c isForeground=true)"; buka; sleep 2; tutup; tap Kembali; sleep 1
tap Chat tail; sleep 1; tap "Tulis pesan" tail; sleep 1; adb shell input text "/"; sleep 1.5; ada "/rilis" 4 "menu garis miring"; shot garis_miring 0; adb shell input keyevent DEL; adb shell input text "apa%situ%sair"; shot tanya_baru 0.5; tap Kirim tail; ada "Jawaban singkat" 20 "tanya dijawab"; tutup; shot tanya 1; tap "Lumi Besar( · [A-Za-z]*)?" tail; sleep 1.5; shot pilih_model 0; tap "Lumi Kecil"; sleep 1.5; kirim "lalu"; sleep 4; tutup; ada "Lumi Kecil" 5 "model chat diganti"; shot tanya2 1; tap "Ulangi jawaban"; sleep 5; ada "Ulangi jawaban" 8 "jawaban diulang"; tap "Edit pesan" tail; sleep 1; ada "Mengedit pesan" 4 "mode edit"; shot edit 0; adb shell input text "xyz"; sleep 0.5; tap Kirim tail; sleep 5; tutup; ada "laluxyz" 6 "pesan diedit"; shot diedit 0; tap "Edit pesan"; sleep 1; tap Kirim tail; sleep 1; ada "Ganti pesan ini" 4 "ditanya sebelum menghapus"; shot edit_tanya 0; tap Batal; sleep 0.5; tap "Batal mengedit"; tutup; tap "Menu chat"; sleep 1; shot menu_chat 0; tap "Lanjutkan di Work"; sleep 1.5; ada "ikut dibawa" 5 "obrolan dibawa ke Work"; shot dibawa 0; tap Kembali; sleep 1; tap Kembali; sleep 1; ada "Riwayat chat" 5 "riwayat chat"; shot chat_riwayat 0
adb shell svc wifi disable; adb shell svc data disable; sleep 4; tap Work tail; shot offline 1; ada "Anda sedang offline" 6 "tanda offline"; adb shell svc wifi enable; adb shell svc data enable; sleep 6
adb shell am force-stop $P; taruh lumi/pengaturan.json '{"look":"Light"}'; buka; sleep 5; shot terang 0; tap Work tail; sleep 1; shot terang_work 0; tap proyek; shot terang_proyek 2; tap Kembali; tap "Proyek baru"; shot terang_baru 1
adb shell am force-stop $P; taruh lumi/pengaturan.json '{"mode":"Performance"}'; taruh lumi/chat.json '{"provider":"a","model":"apimurah/deepseek-v4.1-flash-1214-jailbreak"}'; buka; sleep 4; shot nama_panjang 0; kirim "halo"; sleep 4; tutup; shot nama_panjang2 0; tap Kembali; sleep 1; tap Work tail; sleep 1; tap proyek; shot performa 1.5
# cleared away from the recent apps: the first page again
for k in 1 2 3; do adb shell input keyevent HOME; sleep 2; adb shell input keyevent KEYCODE_APP_SWITCH; sleep 3; adb shell input swipe $((W/2)) $((H/2)) $((W/2)) 60 150; sleep 3; [ "$(adb shell dumpsys activity recents | grep 'Recent #' | grep -c $P)" = 0 ] && break; done
I=$(adb shell am stack list | grep $P | grep -oE "taskId=[0-9]+" | head -1 | cut -d= -f2); [ -n "$I" ] && { echo "Dibuang lewat perintah: $I"; adb shell am stack remove $I; sleep 2; }
echo "SISA DI APLIKASI TERBARU: $(adb shell dumpsys activity recents | grep 'Recent #' | grep -c $P)"; buka; ada "Mau ngobrol apa" 10 "bersih setelah dibuang"; shot bersih 0
echo "GALAT $(adb logcat -d -b crash | head -60)"; adb logcat -d | grep -iE "ANR in|FATAL" | head; adb logcat -d | grep -i "lumiassistant" | tail -200 > shots/log.txt; true
