$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot

Write-Host "[1/2] 验证后端"
Push-Location (Join-Path $root "server")
try {
    & .\mvnw.cmd -B verify
    if ($LASTEXITCODE -ne 0) { throw "后端验证失败" }
} finally {
    Pop-Location
}

Write-Host "[2/2] 验证 Android"
Push-Location (Join-Path $root "android")
try {
    if (-not $env:ANDROID_HOME -and -not $env:ANDROID_SDK_ROOT) {
        Write-Warning "未检测到 Android SDK，跳过 Android 构建；GitHub Actions 会执行完整检查。"
    } else {
        & .\gradlew.bat :core:model:test :core:rule:test :core:safety:test testDebugUnitTest lintDebug assembleDebug
        if ($LASTEXITCODE -ne 0) { throw "Android 验证失败" }
    }
} finally {
    Pop-Location
}
