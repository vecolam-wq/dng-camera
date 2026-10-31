@echo off
rem Zostavi debug verziu, nainstaluje ju do pripojeneho telefonu (USB alebo Wi-Fi ladenie) a spusti ju.
cd /d "%~dp0"
set ADB=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe

"%ADB%" devices -l
call "%~dp0gradlew.bat" installDebug
if errorlevel 1 (
  echo.
  echo Instalacia zlyhala. Je telefon pripojeny a ladenie povolene?
  echo Ak hlasi INSTALL_FAILED_UPDATE_INCOMPATIBLE, telefon ma verziu so starym podpisom.
  echo Urob v aplikacii Full backup, odinstaluj ju a spusti tento subor znova.
  pause
  exit /b 1
)
for /f "skip=1 tokens=1,2" %%a in ('"%ADB%" devices') do (
  if "%%b"=="device" "%ADB%" -s %%a shell am start -n com.samsung.android.ruler/com.example.MainActivity
)
echo Hotovo.
timeout /t 3 >nul
