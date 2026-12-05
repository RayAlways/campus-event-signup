#requires -Version 7.0
[CmdletBinding()]
param([ValidateSet('Start', 'Stop', 'Check', 'Env')][string]$Action = 'Check')

$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'dev-env.ps1')
if (-not $env:CAMPUS_MYSQL_HOME) { throw '请先运行 scripts/install-tools.ps1 安装固定 MySQL。' }
$databasePort = 3307
$serverExe = Join-Path $env:CAMPUS_MYSQL_HOME 'bin/mysqld.exe'
$clientExe = Join-Path $env:CAMPUS_MYSQL_HOME 'bin/mysql.exe'
$dataPath = Join-Path $env:CAMPUS_LOCAL_ROOT 'data/mysql'
$configPath = Join-Path $env:CAMPUS_LOCAL_ROOT 'config/mysql.ini'
$pidPath = Join-Path $env:CAMPUS_LOCAL_ROOT 'run/mysql-launch.pid'
$secretDir = Join-Path $env:CAMPUS_LOCAL_ROOT 'secrets'
$secretPath = Join-Path $secretDir 'database.json'
$adminConfig = Join-Path $secretDir 'admin.ini'

function Get-OwnedDatabaseProcess {
    if (-not (Test-Path -LiteralPath $pidPath)) { return $null }
    $processId = [int](Get-Content -LiteralPath $pidPath -Raw)
    $candidate = Get-Process -Id $processId -ErrorAction SilentlyContinue
    if (-not $candidate) { return $null }
    if ($candidate.Path -ne $serverExe) { throw 'PID 已被其他程序使用，不操作该进程。' }
    $processInfo = Get-CimInstance Win32_Process -Filter "ProcessId=$processId"
    $argument = [regex]::Match($processInfo.CommandLine, '--defaults-file=(?:"([^"]+)"|(\S+))')
    if (-not $argument.Success) { throw '无法确认进程的项目配置文件，不操作该进程。' }
    $actualConfig = if ($argument.Groups[1].Success) { $argument.Groups[1].Value } else { $argument.Groups[2].Value }
    if ([IO.Path]::GetFullPath($actualConfig) -ne [IO.Path]::GetFullPath($configPath)) {
        throw '相同 MySQL 程序正在使用其他项目配置，不操作该进程。'
    }
    return $candidate
}

function Invoke-ProjectSql {
    param([string]$ClientConfig, [string]$Sql, [switch]$Sensitive)
    $startInfo = New-Object System.Diagnostics.ProcessStartInfo
    $startInfo.FileName = $clientExe
    $startInfo.WorkingDirectory = [IO.Path]::GetDirectoryName($ClientConfig)
    $startInfo.Arguments = '--defaults-file="' + [IO.Path]::GetFileName($ClientConfig) + '" --no-login-paths --connect-expired-password --protocol=TCP --connect-timeout=5 --batch --raw --skip-column-names --default-character-set=utf8mb4'
    $startInfo.UseShellExecute = $false
    $startInfo.CreateNoWindow = $true
    $startInfo.RedirectStandardInput = $true
    $startInfo.RedirectStandardOutput = $true
    $startInfo.RedirectStandardError = $true
    $sqlProcess = New-Object System.Diagnostics.Process
    $sqlProcess.StartInfo = $startInfo
    $null = $sqlProcess.Start()
    $sqlProcess.StandardInput.WriteLine($Sql)
    $sqlProcess.StandardInput.Close()
    $result = $sqlProcess.StandardOutput.ReadToEnd()
    $errorText = $sqlProcess.StandardError.ReadToEnd()
    $sqlProcess.WaitForExit()
    $exitCode = $sqlProcess.ExitCode
    $sqlProcess.Dispose()
    if ($exitCode -ne 0) {
        if ($Sensitive) {
            $serverError = [regex]::Match($errorText, 'ERROR [0-9]+').Value
            throw "数据库账户初始化失败（退出码 $exitCode，$serverError；未输出敏感 SQL）。"
        }
        throw "数据库命令失败：$errorText"
    }
    return $result.Trim()
}

function New-LocalPassword {
    $bytes = New-Object byte[] 30
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    return [Convert]::ToBase64String($bytes).Replace('+', '-').Replace('/', '_').TrimEnd('=')
}

function Set-PrivateDirectory {
    New-Item -ItemType Directory -Force -Path $secretDir | Out-Null
    $directory = [IO.DirectoryInfo]$secretDir
    $acl = [IO.FileSystemAclExtensions]::GetAccessControl($directory, [Security.AccessControl.AccessControlSections]::Access)
    $acl.SetAccessRuleProtection($true, $false)
    foreach ($existingRule in $acl.GetAccessRules($true, $false, [Security.Principal.SecurityIdentifier])) {
        $null = $acl.RemoveAccessRuleSpecific($existingRule)
    }
    $currentUser = [Security.Principal.WindowsIdentity]::GetCurrent().User
    foreach ($sid in @($currentUser, (New-Object Security.Principal.SecurityIdentifier('S-1-5-18')))) {
        $rule = New-Object Security.AccessControl.FileSystemAccessRule($sid, 'FullControl', 'ContainerInherit,ObjectInherit', 'None', 'Allow')
        $acl.AddAccessRule($rule)
    }
    [IO.FileSystemAclExtensions]::SetAccessControl($directory, $acl)
}

function Write-ClientConfig {
    param([string]$Path, [string]$UserName, [string]$Password, [string]$Database)
    $escapedPassword = $Password.Replace('\', '\\').Replace('"', '\"')
    $content = "[client]`nhost=127.0.0.1`nport=$databasePort`nuser=$UserName`npassword=`"$escapedPassword`"`n"
    if ($Database) { $content += "database=$Database`n" }
    Set-Content -LiteralPath $Path -Value $content -Encoding utf8
}

if ($Action -eq 'Start') {
    Set-PrivateDirectory
    $complete = Join-Path $secretDir 'bootstrap.complete'
    if (-not (Test-Path -LiteralPath $secretPath)) {
        if (Test-Path -LiteralPath $complete) { throw '已有数据库的凭据丢失，不生成覆盖密码。' }
        [ordered]@{ rootPassword = New-LocalPassword; developmentPassword = New-LocalPassword; testPassword = New-LocalPassword } |
            ConvertTo-Json | Set-Content -LiteralPath $secretPath -Encoding utf8
    }
    $secrets = Get-Content -LiteralPath $secretPath -Raw | ConvertFrom-Json
    Write-ClientConfig -Path $adminConfig -UserName root -Password $secrets.rootPassword
    Write-ClientConfig -Path (Join-Path $secretDir 'development.ini') -UserName campus_dev -Password $secrets.developmentPassword -Database campus_event_dev
    Write-ClientConfig -Path (Join-Path $secretDir 'test.ini') -UserName campus_test -Password $secrets.testPassword -Database campus_event_test
    $bootstrapConfig = $adminConfig
    $initialLog = Join-Path $secretDir 'initialize.log'
    $started = $null
    try {
    $owned = Get-OwnedDatabaseProcess
    if (-not $owned) {
        $listener = Get-NetTCPConnection -State Listen -LocalPort $databasePort -ErrorAction SilentlyContinue
        if ($listener) { throw "本地 $databasePort 端口已被占用，不修改现有服务。" }
        $toMysqlPath = { param($p) $p.Replace('\', '/') }
        $serverPid = Join-Path $env:CAMPUS_LOCAL_ROOT 'run/mysql.pid'
        $serverLog = Join-Path $env:CAMPUS_LOCAL_ROOT 'run/mysql-error.log'
        $mysqlFiles = Join-Path $env:CAMPUS_LOCAL_ROOT 'tmp/mysql-files'
        New-Item -ItemType Directory -Force -Path $mysqlFiles | Out-Null
        $serverConfiguration = @"
[mysqld]
basedir="$(& $toMysqlPath $env:CAMPUS_MYSQL_HOME)"
datadir="$(& $toMysqlPath $dataPath)"
tmpdir="$(& $toMysqlPath $env:TEMP)"
pid-file="$(& $toMysqlPath $serverPid)"
log-error="$(& $toMysqlPath $serverLog)"
secure-file-priv="$(& $toMysqlPath $mysqlFiles)"
bind-address=127.0.0.1
port=$databasePort
mysqlx=OFF
local-infile=OFF
character-set-server=utf8mb4
collation-server=utf8mb4_0900_ai_ci
default-time-zone='+00:00'
"@
        $ansiCodePage = [int](Get-ItemPropertyValue -LiteralPath 'HKLM:/SYSTEM/CurrentControlSet/Control/Nls/CodePage' -Name ACP)
        [Text.Encoding]::RegisterProvider([Text.CodePagesEncodingProvider]::Instance)
        $configurationEncoding = [Text.Encoding]::GetEncoding($ansiCodePage,
            [Text.EncoderFallback]::ExceptionFallback, [Text.DecoderFallback]::ExceptionFallback)
        try { [IO.File]::WriteAllText($configPath, $serverConfiguration, $configurationEncoding) }
        catch { throw 'MySQL Windows 配置目录含当前系统 ANSI 代码页无法表示的字符；请使用可表示的 K 盘目录，不更改系统代码页。' }
        if (-not (Test-Path -LiteralPath (Join-Path $dataPath 'auto.cnf'))) {
            if ((Test-Path -LiteralPath $dataPath) -and @(Get-ChildItem -LiteralPath $dataPath -Force).Count -gt 0) {
                throw '发现非空且未经确认的数据目录，不初始化或覆盖。'
            }
            New-Item -ItemType Directory -Force -Path $dataPath | Out-Null
            & $serverExe --no-defaults --initialize "--basedir=$env:CAMPUS_MYSQL_HOME" "--datadir=$dataPath" "--tmpdir=$env:TEMP" "--log-error=$initialLog"
            if ($LASTEXITCODE -ne 0) { throw 'MySQL 初始化失败，请检查本机私密初始化日志，不要粘贴日志中的临时口令。' }
            $initialPassword = [regex]::Matches((Get-Content -LiteralPath $initialLog -Raw), 'temporary password is generated for root@localhost: ([^\r\n]+)')
            if ($initialPassword.Count -eq 0) { throw '初始化未产生可用临时口令，不启动服务。' }
            $bootstrapConfig = Join-Path $secretDir 'initial-admin.ini'
            Write-ClientConfig -Path $bootstrapConfig -UserName root -Password $initialPassword[-1].Groups[1].Value
        }
        $started = Start-Process -FilePath $serverExe -ArgumentList @("--defaults-file=`"$configPath`"", '--no-monitor') -WorkingDirectory $env:CAMPUS_LOCAL_ROOT -WindowStyle Hidden -PassThru
        Set-Content -LiteralPath $pidPath -Value $started.Id -Encoding ascii
        $ready = $false
        for ($tryIndex = 0; $tryIndex -lt 120; $tryIndex++) {
            if ($started.HasExited) { throw "MySQL 启动退出，请检查 K 盘 $serverLog。" }
            $socket = New-Object Net.Sockets.TcpClient
            try { $socket.Connect('127.0.0.1', $databasePort); $ready = $true }
            catch { Start-Sleep -Milliseconds 500 }
            finally { $socket.Dispose() }
            if ($ready) { break }
        }
        if (-not $ready) { throw "MySQL 未在预期时间内监听，请检查 $serverLog。" }
    }
    if (-not (Test-Path -LiteralPath $complete)) {
        $bootstrapConfig = $adminConfig
        try { $null = Invoke-ProjectSql -ClientConfig $adminConfig -Sql 'SELECT 1;' -Sensitive }
        catch {
            if (-not (Test-Path -LiteralPath $initialLog)) { throw '无有效管理员凭据或安全初始化记录，不尝试空密码，不修改已有数据。' }
            $temporary = [regex]::Matches((Get-Content -LiteralPath $initialLog -Raw), 'temporary password is generated for root@localhost: ([^\r\n]+)')
            if ($temporary.Count -eq 0) { throw '没有可用的临时管理员口令，请保留数据并检查私密配置。' }
            $bootstrapConfig = Join-Path $secretDir 'initial-admin.ini'
            Write-ClientConfig -Path $bootstrapConfig -UserName root -Password $temporary[-1].Groups[1].Value
        }
        $markerValue = [Guid]::NewGuid().ToString()
        $sql = @"
ALTER USER 'root'@'localhost' IDENTIFIED BY '$($secrets.rootPassword)';
CREATE DATABASE IF NOT EXISTS campus_event_dev CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS campus_event_test CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS 'campus_dev'@'127.0.0.1' IDENTIFIED BY '$($secrets.developmentPassword)';
CREATE USER IF NOT EXISTS 'campus_test'@'127.0.0.1' IDENTIFIED BY '$($secrets.testPassword)';
GRANT ALL PRIVILEGES ON campus_event_dev.* TO 'campus_dev'@'127.0.0.1';
GRANT ALL PRIVILEGES ON campus_event_test.* TO 'campus_test'@'127.0.0.1';
CREATE DATABASE IF NOT EXISTS campus_env_check CHARACTER SET utf8mb4;
CREATE TABLE IF NOT EXISTS campus_env_check.persistence_probe (id INT PRIMARY KEY, marker VARCHAR(36) NOT NULL);
INSERT IGNORE INTO campus_env_check.persistence_probe (id, marker) VALUES (1, '$markerValue');
"@
        $null = Invoke-ProjectSql -ClientConfig $bootstrapConfig -Sql $sql -Sensitive
        Set-Content -LiteralPath $complete -Value 'accounts initialized; passwords are in this private directory' -Encoding ascii
        if (Test-Path -LiteralPath $initialLog) {
            $redacted = (Get-Content -LiteralPath $initialLog -Raw) -replace '(temporary password is generated for root@localhost: )[^\r\n]+', '$1[redacted after setup]'
            Set-Content -LiteralPath $initialLog -Value $redacted -Encoding utf8
        }
    }
    Write-Host "MySQL 已在 127.0.0.1:$databasePort 启动，数据和私密配置均在 K 盘。"
    } catch {
        $setupFailure = $_
        if ($started -and -not $started.HasExited) {
            try { $null = Invoke-ProjectSql -ClientConfig $adminConfig -Sql 'SHUTDOWN;' -Sensitive }
            catch {
                try {
                    $null = Invoke-ProjectSql -ClientConfig $bootstrapConfig -Sql "ALTER USER 'root'@'localhost' IDENTIFIED BY '$($secrets.rootPassword)'; SHUTDOWN;" -Sensitive
                } catch { Write-Warning '本次 MySQL 初始化失败且无法自动正常停机；仍是受密码保护的本机实例，请保留数据并检查私密配置。' }
            }
        }
        throw $setupFailure
    }
}
elseif ($Action -eq 'Stop') {
    $owned = Get-OwnedDatabaseProcess
    if ($owned) {
        $null = Invoke-ProjectSql -ClientConfig $adminConfig -Sql 'SHUTDOWN;' -Sensitive
        if (-not $owned.WaitForExit(30000)) { throw 'MySQL 尚未完成正常停止，请检查日志。' }
        Write-Host '项目 MySQL 已正常停止，数据保留。'
    } else { Write-Host '项目 MySQL 未运行。' }
}
elseif ($Action -eq 'Env') {
    if (-not (Test-Path -LiteralPath $secretPath)) { throw '请先初始化并启动项目数据库。' }
    $secrets = Get-Content -LiteralPath $secretPath -Raw | ConvertFrom-Json
    $env:SPRING_DATASOURCE_URL = "jdbc:mysql://127.0.0.1:$databasePort/campus_event_dev?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true"
    $env:SPRING_DATASOURCE_USERNAME = 'campus_dev'
    $env:SPRING_DATASOURCE_PASSWORD = $secrets.developmentPassword
    $env:CAMPUS_TEST_DB_URL = "jdbc:mysql://127.0.0.1:$databasePort/campus_event_test?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true"
    $env:CAMPUS_TEST_DB_USERNAME = 'campus_test'
    $env:CAMPUS_TEST_DB_PASSWORD = $secrets.testPassword
    Write-Host '当前终端已载入项目数据库环境变量，未输出密码。'
}

if ($Action -in @('Start', 'Check')) {
    if (-not (Get-OwnedDatabaseProcess)) { throw '项目 MySQL 未运行，请先执行 -Action Start。' }
    $development = Invoke-ProjectSql -ClientConfig (Join-Path $secretDir 'development.ini') -Sql 'SELECT DATABASE();'
    $test = Invoke-ProjectSql -ClientConfig (Join-Path $secretDir 'test.ini') -Sql 'SELECT DATABASE();'
    $marker = Invoke-ProjectSql -ClientConfig $adminConfig -Sql 'SELECT marker FROM campus_env_check.persistence_probe WHERE id=1;'
    $serverDetails = Invoke-ProjectSql -ClientConfig $adminConfig -Sql 'SELECT VERSION(), @@datadir, @@tmpdir, @@port;'
    [ordered]@{ checkedAt = (Get-Date).ToUniversalTime().ToString('o'); developmentDatabase = $development;
        testDatabase = $test; persistenceMarker = $marker; server = $serverDetails; localRoot = $env:CAMPUS_LOCAL_ROOT } |
        ConvertTo-Json | Set-Content -LiteralPath (Join-Path $env:CAMPUS_LOCAL_ROOT 'run/mysql-check.json') -Encoding utf8
    Write-Host "开发库 $development / 测试库 $test 连接正常；持久性标记 $marker。"
}
