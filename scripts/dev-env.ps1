#requires -Version 7.0
[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$env:CAMPUS_PROJECT_ROOT = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
if ([IO.Path]::GetPathRoot($env:CAMPUS_PROJECT_ROOT) -ne 'K:\') {
    throw '当前环境约定要求项目位于 K 盘，请在 K 盘检出后运行。'
}
$env:CAMPUS_LOCAL_ROOT = Join-Path $env:CAMPUS_PROJECT_ROOT '.local'
New-Item -ItemType Directory -Force -Path $env:CAMPUS_LOCAL_ROOT | Out-Null
$localDirectory = [IO.DirectoryInfo]$env:CAMPUS_LOCAL_ROOT
$localAcl = [IO.FileSystemAclExtensions]::GetAccessControl($localDirectory, [Security.AccessControl.AccessControlSections]::Access)
$localAcl.SetAccessRuleProtection($true, $false)
foreach ($existingRule in $localAcl.GetAccessRules($true, $false, [Security.Principal.SecurityIdentifier])) {
    $null = $localAcl.RemoveAccessRuleSpecific($existingRule)
}
foreach ($sid in @([Security.Principal.WindowsIdentity]::GetCurrent().User,
    [Security.Principal.SecurityIdentifier]::new('S-1-5-18'))) {
    $localAcl.AddAccessRule([Security.AccessControl.FileSystemAccessRule]::new(
        $sid, 'FullControl', 'ContainerInherit,ObjectInherit', 'None', 'Allow'))
}
[IO.FileSystemAclExtensions]::SetAccessControl($localDirectory, $localAcl)
foreach ($relative in @('tmp', 'downloads', 'tools', 'run', 'data', 'config', 'user',
    'cache/uv', 'cache/pycache', 'cache/npm', 'cache/maven-user', 'cache/maven-repository')) {
    New-Item -ItemType Directory -Force -Path (Join-Path $env:CAMPUS_LOCAL_ROOT $relative) | Out-Null
}
$env:TEMP = Join-Path $env:CAMPUS_LOCAL_ROOT 'tmp'
$env:TMP = $env:TEMP
$env:UV_CACHE_DIR = Join-Path $env:CAMPUS_LOCAL_ROOT 'cache/uv'
$env:UV_PYTHON_INSTALL_DIR = Join-Path $env:CAMPUS_LOCAL_ROOT 'tools/uv-python'
$env:PYTHONPYCACHEPREFIX = Join-Path $env:CAMPUS_LOCAL_ROOT 'cache/pycache'
$env:PYTHONIOENCODING = 'utf-8'
$env:PIP_CACHE_DIR = Join-Path $env:CAMPUS_LOCAL_ROOT 'cache/pip'
$env:PYTHONUSERBASE = Join-Path $env:CAMPUS_LOCAL_ROOT 'user/python'
$env:XDG_CACHE_HOME = Join-Path $env:CAMPUS_LOCAL_ROOT 'cache'
$env:npm_config_cache = Join-Path $env:CAMPUS_LOCAL_ROOT 'cache/npm'
$env:npm_config_prefix = Join-Path $env:CAMPUS_LOCAL_ROOT 'tools/npm-global'
$env:npm_config_userconfig = Join-Path $env:CAMPUS_LOCAL_ROOT 'config/npmrc'
if (-not (Test-Path -LiteralPath $env:npm_config_userconfig)) {
    Set-Content -LiteralPath $env:npm_config_userconfig -Value '; project-local npm configuration' -Encoding ascii
}
$env:MAVEN_USER_HOME = Join-Path $env:CAMPUS_LOCAL_ROOT 'cache/maven-user'
$env:MAVEN_OPTS = '-Dmaven.repo.local="' + (Join-Path $env:CAMPUS_LOCAL_ROOT 'cache/maven-repository') + '"'
$env:JAVA_TOOL_OPTIONS = '-Djava.io.tmpdir="' + $env:TEMP + '" -Duser.home="' +
    (Join-Path $env:CAMPUS_LOCAL_ROOT 'user') + '" -Djansi.tmpdir="' + $env:TEMP + '"'

function Get-CampusToolHome {
    param([Parameter(Mandatory)][string]$Name, [Parameter(Mandatory)][string]$Executable)
    $container = Join-Path $env:CAMPUS_LOCAL_ROOT ('tools/' + $Name)
    if (-not (Test-Path -LiteralPath $container)) { return $null }
    $homes = @(Get-ChildItem -LiteralPath $container -Directory | Where-Object {
        Test-Path -LiteralPath (Join-Path $_.FullName $Executable)
    })
    if ($homes.Count -ne 1) { throw "工具 $Name 安装目录不完整或有多个候选，请检查 $container。" }
    return $homes[0].FullName
}

$javaHome = Get-CampusToolHome -Name jdk -Executable 'bin/java.exe'
$mavenHome = Get-CampusToolHome -Name maven -Executable 'bin/mvn.cmd'
$mysqlHome = Get-CampusToolHome -Name mysql -Executable 'bin/mysqld.exe'
$toolBins = @()
if ($javaHome) { $env:JAVA_HOME = $javaHome; $toolBins += Join-Path $javaHome 'bin' }
if ($mavenHome) { $env:MAVEN_HOME = $mavenHome; $toolBins += Join-Path $mavenHome 'bin' }
if ($mysqlHome) { $env:CAMPUS_MYSQL_HOME = $mysqlHome; $toolBins += Join-Path $mysqlHome 'bin' }
if ($toolBins.Count -gt 0) {
    $seenPaths = [Collections.Generic.HashSet[string]]::new([StringComparer]::OrdinalIgnoreCase)
    $pathEntries = @($toolBins) + @($env:Path -split ';')
    $env:Path = (@($pathEntries | Where-Object { $_ -and $seenPaths.Add($_) }) -join ';')
}
