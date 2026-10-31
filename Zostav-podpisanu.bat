@echo off
rem Zostavi podpisanu release verziu. Hesla su v keystore.env (nie je v gite).
cd /d "%~dp0"
if not exist keystore.env (
  echo Chyba keystore.env s heslami ku klucu my-upload-key.jks.
  pause
  exit /b 1
)
for /f "usebackq tokens=1,* delims==" %%a in ("keystore.env") do set "%%a=%%b"
call gradlew.bat assembleRelease
if errorlevel 1 (
  pause
  exit /b 1
)
echo.
echo Hotovo: app\build\outputs\apk\release\app-release.apk
pause
