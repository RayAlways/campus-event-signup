#requires -Version 7.0
[CmdletBinding()]
param([ValidateSet('all', 'jdk', 'maven', 'mysql')][string]$Tool = 'all')

$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'dev-env.ps1')
$manifest = Get-Content -LiteralPath (Join-Path $PSScriptRoot 'tools-lock.json') -Raw | ConvertFrom-Json
if (-not [Environment]::Is64BitOperatingSystem) { throw '此环境锁定 Windows x64。' }

foreach ($package in $manifest.tools) {
    if ($package.name -notin @('jdk', 'maven', 'mysql')) { throw '锁文件包含未知工具名称。' }
    if ($Tool -ne 'all' -and $package.name -ne $Tool) { continue }
    $destination = Join-Path $env:CAMPUS_LOCAL_ROOT ('tools/' + $package.name)
    $marker = Join-Path $destination '.installed.json'
    if (Test-Path -LiteralPath $marker) {
        $installed = Get-Content -LiteralPath $marker -Raw | ConvertFrom-Json
        if ($installed.checksum -ne $package.checksum -or $installed.version -ne $package.version) {
            throw "已有 $($package.name) 与锁文件不一致，不自动覆盖。"
        }
        $null = Get-CampusToolHome -Name $package.name -Executable $package.executable
        Write-Host "$($package.name) $($package.version) 已安装。"
        continue
    }
    if (Test-Path -LiteralPath $destination) {
        throw "发现未完成/非本脚本创建的工具目录 $destination；不覆盖，请先核查。"
    }
    $archive = Join-Path $env:CAMPUS_LOCAL_ROOT ('downloads/' + $package.name + '-' + ($package.version -replace '[^A-Za-z0-9._+-]', '_') + '.zip')
    if (-not (Test-Path -LiteralPath $archive)) {
        $partial = $archive + '.partial'
        Write-Host "下载 $($package.name) $($package.version) 到 K 盘。"
        & curl.exe --fail --location --retry 2 --silent --show-error --output $partial $package.url
        if ($LASTEXITCODE -ne 0) { throw "下载 $($package.name) 失败，退出码 $LASTEXITCODE。" }
        $actual = (Get-FileHash -LiteralPath $partial -Algorithm $package.algorithm).Hash.ToLowerInvariant()
        if ($actual -ne $package.checksum) { throw "$($package.name) 校验失败；保留 partial 文件供核查，不解压。" }
        Move-Item -LiteralPath $partial -Destination $archive
    }
    $hash = (Get-FileHash -LiteralPath $archive -Algorithm $package.algorithm).Hash.ToLowerInvariant()
    if ($hash -ne $package.checksum) { throw "$($package.name) 缓存校验失败，不执行。" }
    $staging = Join-Path $env:CAMPUS_LOCAL_ROOT ('tmp/install-' + $package.name + '-' + [Guid]::NewGuid().ToString('N'))
    Expand-Archive -LiteralPath $archive -DestinationPath $staging
    $homes = @(Get-ChildItem -LiteralPath $staging -Directory | Where-Object {
        Test-Path -LiteralPath (Join-Path $_.FullName $package.executable)
    })
    if ($homes.Count -ne 1) { throw "工具压缩包结构不正确，暂存文件保留在 $staging。" }
    [ordered]@{ name = $package.name; version = $package.version; checksum = $package.checksum;
        algorithm = $package.algorithm; archiveSha256 = (Get-FileHash -LiteralPath $archive -Algorithm SHA256).Hash.ToLowerInvariant()
    } | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $staging '.installed.json') -Encoding utf8
    $rootPrefix = [IO.Path]::GetFullPath($env:CAMPUS_LOCAL_ROOT).TrimEnd('\') + '\'
    foreach ($target in @($staging, $destination)) {
        if (-not [IO.Path]::GetFullPath($target).StartsWith($rootPrefix, [StringComparison]::OrdinalIgnoreCase)) {
            throw '工具发布路径不在项目 .local 范围，停止移动。'
        }
    }
    if (Test-Path -LiteralPath $destination) { throw '发布前目标已存在，不覆盖。' }
    Move-Item -LiteralPath $staging -Destination $destination
    Write-Host "$($package.name) $($package.version) 校验、解压完成。"
}
