@echo off
rem Runs all unit tests on the PC (no phone needed), among them:
rem   SettingsPersistenceTest - every setting must survive an app restart
rem   LimitsProfileTest, SettingsBackupTest, LoupeFocusCheckTest, FocusScaleTest, ...
rem The HTML report opens in the browser when a test fails.
cd /d "%~dp0"
call "%~dp0gradlew.bat" testDebugUnitTest -PneutralId
if errorlevel 1 (
  echo.
  echo Some tests failed, opening the report.
  start "" "app\build\reports\tests\testDebugUnitTest\index.html"
  pause
  exit /b 1
)
echo.
echo All tests passed.
pause
