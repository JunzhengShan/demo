param([ValidateRange(1,65535)][int]$Port=3307)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) { throw '请先配置 Maven PATH。' }

function New-IdentityKey {
    $bytes = New-Object byte[] 32
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes); return [Convert]::ToBase64String($bytes) }
    finally { $rng.Dispose() }
}

$schema = 'animal_rescue_system_d2_test_20261201'
$account = 'animal_rescue_d2_test'
$secure = Read-Host '请输入隔离测试账号的本机 MySQL 密码' -AsSecureString
$vars = @{
    AR_TEST_PORT = [string]$Port
    AR_DB_SCHEMA = $schema
    AR_DB_USER = $account
    AR_DB_PASSWORD = [Net.NetworkCredential]::new('', $secure).Password
    AR_ENCRYPTION_KEY = New-IdentityKey
    AR_HMAC_KEY = New-IdentityKey
    AR_UPLOAD_ROOT = (Join-Path $root '.demo-local/d4-test-uploads')
    AR_BOOTSTRAP_ADMIN_USERNAME = $null
    AR_BOOTSTRAP_ADMIN_PASSWORD = $null
    SPRING_DATASOURCE_URL = ('jdbc:mysql://127.0.0.1:' + $Port + '/' + $schema + '?sslMode=PREFERRED&allowPublicKeyRetrieval=true&connectionTimeZone=%2B08:00&forceConnectionTimeZoneToSession=true')
    SPRING_DATASOURCE_USERNAME = $account
    SPRING_DATASOURCE_PASSWORD = [Net.NetworkCredential]::new('', $secure).Password
}
$prior = @{}
Push-Location $root
try {
    foreach ($name in $vars.Keys) {
        $prior[$name] = [Environment]::GetEnvironmentVariable($name,'Process')
        [Environment]::SetEnvironmentVariable($name,$vars[$name],'Process')
    }
    & mvn -B -ntp clean verify
    $result = $LASTEXITCODE
} finally {
    foreach ($name in $prior.Keys) { [Environment]::SetEnvironmentVariable($name,$prior[$name],'Process') }
    Pop-Location
}
exit $result

