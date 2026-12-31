import json,urllib.request,urllib.parse,re
UA={'User-Agent':'LumiBox/1.0 (https://github.com/vickvam/LumiSuite)'}
def get(u):
    return json.load(urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=60))
W=['Big Buck Bunny','Sintel movie','Tears of Steel','Elephants Dream','Cosmos Laundromat','Spring Blender Open Movie','Caminandes Llama Drama','Caminandes Gran Dillama','Caminandes Llamigos','The Daily Dweebs','Coffee Run Blender','Sprite Fright','Charge Blender Open Movie','Wing It Blender','Hero Blender Open Movie','Glass Half Blender','Night of the Living Dead 1968','The General 1926 Keaton','Nosferatu 1922','Das Cabinet des Dr. Caligari 1920','Le voyage dans la lune 1902','Safety Last 1923','Sherlock Jr. 1924','The Phantom of the Opera 1925','The Lost World 1925']
out={}
for w in W:
    r=[]
    try:
        q=urllib.parse.urlencode(dict(action='query',format='json',generator='search',gsrsearch=w+' filetype:video',gsrnamespace=6,gsrlimit=6,prop='videoinfo',viprop='url|size|mime|derivatives|extmetadata',viextmetadatafilter='LicenseShortName'))
        for p in get('https://commons.wikimedia.org/w/api.php?'+q).get('query',{}).get('pages',{}).values():
            v=p['videoinfo'][0]; r.append(dict(t=p['title'],d=v.get('duration'),h=v.get('height'),lic=v.get('extmetadata',{}).get('LicenseShortName',{}).get('value'),url=v['url'],der=[(x.get('transcodekey'),x.get('src'),x.get('bandwidth')) for x in v.get('derivatives',[]) if x.get('transcodekey') in('480p.vp9.webm','720p.vp9.webm','360p.vp9.webm','480p.webm')]))
    except Exception as e: r.append(str(e))
    a=[]
    try:
        q=urllib.parse.urlencode({'q':'title:("%s") AND mediatype:(movies)'%w.replace(' Blender Open Movie','').replace(' Blender','').replace(' movie',''),'fl[]':'identifier','rows':6,'sort[]':'downloads desc','output':'json'})
        for d in get('https://archive.org/advancedsearch.php?'+q)['response']['docs']:
            m=get('https://archive.org/metadata/'+d['identifier']); a.append(dict(id=d['identifier'],title=m['metadata'].get('title'),lic=m['metadata'].get('licenseurl'),f=[(f['name'],f.get('size'),f.get('height'),f.get('length')) for f in m['files'] if f['name'].lower().endswith('.mp4')][:5]))
    except Exception as e: a.append(str(e))
    out[w]=dict(commons=r,archive=a)
json.dump(out,open('cari.json','w'),indent=1,ensure_ascii=False)
