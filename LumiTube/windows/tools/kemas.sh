# Builds both installers. Run on Windows, from LumiTube/windows, after siapkan.sh. They land in kemasan/.
set -e
./gradlew --console=plain :tube:createDistributable :music:createDistributable 2>&1 | grep -vE '^(> Task|w: )' || true
rm -rf kemasan; mkdir kemasan
one() { # app version folder icon guid
  D=$(find "$3/build/compose/binaries" -maxdepth 4 -type d -name "$1" | head -1); [ -f "$D/$1.exe" ]; cp ../../LICENSE "$D/" 2>/dev/null || cp ../LICENSE "$D/"; cp tools/PIHAK-KETIGA.md "$D/"; du -sh "$D" "$D"/* "$D"/app/resources; ls -lS "$D/app" | head -30
  MSYS2_ARG_CONV_EXCL='*' ISCC.exe /Q "/DApp=$1" "/DVersion=$2" "/DSource=$(cygpath -wa "$D")" "/DIcon=$(cygpath -wa "$4")" "/DGuid=$5" "/DOut=$(cygpath -wa kemasan)" "$(cygpath -wa tools/pemasang.iss)"
}
one LumiTube "$(sed -n 's/versionName=//p' version.properties | tr -d '\r')" tube brand/lumitube.ico 6F1C0C6E-6C1B-4C1E-9B52-1D7E1A2F7A01
one LumiMusic "$(sed -n 's/versionName=//p' ../../LumiMusic/windows/version.properties | tr -d '\r')" ../../LumiMusic/windows ../../LumiMusic/windows/brand/lumimusic.ico 6F1C0C6E-6C1B-4C1E-9B52-1D7E1A2F7A02
ls -la kemasan; sha256sum kemasan/*
