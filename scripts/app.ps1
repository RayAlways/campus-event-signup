#requires -Version 7.0
[CmdletBinding()]
param(
    [Parameter(Mandatory)][ValidateSet('Build','Test','Start','Stop','Restart','Verify')][string]$Action,
    [ValidateRange(1024,65535)][int]$Port = 8080,
    [switch]$TestDatabase
)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'dev-env.ps1')
$projectRoot = $env:CAMPUS_PROJECT_ROOT
$runRoot = Join-Path $env:CAMPUS_LOCAL_ROOT 'run'
$stateFile = Join-Path $runRoot "app-$Port.json"
$jarPath = Join-Path $projectRoot 'backend/target/campus-event-signup-0.0.1-SNAPSHOT.jar'

function Invoke-Frontend([string[]]$Arguments) {
    Push-Location (Join-Path $projectRoot 'frontend')
    try {
        & npm.cmd @Arguments
        if ($LASTEXITCODE -ne 0) { throw '前端命令执行失败。' }
    } finally { Pop-Location }
}
function Invoke-Backend([string[]]$Arguments) {
    Push-Location (Join-Path $projectRoot 'backend')
    try {
        & ./mvnw.cmd -B -ntp @Arguments
        if ($LASTEXITCODE -ne 0) { throw '后端命令执行失败。' }
    } finally { Pop-Location }
}
function Get-OwnedApp {
    if (-not (Test-Path -LiteralPath $stateFile)) { return $null }
    $saved = Get-Content -LiteralPath $stateFile -Raw | ConvertFrom-Json
    $process = Get-Process -Id $saved.processId -ErrorAction SilentlyContinue
    if (-not $process) { return $null }
    $actual = Get-CimInstance Win32_Process -Filter "ProcessId=$($saved.processId)"
    if ($actual.ExecutablePath -ne (Join-Path $env:JAVA_HOME 'bin/java.exe') -or
        -not $actual.CommandLine.Contains($jarPath) -or
        -not $actual.CommandLine.Contains($saved.signalFile)) {
        throw '无法确认这是本项目启动的应用进程，不操作它。'
    }
    return [pscustomobject]@{ Process = $process; State = $saved }
}
function Start-App {
    $owned = Get-OwnedApp
    if ($owned) {
        $actualDatabase = if ($owned.State.testDatabase) { 'campus_event_test（测试库）' } else { 'campus_event_dev（开发库）' }
        if ([bool]$TestDatabase -ne [bool]$owned.State.testDatabase) {
            throw "数据库选择不匹配：当前应用使用 $actualDatabase；拒绝复用该进程。"
        }
        Write-Host "应用已运行（数据库：$actualDatabase）：http://127.0.0.1:$Port/register"
        return
    }
    if (-not (Test-Path -LiteralPath $jarPath)) { throw '请先执行 -Action Build。' }
    if (Get-NetTCPConnection -State Listen -LocalPort $Port -ErrorAction SilentlyContinue) { throw "端口 $Port 已占用。" }
    & (Join-Path $PSScriptRoot 'mysql.ps1') -Action Env
    if ($TestDatabase) {
        $env:SPRING_DATASOURCE_URL = $env:CAMPUS_TEST_DB_URL
        $env:SPRING_DATASOURCE_USERNAME = $env:CAMPUS_TEST_DB_USERNAME
        $env:SPRING_DATASOURCE_PASSWORD = $env:CAMPUS_TEST_DB_PASSWORD
    }
    $env:CAMPUS_PORT = [string]$Port
    $signal = Join-Path $runRoot ("app-$Port-stop-" + [Guid]::NewGuid().ToString('N') + '.signal')
    $stdout = Join-Path $runRoot "app-$Port.stdout.log"
    $stderr = Join-Path $runRoot "app-$Port.stderr.log"
    $process = Start-Process -FilePath (Join-Path $env:JAVA_HOME 'bin/java.exe') -WindowStyle Hidden -PassThru `
        -WorkingDirectory $projectRoot -ArgumentList @('-jar', ('"' + $jarPath + '"'), ('--campus.shutdown-file="' + $signal + '"')) `
        -RedirectStandardOutput $stdout -RedirectStandardError $stderr
    [ordered]@{ processId=$process.Id; signalFile=$signal; testDatabase=[bool]$TestDatabase; port=$Port } |
        ConvertTo-Json | Set-Content -LiteralPath $stateFile -Encoding utf8
    for ($attempt=0; $attempt -lt 120; $attempt++) {
        if ($process.HasExited) { throw '应用启动失败，请检查 K 盘 .local/run 中的应用日志。' }
        try {
            $response = Invoke-WebRequest -Uri "http://127.0.0.1:$Port/register" -TimeoutSec 2 -SkipHttpErrorCheck
            if ($response.StatusCode -eq 200) {
                $actualDatabase = if ($TestDatabase) { 'campus_event_test（测试库）' } else { 'campus_event_dev（开发库）' }
                Write-Host "应用已启动（数据库：$actualDatabase）：http://127.0.0.1:$Port/register"
                return
            }
        } catch { }
        Start-Sleep -Milliseconds 250
    }
    throw '应用未及时就绪，请检查本机应用日志。'
}
function Stop-App {
    $owned = Get-OwnedApp
    if (-not $owned) { Write-Host '应用未运行。'; return }
    [IO.File]::WriteAllText($owned.State.signalFile, 'normal shutdown')
    if (-not $owned.Process.WaitForExit(30000)) { throw '应用未完成正常停止；保留进程和数据，请检查应用日志。' }
    Write-Host '应用已正常停止，数据库数据保留。'
}
function Assert-Result([bool]$Condition,[string]$Message) { if (-not $Condition) { throw $Message } }
function New-SessionToken {
    $session = [Microsoft.PowerShell.Commands.WebRequestSession]::new()
    $response = Invoke-WebRequest -Uri "http://127.0.0.1:$Port/api/auth/csrf" -WebSession $session
    $data = ($response.Content | ConvertFrom-Json).data
    return @{ Session=$session; Token=$data.token }
}
function Read-TestHash([string]$Username) {
    # Username is generated internally from a GUID; never print query results or hashes.
    if ($Username -notmatch '^restart_[a-f0-9]{16}$') { throw '非法验证用户名。' }
    $info = [Diagnostics.ProcessStartInfo]::new()
    $info.FileName = Join-Path $env:CAMPUS_MYSQL_HOME 'bin/mysql.exe'
    $info.WorkingDirectory = Join-Path $env:CAMPUS_LOCAL_ROOT 'secrets'
    $info.UseShellExecute = $false
    $info.CreateNoWindow = $true
    $info.RedirectStandardInput = $true
    $info.RedirectStandardOutput = $true
    $info.RedirectStandardError = $true
    foreach ($argument in @('--defaults-file=test.ini','--no-login-paths','--batch','--skip-column-names')) {
        $info.ArgumentList.Add($argument)
    }
    $process = [Diagnostics.Process]::Start($info)
    $process.StandardInput.WriteLine("SELECT password_hash FROM users WHERE username='$Username';")
    $process.StandardInput.Close()
    $hash = $process.StandardOutput.ReadToEnd().Trim()
    $null = $process.StandardError.ReadToEnd()
    $process.WaitForExit()
    if ($process.ExitCode -ne 0 -or -not $hash) { throw '无法验证持久化密码编码。' }
    return $hash
}
function Assert-DeliveryArchive {
    $archive = [IO.Compression.ZipFile]::OpenRead($jarPath)
    try {
        $fixtures = @($archive.Entries | Where-Object { $_.FullName -match 'ParticipationReviewIntegrationTests|ReviewFixture|ReviewProbe|ParticipationManagementIntegrationTests|ManagementFixture|ManagementProbe|EnrollmentIntegrationTests|EnrollmentFixture|EnrollmentProbe|PublicActivityIntegrationTests|PublishIntegrationTests|PublicationFixture|DraftIntegrationTests|RollbackFixture|SessionIntegrationTests|SessionTimeoutIntegrationTests|RegistrationIntegrationTests|ProtectedWrite|AuthenticationProbe|FailureFixture|TimeoutProbe|TimeoutFixture' })
        Assert-Result ($fixtures.Count -eq 0) '测试专用处理器或夹具进入了交付JAR。'
        Assert-Result (@($archive.Entries | Where-Object { $_.FullName -eq 'BOOT-INF/classes/static/index.html' }).Count -eq 1) '交付JAR缺少前端入口。'
    } finally { $archive.Dispose() }
    [ordered]@{ checkedAt=(Get-Date).ToUniversalTime().ToString('o'); testFixturesAbsent=$true; frontendIncluded=$true } |
        ConvertTo-Json | Set-Content -LiteralPath (Join-Path $runRoot 'story-1-2-jar.json') -Encoding utf8
}
function Verify-App {
    $owned = Get-OwnedApp
    if ($owned -and -not $owned.State.testDatabase) { throw 'Verify 只重启独立测试库上的本项目应用；请使用空闲端口。' }
    Start-App
    & (Join-Path $PSScriptRoot 'test-app-safety.ps1') -Port $Port
    $username = 'restart_' + [Guid]::NewGuid().ToString('N').Substring(0,16)
    $password = 'restart-test-password_1_1'
    $payload = @{ username=$username; nickname='重启验证同学'; password=$password } | ConvertTo-Json -Compress
    $session = New-SessionToken
    $first = Invoke-WebRequest -Uri "http://127.0.0.1:$Port/api/auth/register" -Method Post -WebSession $session.Session `
        -Headers @{ 'X-CSRF-TOKEN'=$session.Token } -ContentType 'application/json; charset=utf-8' -Body $payload -SkipHttpErrorCheck
    Assert-Result ($first.StatusCode -eq 201) '重启验证首次注册失败。'
    $savedUser = ($first.Content | ConvertFrom-Json).data
    $originalHash = Read-TestHash $username
    $login = Invoke-WebRequest -Uri "http://127.0.0.1:$Port/api/auth/login" -Method Post -WebSession $session.Session         -Headers @{ 'X-CSRF-TOKEN'=$session.Token } -ContentType 'application/x-www-form-urlencoded' -Body @{ username=$username; password=$password } -SkipHttpErrorCheck
    Assert-Result ($login.StatusCode -eq 200) '重启验证登录失败。'
    Assert-Result ((($login.Content | ConvertFrom-Json).data.userId) -eq $savedUser.userId) '登录未识别原账号。'
    $beforeRestartMe = Invoke-WebRequest -Uri "http://127.0.0.1:$Port/api/auth/me" -WebSession $session.Session -SkipHttpErrorCheck
    Assert-Result ($beforeRestartMe.StatusCode -eq 200) '重启前身份读取失败。'
    $currentCsrf = Invoke-WebRequest -Uri "http://127.0.0.1:$Port/api/auth/csrf" -WebSession $session.Session
    $oldToken = ($currentCsrf.Content | ConvertFrom-Json).data.token
    $oldSession = $session.Session
    Stop-App
    Start-App
    Assert-Result ((Read-TestHash $username) -eq $originalHash) '重启后密码编码发生变化。'
    $oldMe = Invoke-WebRequest -Uri "http://127.0.0.1:$Port/api/auth/me" -WebSession $oldSession -SkipHttpErrorCheck
    Assert-Result ($oldMe.StatusCode -eq 401) '正常重启后旧Cookie仍被识别为本人。'
    $oldWrite = Invoke-WebRequest -Uri "http://127.0.0.1:$Port/api/_test/protected-write" -Method Post -WebSession $oldSession         -Headers @{ 'X-CSRF-TOKEN'=$oldToken } -SkipHttpErrorCheck
    Assert-Result ($oldWrite.StatusCode -eq 403) '重启后旧Cookie和令牌未被拒绝。'
    $session = New-SessionToken
    $anonymousWrite = Invoke-WebRequest -Uri "http://127.0.0.1:$Port/api/_test/protected-write" -Method Post -WebSession $session.Session         -Headers @{ 'X-CSRF-TOKEN'=$session.Token } -SkipHttpErrorCheck
    Assert-Result ($anonymousWrite.StatusCode -eq 401) '有效匿名CSRF未触发身份拒绝。'
    $repeat = Invoke-WebRequest -Uri "http://127.0.0.1:$Port/api/auth/register" -Method Post -WebSession $session.Session `
        -Headers @{ 'X-CSRF-TOKEN'=$session.Token } -ContentType 'application/json; charset=utf-8' -Body $payload -SkipHttpErrorCheck
    Assert-Result ($repeat.StatusCode -eq 409) '正常重启后未拒绝同名注册。'
    Assert-Result ((($repeat.Content | ConvertFrom-Json).error.code) -eq 'USERNAME_TAKEN') '重启后冲突错误码不符。'
    $relogin = Invoke-WebRequest -Uri "http://127.0.0.1:$Port/api/auth/login" -Method Post -WebSession $session.Session         -Headers @{ 'X-CSRF-TOKEN'=$session.Token } -ContentType 'application/x-www-form-urlencoded' -Body @{ username=$username; password=$password } -SkipHttpErrorCheck
    Assert-Result ($relogin.StatusCode -eq 200) '正常重启后原凭据不能重新登录。'
    Assert-Result ((($relogin.Content | ConvertFrom-Json).data | ConvertTo-Json -Compress) -eq ($savedUser | ConvertTo-Json -Compress)) '正常重启后账号字段变化。'
    Assert-Result ((Read-TestHash $username) -eq $originalHash) '重新登录修改了密码编码。'
    $missing = Invoke-WebRequest -Uri "http://127.0.0.1:$Port/api/not-an-endpoint" -SkipHttpErrorCheck
    Assert-Result ($missing.StatusCode -eq 404) 'API 404 被页面回退吞掉。'
    [ordered]@{ verifiedAt=(Get-Date).ToUniversalTime().ToString('o'); port=$Port; database='campus_event_test';
        firstStatus=$first.StatusCode; afterRestartStatus=$repeat.StatusCode; apiMissingStatus=$missing.StatusCode;
        userId=$savedUser.userId; username=$username; shutdown='normal application context close';
        passwordAndRowPersistence='same password hash before and after normal restart; duplicate rejected' } |
        ConvertTo-Json | Set-Content -LiteralPath (Join-Path $runRoot "story-1-1-restart-$Port.json") -Encoding utf8
    [ordered]@{ verifiedAt=(Get-Date).ToUniversalTime().ToString('o'); port=$Port; database='campus_event_test';
        loginBeforeRestart=$login.StatusCode; identityBeforeRestart=$beforeRestartMe.StatusCode; oldCookieMe=$oldMe.StatusCode;
        oldCookieWrite=$oldWrite.StatusCode; anonymousValidCsrfWrite=$anonymousWrite.StatusCode; reLogin=$relogin.StatusCode;
        originalAccountAndPasswordHashUnchanged=$true; shutdown='normal application context close' } |
        ConvertTo-Json | Set-Content -LiteralPath (Join-Path $runRoot "story-1-2-restart-$Port.json") -Encoding utf8
    Assert-DeliveryArchive
    $env:CAMPUS_VERIFY_PORT = [string]$Port
    & node (Join-Path $PSScriptRoot 'verify-page.mjs')
    if ($LASTEXITCODE -ne 0) { throw '真实浏览器检查失败。' }
    & node (Join-Path $PSScriptRoot 'verify-session.mjs')
    if ($LASTEXITCODE -ne 0) { throw '真实浏览器会话检查失败。' }
    Write-Host '真实测试库注册、正常应用重启、持久化密码及重名、API404、真实浏览器检查通过。'
}

switch ($Action) {
    Build { Invoke-Frontend @('ci','--no-audit','--no-fund'); Invoke-Frontend @('run','build'); Invoke-Backend @('-DskipTests','clean','package'); Assert-DeliveryArchive }
    Test {
        & (Join-Path $PSScriptRoot 'mysql.ps1') -Action Env
        Invoke-Frontend @('ci','--no-audit','--no-fund'); Invoke-Frontend @('run','test:unit'); Invoke-Frontend @('run','build')
        Invoke-Backend @('clean','package')
        Assert-DeliveryArchive
    }
    Start { Start-App }
    Stop { Stop-App }
    Restart {
        $owned = Get-OwnedApp
        if ($owned) {
            if ($PSBoundParameters.ContainsKey('TestDatabase') -and
                [bool]$TestDatabase -ne [bool]$owned.State.testDatabase) {
                throw 'Restart 不切换数据库，请保持当前数据库类型。'
            }
            $TestDatabase = [bool]$owned.State.testDatabase
        }
        Stop-App
        Start-App
    }
    Verify {
        $TestDatabase = $true
        & (Join-Path $PSScriptRoot 'mysql.ps1') -Action Env
        Verify-App
    }
}
