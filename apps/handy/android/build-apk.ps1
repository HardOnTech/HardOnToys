param(
    [string]$SdkPath = $env:ANDROID_HOME,
    [string]$JavaHome = $env:JAVA_HOME,
    [string]$GradlePath = "gradle"
)
$ErrorActionPreference = "Stop"
if (-not (Test-Path (Join-Path $SdkPath "platforms\android-35\android.jar"))) {
    throw "Set -SdkPath to an Android SDK with platforms;android-35 and build-tools;35.0.0."
}
if (-not (Test-Path (Join-Path $JavaHome "bin\java.exe"))) {
    throw "Set -JavaHome to a JDK 17 installation."
}
$env:JAVA_HOME = $JavaHome
$env:ANDROID_HOME = $SdkPath
$env:ANDROID_SDK_ROOT = $SdkPath
$env:PATH = "$JavaHome\bin;$env:PATH"
Push-Location $PSScriptRoot
try {
    & $GradlePath --no-daemon :app:assembleDebug :app:lintDebug
    if ($LASTEXITCODE -ne 0) { throw "Android build or lint failed." }
    New-Item -ItemType Directory -Force -Path "dist" | Out-Null
    Copy-Item "app\build\outputs\apk\debug\app-debug.apk" "dist\handy-phone-direct.apk"
    Write-Host "APK ready: $PSScriptRoot\dist\handy-phone-direct.apk"
} finally {
    Pop-Location
}
