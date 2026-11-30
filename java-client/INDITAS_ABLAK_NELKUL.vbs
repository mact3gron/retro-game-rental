Option Explicit
Dim sh, fs, dir, jar, cmd
Set sh = CreateObject("WScript.Shell")
Set fs = CreateObject("Scripting.FileSystemObject")
dir = fs.GetParentFolderName(WScript.ScriptFullName)
jar = dir & "\RetroArcade-v2.4.0.jar"
If Not fs.FileExists(jar) Then
  MsgBox "RetroArcade-v2.4.0.jar nem talalhato!", 16, "Retro Control"
  WScript.Quit 1
End If
sh.CurrentDirectory = dir
cmd = "javaw.exe -jar """ & jar & """"
On Error Resume Next
sh.Run cmd, 1, False
If Err.Number <> 0 Then MsgBox "Java 17+ szukseges: " & Err.Description, 16, "Retro Control"
On Error GoTo 0
