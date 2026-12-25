@echo off
rem SPDX-License-Identifier: GPL-3.0-or-later
rem Builds WhiteRecompModSender.exe with the C# compiler that comes with Windows (.NET Framework 4.x): nothing to install.
rem   build.cmd [FOLDER]     into FOLDER, else into build\ beside this file
setlocal
set CSC=%WINDIR%\Microsoft.NET\Framework64\v4.0.30319\csc.exe
set OUT=%~1
if "%OUT%"=="" set OUT=%~dp0build
if not exist "%OUT%" mkdir "%OUT%"
"%CSC%" /nologo /optimize /warnaserror /target:winexe /out:"%OUT%\WhiteRecompModSender.exe" /win32manifest:"%~dp0app.manifest" /reference:System.Core.dll /reference:System.Windows.Forms.dll /reference:System.Drawing.dll "%~dp0*.cs"
