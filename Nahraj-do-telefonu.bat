@echo off
rem Zostavi debug verziu, nainstaluje ju do pripojeneho telefonu (USB alebo Wi-Fi ladenie) a spusti ju.
cd /d "%~dp0"
set ADB=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe

"%ADB%" devices -l
call gradlew.bat installDebug
if errorlevel 1 (
  echo.
  echo Instalacia zlyhala. Je telefon pripojeny a ladenie povolene?
  echo Ak hlasi INSTALL_FAILED_UPDATE_INCOMPATIBLE, odinstaluj najprv verziu z AI Studia.
  pause
  exit /b 1
)
"%ADB%" shell am start -n com.samsung.android.ruler/com.example.MainActivity
echo Hotovo.
timeout /t 3 >nul
