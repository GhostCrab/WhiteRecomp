@echo off
rem SPDX-License-Identifier: GPL-3.0-or-later
rem Builds WhiteRecompModSender.exe with the C# compiler that comes with Windows (.NET Framework 4.x): nothing to install.
rem   build.cmd [FOLDER] [VERSION]     into FOLDER, else into build\ beside this file. VERSION is the release's, as in 0.1.0-beta.3, else 0.1.0-dev
setlocal
set CSC=%WINDIR%\Microsoft.NET\Framework64\v4.0.30319\csc.exe
set OUT=%~1
if "%OUT%"=="" set OUT=%~dp0build
if not exist "%OUT%" mkdir "%OUT%"
set VERSION=%~2
if "%VERSION%"=="" set VERSION=0.1.0-dev
rem (Windows' own version field takes numbers alone)
for /f "delims=-" %%v in ("%VERSION%") do set NUMBERS=%%v.0
set INFO=%OUT%\Version.g.cs
>"%INFO%" echo [assembly: System.Reflection.AssemblyVersion("%NUMBERS%")]
>>"%INFO%" echo [assembly: System.Reflection.AssemblyInformationalVersion("%VERSION%")]
"%CSC%" /nologo /optimize /warnaserror /target:winexe /out:"%OUT%\WhiteRecompModSender.exe" /win32manifest:"%~dp0app.manifest" /reference:System.Core.dll /reference:System.Windows.Forms.dll /reference:System.Drawing.dll "%~dp0*.cs" "%INFO%"
set RESULT=%ERRORLEVEL%
del "%INFO%"
exit /b %RESULT%
