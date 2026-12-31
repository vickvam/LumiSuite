sudo apt-get -qq update >/dev/null 2>&1; sudo apt-get -qq install -y ffmpeg imagemagick >/dev/null 2>&1; mkdir -p out f; K=$1
python3 - "$K" <<'P' > list.txt
import json,sys
v=json.load(open('LumiBox/tools/berkas.json'))[sys.argv[1]]
for h,u in v['s']: print(v['d'],h,u)
P
UA='LumiBox/1.0 (https://github.com/vickvam/LumiSuite)'
while read d h u; do echo "$K $h $(curl -sIL -A "$UA" -m 40 "$u" | grep -iE '^(HTTP|content-length|content-type)' | tail -3 | tr '\r\n' '  ')" >> out/jawab.txt; done < list.txt
read d h u < <(awk '$2>=360' list.txt | head -1)
for i in $(seq 1 24); do t=$((d*i/25)); timeout 60 ffmpeg -nostdin -loglevel error -user_agent "$UA" -ss $t -i "$u" -frames:v 1 -vf scale=400:-2 -y f/$(printf %05d $t).jpg 2>>out/galat.txt; done
montage -label '%t' f/*.jpg -tile 6x4 -geometry 330x+3+3 out/lembar.jpg; ls f | wc -l >> out/jawab.txt
