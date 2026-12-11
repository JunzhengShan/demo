[CmdletBinding()]
param(
    [Parameter(Mandatory=$true)][ValidateSet('Check','Initialize','Start','Stop','Reset')][string]$Action,
    [string]$AnswerFile,
    [string]$JavaExecutable,
    [int]$WebPort
)
$ErrorActionPreference = 'Stop'
$OutputEncoding = [Text.UTF8Encoding]::new($false)
[Console]::OutputEncoding = $OutputEncoding
$root = $PSScriptRoot
$toolsDir = Join-Path $root 'tools'
$local = Join-Path $root 'local'
$config = Join-Path $local 'active.json'
$pidFile = Join-Path $local 'running.json'
$jar = Join-Path $root 'animal-rescue-system.jar'
$defaults = Get-Content -LiteralPath (Join-Path $root 'config/defaults.json') -Raw | ConvertFrom-Json
$answers = $null
if ($AnswerFile) {
    $answers = Get-Content -LiteralPath $AnswerFile -Raw | ConvertFrom-Json
    if ($answers.format -ne 'AR-V20-LOCAL-ANSWERS') { throw '本机应答文件格式无效。' }
}
$utf8 = [Text.UTF8Encoding]::new($false)
Add-Type -AssemblyName System.Security

function Read-Value([string]$prompt,[string]$fallback) {
    $inputValue = Read-Host "$prompt [$fallback]"
    if ([string]::IsNullOrWhiteSpace($inputValue)) { return $fallback }
    return $inputValue.Trim()
}
function Read-Secret([string]$prompt) { return Read-Host $prompt -AsSecureString }
function Unlock([Security.SecureString]$value) {
    return [Net.NetworkCredential]::new('', $value).Password
}
function Protect-Local([string]$value) {
    $blob = [Security.Cryptography.ProtectedData]::Protect($utf8.GetBytes($value),$null,[Security.Cryptography.DataProtectionScope]::CurrentUser)
    return [Convert]::ToBase64String($blob)
}
function Unprotect-Local([string]$value) {
    $blob = [Security.Cryptography.ProtectedData]::Unprotect([Convert]::FromBase64String($value),$null,[Security.Cryptography.DataProtectionScope]::CurrentUser)
    return $utf8.GetString($blob)
}
function Parse-Port([string]$inputValue) {
    $parsed = 0
    if (-not [int]::TryParse($inputValue, [ref]$parsed) -or $parsed -lt 1 -or $parsed -gt 65535) {
        throw '端口须为 1 至 65535 的整数。'
    }
    return $parsed
}
function Get-Java {
    if ($JavaExecutable) { $selected = $JavaExecutable }
    elseif ($env:JAVA_HOME -and (Test-Path -LiteralPath (Join-Path $env:JAVA_HOME 'bin/java.exe') -PathType Leaf)) {
        $selected = Join-Path $env:JAVA_HOME 'bin/java.exe'
    } else {
        $command = Get-Command java.exe -ErrorAction SilentlyContinue
        if (-not $command) { throw '未找到 Java。请安装 Temurin 17 并设置 JAVA_HOME，或用 -JavaExecutable 指定 java.exe。' }
        $selected = $command.Source
    }
    if (-not (Test-Path -LiteralPath $selected -PathType Leaf)) { throw '未找到指定的 Java 可执行文件。' }
    $selected = (Resolve-Path -LiteralPath $selected).Path
    $saved = $ErrorActionPreference
    try {
        $ErrorActionPreference = 'Continue'
        $version = (& $selected '-version' 2>&1 | ForEach-Object { $_.ToString() }) -join ' '
    } finally { $ErrorActionPreference = $saved }
    if ($version -notmatch 'version\s+"17(?:\.|")') { throw '需要 Java 17。请使 JAVA_HOME 指向 Java 17，再用 01 复查。' }
    Write-Host ('Java 17 检查通过：' + $selected)
    return $selected
}
function Is-Listening([int]$port) {
    $client = [Net.Sockets.TcpClient]::new()
    try {
        $task = $client.ConnectAsync('127.0.0.1',$port)
        return ($task.Wait(850) -and $client.Connected)
    } catch { return $false }
    finally { $client.Dispose() }
}
function Is-Free([int]$port) {
    $listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback,$port)
    try { $listener.Start(); return $true } catch { return $false }
    finally { $listener.Stop() }
}
function New-Key {
    $bytes = New-Object byte[] 32
    $generator = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $generator.GetBytes($bytes); return [Convert]::ToBase64String($bytes) }
    finally { $generator.Dispose() }
}
function Save-Json([string]$path,$value) {
    $temporary = $path + '.new'
    [IO.File]::WriteAllText($temporary, ($value | ConvertTo-Json -Depth 5), $utf8)
    if (Test-Path -LiteralPath $path) { [IO.File]::Replace($temporary,$path,($path + '.previous')) }
    else { [IO.File]::Move($temporary,$path) }
}
function Settings {
    if (-not (Test-Path -LiteralPath $config -PathType Leaf)) { throw '请先执行 02 数据库初始化。' }
    $settings = Get-Content -LiteralPath $config -Raw | ConvertFrom-Json
    if ($settings.mode -ne 'AR-V20-DEMO' -or $settings.schema -cnotmatch '^animal_rescue_demo_[0-9a-f]{12}$') {
        throw '当前配置未标识为本测试包的演示库，操作已停止。'
    }
    $tail = $settings.schema.Substring('animal_rescue_demo_'.Length)
    if ($settings.account -cne "ar_demo_$tail" -or $settings.marker -cnotmatch '^[0-9a-f]{32}$') { throw '演示库或账号标识不一致。' }
    return $settings
}
function Get-OwnProcess {
    if (-not (Test-Path -LiteralPath $pidFile -PathType Leaf)) { return $null }
    $entry = Get-Content -LiteralPath $pidFile -Raw | ConvertFrom-Json
    $process = Get-Process -Id ([int]$entry.pid) -ErrorAction SilentlyContinue
    if (-not $process -or $process.StartTime.ToUniversalTime().Ticks.ToString() -ne $entry.start) { return $null }
    $details = Get-CimInstance Win32_Process -Filter ("ProcessId=" + [int]$entry.pid)
    if (-not $details.CommandLine -or $details.CommandLine.IndexOf($jar,[StringComparison]::OrdinalIgnoreCase) -lt 0) {
        throw '本地进程记录与本测试包不符，请核对端口和进程。'
    }
    return $process
}
function Stop-Own {
    $process = Get-OwnProcess
    if ($process) {
        Stop-Process -InputObject $process
        if (-not $process.WaitForExit(10000)) { throw '本包进程未及时停止。' }
        Write-Host '本测试包应用已停止。'
    } else { Write-Host '本测试包的应用当前未运行。' }
    if (Test-Path -LiteralPath $pidFile -PathType Leaf) { Remove-Item -LiteralPath $pidFile }
}
function With-Environment([hashtable]$vars,[scriptblock]$code) {
    $old = @{}
    try {
        foreach ($pair in $vars.GetEnumerator()) {
            $old[$pair.Key] = [Environment]::GetEnvironmentVariable($pair.Key,'Process')
            [Environment]::SetEnvironmentVariable($pair.Key,$pair.Value,'Process')
        }
        & $code
    } finally {
        foreach ($pair in $old.GetEnumerator()) {
            [Environment]::SetEnvironmentVariable($pair.Key,$pair.Value,'Process')
        }
    }
}
function Run-Tool([string]$main,[string[]]$arguments,[hashtable]$vars) {
    $classPath = Join-Path $toolsDir '*'
    With-Environment $vars {
        & $script:java '-cp' $classPath $main @arguments | ForEach-Object { Write-Host $_ }
        if ($LASTEXITCODE -ne 0) { throw '执行未完成。请核对上面的步骤或本地运行日志。' }
    }
}
function Db-Tool([string]$mode,$settings,[hashtable]$variables) {
    $variables['D8_RUNTIME_SECRET'] = Unprotect-Local $settings.password
    $scope = @($mode, [string]$settings.dbPort, $settings.schema, $settings.account, $settings.marker)
    if ($mode -eq 'provision') { $scope += (Join-Path $toolsDir 'schema-plan.json') }
    Run-Tool 'PackageDatabase' $scope $variables
}
function Boot-App($settings,[string]$bootstrap) {
    if (Get-OwnProcess) { throw '本测试包应用正在运行，请使用 04 停止。' }
    if (-not (Is-Free $settings.httpPort)) { throw ('HTTP 端口 ' + $settings.httpPort + ' 被占用。请先释放端口，或按手册改用空闲端口。') }
    $scope = Join-Path $local $settings.schema
    [void](New-Item -ItemType Directory -Force -Path $scope)
    $dataSource = 'jdbc:mysql://127.0.0.1:{0}/{1}?sslMode=PREFERRED&allowPublicKeyRetrieval=true&connectionTimeZone=%2B08:00&connectTimeout=4000&socketTimeout=12000' -f $settings.dbPort,$settings.schema
    $dump=$env:AR_MYSQLDUMP
    if (-not $dump) {
        $command=Get-Command mysqldump -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($command) { $dump=$command.Source }
    }
    if (-not $dump -and $env:ProgramFiles) {
        $dump=(Get-ChildItem (Join-Path $env:ProgramFiles 'MySQL/MySQL Server */bin/mysqldump.exe') -ErrorAction SilentlyContinue |
            Sort-Object FullName -Descending | Select-Object -First 1).FullName
    }
    $runtime = @{
        'AR_HTTP_PORT' = [string]$settings.httpPort
        'AR_DB_SCHEMA' = $settings.schema
        'AR_DB_USER' = $settings.account
        'AR_DB_PASSWORD' = Unprotect-Local $settings.password
        'AR_BOOTSTRAP_ADMIN_USERNAME' = $(if ($bootstrap) { 'demo_admin' } else { $null })
        'AR_BOOTSTRAP_ADMIN_PASSWORD' = $bootstrap
        'AR_ENCRYPTION_KEY' = Unprotect-Local $settings.encryption
        'AR_HMAC_KEY' = Unprotect-Local $settings.hmac
        'AR_UPLOAD_ROOT' = Join-Path $scope 'uploads'
        'AR_MYSQLDUMP' = $dump
        'AR_BACKUP_ROOT' = Join-Path $scope 'backups'
        'AR_BACKUP_RECOVERY_KEY' = $(if ($env:AR_BACKUP_RECOVERY_KEY) { $env:AR_BACKUP_RECOVERY_KEY } else { Unprotect-Local $settings.recovery })
        'AR_COOKIE_SECURE' = 'false'
        'SPRING_DATASOURCE_URL' = $dataSource
        'SPRING_DATASOURCE_USERNAME' = $settings.account
        'SPRING_DATASOURCE_PASSWORD' = Unprotect-Local $settings.password
        'SPRING_APPLICATION_JSON' = $null
        'SPRING_CONFIG_LOCATION' = 'classpath:/application.yml'
        'SERVER_ADDRESS' = '127.0.0.1'
        'SERVER_PORT' = [string]$settings.httpPort
    }
    $process = With-Environment $runtime {
        Start-Process -FilePath $script:java -ArgumentList @('-jar', ('"' + $jar + '"')) -WindowStyle Hidden -PassThru -WorkingDirectory $scope -RedirectStandardOutput (Join-Path $scope 'application.log') -RedirectStandardError (Join-Path $scope 'application-error.log')
    }
    Save-Json $pidFile @{ pid=$process.Id; start=$process.StartTime.ToUniversalTime().Ticks.ToString() }
    $url = 'http://127.0.0.1:' + $settings.httpPort
    $ready = $false
    for ($i=0; $i -lt 70; $i++) {
        if ($process.HasExited) { break }
        try {
            $probe = Invoke-RestMethod -Uri "$url/api/auth/session" -TimeoutSec 2
            if ($probe.code -eq 'OK') { $ready = $true; break }
        } catch { }
        Start-Sleep -Milliseconds 350
    }
    if (-not $ready) { Stop-Own; throw ('系统启动未完成。日志在 ' + $scope) }
    Write-Host ('系统已启动：' + $url)
    return $url
}
function Admin-Values {
    if ($answers) {
        return @{ 'D8_DB_ADMIN'=[string]$answers.dbUser; 'D8_DB_ADMIN_SECRET'=Unprotect-Local $answers.dbSecret }
    }
    return @{ 'D8_DB_ADMIN'=(Read-Value '有建库和授权权限的本机 MySQL 账号' 'root'); 'D8_DB_ADMIN_SECRET'=(Unlock (Read-Secret 'MySQL 管理密码（隐藏输入）')) }
}
function Demo-Password {
    if ($answers) { $password = Unprotect-Local $answers.demoSecret }
    else {
        $password = Unlock (Read-Secret '设置测试账号共用密码（隐藏输入）')
        if ($password -cne (Unlock (Read-Secret '再次输入演示密码'))) { throw '两次演示密码输入不一致。' }
    }
    if ($password.Length -lt 10 -or [Text.Encoding]::UTF8.GetByteCount($password) -gt 72) {
        throw '演示密码需要至少 10 个字符且不超过 72 字节。请勿使用正式或个人常用密码。'
    }
    return $password
}
function Prepare-Demo([int]$dbPort,[int]$httpPort) {
    if ($dbPort -eq $httpPort) { throw 'MySQL 端口和浏览器端口必须不同。' }
    if (Get-OwnProcess) { throw '请先用 04 停止系统。' }
    if (-not (Is-Free $httpPort)) { throw ('HTTP 端口 ' + $httpPort + ' 被占用。请选空闲端口。') }
    if (-not (Is-Listening $dbPort)) { throw ('找不到本机 MySQL 监听端口 ' + $dbPort + '。请按手册检查服务。') }
    $id = [guid]::NewGuid().ToString('N').Substring(0,12)
    $settings = @{
        mode='AR-V20-DEMO'; schema="animal_rescue_demo_$id"; account="ar_demo_$id"
        marker=[guid]::NewGuid().ToString('N'); dbPort=$dbPort; httpPort=$httpPort
        password=(Protect-Local ((New-Key).TrimEnd('=')))
        encryption=(Protect-Local (New-Key))
        hmac=(Protect-Local (New-Key))
        recovery=(Protect-Local $(if ($env:AR_BACKUP_RECOVERY_KEY) { $env:AR_BACKUP_RECOVERY_KEY } else { New-Key }))
    }
    $password = Demo-Password
    [void](New-Item -ItemType Directory -Force -Path $local)
    Db-Tool 'provision' $settings (Admin-Values)
    $url = Boot-App $settings $password
    try {
        Run-Tool 'PackageSeed' @([string]$httpPort,$settings.marker,(Join-Path $toolsDir 'animal-demo.png'),
            [string]$dbPort,$settings.schema,$settings.account) @{'D8_DEMO_PASSWORD'=$password; 'D8_RUNTIME_SECRET'=(Unprotect-Local $settings.password)}
        Db-Tool 'verify' $settings @{}
        Save-Json $config $settings
    } finally { Stop-Own }
    Write-Host ('演示库已就绪：' + $settings.schema)
    Write-Host ('运行 03 启动系统，再用 Edge 打开 ' + $url)
}

try {
    if ($Action -eq 'Stop') { Stop-Own; exit 0 }
    $script:java = Get-Java
    switch ($Action) {
        'Check' {
            if ((Test-Path -LiteralPath $config) -and -not $answers) {
                $settings=Settings
                Db-Tool 'verify' $settings @{}
                Write-Host ('本机演示库已就绪：' + $settings.schema)
            } else {
                $port=Parse-Port $(if ($answers) { [string]$answers.dbPort } else { Read-Value '本机 MySQL 端口' ([string]$defaults.dbPort) })
                if (-not (Is-Listening $port)) { throw ('MySQL 未监听 127.0.0.1:' + $port + '。请启动本机 MySQL 后重试。') }
                $databaseAdmin=Admin-Values
                Run-Tool 'PackageDatabase' @('probe',[string]$port) $databaseAdmin
            }
        }
        'Initialize' {
            if (Test-Path -LiteralPath $config) { throw '本包已有演示库。请执行 03 启动，或执行 05 恢复初始演示场景。' }
            $dbPort = Parse-Port $(if ($answers) { [string]$answers.dbPort } else { Read-Value '本机 MySQL 端口' ([string]$defaults.dbPort) })
            $webPort = Parse-Port $(if ($answers) { [string]$answers.httpPort } else { Read-Value '浏览器访问端口' ([string]$defaults.httpPort) })
            Prepare-Demo $dbPort $webPort
        }
        'Start' {
            $settings=Settings
            Db-Tool 'verify' $settings @{}
            if ($WebPort) {
                if ($settings.dbPort -eq $WebPort) { throw 'MySQL 端口和浏览器端口必须不同。' }
                $settings.httpPort=Parse-Port $WebPort
            }
            $null=Boot-App $settings ''
            if ($WebPort) { Save-Json $config $settings }
        }
        'Reset' {
            $old=Settings
            Db-Tool 'verify' $old @{}
            Write-Host ('当前演示库：' + $old.schema)
            Write-Host '恢复将创建全新的演示库和附件目录，并在成功后切换。原演练记录和文件会保留。'
            $confirmation = if ($answers) { [string]$answers.confirm } else { Read-Host ('请完整输入演示库名 ' + $old.schema + ' 确认') }
            if ($confirmation -cne $old.schema) { throw '确认内容不符。本次未变更演示环境。' }
            Prepare-Demo (Parse-Port $old.dbPort) (Parse-Port $old.httpPort)
        }
    }
    exit 0
} catch {
    Write-Host ('操作停止：' + $_.Exception.Message) -ForegroundColor Red
    exit 1
}

