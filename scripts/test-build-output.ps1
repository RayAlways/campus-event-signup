#requires -Version 7.0
[CmdletBinding()]
param([switch]$BackendOnly)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'dev-env.ps1')
$target = Join-Path $env:CAMPUS_PROJECT_ROOT 'backend/target'
$marker = 'obsolete-' + [Guid]::NewGuid().ToString('N')
$staleAsset = Join-Path $target "classes/static/$marker.js"
$staleClass = Join-Path $target "classes/$marker.class"
$staleTestClass = Join-Path $target "test-classes/$marker.class"
New-Item -ItemType Directory -Force -Path (Split-Path $staleAsset) | Out-Null
[IO.File]::WriteAllText($staleAsset, 'obsolete asset')
[IO.File]::WriteAllText($staleClass, 'obsolete class')
New-Item -ItemType Directory -Force -Path (Split-Path $staleTestClass) | Out-Null
[IO.File]::WriteAllText($staleTestClass, 'obsolete test class')
try {
    if ($BackendOnly) {
        # Targeted regression: exercise the clean/package command without rerunning frontend setup.
        Push-Location (Join-Path $env:CAMPUS_PROJECT_ROOT 'backend')
        try {
            & ./mvnw.cmd -B -ntp -DskipTests clean package
            if ($LASTEXITCODE -ne 0) { throw '后端清理打包回归失败。' }
        } finally { Pop-Location }
    } else {
        & (Join-Path $PSScriptRoot 'app.ps1') -Action Build
    }
    $jar = Join-Path $target 'campus-event-signup-0.0.1-SNAPSHOT.jar'
    $archive = [IO.Compression.ZipFile]::OpenRead($jar)
    try {
        if (@($archive.Entries | Where-Object { $_.FullName.Contains($marker) }).Count -ne 0) {
            throw '已删除前端资源或旧类仍进入交付JAR。'
        }
    } finally { $archive.Dispose() }
    if ((Test-Path -LiteralPath $staleAsset) -or (Test-Path -LiteralPath $staleClass) -or (Test-Path -LiteralPath $staleTestClass)) { throw '旧生成产物未清理。' }
    Write-Host '构建清理回归通过：旧前端资源与旧类均未进入JAR。'
} finally {
    # Remove only this test's known generated files if an earlier build failed.
    foreach ($file in @($staleAsset,$staleClass,$staleTestClass)) {
        if (Test-Path -LiteralPath $file) { Remove-Item -LiteralPath $file }
    }
}