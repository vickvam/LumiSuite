# Installs what was built, opens it like a person would, closes it, updates over it, and takes it off again.
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Windows.Forms, System.Drawing
Add-Type 'using System;using System.Runtime.InteropServices;public class W{[DllImport("user32.dll")]public static extern bool SetForegroundWindow(IntPtr h);[StructLayout(LayoutKind.Sequential)]public struct R{public int l,t,r,b;}[DllImport("user32.dll")]public static extern bool GetWindowRect(IntPtr h,out R r);[DllImport("user32.dll")]public static extern bool SetCursorPos(int x,int y);[DllImport("user32.dll")]public static extern void mouse_event(int f,int x,int y,int d,int e);public static void Click(int x,int y){SetCursorPos(x-9,y+3);System.Threading.Thread.Sleep(200);SetCursorPos(x,y);System.Threading.Thread.Sleep(300);mouse_event(2,0,0,0,0);System.Threading.Thread.Sleep(60);mouse_event(4,0,0,0,0);}}'
$bad = 0; $shots = "$PWD\foto-pasang"; New-Item -ItemType Directory -Force $shots | Out-Null
function Check($name, $ok) { if ($ok) { "LOLOS  $name" } else { "GAGAL  $name"; $script:bad++ } }
function Shot($name) { $b = [System.Windows.Forms.Screen]::PrimaryScreen.Bounds; $i = New-Object System.Drawing.Bitmap $b.Width, $b.Height; $g = [System.Drawing.Graphics]::FromImage($i); $g.CopyFromScreen(0, 0, 0, 0, $b.Size); $i.Save("$shots\$name.png") }
# -Wait would wait for the app the installer opens too
function Run($f, $with) { $x = Start-Process $f $with -PassThru; if (-not $x.WaitForExit(180000)) { $x.Kill() } }
foreach ($a in 'LumiTube', 'LumiMusic') {
  # the second one goes somewhere else, as people do
  $dir = if ($a -eq 'LumiMusic') { "D:\$a" } else { "$env:LOCALAPPDATA\Programs\$a" }; $exe = "$dir\$a.exe"; $data = "$env:LOCALAPPDATA\$a"
  Run ".\kemasan\$a-Windows.exe" ('/VERYSILENT', '/SUPPRESSMSGBOXES', '/NORESTART', "/DIR=$dir")
  Check "$a terpasang" (Test-Path $exe)
  # the classes kept beside the app have to fit where it was installed: then the app leaves them as they are
  $jsa = Get-Item "$dir\app\kelas.jsa" -ErrorAction SilentlyContinue; $made = $jsa.LastWriteTimeUtc; "   kelas $([int]($jsa.Length / 1MB)) MB"
  $t = Get-Date; Start-Process $exe
  $p = $null; for ($i = 0; $i -lt 60 -and -not $p; $i++) { Start-Sleep -Milliseconds 500; $p = Get-Process $a -ErrorAction SilentlyContinue | Where-Object MainWindowHandle -ne 0 }
  Check "$a membuka jendela" ($null -ne $p); "   dalam $([int]((Get-Date) - $t).TotalMilliseconds) ms"
  Start-Sleep 14; if ($p) { [W]::SetForegroundWindow($p.MainWindowHandle) | Out-Null }; Start-Sleep 1; Shot "$a-terpasang"
  $all = Get-Process $a; "   memori $([int](($all | Measure-Object WorkingSet64 -Sum).Sum / 1MB)) MB"
  Start-Process $exe; Start-Sleep 5; Check "$a tidak terbuka dua kali" (@(Get-Process $a | Where-Object MainWindowHandle -ne 0).Count -eq 1)
  $h = (Get-Process $a | Where-Object MainWindowHandle -ne 0 | Select-Object -First 1).MainWindowHandle; [W]::SetForegroundWindow($h) | Out-Null; $r = New-Object W+R; [W]::GetWindowRect($h, [ref]$r) | Out-Null; [W]::Click($r.r - 30, $r.t + 28)
  for ($i = 0; $i -lt 30 -and (Get-Process $a -ErrorAction SilentlyContinue); $i++) { Start-Sleep -Milliseconds 500 }
  Check "$a benar-benar berhenti saat ditutup dengan mouse" (-not (Get-Process $a -ErrorAction SilentlyContinue))
  Check "$a memakai kelas yang disiapkan" ($jsa -and (Get-Item "$dir\app\kelas.jsa").LastWriteTimeUtc -eq $made)
  Check "$a memakai bilah judulnya sendiri" (-not (Select-String -Path "$data\catatan.txt" -Pattern "bilah judul" -Quiet))
  Check "$a menyimpan data" (Test-Path "$data\data")
  Set-Content "$data\data\tanda.txt" 'ada'
  # an update while it's open: closed, renewed and opened again
  Start-Process $exe; Start-Sleep 8
  Run ".\kemasan\$a-Windows.exe" ('/SILENT', '/SUPPRESSMSGBOXES', '/NORESTART', '/LAGI=1', "/LOG=$PWD\pasang-$a.log"); Start-Sleep 9
  Select-String -Path "$PWD\pasang-$a.log" -Pattern 'fail|error|abort|in use|clos|exit code|succeeded|LAGI' | Select-Object -Last 12 | ForEach-Object { "   $($_.Line)" }
  Check "$a terbuka lagi setelah diperbarui" ($null -ne (Get-Process $a -ErrorAction SilentlyContinue)); Check "$a datanya masih ada" (Test-Path "$data\data\tanda.txt"); Shot "$a-diperbarui"
  Get-Content "$data\catatan.txt" -ErrorAction SilentlyContinue | Select-Object -Last 15
  Get-Process $a -ErrorAction SilentlyContinue | Stop-Process -Force; Start-Sleep 2
  Run "$dir\unins000.exe" ('/VERYSILENT', '/SUPPRESSMSGBOXES'); Start-Sleep 3; Check "$a bisa dihapus" (-not (Test-Path $exe))
}
if ($bad) { "GAGAL: $bad"; exit 1 } else { 'SEMUA LOLOS' }
