[CmdletBinding()]
param()
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$signing = Join-Path $root 'release-signing'
$keystore = Join-Path $signing 'anotheriptvplayer-release.p12'
$passwordFile = Join-Path $signing 'password.dpapi'
if (!(Test-Path $keystore) -or !(Test-Path $passwordFile)) {
    throw 'Signing files are missing. Run Initialize-ReleaseSigning.ps1 first.'
}
$secure = ConvertTo-SecureString ((Get-Content -LiteralPath $passwordFile -Raw).Trim())
$pointer = [IntPtr]::Zero
$previous = $env:ANOTHERIPTVPLAYER_SIGNING_PASSWORD
$androidRoot = Join-Path $root 'apps\android'
$output = Join-Path $root 'artifacts\android-universal'
try {
    $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    $env:ANOTHERIPTVPLAYER_SIGNING_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
    Push-Location $androidRoot
    & .\gradlew.bat :app:assembleRelease --no-daemon
    Pop-Location
    if ($LASTEXITCODE -ne 0) { throw 'Gradle assembleRelease failed.' }

    $apk = Join-Path $androidRoot 'app\build\outputs\apk\release\app-release.apk'
    if (!(Test-Path $apk)) { throw "Expected signed APK is missing at $apk." }
    New-Item -ItemType Directory -Path $output -Force | Out-Null
    $destination = Join-Path $output 'AnotherIPTVPlayer-MIT-Signed.apk'
    Copy-Item -LiteralPath $apk -Destination $destination -Force
    $hash = (Get-FileHash $destination -Algorithm SHA256).Hash
    "$hash  AnotherIPTVPlayer-MIT-Signed.apk" | Set-Content (Join-Path $output 'AnotherIPTVPlayer-MIT-Signed.apk.sha256') -Encoding ASCII
    $sizeMb = [Math]::Round((Get-Item $destination).Length / 1MB, 2)
    Write-Output "Sideload APK: $destination ($sizeMb MB)"
    Write-Output "SHA256: $hash"
} finally {
    $env:ANOTHERIPTVPLAYER_SIGNING_PASSWORD = $previous
    if ($pointer -ne [IntPtr]::Zero) { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer) }
    $secure.Dispose()
}
