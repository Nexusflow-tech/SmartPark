# SmartPark: derle, testleri ve konsol demosunu calistir (JDK 21+ ve lib/ klasorundeki SQLite surucusu).
# Kullanim:  powershell -ExecutionPolicy Bypass -File build.ps1
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$out = 'out'
$cp = "$out;lib\sqlite-jdbc-3.54.1.0.jar"
$jvm = @('-Dstdout.encoding=UTF-8', '--enable-native-access=ALL-UNNAMED')
if (Test-Path $out) { Remove-Item -Recurse -Force $out }
$sources = Get-ChildItem -Recurse -Filter *.java -Path src, test | ForEach-Object { $_.FullName }
javac --release 21 -encoding UTF-8 -Xlint:all -cp lib\sqlite-jdbc-3.54.1.0.jar -d $out $sources
if ($LASTEXITCODE -ne 0) { throw 'Derleme basarisiz' }
java @jvm -cp $cp com.smartpark.AllTests
if ($LASTEXITCODE -ne 0) { throw 'Testler basarisiz' }
java @jvm -cp $cp com.smartpark.presentation.console.ConsoleApp --demo
