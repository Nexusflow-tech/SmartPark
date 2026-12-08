# SmartPark: derle, testleri ve konsol demosunu çalıştır (yalnızca JDK gerekir).
# Kullanım:  powershell -ExecutionPolicy Bypass -File build.ps1
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$out = 'out'
if (Test-Path $out) { Remove-Item -Recurse -Force $out }
$sources = Get-ChildItem -Recurse -Filter *.java -Path src, test | ForEach-Object { $_.FullName }
javac --release 21 -encoding UTF-8 -Xlint:all -d $out $sources
if ($LASTEXITCODE -ne 0) { throw 'Derleme basarisiz' }
java '-Dstdout.encoding=UTF-8' -cp $out com.smartpark.AllTests
if ($LASTEXITCODE -ne 0) { throw 'Testler basarisiz' }
java '-Dstdout.encoding=UTF-8' -cp $out com.smartpark.presentation.console.ConsoleApp --demo
