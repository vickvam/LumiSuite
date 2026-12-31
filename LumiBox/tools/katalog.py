#!/usr/bin/env python3
"""Writes the catalogue of the free films: app/src/main/assets/films.json, and with `gambar` their pictures in assets/films/.

The pictures are single frames of the films themselves, so they have the films' own terms (see THIRD_PARTY.md). Making them needs ffmpeg and the internet:
    python3 tools/katalog.py gambar [id …]
"""
import json, os, subprocess, sys, urllib.parse
HERE = os.path.dirname(os.path.abspath(__file__)); ASSETS = os.path.join(HERE, '../app/src/main/assets')
def ia(item, *files): return [dict(url='https://archive.org/download/' + item + '/' + urllib.parse.quote(f), height=h) for h, f in files]
BLENDER = 'Film terbuka Blender Studio, %s. Boleh ditonton dan dibagikan dengan menyebut pembuatnya. Berkas dari Internet Archive.'
FREE = 'Domain publik: hak ciptanya sudah habis. Berkas dari Internet Archive.'
FILMS, SEASONS, STREAMS, SHOTS = [], {}, {}, []

def film(id, title, year, age, minutes, genres, mood, about, makers, cast=(), by=None, at=None, wide=None, scene=0, videos=None, link=None, series=False, amount='', **stream):
    """at / wide: (second, middle of the poster from 0 to 1, part of the frame that is picture)"""
    f = dict(id=id, title=title, poster=f'file:///android_asset/films/{id}.webp', wide=f'file:///android_asset/films/{id}-w.webp', year=year, age=age, genres=genres, mood=mood, about=about, makers=makers, cast=list(cast), credit=BLENDER % by if by else FREE, scene=scene)
    if minutes: f['minutes'] = minutes
    if series: f.update(series=True, amount=amount)
    if link: f['link'] = link
    FILMS.append(f)
    if videos: STREAMS[id] = dict(videos=videos, **stream)
    return at, wide, id
def shot(name, url, t, x, box, shape): SHOTS.append((name, url, t, x, box, shape))
def pictures(id, url, at, wide): shot(id, url, *at, 'poster'); shot(id + '-w', url, *wide, 'wide')
ALL = (0, 0, 1, 1)
def one(id, *a, at, wide, **k): film(id, *a, link='https://archive.org/details/' + k['videos'][0]['url'].split('/')[4], **k); pictures(id, max(k['videos'], key=lambda v: v['height'])['url'], at, wide)

one('big-buck-bunny', 'Big Buck Bunny', 2008, 0, 10, ['Animasi', 'Komedi', 'Keluarga'], ['Lucu', 'Hangat'], 'Seekor kelinci raksasa yang baik hati hanya ingin menikmati pagi. Tiga hewan pengerat yang jahil merusaknya, dan kesabaran Buck ternyata ada batasnya.', ['Sacha Goedegebure'], by='CC BY 3.0', scene=160,
    videos=ia('BigBuckBunny_124', (360, 'Content/big_buck_bunny_720p_surround.mp4')) + ia('BigBuckBunnyFULLHD60FPS', (1080, 'Big Buck Bunny - FULL HD 60FPS.mp4')), at=(238, .46, ALL), wide=(119, .5, ALL), credits=492.0)
one('sintel', 'Sintel', 2010, 13, 15, ['Animasi', 'Fantasi', 'Petualangan'], ['Mengharukan', 'Menegangkan'], 'Seorang gadis pengembara merawat anak naga yang terluka. Ketika naga itu direbut darinya, ia menempuh perjalanan yang lebih jauh dari yang ia kira.', ['Colin Levy'], ['Halina Reijn', 'Thom Hoffman'], by='CC BY 3.0', scene=278,
    videos=ia('Sintel', (240, 'sintel-2048-stereo_512kb.mp4'), (872, 'sintel-2048-stereo.mp4')), at=(710, .42, ALL), wide=(284, .5, ALL), credits=742.0)
one('spring', 'Spring', 2019, 7, 8, ['Animasi', 'Fantasi', 'Petualangan'], ['Indah', 'Tenang'], 'Di pegunungan yang membeku, seorang gembala muda dan anjingnya berhadapan dengan roh-roh purba supaya musim semi bisa datang lagi.', ['Andy Goralczyk'], by='CC BY 4.0', scene=300,
    videos=ia('spring_blenderopenmovie', (480, 'Spring - Blender Open Movie - YouTube.mp4')), at=(315, .62, ALL), wide=(389, .5, ALL), credits=424.0)
one('sprite-fright', 'Sprite Fright', 2021, 13, 11, ['Animasi', 'Komedi', 'Horor'], ['Lucu', 'Menegangkan'], 'Sekelompok remaja berisik berkemah di hutan dan bertemu makhluk jamur yang menggemaskan. Makhluk itu tidak suka hutannya dikotori.', ['Matthew Luhn', 'Hjalti Hjálmarsson'], by='CC BY 4.0', scene=172,
    videos=ia('sprite-fright-2021', (480, 'Sprite Fright (2021).mp4')) + ia('sprite-fright', (804, 'Sprite Fright - Open Movie by Blender Studio-804p.mp4')), at=(528, .5, ALL), wide=(75, .5, ALL), credits=560.0)
one('cosmos-laundromat', 'Cosmos Laundromat', 2015, 13, 12, ['Animasi', 'Fiksi ilmiah', 'Drama'], ['Aneh', 'Indah'], 'Di pulau terpencil, seekor domba yang bosan hidup bertemu penjual misterius yang menawarkan segala kehidupan yang bisa ia bayangkan.', ['Mathieu Auvray'], ['Pierre Bokma', 'Reinout Scholten van Aschat'], by='CC BY 4.0', scene=286,
    videos=ia('CosmosLaundromatFirstCycle', (804, 'Cosmos Laundromat - First Cycle (1080p).mp4')), subtitles=[dict(url='https://archive.org/download/CosmosLaundromatFirstCycle/CosmosLaundromat-FirstCycle1080p.%s.srt' % l, language=l, name=n) for l, n in (('en', 'Inggris'), ('es', 'Spanyol'), ('fr', 'Prancis'), ('it', 'Italia'))], at=(321, .5, ALL), wide=(292, .5, ALL), credits=606.0)
one('charge', 'Charge', 2022, 13, 4, ['Animasi', 'Fiksi ilmiah', 'Aksi'], ['Menegangkan'], 'Dunia sudah dingin dan gelap. Seorang lelaki tua menyusup ke pabrik baterai demi satu hal yang tidak mau ia lepaskan, dan penjaganya bukan manusia.', ['Hjalti Hjálmarsson'], by='CC BY 4.0', scene=90,
    videos=ia('charge-blender-open-movie-1608p', (1608, 'Charge - Blender Open Movie 1608p.mp4')), at=(52, .42, ALL), wide=(167, .5, ALL), credits=186.0)
one('tears-of-steel', 'Tears of Steel', 2012, 13, 12, ['Fiksi ilmiah', 'Aksi', 'Drama'], ['Menegangkan', 'Aneh'], 'Amsterdam di masa depan. Sekelompok prajurit dan ilmuwan mengulang satu kenangan lama untuk menghentikan robot yang patah hati.', ['Ian Hubert'], ['Derek de Lint', 'Sergio Hasselbaink', 'Vanja Rukavina', 'Denise Rebergen'], by='CC BY 3.0', scene=400,
    videos=ia('Tears-of-Steel', (360, 'tears_of_steel_1080p.mp4')), at=(322, .5, ALL), wide=(469, .5, ALL), credits=602.0)
one('wing-it', 'Wing It!', 2023, 0, 4, ['Animasi', 'Komedi', 'Keluarga'], ['Lucu', 'Seru'], 'Kucing insinyur yang teliti dan anjing yang terlalu bersemangat menerbangkan roket rakitan mereka. Tombol merahnya sebaiknya jangan ditekan.', ['Rik Schutte'], by='CC BY 4.0', scene=60,
    videos=ia('wing_it', (1080, 'wing_it.mp4')), at=(151, .42, ALL), wide=(75, .5, ALL), credits=184.0)
one('coffee-run', 'Coffee Run', 2020, 7, 3, ['Animasi', 'Komedi', 'Romansa'], ['Seru', 'Hangat'], 'Dengan bahan bakar kopi, seorang perempuan muda berlari melintasi kenangan manis dan pahit dari hubungannya.', ['Hjalti Hjálmarsson'], by='CC BY 4.0', scene=22,
    videos=ia('coffee-run', (536, 'Coffee Run.mp4')), at=(103, .42, ALL), wide=(88, .5, ALL), credits=158.0)
one('glass-half', 'Glass Half', 2015, 0, 3, ['Animasi', 'Komedi', 'Keluarga'], ['Lucu'], 'Dua pengunjung museum melihat lukisan yang sama dan tidak pernah sepakat. Sampai mereka melihat sesuatu yang tidak bisa diperdebatkan.', ['Beorn Leonard'], by='CC BY 4.0', scene=28,
    videos=ia('GlassHalf1080p', (1080, 'Glass Half-1080p.mp4')), at=(54, .4, (0, .1, 1, .8)), wide=(138, .5, (.07, .07, .86, .86)), credits=173.0)
one('elephants-dream', 'Elephants Dream', 2006, 13, 11, ['Animasi', 'Fiksi ilmiah'], ['Aneh', 'Menegangkan'], 'Proog memandu Emo yang masih muda menyusuri mesin raksasa tanpa ujung. Yang satu melihat keajaiban, yang lain tidak melihat apa-apa.', ['Bassam Kurdali'], ['Tygo Gernandt', 'Cas Jansen'], by='CC BY 2.5', scene=385,
    videos=ia('ElephantsDream', (240, 'ed_1024_512kb.mp4'), (360, 'ed_1024.mp4')), at=(496, .5, ALL), wide=(417, .5, ALL), credits=560.0)

GEN = (.127, .125, .745, .755)
one('the-general', 'The General', 1926, 7, 79, ['Komedi', 'Aksi', 'Klasik'], ['Lucu', 'Seru'], 'Masinis Johnnie punya dua cinta: lokomotifnya dan Annabelle. Ketika musuh mencuri keduanya sekaligus, ia mengejar sendirian.', ['Buster Keaton', 'Clyde Bruckman'], ['Buster Keaton', 'Marion Mack'], scene=1270,
    videos=ia('TheGeneralBusterKeaton1926', (480, 'TheGeneral2.mp4')), at=(546, .5, GEN), wide=(1274, .5, GEN))
one('sherlock-jr', 'Sherlock Jr.', 1924, 7, 45, ['Komedi', 'Misteri', 'Klasik'], ['Lucu', 'Seru'], 'Petugas proyektor bioskop yang bermimpi jadi detektif tertidur saat bekerja, lalu melangkah masuk ke dalam film yang ia putar.', ['Buster Keaton'], ['Buster Keaton', 'Kathryn McGuire', 'Joe Keaton'], scene=1170,
    videos=ia('sherlockjr1924_201909', (720, 'Sherlock Jr. - Buster Keaton (1924) HD [720p].mp4')), at=(641, .55, ALL), wide=(1283, .5, ALL))
one('safety-last', 'Safety Last!', 1923, 7, 74, ['Komedi', 'Romansa', 'Klasik'], ['Lucu', 'Menegangkan'], 'Demi terlihat sukses di mata kekasihnya, seorang pegawai toko harus memanjat gedung dua belas lantai dengan tangan kosong. Di atas ada jam besar yang menunggu.', ['Fred C. Newmeyer', 'Sam Taylor'], ['Harold Lloyd', 'Mildred Davis', 'Bill Strother'], scene=3890,
    videos=ia('safety-last-final_202506', (480, 'Safety Last! Final.mp4')), at=(3900, .5, ALL), wide=(3368, .5, ALL))
one('steamboat-bill', 'Steamboat Bill, Jr.', 1928, 7, 69, ['Komedi', 'Aksi', 'Klasik'], ['Lucu', 'Hangat'], 'Kapten kapal tua yang garang menanti putranya pulang. Yang turun dari kereta ternyata pemuda berkumis tipis membawa ukulele, tepat sebelum badai datang.', ['Charles Reisner'], ['Buster Keaton', 'Ernest Torrence', 'Marion Byron'], scene=3500,
    videos=ia('steamboat_bill_ipod', (240, 'steamboat_bill_512kb.mp4'), (480, 'steamboat_bill.mp4')), at=(2523, .5, ALL), wide=(1009, .5, ALL))
one('nosferatu', 'Nosferatu', 1922, 13, 92, ['Horor', 'Klasik'], ['Menegangkan', 'Aneh'], 'Seorang agen rumah menempuh perjalanan ke kastel terpencil untuk menjual rumah kepada Count Orlok. Pembelinya hanya keluar setelah matahari terbenam.', ['F. W. Murnau'], ['Max Schreck', 'Gustav von Wangenheim', 'Greta Schröder'], scene=1300,
    videos=ia('Nosferatu1922', (240, 'Nosferatu-smaller2.mp4'), (480, 'Nosferatu.mp4')), at=(1323, .45, ALL), wide=(1985, .5, ALL))
one('night-of-the-living-dead', 'Night of the Living Dead', 1968, 17, 96, ['Horor', 'Klasik'], ['Menegangkan'], 'Tujuh orang asing terjebak semalaman di rumah pertanian. Di luar, orang-orang yang baru meninggal bangkit dan lapar.', ['George A. Romero'], ['Duane Jones', "Judith O'Dea", 'Karl Hardman'], scene=905,
    videos=ia('NightOfTheLivingDead1968-Restored', (240, 'Notld1968Restoration-desktop_512kb.mp4'), (480, 'Notld1968Restoration-desktop.mp4')), subtitles=[dict(url='https://archive.org/download/NightOfTheLivingDead1968-Restored/Notld1968Restoration-desktop.asr.srt', language='en', name='Inggris (otomatis)')], at=(920, .3, (0, .04, 1, .92)), wide=(230, .5, ALL))
one('the-lost-world', 'The Lost World', 1925, 7, 76, ['Petualangan', 'Fiksi ilmiah', 'Klasik'], ['Seru', 'Aneh'], 'Profesor Challenger bersumpah dinosaurus masih hidup di dataran tinggi Amazon. Untuk membuktikannya, ia mengajak rombongan yang tidak percaya padanya.', ['Harry O. Hoyt'], ['Wallace Beery', 'Bessie Love', 'Lewis Stone'], scene=2205,
    videos=ia('TheLostWorld512', (540, 'TheLostWorld512.mp4')), at=(1722, .55, ALL), wide=(2214, .5, ALL))
one('perjalanan-ke-bulan', 'Perjalanan ke Bulan', 1902, 0, 14, ['Fiksi ilmiah', 'Fantasi', 'Klasik'], ['Aneh', 'Indah'], 'Enam ahli bintang masuk ke dalam peluru dan ditembakkan ke bulan. Bulannya punya wajah, dan penghuninya tidak ramah. Versi berwarna dari Le Voyage dans la Lune.', ['Georges Méliès'], ['Georges Méliès', 'Bleuette Bernon'], scene=360,
    videos=ia('le-voyage-dans-la-lune-1902-color_202611', (480, 'Le_Voyage_dans_la_lune_(1902) Color.mp4')), at=(401, .56, ALL), wide=(368, .5, ALL))

def series(id, title, year, age, genres, mood, about, makers, cast, by, seasons, at, wide, scene, link):
    n = sum(len(s[1]) for s in seasons)
    film(id, title, year, age, None, genres, mood, about, makers, cast, by=by, series=True, amount=f'{len(seasons)} Musim' if len(seasons) > 1 else f'{n} Episode', scene=scene, link=link)
    out = []
    for name, eps in seasons:
        l = []
        for i, e in enumerate(eps):
            key = f"{id}-{e['id']}"; l.append(dict(id=key, number=i + 1, title=e['title'], about=e['about'], minutes=e['minutes'], picture=f'file:///android_asset/films/{key}.webp', scene=e.get('scene', 0)))
            STREAMS[key] = dict(videos=e['videos'], **{k: e[k] for k in ('intro', 'credits') if k in e}); shot(key, max(e['videos'], key=lambda v: v['height'])['url'], *e['at'], 'episode')
        out.append(dict(name=name, episodes=l))
    SEASONS[id] = out
    for name, (key, *p), shape in ((id, at, 'poster'), (id + '-w', wide, 'wide')): shot(name, max(STREAMS[key]['videos'], key=lambda v: v['height'])['url'], *p, shape)
part = lambda a, b: {'from': a, 'to': b}
series('caminandes', 'Caminandes', 2013, 0, ['Animasi', 'Komedi', 'Keluarga'], ['Lucu', 'Hangat'], 'Koro si llama dari Patagonia hanya ingin menyeberang jalan, melewati pagar, dan makan buah beri. Dunia di sekitarnya tidak pernah setuju.', ['Pablo Vázquez'], [], 'CC BY 3.0', [('Semua Episode', [
    dict(id='1', title='Llama Drama', about='Koro berdiri di tepi jalan kosong di tengah gurun. Menyeberang ternyata tidak sesederhana itu.', minutes=2, scene=12, videos=ia('Caminandes1LlamaDrama', (1080, '01_llama_drama_1080p.mp4')), intro=part(.5, 6), credits=76.0, at=(46, .5, ALL)),
    dict(id='2', title='Gran Dillama', about='Di balik pagar listrik ada semak yang kelihatannya lezat. Koro yakin ia bisa mengambilnya.', minutes=2, scene=14, videos=ia('Caminandes2GranDillama', (1080, '02_gran_dillama_1080p.mp4')), intro=part(.5, 9), credits=118.0, at=(23, .5, ALL)),
    dict(id='3', title='Llamigos', about='Musim dingin. Koro dan seekor penguin kecil sama-sama mengincar buah beri terakhir.', minutes=3, scene=20, videos=ia('CaminandesLlamigos', (1080, 'Caminandes_ Llamigos-1080p.mp4')), credits=134.0, at=(54, .5, ALL))])],
    ('caminandes-3', 42, .38, ALL), ('caminandes-3', 24, .5, ALL), 12, 'https://studio.blender.org/projects/caminandes-3/')
CURE = (.128, 0, .744, 1)
series('chaplin', 'Chaplin: Masa Mutual', 1916, 7, ['Komedi', 'Klasik', 'Romansa'], ['Lucu', 'Hangat'], 'Topi bundar, tongkat, dan sepatu kebesaran. Tujuh komedi pendek dari masa yang menurut Charlie Chaplin paling bahagia dalam kariernya.', ['Charlie Chaplin'], ['Charlie Chaplin', 'Edna Purviance', 'Eric Campbell'], None, [
    ('Musim 1916', [
        dict(id='one-am', title='One A.M.', about='Pulang tengah malam dalam keadaan mabuk, dan rumah sendiri pun terasa seperti musuh.', minutes=27, videos=ia('charlie-chaplin-one-a.-m.', (480, 'Charlie Chaplin - One A.M..mp4')), at=(659, .5, CURE)),
        dict(id='pawnshop', title='The Pawnshop', about='Charlie bekerja di toko gadai. Jam weker seorang pelanggan menjadi korban paling terkenalnya.', minutes=27, scene=1150, videos=ia('CharlieChaplinThePawnshopFullMovieHD1916', (720, 'Charlie Chaplin - The Pawnshop full movie HD, 1916.mp4')), at=(1025, .5, ALL)),
        dict(id='rink', title='The Rink', about='Pelayan yang kacau di restoran, tetapi raja di atas sepatu roda.', minutes=25, videos=ia('TheRink1916CharlieChaplinSkating.WithEdnaPurvianceEricCampbell', (720, 'The Rink (1916) Charlie Chaplin skating. With Edna Purviance, Eric Campbell.mp4')), at=(828, .5, ALL))]),
    ('Musim 1917', [
        dict(id='easy-street', title='Easy Street', about='Seorang gelandangan menjadi polisi di jalan paling berbahaya di kota.', minutes=19, videos=ia('EasyStreet1917_201708', (360, 'Easy Street (1917).mp4')), at=(443, .5, ALL)),
        dict(id='cure', title='The Cure', about='Ia datang ke tempat pemulihan untuk berhenti minum, dengan koper penuh botol.', minutes=21, videos=ia('charlie-chaplin-.-the-cure-1917-classic-siletnt-film-noir-comedy', (720, 'Charlie Chaplin . The Cure (1917 Classic, Siletnt, Film noir, Comedy).mp4')), at=(1195, .5, CURE)),
        dict(id='immigrant', title='The Immigrant', about='Di kapal yang oleng menuju Amerika, ia menemukan cinta dan kehilangan uang makannya.', minutes=25, videos=ia('charlie-chaplin-.-the-immigrant-1917-restored-silent-short-film-noir-comedy', (360, 'Charlie Chaplin . The Immigrant (1917 Restored Silent Short Film Noir Comedy).mp4')), at=(882, .5, ALL)),
        dict(id='adventurer', title='The Adventurer', about='Narapidana yang kabur menyelamatkan orang tenggelam, lalu diundang ke pesta orang kaya.', minutes=27, videos=ia('CharlieChaplinTheAdventurer1917pianoScore', (720, 'Charlie Chaplin - The Adventurer (1917) [piano score].mp4')), at=(903, .5, ALL))])],
    ('chaplin-pawnshop', 1025, .5, ALL), ('chaplin-adventurer', 903, .5, ALL), 380, 'https://archive.org/search?query=chaplin+mutual')

ROWS = [('10 Teratas Minggu Ini', 'Ranked', ['big-buck-bunny', 'sprite-fright', 'chaplin', 'sintel', 'safety-last', 'caminandes', 'spring', 'nosferatu', 'charge', 'the-general']),
    ('Serial Pilihan', 'Wide', ['caminandes', 'chaplin']),
    ('Animasi pemenang hati', 'Posters', ['spring', 'sintel', 'cosmos-laundromat', 'big-buck-bunny', 'sprite-fright', 'coffee-run', 'wing-it', 'glass-half', 'caminandes']),
    ('Selesai dalam 15 menit', 'Wide', ['charge', 'coffee-run', 'wing-it', 'perjalanan-ke-bulan', 'spring', 'glass-half', 'elephants-dream']),
    ('Komedi klasik tanpa kata', 'Posters', ['safety-last', 'the-general', 'sherlock-jr', 'steamboat-bill', 'chaplin']),
    ('Dunia lain dan masa depan', 'Posters', ['tears-of-steel', 'charge', 'cosmos-laundromat', 'the-lost-world', 'perjalanan-ke-bulan', 'elephants-dream']),
    ('Matikan lampunya', 'Posters', ['nosferatu', 'night-of-the-living-dead', 'sprite-fright', 'elephants-dream']),
    ('Untuk seluruh keluarga', 'Posters', ['big-buck-bunny', 'caminandes', 'wing-it', 'glass-half', 'spring', 'perjalanan-ke-bulan'])]
FRESH = [('Baru ditambahkan', 'Posters', ['wing-it', 'charge', 'sprite-fright', 'coffee-run', 'spring']), ('Sedang ramai', 'Posters', ['caminandes', 'safety-last', 'sintel', 'night-of-the-living-dead', 'sherlock-jr']), ('10 Film Teratas', 'Ranked', ['big-buck-bunny', 'sprite-fright', 'sintel', 'safety-last', 'spring', 'nosferatu', 'charge', 'the-general', 'tears-of-steel', 'the-lost-world'])]
rows = lambda l: [dict(title=t, shape=s, ids=i) for t, s, i in l]
ALLDATA = dict(heroes=['spring', 'sprite-fright', 'caminandes', 'sintel', 'safety-last', 'charge'], rows=rows(ROWS), fresh=rows(FRESH), popular=['big-buck-bunny', 'chaplin', 'nosferatu', 'sintel', 'caminandes', 'tears-of-steel', 'the-general', 'cosmos-laundromat', 'steamboat-bill', 'perjalanan-ke-bulan'], films=FILMS, seasons=SEASONS, streams=STREAMS)

def unknown():
    ids = {f['id'] for f in FILMS}; return [i for l in [ALLDATA['heroes'], ALLDATA['popular']] + [r['ids'] for r in ALLDATA['rows'] + ALLDATA['fresh']] for i in l if i not in ids]
assert not unknown(), unknown()
os.makedirs(ASSETS + '/films', exist_ok=True)
json.dump(ALLDATA, open(ASSETS + '/films.json', 'w'), ensure_ascii=False, separators=(',', ':'))
if 'gambar' in sys.argv:
    want = sys.argv[2:]
    size = dict(poster=(480, 720), wide=(960, 540), episode=(480, 270))
    for name, url, t, x, (bx, by, bw, bh), shape in SHOTS:
        if want and not any(name.startswith(w) for w in want): continue
        w, h = size[shape]
        # its own black edges first, then the shape around the middle that was chosen; a little sharper, as most are small
        vf = f"crop=iw*{bw}:ih*{bh}:iw*{bx}:ih*{by},crop='min(iw,ih*{w}/{h})':'min(ih,iw*{h}/{w})':'max(0,min(iw-ow,iw*{x}-ow/2))':'(ih-oh)*0.3',scale={w}:{h}:flags=lanczos,unsharp=3:3:0.5"
        r = subprocess.run(['ffmpeg', '-nostdin', '-loglevel', 'error', '-ss', str(t), '-i', url, '-frames:v', '1', '-vf', vf, '-c:v', 'libwebp', '-quality', '80', '-y', f'{ASSETS}/films/{name}.webp'], timeout=300)
        print(name, 'ok' if r.returncode == 0 else 'GAGAL', flush=True)
