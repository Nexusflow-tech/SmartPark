# SmartPark: derle, testleri ve konsol demosunu calistir (JDK 21+ ve lib/ klasorundeki SQLite surucusu).
# Kullanim:  powershell -ExecutionPolicy Bypass -File build.ps1
param([switch]$JdkBin)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
# Prefer a full JDK over the Oracle javapath launcher on Windows.
$jdk = $env:JAVA_HOME
if (-not $jdk) {
    $jdk = Get-ChildItem 'HKLM:\SOFTWARE\JavaSoft\JDK' -ErrorAction SilentlyContinue |
        Where-Object { $_.PSChildName -match '^\d+(\.\d+){0,3}$' -and [int]($_.PSChildName.Split('.')[0]) -ge 21 } |
        Sort-Object PSChildName -Descending | Select-Object -First 1 -ExpandProperty PSPath |
        ForEach-Object { (Get-ItemProperty -LiteralPath $_).JavaHome }
}
if ($jdk -and (Test-Path "$jdk\bin\javac.exe")) {
    if ($JdkBin) { Write-Output "$jdk\bin" }
    $env:Path = "$jdk\bin;$env:Path"
}
if ($JdkBin) { return }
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
