@echo off
rem Installs SuperStack on a Supernote from a Windows computer (Windows 10 or later).
rem Put this file in the same folder as the SuperStack .apk and double-click it.
setlocal
cd /d "%~dp0"
title SuperStack installer

rem The newest SuperStack apk in this folder.
set "APK="
for /f "delims=" %%f in ('dir /b /o:-d SuperStack*.apk 2^>nul') do if not defined APK set "APK=%%f"
if not defined APK echo No SuperStack .apk found. Put it in the same folder as this file and run it again.& goto end

rem adb is Google's tool that talks to the tablet. Use this computer's, or fetch it into this folder.
set "ADB=adb"
where adb >nul 2>nul && goto ready
set "ADB=platform-tools\adb.exe"
if exist "%ADB%" goto ready
echo Fetching Android platform-tools from Google (about 7 MB)...
curl -fL -o platform-tools.zip https://dl.google.com/android/repository/platform-tools-latest-windows.zip || goto nofetch
tar -xf platform-tools.zip || goto nofetch
del platform-tools.zip
if exist "%ADB%" goto ready

:nofetch
echo Couldn't fetch platform-tools. Check the internet connection, or download it yourself from
echo https://developer.android.com/tools/releases/platform-tools and unzip it into this folder.
goto end

:ready
echo.
echo On the Supernote: open Settings, then Security and Privacy, and switch Sideloading on.
echo Plug the tablet into this computer with its USB cable.
echo If the tablet asks whether to allow this computer, tap Allow.
echo.
echo Waiting for the tablet...
"%ADB%" wait-for-device
echo Installing %APK%...
"%ADB%" install -r "%APK%"
if errorlevel 1 goto failed
echo.
echo Done. SuperStack is in the tablet's apps.
goto end

:failed
echo.
echo The install didn't go through; the reason is in the lines above.
echo If it says INSTALL_FAILED_UPDATE_INCOMPATIBLE, the copy on the tablet was signed with a
echo different key. Uninstalling it first fixes that, but clears its reading list and settings.

:end
echo.
pause
