# This script is explicit opt-in: it downloads only the pinned people-detection files.
param([switch]$Download)
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    $directory = 'build/people-deps'
    $files = @(
        @{ Name='litert-1.4.2.aar'; Url='https://dl.google.com/dl/android/maven2/com/google/ai/edge/litert/litert/1.4.2/litert-1.4.2.aar'; Hash='9B02CDF9DB0A698B341B59E75C54AB8221D6304577CC43830D01024CAF1FCA74' },
        @{ Name='litert-api-1.4.2.aar'; Url='https://dl.google.com/dl/android/maven2/com/google/ai/edge/litert/litert-api/1.4.2/litert-api-1.4.2.aar'; Hash='66C2BA8086BD5CBF89BEC2BD81C3DE6C1A852312829CD55BC30C9DD26FFA357C' },
        @{ Name='efficientdet_lite0_detection_metadata_1.tflite'; Url='https://storage.googleapis.com/download.tensorflow.org/models/tflite/task_library/object_detection/rpi/lite-model_efficientdet_lite0_detection_metadata_1.tflite'; Hash='2E04C53BFEAC0AC2A30C057C7E2A777594CE39BAAAC35A92F74FB1E8C4FC4E0B' }
    )
    New-Item -ItemType Directory -Path $directory -Force | Out-Null
    foreach ($file in $files) {
        $path = Join-Path $directory $file.Name
        $valid = (Test-Path -LiteralPath $path -PathType Leaf) -and ((Get-FileHash -LiteralPath $path).Hash -eq $file.Hash)
        if (-not $valid) {
            if (-not $Download) { throw "Missing or incorrect dependency: $($file.Name). Run prepare-people-deps.ps1 -Download after approval." }
            $temporary = "$path.download"
            Invoke-WebRequest -Uri $file.Url -OutFile $temporary
            if ((Get-FileHash -LiteralPath $temporary).Hash -ne $file.Hash) { throw "Checksum mismatch: $($file.Name)" }
            Move-Item -LiteralPath $temporary -Destination $path -Force
        }
        Write-Host "Verified: $($file.Name)"
    }
} finally {
    Pop-Location
}
