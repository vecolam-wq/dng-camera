@echo off
rem Zostavi DNG Camera (com.vecolam.dngcamera), nainstaluje ju do kazdeho pripojeneho telefonu
rem (USB alebo Wi-Fi ladenie) a spusti ju. Nastavenia v telefone ostanu.
rem Instaluje sa cez "adb -s <telefon> install -r", adb server sa nerestartuje (zdielaju ho ine projekty).
cd /d "%~dp0"
set ADB=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe
set APK=app\build\outputs\apk\debug\app-debug.apk

call "%~dp0gradlew.bat" assembleDebug -PneutralId
if errorlevel 1 (
  echo.
  echo Zostavenie zlyhalo.
  pause
  exit /b 1
)

set FOUND=0
for /f "skip=1 tokens=1,2" %%a in ('"%ADB%" devices') do (
  if "%%b"=="device" (
    set FOUND=1
    echo.
    echo Instalujem do %%a ...
    "%ADB%" -s %%a install -r "%APK%"
    if errorlevel 1 (
      echo Instalacia do %%a zlyhala. Ak hlasi INSTALL_FAILED_UPDATE_INCOMPATIBLE, telefon ma verziu s inym podpisom:
      echo urob v aplikacii Full backup, odinstaluj ju a spusti tento subor znova.
    ) else (
      "%ADB%" -s %%a shell am start -n com.vecolam.dngcamera/com.example.MainActivity >nul
    )
  )
)
if "%FOUND%"=="0" (
  echo.
  echo Ziadny telefon nie je pripojeny. Skontroluj kabel a povolenie ladenia USB.
  pause
  exit /b 1
)
echo.
echo Hotovo.
timeout /t 3 >nul
