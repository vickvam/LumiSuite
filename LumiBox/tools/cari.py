import json,urllib.request,urllib.parse,time
UA={'User-Agent':'LumiBox/1.0 (https://github.com/vickvam/LumiSuite)'}
def get(u):
    for i in range(3):
        try: return json.load(urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=60))
        except Exception as e: err=e; time.sleep(4)
    return dict(error=str(err))
out=dict(commons={},archive={},found={})
for w in ['Big Buck Bunny','Sintel','Elephants Dream','Cosmos Laundromat','Spring Blender Studio','Caminandes','Daily Dweebs','Coffee Run','Sprite Fright','Charge Blender Studio','Wing It Blender','Hero Blender Grease Pencil','Glass Half','Agent 327','Night of the Living Dead','The General Buster Keaton','Nosferatu','Caligari','Voyage dans la lune','Sherlock Jr','Phantom of the Opera 1925','Easy Street Chaplin','The Immigrant Chaplin','The Rink Chaplin','The Adventurer Chaplin','The Cure Chaplin','The Pawnshop Chaplin','One A.M. Chaplin','The Kid Chaplin','Steamboat Bill','Metropolis 1927','Singularity Blender Studio','Fallen leaves Blender']:
    s=get('https://commons.wikimedia.org/w/api.php?'+urllib.parse.urlencode(dict(action='query',format='json',list='search',srsearch=w+' filetype:video',srnamespace=6,srlimit=12)))
    T=[x['title'] for x in s.get('query',{}).get('search',[])]
    r=[] if T else [str(s)[:200]]
    if T:
        q=get('https://commons.wikimedia.org/w/api.php?'+urllib.parse.urlencode(dict(action='query',format='json',titles='|'.join(T),prop='videoinfo',viprop='url|size|mime|derivatives|extmetadata',viextmetadatafilter='LicenseShortName')))
        for p in q.get('query',{}).get('pages',{}).values():
            v=(p.get('videoinfo') or [{}])[0]
            r.append(dict(t=p['title'],d=v.get('duration'),h=v.get('height'),size=v.get('size'),lic=v.get('extmetadata',{}).get('LicenseShortName',{}).get('value'),url=v.get('url'),der=[(x.get('transcodekey'),x.get('src'),x.get('bandwidth')) for x in v.get('derivatives',[])]))
    out['commons'][w]=r; time.sleep(1)
for i in ['BigBuckBunny_124','BigBuckBunnyFULLHD60FPS','Sintel','Tears-of-Steel','ElephantsDream','CosmosLaundromatFirstCycle','sprite-fright','sprite-fright-2021','wing_it','nunexplix-llamigos','GlassHalf1080p','NightOfTheLivingDead1968-Restored','night-of-the-living-dead-1968-english','Nosferatu1922','a-trip-to-the-moon-le-voyage-dans-la-lun','le-voyage-dans-la-lune-1902-color_202611','sherlockjr1924_201909','ThePhantomOfTheOpera1925WithNewSynchroni','safety-last-final_202506','TheLostWorld512','TheLostWorld1925']:
    m=get('https://archive.org/metadata/'+i)
    out['archive'][i]=dict(lic=m.get('metadata',{}).get('licenseurl'),f=[(f['name'],f.get('size'),f.get('height'),f.get('length')) for f in m.get('files',[]) if f['name'].lower().rsplit('.',1)[-1] in('mp4','srt','vtt','webm','ogv')])
for q in ['spring blender','caminandes','daily dweebs','the general keaton','cabinet caligari','charlie chaplin mutual','chaplin easy street','chaplin the immigrant','charge blender','coffee run blender','agent 327 barbershop','steamboat bill jr','metropolis 1927']:
    d=get('https://archive.org/advancedsearch.php?'+urllib.parse.urlencode({'q':'title:(%s) AND mediatype:(movies)'%q,'fl[]':'identifier','rows':8,'sort[]':'downloads desc','output':'json'}))
    L=[]
    for x in d.get('response',{}).get('docs',[]):
        m=get('https://archive.org/metadata/'+x['identifier']); L.append(dict(id=x['identifier'],lic=m.get('metadata',{}).get('licenseurl'),f=[(f['name'],f.get('size'),f.get('height'),f.get('length')) for f in m.get('files',[]) if f['name'].lower().rsplit('.',1)[-1] in('mp4','srt','vtt')][:14]))
    out['found'][q]=L
json.dump(out,open('cari.json','w'),indent=1,ensure_ascii=False)
