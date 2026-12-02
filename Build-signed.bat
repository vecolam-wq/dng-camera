@echo off
rem Builds the signed release variant. Passwords are in keystore.env (not in git).
cd /d "%~dp0"
if not exist keystore.env (
  echo Missing keystore.env with the passwords for my-upload-key.jks.
  pause
  exit /b 1
)
call "%~dp0gradlew.bat" assembleRelease
if errorlevel 1 (
  pause
  exit /b 1
)
echo.
echo Done: app\build\outputs\apk\release\app-release.apk
pause
