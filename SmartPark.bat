@echo off
rem SmartPark gorevli ekranini acar. Cift tiklayin.
rem Kayitlar bu klasordeki smartpark.db dosyasinda saklanir.
rem Ek secenekler verilebilir: SmartPark.bat --first-fit   veya   SmartPark.bat --memory
setlocal
cd /d "%~dp0"

for /f "delims=" %%J in ('powershell -NoProfile -ExecutionPolicy Bypass -File build.ps1 -JdkBin') do set "PATH=%%J;%PATH%"
where javaw >nul 2>nul
if errorlevel 1 (
    echo Java bulunamadi. JDK 21 veya ustu kurulu olmali ve PATH'te olmalidir.
    pause
    exit /b 1
)

if not exist "out\com\smartpark\presentation\swing\SmartParkSwingApp.class" (
    echo Ilk acilis: program derleniyor ve testler calistiriliyor, bu bir kez yapilir...
    powershell -NoProfile -ExecutionPolicy Bypass -File build.ps1
    if errorlevel 1 (
        echo Derleme veya testler basarisiz oldu. Yukaridaki mesaja bakin.
        pause
        exit /b 1
    )
)

start "" javaw --enable-native-access=ALL-UNNAMED -cp "out;lib\sqlite-jdbc-3.54.1.0.jar" com.smartpark.presentation.swing.SmartParkSwingApp %*
