#!/usr/bin/env python3
"""Mencari kolom (field) yang masih dibaca kode padahal sudah tidak ada di kelasnya.

R8 pernah membuang `Reels.Slot.$stable` sementara halaman Shorts masih membacanya: APK-nya jadi, terpasang, lalu mati
dengan NoSuchFieldError begitu Shorts dibuka (LumiTube 2.0.1 dan 2.0.2). Hasil R8 bisa berbeda di tiap pembangunan, jadi
setiap APK diperiksa. Pemakaian: python3 tools/cek-apk.py satu.apk [dua.apk ...]
"""
import re, struct, sys, zipfile


def read(d):
    """(kelas: (induk, antarmuka, nama kolom), rujukan kolom) dari satu berkas dex"""
    u4 = lambda o: struct.unpack_from("<I", d, o)[0]
    u2 = lambda o: struct.unpack_from("<H", d, o)[0]

    def leb(o):
        r = s = 0
        while True:
            b = d[o]; o += 1; r |= (b & 127) << s; s += 7
            if b < 128: return r, o

    strings, types, fields, classes = u4(0x3C), u4(0x44), (u4(0x50), u4(0x54)), (u4(0x60), u4(0x64))

    def string(i):
        _, o = leb(u4(strings + 4 * i))
        return d[o:d.index(b"\0", o)].decode("utf-8", "replace")

    kind = lambda i: string(u4(types + 4 * i))
    refs = [(kind(u2(o)), string(u4(o + 4)), kind(u2(o + 2))) for o in range(fields[1], fields[1] + 8 * fields[0], 8)]
    out = {}
    for o in range(classes[1], classes[1] + 32 * classes[0], 32):
        up, ifs, data, own = u4(o + 8), u4(o + 12), u4(o + 24), set()
        if data:
            n = []
            for _ in range(4): v, data = leb(data); n.append(v)
            for count in n[:2]:
                at = 0
                for _ in range(count): v, data = leb(data); at += v; _, data = leb(data); own.add(refs[at][1:])
        faces = [kind(u2(ifs + 4 + 2 * i)) for i in range(u4(ifs))] if ifs else []
        out[kind(u4(o))] = (kind(up) if up != 0xFFFFFFFF else None, faces, own)
    return out, refs


def missing(apk):
    classes, refs = {}, set()
    with zipfile.ZipFile(apk) as z:
        dex = [n for n in z.namelist() if re.fullmatch(r"classes\d*\.dex", n)]
        if not dex: raise SystemExit(f"{apk}: tidak ada classes.dex")
        for n in dex: c, r = read(z.read(n)); classes.update(c); refs.update(r)

    def has(c, f):
        if c is None or c == "Ljava/lang/Object;": return False
        if c not in classes: return True  # milik Android: tidak terlihat dari sini
        up, faces, own = classes[c]
        return f in own or any(i in classes and has(i, f) for i in faces) or has(up, f)

    return len(classes), sorted((c, n, t) for c, n, t in refs if c in classes and not has(c, (n, t)))


if len(sys.argv) < 2: raise SystemExit(__doc__)
bad = False
for apk in sys.argv[1:]:
    n, gone = missing(apk)
    print(f"{apk}: {n} kelas, {len(gone)} kolom hilang")
    for c, f, t in gone: bad = True; print(f"::error::{apk}: {c}->{f}:{t} dibaca tetapi tidak ada")
sys.exit(bad)
