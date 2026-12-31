; Makes the installer of one of the Lumi apps: iscc /DApp=LumiTube /DVersion=1.0.0 /DSource=... /DIcon=... /DGuid=... /DOut=...
#define Low LowerCase(App)
[Setup]
AppId={{{#Guid}}
AppName={#App}
AppVersion={#Version}
AppVerName={#App} {#Version}
AppPublisher=vickvam
AppPublisherURL=https://github.com/vickvam/LumiSuite
VersionInfoVersion={#Version}
DefaultDirName={localappdata}\Programs\{#App}
DisableProgramGroupPage=yes
DisableDirPage=auto
DisableReadyPage=yes
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
MinVersion=10.0.17763
SetupIconFile={#Icon}
UninstallDisplayIcon={app}\{#App}.exe
UninstallDisplayName={#App}
Compression=lzma2/ultra64
SolidCompression=yes
LZMAUseSeparateProcess=yes
WizardStyle=modern
CloseApplications=force
RestartApplications=no
; the classes kept beside the app count only as long as the times of its files stay exactly the same
TimeStampsInUTC=yes
TimeStampRounding=0
OutputDir={#Out}
OutputBaseFilename={#App}-Windows

[Languages]
Name: "id"; MessagesFile: "compiler:Default.isl"

[Messages]
id.SetupAppTitle=Pasang {#App}
id.SetupWindowTitle=Pasang %1
id.WelcomeLabel1=Selamat datang di [name]
id.WelcomeLabel2=[name/ver] akan dipasang di komputer Anda, tanpa izin administrator.%n%nData dan pengaturan versi sebelumnya tetap ada.
id.WizardSelectDir=Pilih lokasi
id.SelectDirDesc=Di mana [name] dipasang?
id.SelectDirLabel3=[name] dipasang di folder ini.
id.SelectDirBrowseLabel=Klik Lanjut untuk meneruskan, atau Telusuri untuk memilih folder lain.
id.WizardSelectTasks=Pilihan tambahan
id.SelectTasksDesc=Apa lagi yang perlu dibuat?
id.SelectTasksLabel2=Pilih yang Anda inginkan, lalu klik Lanjut.
id.WizardPreparing=Menyiapkan
id.PreparingDesc=[name] sedang disiapkan.
id.WizardInstalling=Memasang
id.InstallingLabel=Tunggu sebentar, [name] sedang dipasang.
id.FinishedHeadingLabel=[name] sudah terpasang
id.FinishedLabel=[name] siap dipakai. Anda bisa membukanya dari menu Start.
id.FinishedLabelNoIcons=[name] siap dipakai.
id.ClickFinish=Klik Selesai untuk menutup jendela ini.
id.RunEntryExec=Buka %1
id.ButtonNext=&Lanjut
id.ButtonBack=&Kembali
id.ButtonInstall=&Pasang
id.ButtonCancel=Batal
id.ButtonFinish=&Selesai
id.ButtonBrowse=&Telusuri...
id.ButtonYes=&Ya
id.ButtonNo=&Tidak
id.ExitSetupTitle=Keluar
id.ExitSetupMessage=Pemasangan belum selesai. Keluar sekarang?
id.UninstallAppFullTitle=Hapus %1
id.ConfirmUninstall=Hapus %1 dari komputer ini?
id.UninstallStatusLabel=Tunggu sebentar, %1 sedang dihapus.
id.UninstalledAll=%1 sudah dihapus dari komputer Anda.
id.StatusExtractFiles=Menyalin file...
id.StatusClosingApplications=Menutup aplikasi...
id.StatusCreateIcons=Membuat pintasan...

[Tasks]
Name: "desktop"; Description: "Buat pintasan di desktop"; GroupDescription: "Pintasan:"

[InstallDelete]
; files of an older version that the new one doesn't have
Type: filesandordirs; Name: "{app}\app"
Type: filesandordirs; Name: "{app}\runtime"

[Files]
Source: "{#Source}\*"; DestDir: "{app}"; Flags: ignoreversion overwritereadonly uninsremovereadonly recursesubdirs createallsubdirs

[Icons]
Name: "{autoprograms}\{#App}"; Filename: "{app}\{#App}.exe"
Name: "{autodesktop}\{#App}"; Filename: "{app}\{#App}.exe"; Tasks: desktop

[Registry]
Root: HKCU; Subkey: "Software\Classes\{#Low}"; ValueType: string; ValueData: "URL:{#App}"; Flags: uninsdeletekey
Root: HKCU; Subkey: "Software\Classes\{#Low}"; ValueType: string; ValueName: "URL Protocol"; ValueData: ""
Root: HKCU; Subkey: "Software\Classes\{#Low}\shell\open\command"; ValueType: string; ValueData: """{app}\{#App}.exe"" ""%1"""

[Run]
Filename: "{app}\{#App}.exe"; Description: "{cm:LaunchProgram,{#App}}"; Flags: nowait postinstall skipifsilent
Filename: "{app}\{#App}.exe"; Flags: nowait; Check: Again

[CustomMessages]
id.LaunchProgram=Buka %1

[Code]
function Again: Boolean;
begin
  { an update opens the app again }
  Result := ExpandConstant('{param:LAGI|0}') = '1';
end;

function Tell(Line: String): Integer;
begin
  if not Exec(ExpandConstant('{cmd}'), '/C ' + Line, '', SW_HIDE, ewWaitUntilTerminated, Result) then Result := -1;
end;

function Running: Boolean;
begin
  Result := Tell('tasklist /NH /FI "IMAGENAME eq {#App}.exe" | find /I "{#App}.exe"') = 0;
end;

{ Nothing is touched until the app is really over: files it still holds would leave half an app behind }
function PrepareToInstall(var NeedsRestart: Boolean): String;
var
  I: Integer;
begin
  Result := '';
  if not Running then exit;
  Tell('taskkill /IM "{#App}.exe"');
  for I := 1 to 30 do begin
    if not Running then break;
    Sleep(400);
  end;
  if Running then Tell('taskkill /F /T /IM "{#App}.exe"');
  Sleep(1200);
end;

procedure CurUninstallStepChanged(Step: TUninstallStep);
begin
  if Step = usPostUninstall then
    if DirExists(ExpandConstant('{localappdata}\{#App}')) and not UninstallSilent then
      if MsgBox('Hapus juga data {#App} (proyek, kunci, dan pengaturan di komputer ini)?' + #13#10 + 'Folder proyek Anda sendiri dan repo di GitHub tidak ikut terhapus.', mbConfirmation, MB_YESNO or MB_DEFBUTTON2) = IDYES then
        DelTree(ExpandConstant('{localappdata}\{#App}'), True, True, True);
end;
