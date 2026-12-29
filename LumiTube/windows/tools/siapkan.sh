# Fetches what goes along with both apps on Windows: mpv's library and LumiWeb.exe. Run on Windows, from LumiTube/windows.
set -e
T=$(mktemp -d)
J=$(curl -sfL -H "Authorization: Bearer $GITHUB_TOKEN" https://api.github.com/repos/zhongfly/mpv-winbuild/releases/latest)
read -r URL SUM < <(echo "$J" | python -c "import json,sys,re; a=[x for x in json.load(sys.stdin)['assets'] if re.match(r'mpv-dev-lgpl-x86_64-\d', x['name'])][0]; print(a['browser_download_url'], a['digest'].split(':')[1])" | tr -d '\r')
curl -sfL -o "$T/mpv.7z" "$URL"; [ "$(sha256sum "$T/mpv.7z" | cut -d' ' -f1)" = "$SUM" ]
7z e -y -o"$(cygpath -w "$T")" "$(cygpath -w "$T/mpv.7z")" libmpv-2.dll > /dev/null
(cd dasar/web && dotnet publish -c Release -o "$(cygpath -w "$T/web")" -v q --nologo)
ls -la "$T/web" "$T/libmpv-2.dll"
for A in tube:lumitube ../../LumiMusic/windows:lumimusic; do
  D=${A%:*}/alat/windows-x64; N=${A##*:}; rm -rf "$D"; mkdir -p "$D/web"
  cp "$T/libmpv-2.dll" "$D/"; cp "$T"/web/LumiWeb.exe "$T"/web/LumiWeb.exe.config "$T"/web/Microsoft.Web.WebView2.Core.dll "$T"/web/Microsoft.Web.WebView2.WinForms.dll "$D/web/" 2>/dev/null || true
  find "$T/web" -path '*win-x64*' -name WebView2Loader.dll -exec cp {} "$D/web/" \; ; [ -f "$D/web/WebView2Loader.dll" ] || find "$T/web" -name WebView2Loader.dll | head -1 | xargs -I{} cp {} "$D/web/"
  if [ $N = lumitube ]; then cp brand/lumitube.ico "$D/"; else cp ../../LumiMusic/windows/brand/lumimusic.ico "$D/"; fi
  ls -R "$D"
done
