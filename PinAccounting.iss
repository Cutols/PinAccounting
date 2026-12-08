#define MyAppName "PinAccounting"
#define MyAppVersion "1.0.1"
#define MyAppPublisher "PinAccounting"
#define MyAppExeName "PinAccounting.exe"

[Setup]
; Унікальний і постійний ID програми — НЕ змінюйте його в майбутніх версіях,
; щоб інсталятор розпізнавав стару версію та оновлював її поверх
AppId={{8F4E2B91-3C7A-4D1E-9B62-5A1D8E7C304F}
AppName={#MyAppName}
AppVersion={#MyAppVersion}
AppPublisher={#MyAppPublisher}
DefaultDirName={localappdata}\Programs\{#MyAppName}
DisableProgramGroupPage=yes
PrivilegesRequired=lowest

; Куди збережеться готовий інсталятор (target\installer\PinAccountingSetup.exe)
OutputDir=target\installer
OutputBaseFilename=PinAccountingSetup

; Іконка інсталятора (якщо файлу icon.ico ще немає — закоментуйте рядок нижче символом ;)
SetupIconFile=src\main\resources\icon.ico
UninstallDisplayIcon={app}\{#MyAppExeName}

Compression=lzma2/max
SolidCompression=yes
WizardStyle=modern

; Параметри для тихого оновлення поверх запущеної програми
CloseApplications=yes
CloseApplicationsFilter={#MyAppExeName}
RestartApplications=yes

[Languages]
Name: "ukrainian"; MessagesFile: "compiler:Languages\Ukrainian.isl"
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
; Галочка створення ярлика на робочому столі увімкнена за замовчуванням
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"

[Files]
; Пакуємо всю папку, яку створив jpackage (разом із PinAccounting.exe та runtime)
Source: "target\dist\PinAccounting\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{autoprograms}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"
Name: "{autodesktop}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"; Tasks: desktopicon

[Run]
Filename: "{app}\{#MyAppExeName}"; Description: "{cm:LaunchProgram,{#StringChange(MyAppName, '&', '&&')}}"; Flags: nowait postinstall skipifsilent