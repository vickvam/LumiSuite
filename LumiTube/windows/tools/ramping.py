# Makes the app folder small: leaves out the thousands of icons nobody uses, and stores the jars without compression of their own,
# which the installer's is far better at. ramping.py <folder with the jars>
import os, re, sys, zipfile
jars = [os.path.join(sys.argv[1], f) for f in os.listdir(sys.argv[1]) if f.endswith('.jar')]
used = set()
for j in jars:
    if 'material-icons-extended' in j: continue
    with zipfile.ZipFile(j) as z:
        for n in z.namelist():
            if n.endswith('.class'): used |= set(re.findall(rb'androidx/compose/material/icons/[A-Za-z0-9_/]+', z.read(n)))
used = {u.decode() + '.class' for u in used}
for j in jars:
    icons = 'material-icons-extended' in j
    with zipfile.ZipFile(j) as z, zipfile.ZipFile(j + '.new', 'w', zipfile.ZIP_STORED) as o:
        kept = 0
        for i in z.infolist():
            if i.is_dir() or icons and i.filename.endswith('.class') and i.filename not in used: continue
            data = z.read(i)
            # a sealed package can't come partly from the classes kept beside the app and partly from its jar: Java then refuses it
            if i.filename == 'META-INF/MANIFEST.MF' and re.search(rb'(?im)^Sealed:', data): data = re.sub(rb'(?im)^Sealed:.*\r?\n', b'', data); print(os.path.basename(j), 'segel dilepas')
            n = zipfile.ZipInfo(i.filename, (2026, 1, 1, 0, 0, 0)); o.writestr(n, data); kept += 1
        if icons: print(os.path.basename(j), kept, 'berkas tersisa')
    os.replace(j + '.new', j)
