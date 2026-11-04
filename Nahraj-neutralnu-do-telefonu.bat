@echo off
rem Zostavi skusobnu verziu s neutralnym ID (com.vecolam.dngcamera, "DNG Camera N"),
rem nainstaluje ju do pripojeneho telefonu ako samostatnu aplikaciu a spusti ju.
rem Povodna aplikacia (com.samsung.android.ruler) ostava nedotknuta.
cd /d "%~dp0"
set ADB=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe

"%ADB%" devices -l
call "%~dp0gradlew.bat" installDebug -PneutralId
if errorlevel 1 (
  echo.
  echo Instalacia zlyhala. Je telefon pripojeny a ladenie povolene?
  pause
  exit /b 1
)
for /f "skip=1 tokens=1,2" %%a in ('"%ADB%" devices') do (
  if "%%b"=="device" "%ADB%" -s %%a shell am start -n com.vecolam.dngcamera/com.example.MainActivity
)
echo Hotovo.
timeout /t 3 >nul
