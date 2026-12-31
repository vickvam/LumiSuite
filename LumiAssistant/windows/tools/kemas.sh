# Builds the installer. Run on Windows, from LumiAssistant/windows. It lands in kemasan/.
set -e
./gradlew --console=plain :pc:createDistributable 2>&1 | grep -vE '^(> Task|w: )' || true
rm -rf kemasan; mkdir kemasan; A=LumiAssistant
D=$(find pc/build/compose/binaries -maxdepth 4 -type d -name $A | head -1); [ -f "$D/$A.exe" ]; cp ../LICENSE tools/PIHAK-KETIGA.md "$D/"; python tools/ramping.py "$D/app"
# Java's own classes and the app's, as they are once loaded: without them each opening reads thousands of files first
cp -n "$(cygpath -u "$JAVA_HOME")"/bin/{java.exe,jli.dll} "$D/runtime/bin/" 2>/dev/null || true
"$D/runtime/bin/java.exe" -Xshare:dump > /dev/null; rm "$D/runtime/bin/java.exe"
T=$(mktemp -d); MSYS2_ARG_CONV_EXCL='*' timeout 120 "$D/$A.exe" --siapkan "$(cygpath -wa "$T")" || true
tail -4 "$T/catatan.txt" || true
for i in $(seq 30); do tasklist | grep -q "$A.exe" || break; sleep 1; done
attrib -R "$(cygpath -wa "$D/app/kelas.jsa")"; attrib -R "$(cygpath -wa "$D/runtime/bin/server/classes.jsa")"; attrib -R "$(cygpath -wa "$D/runtime/bin/server/classes_nocoops.jsa")" || true
ls -la "$D/app/kelas.jsa"; du -sh "$D"
V=$(sed -n 's/versionName=//p' version.properties | tr -d '\r')
MSYS2_ARG_CONV_EXCL='*' ISCC.exe /Q "/DApp=$A" "/DVersion=$V" "/DSource=$(cygpath -wa "$D")" "/DIcon=$(cygpath -wa brand/lumiassistant.ico)" "/DGuid=6F1C0C6E-6C1B-4C1E-9B52-1D7E1A2F7A04" "/DOut=$(cygpath -wa kemasan)" "$(cygpath -wa tools/pemasang.iss)"
ls -la kemasan; sha256sum kemasan/*
