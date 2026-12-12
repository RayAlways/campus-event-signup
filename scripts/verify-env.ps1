#requires -Version 7.0
[CmdletBinding()]
param([switch]$Restart)

$ErrorActionPreference = 'Stop'
$project = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
. (Join-Path $PSScriptRoot 'dev-env.ps1')
$pathOnce = $env:Path
. (Join-Path $PSScriptRoot 'dev-env.ps1')
if ($pathOnce -ne $env:Path) { throw '重复加载环境改变了 PATH。' }

function Test-ProjectLocalPath {
    param([AllowEmptyString()][string]$CandidatePath)
    if ([string]::IsNullOrWhiteSpace($CandidatePath)) { return $false }
    $candidate = [IO.Path]::GetFullPath($CandidatePath)
    $localRoot = [IO.Path]::GetFullPath($env:CAMPUS_LOCAL_ROOT).TrimEnd([IO.Path]::DirectorySeparatorChar)
    return ($candidate.Equals($localRoot, [StringComparison]::OrdinalIgnoreCase) -or
        $candidate.StartsWith($localRoot + [IO.Path]::DirectorySeparatorChar, [StringComparison]::OrdinalIgnoreCase))
}

function Invoke-VerificationSql {
    param([string]$ConfigName, [string]$Sql)
    $info = [Diagnostics.ProcessStartInfo]::new()
    $info.FileName = Join-Path $env:CAMPUS_MYSQL_HOME 'bin/mysql.exe'
    $clientConfig = Join-Path $env:CAMPUS_LOCAL_ROOT ('secrets/' + $ConfigName + '.ini')
    $info.WorkingDirectory = [IO.Path]::GetDirectoryName($clientConfig)
    $info.Arguments = '--defaults-file="' + [IO.Path]::GetFileName($clientConfig) + '" --no-login-paths --protocol=TCP --connect-timeout=5 --batch --raw --skip-column-names --default-character-set=utf8mb4'
    $info.UseShellExecute = $false
    $info.CreateNoWindow = $true
    $info.RedirectStandardInput = $true
    $info.RedirectStandardOutput = $true
    $info.RedirectStandardError = $true
    $query = [Diagnostics.Process]::new()
    $query.StartInfo = $info
    $null = $query.Start()
    $query.StandardInput.WriteLine($Sql)
    $query.StandardInput.Close()
    $stdout = $query.StandardOutput.ReadToEnd()
    $stderr = $query.StandardError.ReadToEnd()
    $query.WaitForExit()
    $result = @{ code = $query.ExitCode; output = $stdout.Trim(); error = $stderr.Trim() }
    $query.Dispose()
    return $result
}

if (-not (Test-Path -LiteralPath (Join-Path $env:CAMPUS_LOCAL_ROOT 'run/mysql-check.json'))) {
    throw '请先运行 mysql.ps1 -Action Start。'
}
$baseline = Get-Content -LiteralPath (Join-Path $env:CAMPUS_LOCAL_ROOT 'run/mysql-check.json') -Raw | ConvertFrom-Json
$ownDev = Invoke-VerificationSql development 'SELECT DATABASE();'
$ownTest = Invoke-VerificationSql test 'SELECT DATABASE();'
$crossDev = Invoke-VerificationSql development 'USE campus_event_test;'
$crossTest = Invoke-VerificationSql test 'USE campus_event_dev;'
if ($ownDev.code -ne 0 -or $ownDev.output -ne 'campus_event_dev' -or $ownTest.code -ne 0 -or $ownTest.output -ne 'campus_event_test') {
    throw '本人数据库连接不正确。'
}
if ($crossDev.code -eq 0 -or $crossDev.error -notmatch 'ERROR 1044' -or $crossTest.code -eq 0 -or $crossTest.error -notmatch 'ERROR 1044') {
    throw '跨库请求没有按预期拒绝。'
}
$server = Invoke-VerificationSql admin "SELECT JSON_OBJECT('engineVersion',VERSION(),'datadir',@@datadir,'tmpdir',@@tmpdir,'port',@@port,'bindAddress',@@bind_address);"
if ($server.code -ne 0) { throw '服务器属性查询失败。' }
$serverInfo = $server.output | ConvertFrom-Json
foreach ($name in @('datadir', 'tmpdir')) {
    if (-not (Test-ProjectLocalPath $serverInfo.$name)) { throw "数据库 $name 不在当前项目的 .local 下。" }
}
if ($serverInfo.port -ne 3307 -or $serverInfo.bindAddress -ne '127.0.0.1') { throw '数据库监听范围不正确。' }
$allowed = @([Security.Principal.WindowsIdentity]::GetCurrent().User.Value, 'S-1-5-18')
foreach ($relative in @('', 'data/mysql', 'config', 'run', 'secrets')) {
    $directory = [IO.DirectoryInfo](Join-Path $env:CAMPUS_LOCAL_ROOT $relative)
    $acl = [IO.FileSystemAclExtensions]::GetAccessControl($directory, [Security.AccessControl.AccessControlSections]::Access)
    $rules = @($acl.GetAccessRules($true, $true, [Security.Principal.SecurityIdentifier]))
    if ($rules.Count -ne 2 -or @($rules | Where-Object { $_.IdentityReference.Value -notin $allowed }).Count -ne 0) {
        throw "本机目录权限不符合预期：$relative"
    }
}
foreach ($name in @('TEMP', 'TMP', 'UV_CACHE_DIR', 'PYTHONPYCACHEPREFIX', 'npm_config_cache', 'MAVEN_USER_HOME')) {
    if (-not (Test-ProjectLocalPath ([Environment]::GetEnvironmentVariable($name)))) { throw "$name 未指向当前项目的 .local 目录。" }
}
if ($Restart) {
    & (Join-Path $PSScriptRoot 'mysql.ps1') -Action Stop
    & (Join-Path $PSScriptRoot 'mysql.ps1') -Action Stop
    & (Join-Path $PSScriptRoot 'mysql.ps1') -Action Start
    & (Join-Path $PSScriptRoot 'mysql.ps1') -Action Start
}
$currentMarker = Invoke-VerificationSql admin 'SELECT marker FROM campus_env_check.persistence_probe WHERE id=1;'
if ($currentMarker.code -ne 0 -or $currentMarker.output -ne $baseline.persistenceMarker) { throw '原持久性标记变化。' }
$report = [ordered]@{
    checkedAt = (Get-Date).ToUniversalTime().ToString('o'); projectPath = $project
    restartChecked = $Restart.IsPresent; markerPreserved = if ($Restart) { $true } else { $null }
    persistenceMarker = $currentMarker.output; developmentLogin = $true; testLogin = $true
    crossDatabaseDenied = $true; loopbackOnly = $true; port = 3307; privateDirectoryRestricted = $true
    repeatedEnvironmentLoadStable = $true; repeatedStartStop = $Restart.IsPresent; cachesInProject = $true
    server = $serverInfo; fileVersion = (Get-Item (Join-Path $env:CAMPUS_MYSQL_HOME 'bin/mysqld.exe')).VersionInfo.FileVersion
}
$report | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath (Join-Path $env:CAMPUS_LOCAL_ROOT 'run/environment-verification.json') -Encoding utf8
$report | ConvertTo-Json -Depth 4
