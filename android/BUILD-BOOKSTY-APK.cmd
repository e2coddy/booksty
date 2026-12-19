@echo off
setlocal
cd /d "%~dp0"
echo ============================================================
echo Booksty 3.3.5 - SETUP GRADLE AND BUILD DEBUG APK
 echo ============================================================
echo This tests the Android build WITHOUT the Android Studio AI chat.
echo.
if not defined JAVA_HOME if exist "%ProgramFiles%\Android\Android Studio\jbr\bin\java.exe" set "JAVA_HOME=%ProgramFiles%\Android\Android Studio\jbr"
if not defined ANDROID_HOME if exist "%LOCALAPPDATA%\Android\Sdk" set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
if not exist "gradle\wrapper\gradle-wrapper.jar" goto setup
if not exist "gradlew.bat" goto setup
goto ready
:setup
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0SETUP-GRADLE-WRAPPER.ps1"
if errorlevel 1 goto failed
:ready
echo.
if exist "debug.keystore" (
  echo Using existing project debug.keystore.
) else (
  echo Using the standard Android SDK debug signing key in your user profile.
)
echo Keep the original signing key if updating an installed Booksty.
:build
echo.
echo Starting Gradle build. Log: BOOKSTY-BUILD-LOG.txt
echo This build may need internet and installed Android SDK packages.
call "%~dp0gradlew.bat" --no-daemon :app:assembleDebug > "%~dp0BOOKSTY-BUILD-LOG.txt" 2>&1
set "RC=%ERRORLEVEL%"
type "%~dp0BOOKSTY-BUILD-LOG.txt"
if not "%RC%"=="0" goto failed
echo.
echo SUCCESS: app\build\outputs\apk\debug\app-debug.apk
echo IMPORTANT: an update requires exactly the same signing certificate as the installed app.
echo Keep the installed Booksty; use the original signing key to preserve its data.
pause
exit /b 0
:failed
echo.
echo Build/setup failed. If the build started, inspect BOOKSTY-BUILD-LOG.txt.
echo Share the FIRST Gradle/Kotlin ERROR. The AI region error is unrelated.
pause
exit /b 1
