# Builds both installers. Run on Windows, from LumiTube/windows, after siapkan.sh. They land in kemasan/.
set -e
./gradlew --console=plain :tube:createDistributable :music:createDistributable 2>&1 | grep -vE '^(> Task|w: )' || true
rm -rf kemasan; mkdir kemasan
# Java's own classes and the app's, as they are once loaded: without them each opening reads thousands of files first
ready() { # app folder
  cp -n "$(cygpath -u "$JAVA_HOME")"/bin/{java.exe,jli.dll} "$2/runtime/bin/" 2>/dev/null || true
  "$2/runtime/bin/java.exe" -Xshare:dump > /dev/null; rm "$2/runtime/bin/java.exe"
  T=$(mktemp -d); MSYS2_ARG_CONV_EXCL='*' timeout 120 "$2/$1.exe" --siapkan "$(cygpath -wa "$T")" || true
  tail -4 "$T/catatan.txt" || true
  for i in $(seq 30); do tasklist | grep -q "$1.exe" || break; sleep 1; done
  attrib -R "$(cygpath -wa "$2/app/kelas.jsa")"; attrib -R "$(cygpath -wa "$2/runtime/bin/server/classes.jsa")"; attrib -R "$(cygpath -wa "$2/runtime/bin/server/classes_nocoops.jsa")" || true
  ls -la "$2/app/kelas.jsa" "$2/runtime/bin/server/"*.jsa
}
one() { # app version folder icon guid
  D=$(find "$3/build/compose/binaries" -maxdepth 4 -type d -name "$1" | head -1); [ -f "$D/$1.exe" ]; cp ../../LICENSE "$D/" 2>/dev/null || cp ../LICENSE "$D/"; cp tools/PIHAK-KETIGA.md "$D/"; python tools/ramping.py "$D/app"; ready "$1" "$D"; du -sh "$D" "$D"/*
  MSYS2_ARG_CONV_EXCL='*' ISCC.exe /Q "/DApp=$1" "/DVersion=$2" "/DSource=$(cygpath -wa "$D")" "/DIcon=$(cygpath -wa "$4")" "/DGuid=$5" "/DOut=$(cygpath -wa kemasan)" "$(cygpath -wa tools/pemasang.iss)"
}
one LumiTube "$(sed -n 's/versionName=//p' version.properties | tr -d '\r')" tube brand/lumitube.ico 6F1C0C6E-6C1B-4C1E-9B52-1D7E1A2F7A01
one LumiMusic "$(sed -n 's/versionName=//p' ../../LumiMusic/windows/version.properties | tr -d '\r')" ../../LumiMusic/windows ../../LumiMusic/windows/brand/lumimusic.ico 6F1C0C6E-6C1B-4C1E-9B52-1D7E1A2F7A02
ls -la kemasan; sha256sum kemasan/*
