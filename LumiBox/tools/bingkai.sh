# Contact sheets of every film, and which addresses answer
sudo apt-get -qq install -y ffmpeg imagemagick >/dev/null 2>&1; mkdir -p out; UA='LumiBox/1.0 (https://github.com/vickvam/LumiSuite)'
python3 - <<'P' > list.txt
import json
for k,v in json.load(open('LumiBox/tools/berkas.json')).items():
    for h,u in v['s']: print(k,v['d'],h,u)
P
while read k d h u; do echo "$k $h $(curl -sIL -A "$UA" -o /dev/null -m 40 -w '%{http_code} %{content_type}' "$u") $(curl -sIL -A "$UA" -m 40 "$u" | grep -i '^content-length' | tail -1 | tr -d '\r')" >> out/jawab.txt; sleep 0.5; done < list.txt
one(){ k=$1; d=$2; u=$3; mkdir -p f/$k; for i in $(seq 1 24); do t=$((d*i/25)); timeout 90 ffmpeg -nostdin -loglevel error -user_agent 'LumiBox/1.0 (https://github.com/vickvam/LumiSuite)' -ss $t -i "$u" -frames:v 1 -vf scale=400:-2 -y f/$k/$(printf %05d $t).jpg; done; montage -label '%t' f/$k/*.jpg -tile 6x4 -geometry 330x+3+3 out/$k.jpg; echo "$k $(ls f/$k | wc -l)" >> out/jumlah.txt; }
export -f one
python3 - <<'P' > two.txt
import json
for k,v in json.load(open('LumiBox/tools/berkas.json')).items(): s=[x for x in v['s'] if x[0]>=360]; print(k,v['d'],s[0][1])
P
xargs -P 5 -L 1 bash -c 'one $0 $1 $2' < two.txt; ls -la out
