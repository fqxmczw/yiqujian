# Android 8.0+ | Native Kotlin + Jetpack Compose + Miuix
# Build: powershell -ExecutionPolicy Bypass -File build-android.ps1
# Output: dist/yiqujian-v*.apk & dist/express-pickup.apk
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
Push-Location $root
try {
    $gradleFile = Get-Content -LiteralPath (Join-Path $root 'app\build.gradle.kts') -Raw
    $versionName = if ($gradleFile -match 'versionName\s*=\s*"([^"]+)"') { $Matches[1] } else { '2.0.0' }

    & (Join-Path $root 'gradlew.bat') ':app:testDebugUnitTest' ':app:assembleRelease' '--no-daemon'
    if ($LASTEXITCODE) { throw 'Gradle build failed.' }

    $builtApk = Join-Path $root 'app\build\outputs\apk\release\app-release.apk'
    if (-not (Test-Path -LiteralPath $builtApk)) {
        throw "Release APK not found at: $builtApk"
    }

    $output = Join-Path $root 'dist'
    New-Item -ItemType Directory -Force -Path $output | Out-Null

    $versionedApk = Join-Path $output "yiqujian-v$versionName.apk"
    $compatApk = Join-Path $output 'express-pickup.apk'
    Copy-Item -LiteralPath $builtApk -Destination $versionedApk -Force
    Copy-Item -LiteralPath $builtApk -Destination $compatApk -Force

    $hash = (Get-FileHash -LiteralPath $versionedApk -Algorithm SHA256).Hash.ToLowerInvariant()
    "$hash  $(Split-Path -Leaf $versionedApk)" | Set-Content -Encoding ASCII -LiteralPath "$versionedApk.sha256"

    Write-Output "APK created: $versionedApk (sha256=$hash)"
} finally {
    Pop-Location
}
