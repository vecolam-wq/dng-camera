@echo off
rem Vydanie novej verzie na GitHub (podrobnosti vo Vydaj-verziu.ps1). Parameter -IbaZostavit iba zostavi APK.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0Vydaj-verziu.ps1" %*
pause
