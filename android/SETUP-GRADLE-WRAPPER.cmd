@echo off
setlocal
cd /d "%~dp0"
echo Booksty 3.3.5 - official Gradle 9.3.1 setup
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0SETUP-GRADLE-WRAPPER.ps1"
set "RC=%ERRORLEVEL%"
if not "%RC%"=="0" echo Setup failed; see message above.
if "%RC%"=="0" echo Gradle is ready. Open this folder in Android Studio.
pause
exit /b %RC%
