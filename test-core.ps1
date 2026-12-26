$ErrorActionPreference = 'Stop'
if (-not $env:JAVA_HOME) { throw 'Set JAVA_HOME to an installed JDK.' }
$jdk = Join-Path $env:JAVA_HOME 'bin'
Push-Location $PSScriptRoot
try {
    $testOutput = 'build/core-tests'
    New-Item -ItemType Directory -Path $testOutput -Force | Out-Null
    & (Join-Path $jdk 'javac.exe') -encoding UTF-8 --release 8 -d $testOutput `
        app/src/main/java/jp/skydive/signaltower/Detector.java `
        app/src/main/java/jp/skydive/signaltower/MailMessage.java `
        app/src/main/java/jp/skydive/signaltower/FrameFeatures.java `
        app/src/main/java/jp/skydive/signaltower/DashboardPage.java `
        tests/DetectorAcceptance.java tests/MailMessageAcceptance.java tests/ImageAcceptance.java tests/DashboardAcceptance.java
    if ($LASTEXITCODE -ne 0) { throw 'Core test compilation failed.' }
    & (Join-Path $jdk 'java.exe') -cp $testOutput DetectorAcceptance
    if ($LASTEXITCODE -ne 0) { throw 'Core tests failed.' }
    & (Join-Path $jdk 'java.exe') -cp $testOutput jp.skydive.signaltower.MailMessageAcceptance
    if ($LASTEXITCODE -ne 0) { throw 'Mail message tests failed.' }
    & (Join-Path $jdk 'java.exe') -cp $testOutput ImageAcceptance
    if ($LASTEXITCODE -ne 0) { throw 'Image input tests failed.' }
    & (Join-Path $jdk 'java.exe') -cp $testOutput jp.skydive.signaltower.DashboardAcceptance
    if ($LASTEXITCODE -ne 0) { throw 'Dashboard tests failed.' }
} finally {
    Pop-Location
}
