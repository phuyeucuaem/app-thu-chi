@echo off
rem ThuChi Pro - dong goi APK tren Windows, KHONG can Android Studio.
rem Yeu cau: da cai Java JDK 17 tro len (https://adoptium.net/) va co Internet.
rem Lan dau chay se tu tai Android SDK (~1 GB) vao thu muc .android-sdk, cac lan sau chay nhanh hon.
setlocal EnableExtensions
cd /d "%~dp0"

where java >nul 2>nul
if errorlevel 1 (
  echo [LOI] Chua cai Java. Hay cai JDK 17 tai https://adoptium.net/ roi chay lai build.bat
  pause
  exit /b 1
)

if "%ANDROID_HOME%"=="" set "ANDROID_HOME=%~dp0.android-sdk"
set "ANDROID_SDK_ROOT=%ANDROID_HOME%"
set "SDKM=%ANDROID_HOME%\cmdline-tools\latest\bin\sdkmanager.bat"

if not exist "%SDKM%" (
  echo [1/4] Dang tai Android command-line tools ...
  powershell -NoProfile -ExecutionPolicy Bypass -Command "[Net.ServicePointManager]::SecurityProtocol=[Net.SecurityProtocolType]::Tls12; Invoke-WebRequest -UseBasicParsing 'https://dl.google.com/android/repository/commandlinetools-win-11076708_latest.zip' -OutFile '%TEMP%\cmdtools.zip'"
  if errorlevel 1 goto :fail
  if exist "%TEMP%\cmdtools" rmdir /s /q "%TEMP%\cmdtools"
  powershell -NoProfile -ExecutionPolicy Bypass -Command "Expand-Archive -Force -Path '%TEMP%\cmdtools.zip' -DestinationPath '%TEMP%\cmdtools'"
  if errorlevel 1 goto :fail
  if not exist "%ANDROID_HOME%\cmdline-tools" mkdir "%ANDROID_HOME%\cmdline-tools"
  move "%TEMP%\cmdtools\cmdline-tools" "%ANDROID_HOME%\cmdline-tools\latest" >nul
  if errorlevel 1 goto :fail
)

echo [2/4] Dong y dieu khoan Android SDK ...
(for /l %%i in (1,1,40) do @echo y)| "%SDKM%" --sdk_root="%ANDROID_HOME%" --licenses >nul

echo [3/4] Cai Android SDK Platform 35 va Build-Tools ...
call "%SDKM%" --sdk_root="%ANDROID_HOME%" "platforms;android-35" "build-tools;34.0.0"
if errorlevel 1 goto :fail

echo [4/4] Dang build APK (lan dau Gradle tai thu vien nen hoi lau) ...
call gradlew.bat assembleDebug
if errorlevel 1 goto :fail

copy /y "app\build\outputs\apk\debug\app-debug.apk" "ThuChiPro.apk" >nul
echo.
echo XONG! File APK: %~dp0ThuChiPro.apk
echo Chep file nay sang dien thoai de cai dat (cho phep "Cai ung dung tu nguon khong xac dinh").
pause
exit /b 0

:fail
echo.
echo [LOI] Build that bai. Xem thong bao phia tren.
pause
exit /b 1
