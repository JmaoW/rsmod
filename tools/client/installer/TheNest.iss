; Inno Setup 6 script for The Nest RSPS launcher. build.ps1 -Installer compiles it after the
; app image is built; to compile by hand:
;   ISCC.exe /DAppVersion=1.0.0 tools\client\installer\TheNest.iss
;
; Per-user install (no admin prompt) to %LOCALAPPDATA%\Programs\The Nest RSPS, Start menu entry,
; optional desktop shortcut, uninstaller. Game files, settings and the client itself live in
; %USERPROFILE%\.thenest (managed by the launcher) and are left alone on uninstall.

#ifndef AppVersion
  #define AppVersion "1.0.0"
#endif
#define AppName "The Nest RSPS"
#define AppExe "The Nest RSPS.exe"
#define SourceDir "..\build\dist\The Nest RSPS"

[Setup]
; Never change AppId: it is how Windows matches upgrades and the uninstaller to this app.
AppId={{2EB841DF-2599-4FED-977F-D958366534CA}
AppName={#AppName}
AppVersion={#AppVersion}
AppPublisher={#AppName}
DefaultDirName={localappdata}\Programs\{#AppName}
DisableProgramGroupPage=yes
DisableDirPage=yes
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
OutputDir=..\build
OutputBaseFilename=TheNest-Setup
Compression=lzma2/max
SolidCompression=yes
WizardStyle=modern
UninstallDisplayIcon={app}\{#AppExe}
UninstallDisplayName={#AppName}
CloseApplications=yes

[Tasks]
Name: "desktopicon"; Description: "Create a desktop shortcut"; GroupDescription: "Shortcuts:"

[InstallDelete]
; Clear the previous version's launcher, bundle and runtime so no stale files survive an upgrade.
Type: filesandordirs; Name: "{app}\app"
Type: filesandordirs; Name: "{app}\runtime"

[Files]
Source: "{#SourceDir}\*"; DestDir: "{app}"; Flags: recursesubdirs createallsubdirs ignoreversion

[Icons]
Name: "{autoprograms}\{#AppName}"; Filename: "{app}\{#AppExe}"
Name: "{autodesktop}\{#AppName}"; Filename: "{app}\{#AppExe}"; Tasks: desktopicon

[Run]
Filename: "{app}\{#AppExe}"; Description: "Start {#AppName} now"; Flags: nowait postinstall skipifsilent
