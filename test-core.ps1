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
        app/src/main/java/jp/skydive/signaltower/SetupGuide.java `
        app/src/main/java/jp/skydive/signaltower/LampLocator.java `
        app/src/main/java/jp/skydive/signaltower/RegionEditor.java `
        app/src/main/java/jp/skydive/signaltower/NotificationCondition.java `
        app/src/main/java/jp/skydive/signaltower/RecipientDirectory.java `
        app/src/main/java/jp/skydive/signaltower/PeopleCounter.java `
        app/src/main/java/jp/skydive/signaltower/PeopleFrame.java `
        app/src/main/java/jp/skydive/signaltower/DisplayRotation.java `
        tests/DetectorAcceptance.java tests/MailMessageAcceptance.java tests/ImageAcceptance.java tests/DashboardAcceptance.java tests/SetupGuideAcceptance.java tests/LampLocatorAcceptance.java tests/NotificationConditionAcceptance.java tests/RecipientDirectoryAcceptance.java tests/PeopleCounterAcceptance.java tests/DisplayRotationAcceptance.java
    if ($LASTEXITCODE -ne 0) { throw 'Core test compilation failed.' }
    & (Join-Path $jdk 'java.exe') -cp $testOutput DetectorAcceptance
    if ($LASTEXITCODE -ne 0) { throw 'Core tests failed.' }
    & (Join-Path $jdk 'java.exe') -cp $testOutput jp.skydive.signaltower.MailMessageAcceptance
    if ($LASTEXITCODE -ne 0) { throw 'Mail message tests failed.' }
    & (Join-Path $jdk 'java.exe') -cp $testOutput ImageAcceptance
    if ($LASTEXITCODE -ne 0) { throw 'Image input tests failed.' }
    & (Join-Path $jdk 'java.exe') -cp $testOutput jp.skydive.signaltower.DashboardAcceptance
    if ($LASTEXITCODE -ne 0) { throw 'Dashboard tests failed.' }
    & (Join-Path $jdk 'java.exe') -cp $testOutput jp.skydive.signaltower.SetupGuideAcceptance
    if ($LASTEXITCODE -ne 0) { throw 'Setup guide tests failed.' }
    & (Join-Path $jdk 'java.exe') -cp $testOutput jp.skydive.signaltower.LampLocatorAcceptance
    if ($LASTEXITCODE -ne 0) { throw 'Lamp location and preview tests failed.' }
    & (Join-Path $jdk 'java.exe') -cp $testOutput jp.skydive.signaltower.NotificationConditionAcceptance
    if ($LASTEXITCODE -ne 0) { throw 'Notification condition tests failed.' }
    & (Join-Path $jdk 'java.exe') -cp $testOutput jp.skydive.signaltower.RecipientDirectoryAcceptance
    if ($LASTEXITCODE -ne 0) { throw 'Recipient directory tests failed.' }
    & (Join-Path $jdk 'java.exe') -cp $testOutput jp.skydive.signaltower.PeopleCounterAcceptance
    if ($LASTEXITCODE -ne 0) { throw 'People occupancy tests failed.' }
    & (Join-Path $jdk 'java.exe') -cp $testOutput jp.skydive.signaltower.DisplayRotationAcceptance
    if ($LASTEXITCODE -ne 0) { throw 'Display rotation tests failed.' }
} finally {
    Pop-Location
}
