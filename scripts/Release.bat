@echo off
rem Publishes a new version on GitHub (details in Release.ps1). The -BuildOnly parameter only builds the signed APK.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0Release.ps1" %*
pause
