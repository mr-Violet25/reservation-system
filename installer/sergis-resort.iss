; Sergi's Beach Resort - Windows installer (Inno Setup 6)
; Build: iscc.exe installer\sergis-resort.iss
; Requires target\sergis-resort.jar to exist (run mvnw package first).

#define MyAppName "Sergi's Beach Resort"
#define MyAppVersion "1.0.0"
#define MyAppPublisher "Sergi's Beach Resort and Hotel"
#define MyAppURL ""
#define MyAppExeName "launcher.vbs"

[Setup]
AppId={{8F3A2C1D-4B5E-4A6F-9C7D-1E2F3A4B5C6D}
AppName={#MyAppName}
AppVersion={#MyAppVersion}
AppPublisher={#MyAppPublisher}
DefaultDirName={localappdata}\Programs\Sergi Resort
DefaultGroupName={#MyAppName}
DisableProgramGroupPage=yes
OutputDir=output
OutputBaseFilename=SergiResortSetup-{#MyAppVersion}
Compression=lzma2
SolidCompression=yes
WizardStyle=modern
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
UninstallDisplayIcon={app}\resort.ico
LicenseFile=license.txt
SetupIconFile=..\assets\resort.ico

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"; Flags: checkedonce

[Files]
Source: "..\target\sergis-resort.jar"; DestDir: "{app}"; Flags: ignoreversion
Source: "..\assets\resort.ico"; DestDir: "{app}"; Flags: ignoreversion
Source: "launcher.bat"; DestDir: "{app}"; Flags: ignoreversion
Source: "launcher.vbs"; DestDir: "{app}"; Flags: ignoreversion
Source: "find-java.ps1"; DestDir: "{app}"; Flags: ignoreversion
Source: "..\db.properties.example"; DestDir: "{app}"; Flags: ignoreversion skipifsourcedoesntexist
Source: "..\README.md"; DestDir: "{app}"; Flags: ignoreversion skipifsourcedoesntexist
Source: "..\sql\*"; DestDir: "{app}\sql"; Flags: ignoreversion recursesubdirs createallsubdirs
Source: "find-java.ps1"; DestDir: "{tmp}"; Flags: dontcopy

[Dirs]
Name: "{app}\logs"

[Icons]
Name: "{autoprograms}\{#MyAppName}"; Filename: "{sys}\wscript.exe"; Parameters: """{app}\{#MyAppExeName}"""; WorkingDir: "{app}"; IconFilename: "{app}\resort.ico"
Name: "{autodesktop}\{#MyAppName}"; Filename: "{sys}\wscript.exe"; Parameters: """{app}\{#MyAppExeName}"""; WorkingDir: "{app}"; IconFilename: "{app}\resort.ico"; Tasks: desktopicon

[Run]
; Nothing extra; db.properties is written by [Code].

[UninstallDelete]
Type: files; Name: "{app}\db.properties"
Type: filesandordirs; Name: "{app}\logs"

[Code]
var
  DbPage: TInputQueryWizardPage;

procedure InitializeWizard();
begin
  DbPage := CreateInputQueryPage(wpSelectDir,
    'Database connection',
    'Enter the MySQL connection details for this installation.',
    'These values are stored in db.properties beside the application. ' +
    'The installer does not touch the database itself.');
  DbPage.Add('Host:', False);
  DbPage.Add('Port:', False);
  DbPage.Add('Database:', False);
  DbPage.Add('User:', False);
  DbPage.Add('Password:', True);
  DbPage.Values[0] := '127.0.0.1';
  DbPage.Values[1] := '3306';
  DbPage.Values[2] := 'sergis_resort';
  DbPage.Values[3] := 'sergis_app';
  DbPage.Values[4] := '';
end;

function NextButtonClick(CurPageID: Integer): Boolean;
var
  PortNum: Integer;
begin
  Result := True;
  if (CurPageID = DbPage.ID) and (not WizardSilent()) then
  begin
    PortNum := StrToIntDef(DbPage.Values[1], -1);
    if PortNum = -1 then
    begin
      MsgBox('The port must be a number between 1 and 65535.', mbError, MB_OK);
      Result := False;
      exit;
    end;
    if (PortNum < 1) or (PortNum > 65535) then
    begin
      MsgBox('The port must be between 1 and 65535.', mbError, MB_OK);
      Result := False;
      exit;
    end;
    if DbPage.Values[4] = '' then
    begin
      MsgBox('A password is required for the application account.', mbError, MB_OK);
      Result := False;
      exit;
    end;
  end;
end;

function InitializeSetup(): Boolean;
var
  ResultCode: Integer;
  TmpFile: String;
begin
  Result := True;
  ExtractTemporaryFile('find-java.ps1');
  TmpFile := ExpandConstant('{tmp}\find-java.ps1');
  if not Exec('powershell.exe',
              '-NoProfile -ExecutionPolicy Bypass -File "' + TmpFile + '"',
              '', SW_HIDE, ewWaitUntilTerminated, ResultCode) then
  begin
    MsgBox('Could not verify the Java installation. Please install Java 17 or newer and try again.',
           mbError, MB_OK);
    Result := False;
    exit;
  end;
  if ResultCode <> 0 then
  begin
    MsgBox('Java 17 or newer is required. Install Temurin 17 from https://adoptium.net, then run this installer again.',
           mbError, MB_OK);
    Result := False;
  end;
end;

procedure CurStepChanged(CurStep: TSetupStep);
var
  ConfigPath: String;
  Lines: TStringList;
begin
  if CurStep = ssPostInstall then
  begin
    ConfigPath := ExpandConstant('{app}\db.properties');
    Lines := TStringList.Create;
    try
      Lines.Add('# Written by the installer. Do not commit this file.');
      Lines.Add('db.url=jdbc:mysql://' + DbPage.Values[0] + ':' + DbPage.Values[1] + '/' +
                DbPage.Values[2] +
                '?useUnicode=true&characterEncoding=UTF-8&allowPublicKeyRetrieval=true&useSSL=false&serverTimezone=Asia/Manila');
      Lines.Add('db.username=' + DbPage.Values[3]);
      Lines.Add('db.password=' + DbPage.Values[4]);
      Lines.SaveToFile(ConfigPath);
    finally
      Lines.Free;
    end;
  end;
end;