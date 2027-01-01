param([switch]$Install)
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    if (-not (Test-Path '.\local.properties')) {
        $sdk = $env:ANDROID_HOME
        if (-not $sdk) { $sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
        if (-not (Test-Path (Join-Path $sdk 'platforms\android-35\android.jar'))) {
            throw 'Install Android SDK Platform 35 and Build Tools 35 with Android Studio SDK Manager first.'
        }
        'sdk.dir=' + ($sdk -replace '\\','/') | Set-Content -Encoding ascii '.\local.properties'
    }
    if (-not $env:JAVA_HOME) {
        $jbr = Join-Path $env:ProgramFiles 'Android\Android Studio\jbr'
        if (Test-Path (Join-Path $jbr 'bin\java.exe')) { $env:JAVA_HOME = $jbr }
    }
    & .\gradlew.bat testDebugUnitTest assembleDebug
    if ($LASTEXITCODE -ne 0) { throw "Build or unit tests failed (exit $LASTEXITCODE). No APK installed." }
    $apk = Resolve-Path '.\app\build\outputs\apk\debug\app-debug.apk'
    Write-Host "Built APK: $apk" -ForegroundColor Green
    if ($Install) {
        adb devices
        if ($LASTEXITCODE -ne 0) { throw 'ADB unavailable. Add Android SDK Platform-Tools to PATH.' }
        adb install -r $apk.Path
        if ($LASTEXITCODE -ne 0) { throw 'ADB install failed. Check authorization, connection and signing certificate. No data has been intentionally removed.' }
        adb shell am start -n com.balochcoder.assistant.jarvis/com.balochcoder.assistant.MainActivity
        if ($LASTEXITCODE -ne 0) { throw 'App installed but launch could not be confirmed.' }
    }
} finally { Pop-Location }
