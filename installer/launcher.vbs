' Starts the installed console with no console window flash.
Option Explicit
Dim shell, fso, folder
Set fso = CreateObject("Scripting.FileSystemObject")
Set shell = CreateObject("WScript.Shell")
folder = fso.GetParentFolderName(WScript.ScriptFullName)
shell.CurrentDirectory = folder
shell.Run """" & folder & "\launcher.bat""", 0, False
