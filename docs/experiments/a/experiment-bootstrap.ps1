#requires -Version 7.0
$ErrorActionPreference = 'Stop'
$conditionRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$allowedRoots = @('K:\campus-event-experiments\a-20261206-f4849cb\control-y','K:\campus-event-experiments\a-20261206-f4849cb\planned-x')
if ($conditionRoot -notin $allowedRoots) { throw 'This runtime helper only serves the two prepared experiment directories.' }
# Stop only the original project's owned applications, never Windows services.
& 'K:/campus-event-signup/scripts/app.ps1' -Action Stop -Port 8080
& 'K:/campus-event-signup/scripts/app.ps1' -Action Stop -Port 8081
$listeners = @(Get-NetTCPConnection -State Listen -LocalPort 3307 -ErrorAction SilentlyContinue)
if ($listeners.Count) {
    $databaseProcess = Get-CimInstance Win32_Process -Filter "ProcessId=$($listeners[0].OwningProcess)"
    $configMatch = [regex]::Match($databaseProcess.CommandLine, '--defaults-file=(?:"([^"]+)"|(\S+))')
    if (-not $configMatch.Success) { throw 'Port 3307 belongs to an unidentified process; no process was stopped.' }
    $actualConfig = if ($configMatch.Groups[1].Success) { $configMatch.Groups[1].Value } else { $configMatch.Groups[2].Value }
    $actualConfig = [IO.Path]::GetFullPath($actualConfig)
    $originalConfig = [IO.Path]::GetFullPath('K:/campus-event-signup/.local/config/mysql.ini')
    $ownConfig = Join-Path $conditionRoot '.local/config/mysql.ini'
    if ($actualConfig -eq $originalConfig) { & 'K:/campus-event-signup/scripts/mysql.ps1' -Action Stop }
    elseif ($actualConfig -ne $ownConfig) { throw 'Another experiment database is active. Stop it normally from its own directory before switching.' }
}
. (Join-Path $conditionRoot 'scripts/dev-env.ps1')
& (Join-Path $conditionRoot 'scripts/mysql.ps1') -Action Start
$readyPath = Join-Path $conditionRoot '.local/run/runtime-ready.json'
$firstPrepared = if (Test-Path -LiteralPath $readyPath) { (Get-Content -LiteralPath $readyPath -Raw | ConvertFrom-Json).firstPreparedAt } else { (Get-Date).ToUniversalTime().ToString('o') }
[ordered]@{ firstPreparedAt=$firstPrepared; lastActivatedAt=(Get-Date).ToUniversalTime().ToString('o'); conditionRoot=$conditionRoot; independentDatabase=$true } | ConvertTo-Json | Set-Content -LiteralPath $readyPath -Encoding utf8
