import json,urllib.request,os
os.makedirs('d',exist_ok=True)
V='1.20261214.01.00'; vis=None
def ask(call,body,name=None,client='WEB_REMIX',ver=V,site='music.youtube.com'):
    global vis
    c={'clientName':client,'clientVersion':ver,'hl':'id','gl':'ID'}
    if vis: c['visitorData']=vis
    body=dict(body); body['context']={'client':c}
    r=urllib.request.Request(f'https://{site}/youtubei/v1/{call}?prettyPrint=false',json.dumps(body).encode(),{'Content-Type':'application/json','Origin':'https://music.youtube.com','User-Agent':'Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0'})
    try: j=json.load(urllib.request.urlopen(r,timeout=30))
    except Exception as e:
        print(name,'GAGAL',e, getattr(e,'read',lambda:b'')()[:200]); return {}
    vis=vis or j.get('responseContext',{}).get('visitorData')
    if name: open(f'd/{name}.json','w').write(json.dumps(j,ensure_ascii=False)); print(name,len(json.dumps(j)))
    return j
def find(v,k):
    if isinstance(v,dict):
        if k in v: yield v[k]
        for x in v.values(): yield from find(x,k)
    elif isinstance(v,list):
        for x in v: yield from find(x,k)
h=ask('browse',{'browseId':'FEmusic_home'},'home')
c=next(find(h,'nextContinuationData'),None) or {}
if c: ask('browse',{'continuation':c['continuation']},'home2')
chips=[x for x in find(h,'chipCloudChipRenderer')]
if chips:
    e=chips[0].get('navigationEndpoint',{}).get('browseEndpoint',{}); ask('browse',{k:e[k] for k in e if k in('browseId','params')},'homechip')
ask('browse',{'browseId':'FEmusic_explore'},'explore')
m=ask('browse',{'browseId':'FEmusic_moods_and_genres'},'moods')
b=next(find(m,'musicNavigationButtonRenderer'),None)
if b: e=b['clickCommand']['browseEndpoint']; ask('browse',{k:e[k] for k in e if k in('browseId','params')},'mood')
ask('browse',{'browseId':'FEmusic_charts'},'charts')
ask('browse',{'browseId':'FEmusic_new_releases_albums'},'newalbums')
s=ask('search',{'query':'tulus'},'search')
chips=[x for x in find(s,'chipCloudChipRenderer')]
for x in chips:
    t=x.get('text',{}).get('runs',[{}])[0].get('text','?'); p=x.get('navigationEndpoint',{}).get('searchEndpoint',{}).get('params'); print('chip',t,p)
P={'songs':'EgWKAQIIAWoKEAkQBRAKEAMQBA==','videos':'EgWKAQIQAWoKEAkQChAFEAMQBA==','albums':'EgWKAQIYAWoKEAkQChAFEAMQBA==','artists':'EgWKAQIgAWoKEAkQChAFEAMQBA==','playlists':'EgeKAQQoAEABagoQAxAEEAoQCRAF'}
for k,p in P.items():
    r=ask('search',{'query':'tulus','params':p},'search_'+k)
    if k=='songs':
        c=next(find(r,'nextContinuationData'),None) or next(find(r,'continuationCommand'),None)
        if c: ask('search',{'continuation':c.get('continuation') or c.get('token')},'search_songs2')
ask('music/get_search_suggestions',{'input':'hati hati di'},'suggest')
r=json.load(open('d/search_songs.json'))
vid=next(find(r,'videoId')); print('song',vid)
n=ask('next',{'videoId':vid,'playlistId':'RDAMVM'+vid,'isAudioOnly':True,'enablePersistentPlaylistPanel':True,'params':'wAEB'},'next')
c=next(find(n,'nextRadioContinuationData'),None)
if c: ask('next',{'continuation':c['continuation'],'videoId':vid,'playlistId':'RDAMVM'+vid},'next2')
for t in find(n,'tabRenderer'):
    e=t.get('endpoint',{}).get('browseEndpoint'); 
    if e: print('tab',t.get('title'),e.get('browseId')); ask('browse',{'browseId':e['browseId']},'tab_'+('lyrics' if e['browseId'].startswith('MPLY') else 'related'))
ids=[x for x in find(json.load(open('d/search_artists.json')),'browseId') if x.startswith('UC')]
a=ask('browse',{'browseId':ids[0]},'artist')
more=[x for x in find(a,'browseEndpoint') if x.get('params') and not str(x.get('browseId')).startswith('UC')]
print('more',more[:5])
for i,e in enumerate(x for x in find(a,'moreContentButton')):
    b=next(find(e,'browseEndpoint'),None)
    if b and i<2: ask('browse',{k:b[k] for k in b if k in('browseId','params')},f'artistmore{i}')
al=[x for x in find(json.load(open('d/search_albums.json')),'browseId') if x.startswith('MPRE')]
ask('browse',{'browseId':al[0]},'album')
pl=[x for x in find(json.load(open('d/search_playlists.json')),'browseId') if x.startswith('VL')]
p=ask('browse',{'browseId':pl[0]},'playlist')
c=next(find(p,'continuationCommand'),None) or next(find(p,'nextContinuationData'),None)
print('plcont',str(c)[:200])
if c: ask('browse',{'continuation':c.get('token') or c.get('continuation')},'playlist2')
v=next(find(json.load(open('d/search_videos.json')),'videoId')); ask('next',{'videoId':v,'enablePersistentPlaylistPanel':True,'isAudioOnly':True},'nextvideo')
import urllib.parse
for q in ({'track_name':'Hati-Hati di Jalan','artist_name':'Tulus'},):
    try: print('lrclib',urllib.request.urlopen(urllib.request.Request('https://lrclib.net/api/search?'+urllib.parse.urlencode(q),headers={'User-Agent':'LumiMusic/1.0 (https://github.com/vickvam/LumiSuite)'}),timeout=30).read()[:700])
    except Exception as e: print('lrclib GAGAL',e)
