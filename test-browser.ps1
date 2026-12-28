$ErrorActionPreference = 'Stop'
if (-not $env:JAVA_HOME) { throw 'Set JAVA_HOME to an installed JDK 17.' }
if (-not (Get-Command node -ErrorAction SilentlyContinue)) { throw 'Install or select Node.js 22+ only with user approval.' }
$edge = Join-Path ${env:ProgramFiles(x86)} 'Microsoft\Edge\Application\msedge.exe'
if (-not (Test-Path -LiteralPath $edge)) { throw 'Microsoft Edge is required for the optional browser acceptance test.' }
Push-Location $PSScriptRoot
try {
    $output = 'build/browser-test/classes'
    New-Item -ItemType Directory -Path $output -Force | Out-Null
    & (Join-Path $env:JAVA_HOME 'bin\javac.exe') -encoding UTF-8 -d $output `
        app/src/main/java/jp/skydive/signaltower/Detector.java `
        app/src/main/java/jp/skydive/signaltower/DashboardPage.java `
        tests/DashboardFixture.java
    if ($LASTEXITCODE -ne 0) { throw 'Browser fixture compilation failed.' }
    & node tests/dashboard-browser-test.mjs
    if ($LASTEXITCODE -ne 0) { throw 'Browser acceptance test failed.' }
} finally {
    Pop-Location
}
