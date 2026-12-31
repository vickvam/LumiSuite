sudo apt-get -qq update >/dev/null 2>&1; sudo apt-get -qq install -y ffmpeg imagemagick >/dev/null 2>&1; mkdir -p out f; K=$1
python3 - "$K" <<'P' > list.txt
import json,sys,urllib.request,urllib.parse
get=lambda u: json.load(urllib.request.urlopen(u,timeout=60))
v=json.load(open('LumiBox/tools/berkas.json'))[sys.argv[1]]
if 'q' in v:
    r=[]
    for d in get('https://archive.org/advancedsearch.php?'+urllib.parse.urlencode({'q':'title:(%s) AND mediatype:(movies)'%v['q'],'fl[]':'identifier','rows':10,'sort[]':'downloads desc','output':'json'}))['response']['docs']:
        m=get('https://archive.org/metadata/'+d['identifier'])
        for f in m.get('files',[]):
            if f['name'].lower().endswith('.mp4'): r.append((d['identifier'],m['metadata'].get('licenseurl'),f['name'],int(f.get('height') or 0),float(f.get('length') or 0) if ':' not in str(f.get('length')) else 0,int(f.get('size') or 0)))
    json.dump(r,open('out/cari.json','w'),indent=0,ensure_ascii=False)
    r=[x for x in r if 900<x[4]<1900 and x[3]>=360] or [x for x in r if 900<x[4]<1900]
    r.sort(key=lambda x:(not x[1],-min(x[3],720),x[5]))
    x=r[0]; v=dict(d=int(x[4]),s=[(x[3],'https://archive.org/download/'+x[0]+'/'+urllib.parse.quote(x[2]))])
for h,u in v['s']: print(v['d'],h,u)
P
cat list.txt >> out/jawab.txt
while read d h u; do ffprobe -v error -select_streams v:0 -show_entries stream=width,height,codec_name,pix_fmt:format=duration,size,bit_rate -of csv=p=0 "$u" 2>&1 </dev/null | tr '\n' ' ' >> out/jawab.txt; echo >> out/jawab.txt; done < list.txt
read d h u < <(awk '$2>=360' list.txt | head -1)
for i in $(seq 1 24); do t=$((d*i/25)); timeout 60 ffmpeg -nostdin -loglevel error -ss $t -i "$u" -frames:v 1 -vf scale=400:-2 -y f/$(printf %05d $t).jpg 2>>out/galat.txt; done
montage -label '%t' f/*.jpg -tile 6x4 -geometry 330x+3+3 out/lembar.jpg; ls f | wc -l >> out/jawab.txt
