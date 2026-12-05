#requires -Version 7.0
[CmdletBinding()]
param([Parameter(Mandatory)][ValidateRange(1024,65535)][int]$Port)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'dev-env.ps1')
$stateFile = Join-Path $env:CAMPUS_LOCAL_ROOT "run/app-$Port.json"
$original = Get-Content -LiteralPath $stateFile -Raw
$state = $original | ConvertFrom-Json
# This fixture only relabels an already running TEST database process; it never starts a development instance.
if (-not $state.testDatabase) { throw '安全回归仅允许已有测试库进程。' }
$owned = Get-CimInstance Win32_Process -Filter "ProcessId=$($state.processId)"
$jar = Join-Path $env:CAMPUS_PROJECT_ROOT 'backend/target/campus-event-signup-0.0.1-SNAPSHOT.jar'
if (-not $owned -or $owned.ExecutablePath -ne (Join-Path $env:JAVA_HOME 'bin/java.exe') -or
    -not $owned.CommandLine.Contains($jar) -or -not $owned.CommandLine.Contains($state.signalFile)) {
    throw '安全回归无法确认测试进程归属。'
}
function Read-TestCount {
    $info = [Diagnostics.ProcessStartInfo]::new()
    $info.FileName = Join-Path $env:CAMPUS_MYSQL_HOME 'bin/mysql.exe'
    $info.WorkingDirectory = Join-Path $env:CAMPUS_LOCAL_ROOT 'secrets'
    $info.UseShellExecute = $false
    $info.CreateNoWindow = $true
    $info.RedirectStandardInput = $true
    $info.RedirectStandardOutput = $true
    $info.RedirectStandardError = $true
    foreach ($argument in @('--defaults-file=test.ini','--no-login-paths','--batch','--skip-column-names')) { $info.ArgumentList.Add($argument) }
    $process = [Diagnostics.Process]::Start($info)
    $process.StandardInput.WriteLine('SELECT COUNT(*) FROM users;')
    $process.StandardInput.Close()
    $result = $process.StandardOutput.ReadToEnd().Trim()
    $null = $process.StandardError.ReadToEnd()
    $process.WaitForExit()
    if ($process.ExitCode -ne 0 -or $result -notmatch '^\d+$') { throw '安全回归无法读取测试用户数。' }
    return [long]$result
}
function Assert-Rejected([string]$Action,[bool]$SelectTest,[string]$Expected) {
    $arguments = @('-NoLogo','-NoProfile','-NonInteractive','-File',(Join-Path $PSScriptRoot 'app.ps1'),'-Action',$Action,'-Port',"$Port")
    if ($SelectTest) { $arguments += '-TestDatabase' }
    $output = & pwsh @arguments 2>&1
    if ($LASTEXITCODE -eq 0 -or ($output -join "`n") -notlike "*$Expected*") {
        throw "安全回归未按预期拒绝 $Action。"
    }
    if (-not (Get-Process -Id $state.processId -ErrorAction SilentlyContinue) -or (Test-Path -LiteralPath $state.signalFile)) {
        throw '拒绝路径改变了已有测试进程。'
    }
    if ((Read-TestCount) -ne $before) { throw '拒绝路径新增了用户。' }
}
$before = Read-TestCount
try {
    # Start requesting the default development selection cannot silently reuse the actual test process.
    Assert-Rejected 'Start' $false 'campus_event_test'
    # Exercise the development-state safety branches using the same real test process and test data.
    $state.testDatabase = $false
    $state | ConvertTo-Json | Set-Content -LiteralPath $stateFile -Encoding utf8
    Assert-Rejected 'Start' $true 'campus_event_dev'
    Assert-Rejected 'Verify' $true 'Verify 只重启独立测试库'
} finally {
    [IO.File]::WriteAllText($stateFile, $original, [Text.UTF8Encoding]::new($false))
}
$restored = Get-Content -LiteralPath $stateFile -Raw | ConvertFrom-Json
if (-not $restored.testDatabase -or $restored.processId -ne $state.processId -or
    (Read-TestCount) -ne $before -or -not (Get-Process -Id $state.processId -ErrorAction SilentlyContinue)) {
    throw '安全回归恢复检查失败。'
}
[ordered]@{ checkedAt=(Get-Date).ToUniversalTime().ToString('o'); port=$Port; backingDatabase='campus_event_test';
    startWrongDatabaseRejected=$true; verifyDevelopmentStateRejected=$true; userCountUnchanged=$true;
    ownedProcessAlive=$true; originalStateRestored=$true } | ConvertTo-Json |
    Set-Content -LiteralPath (Join-Path $env:CAMPUS_LOCAL_ROOT "run/story-1-1-safety-$Port.json") -Encoding utf8
Write-Host 'Start/Verify数据库误用拒绝回归通过；只使用测试库，用户数未变，原进程与状态保留。'