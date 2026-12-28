param(
    [string]$Sdk = $env:ANDROID_HOME,
    [string]$JavaHome = $env:JAVA_HOME
)

$ErrorActionPreference = 'Stop'
if (-not $Sdk) { $Sdk = $env:ANDROID_SDK_ROOT }
if (-not $Sdk -or -not $JavaHome) {
    throw 'Set ANDROID_HOME (or ANDROID_SDK_ROOT) and JAVA_HOME to installed SDK/JDK paths.'
}

function Invoke-BuildTool($Executable, [string[]]$Arguments) {
    & $Executable @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Build tool failed ($LASTEXITCODE): $Executable" }
}

$platform = Join-Path $Sdk 'platforms\android-36\android.jar'
$tools = Join-Path $Sdk 'build-tools\36.0.0'
$jdk = Join-Path $JavaHome 'bin'
$required = @($platform, (Join-Path $tools 'aapt2.exe'), (Join-Path $tools 'd8.bat'),
    (Join-Path $tools 'zipalign.exe'), (Join-Path $tools 'apksigner.bat'),
    (Join-Path $jdk 'javac.exe'), (Join-Path $jdk 'jar.exe'), (Join-Path $jdk 'keytool.exe'))
foreach ($file in $required) {
    if (-not (Test-Path -LiteralPath $file -PathType Leaf)) {
        throw "Required installed build tool missing: $file. No downloads are performed."
    }
}

Push-Location $PSScriptRoot
try {
    & (Join-Path $PSScriptRoot 'prepare-people-deps.ps1')
    $manifest = 'app/src/main/AndroidManifest.xml'
    [xml]$manifestXml = Get-Content -LiteralPath $manifest -Encoding UTF8 -Raw
    $minApi = $manifestXml.manifest.'uses-sdk'.GetAttribute('minSdkVersion', 'http://schemas.android.com/apk/res/android')
    if (-not $minApi) { throw 'AndroidManifest.xml must declare minSdkVersion.' }

    $outputDir = 'build'
    $work = Join-Path $outputDir ('work-' + [Guid]::NewGuid().ToString('N'))
    $classes = Join-Path $work 'classes'
    $generated = Join-Path $work 'generated'
    $dex = Join-Path $work 'dex'
    New-Item -ItemType Directory -Path $classes,$generated,$dex -Force | Out-Null
    $dependencyDirectory = Join-Path $work 'dependencies'
    $assetDirectory = Join-Path $work 'assets'
    $nativeDirectory = Join-Path $dependencyDirectory 'native'
    New-Item -ItemType Directory -Path $assetDirectory,$nativeDirectory -Force | Out-Null
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $dependencyJars = @()
    foreach ($name in @('litert-1.4.2','litert-api-1.4.2')) {
        $archive = [IO.Compression.ZipFile]::OpenRead((Resolve-Path "build/people-deps/$name.aar").Path)
        try {
            $jar = Join-Path $dependencyDirectory "$name.jar"
            [IO.Compression.ZipFileExtensions]::ExtractToFile($archive.GetEntry('classes.jar'),(Join-Path (Get-Location).Path $jar),$true)
            $dependencyJars += $jar
            foreach ($entry in $archive.Entries | Where-Object { $_.FullName -match '^jni/(arm64-v8a|armeabi-v7a|x86|x86_64)/[^/]+\.so$' }) {
                $relative = $entry.FullName.Replace('jni/','lib/')
                $target = Join-Path $nativeDirectory $relative
                New-Item -ItemType Directory -Path (Split-Path $target) -Force | Out-Null
                [IO.Compression.ZipFileExtensions]::ExtractToFile($entry,(Join-Path (Get-Location).Path $target),$true)
            }
            $license = $archive.GetEntry('LICENSE')
            if ($license) { [IO.Compression.ZipFileExtensions]::ExtractToFile($license,(Join-Path (Get-Location).Path (Join-Path $assetDirectory "$name-LICENSE.txt")),$true) }
        } finally { $archive.Dispose() }
    }
    if (Test-Path 'app/src/main/assets') { Copy-Item 'app/src/main/assets/*' -Destination $assetDirectory -Recurse -Force }
    Copy-Item 'build/people-deps/efficientdet_lite0_detection_metadata_1.tflite' -Destination $assetDirectory
    $jarTemp = '-J-Djava.io.tmpdir=' + (Get-Item -LiteralPath $work).FullName

    $unsigned = Join-Path $work 'unsigned.apk'
    $linkArgs = @('link','-o',$unsigned,'-I',$platform,'--manifest',$manifest,'--java',$generated)
    if (Test-Path 'app/src/main/res') {
        $compiledRes = Join-Path $work 'resources.zip'
        Invoke-BuildTool (Join-Path $tools 'aapt2.exe') @('compile','--dir','app/src/main/res','-o',$compiledRes)
        $linkArgs += @('-R',$compiledRes,'--auto-add-overlay')
    }
    $linkArgs += @('-A',$assetDirectory)
    Invoke-BuildTool (Join-Path $tools 'aapt2.exe') $linkArgs

    $sourceRoots = @('app/src/main/java',$generated)
    $root = (Get-Location).Path
    $javaFiles = @(Get-ChildItem -LiteralPath $sourceRoots -Recurse -Filter '*.java' -File |
        ForEach-Object { $_.FullName.Substring($root.Length + 1) })
    if ($javaFiles.Count -eq 0) { throw 'No Java source files found.' }
    $classpath = (@($platform)+$dependencyJars) -join [IO.Path]::PathSeparator
    $javacArgs = @('-encoding','UTF-8','--release','8','-classpath',$classpath,'-d',$classes) + $javaFiles
    Invoke-BuildTool (Join-Path $jdk 'javac.exe') $javacArgs
    $classJar = Join-Path $work 'classes.jar'
    Invoke-BuildTool (Join-Path $jdk 'jar.exe') @($jarTemp,'cf',$classJar,'-C',$classes,'.')
    Invoke-BuildTool (Join-Path $tools 'd8.bat') (@('--release','--min-api',$minApi,'--lib',$platform,'--output',$dex,$classJar)+$dependencyJars)

    $dexFiles = @(Get-ChildItem -LiteralPath $dex -Filter 'classes*.dex' -File)
    if ($dexFiles.Count -eq 0) { throw 'D8 produced no DEX files.' }
    $jarArgs = @($jarTemp,'uf',$unsigned)
    foreach ($dexFile in $dexFiles) { $jarArgs += @('-C',$dex,$dexFile.Name) }
    $jarArgs += @('-C',$nativeDirectory,'lib')
    Invoke-BuildTool (Join-Path $jdk 'jar.exe') $jarArgs

    $aligned = Join-Path $work 'aligned.apk'
    Invoke-BuildTool (Join-Path $tools 'zipalign.exe') @('-f','4',$unsigned,$aligned)
    $debugKey = Join-Path $outputDir 'debug.keystore'
    if (-not (Test-Path -LiteralPath $debugKey)) {
        Invoke-BuildTool (Join-Path $jdk 'keytool.exe') @('-genkeypair','-keystore',$debugKey,
            '-storepass','android','-keypass','android','-alias','androiddebugkey','-dname','CN=Android Debug,O=Android,C=US',
            '-keyalg','RSA','-keysize','2048','-validity','10000','-storetype','JKS')
    }
    $signed = Join-Path $work 'SignalTowerMonitor-debug.apk'
    Invoke-BuildTool (Join-Path $tools 'apksigner.bat') @('sign','--ks',$debugKey,'--ks-key-alias','androiddebugkey',
        '--ks-pass','pass:android','--key-pass','pass:android','--out',$signed,$aligned)
    Invoke-BuildTool (Join-Path $tools 'apksigner.bat') @('verify','--verbose',$signed)
    Invoke-BuildTool (Join-Path $tools 'zipalign.exe') @('-c','4',$signed)
    $apk = Join-Path $outputDir 'SignalTowerMonitor-debug.apk'
    Copy-Item -LiteralPath $signed -Destination $apk -Force
    Get-FileHash -LiteralPath $apk -Algorithm SHA256 | Format-List
    Write-Host "APK: $((Get-Item -LiteralPath $apk).FullName)"
} finally {
    Pop-Location
}
