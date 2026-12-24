#requires -Version 7.0
# Never replace the operator's environment, even if invoked from an interactive shell.
param([switch]$FixtureProcess)
$ErrorActionPreference = 'Stop'
if (-not $FixtureProcess) {
    pwsh -NoProfile -NonInteractive -File $PSCommandPath -FixtureProcess
    exit $LASTEXITCODE
}
$PSNativeCommandUseErrorActionPreference = $false
$backend = Join-Path $PSScriptRoot '../backend'
$readiness = Join-Path $PSScriptRoot 'Test-VnPaySandboxReadiness.ps1'
$files = @("$backend/compose.yaml", "$backend/compose.prod.yaml")
$empty = if ($IsWindows) { 'NUL' } else { '/dev/null' }
$compose = @('compose', '--env-file', $empty, '-f', $files[0], '-f', $files[1])

$fixture = @{
    VNPAY_CONTRACT_VERSION = '2.1.0'
    VNPAY_TMN_CODE = 'FIXTURE1'
    VNPAY_HASH_SECRET = [guid]::NewGuid().ToString('N')
    VNPAY_PAYMENT_URL = 'https://sandbox.vnpayment.vn/paymentv2/vpcpay.html'
    VNPAY_RETURN_URL = 'https://merchant.test/api/payments/vnpay/return'
    VNPAY_IPN_URL = 'https://merchant.test/api/payments/vnpay/ipn'
    VNPAY_CURRENCY = 'VND'
    VNPAY_RESPONSE_SUCCESS_CODE = '01'
    VNPAY_TRANSACTION_SUCCESS_CODE = '02'
    VNPAY_ORDER_TYPE = 'other'
    VNPAY_LOCALE = 'vn'
    VNPAY_CHECKOUT_DURATION = '10m'
}
$yaml = Get-Content "$backend/src/main/resources/application.yaml" -Raw
$names = [regex]::Matches($yaml, '\$\{(VNPAY_[A-Z_]+)\}') | ForEach-Object { $_.Groups[1].Value }
if ($names.Count -ne 12 -or (Compare-Object $names @($fixture.Keys) -CaseSensitive)) {
    throw 'Unexpected application.yaml VNPay bindings'
}
foreach ($template in @('.env.example', '.env.staging.example')) {
    $keys = (Get-Content "$backend/$template" | Where-Object { $_ -cmatch '^VNPAY_[A-Z_]+=$' }) -replace '=$',''
    if (Compare-Object $names $keys -CaseSensitive) { throw "Check blank VNPay entries in $template" }
}

# Do not import a developer's .env or forward their application settings to Compose.
foreach ($file in $files) {
    foreach ($match in [regex]::Matches((Get-Content $file -Raw), '\$\{([A-Z_]+)')) {
        [Environment]::SetEnvironmentVariable($match.Groups[1].Value, $null)
    }
}
$settings = $fixture + @{
    DB_PASSWORD = 'fixture'; JWT_SECRET = 'fixture'; ADMIN_EMAIL = 'fixture@example.test'
    ADMIN_PASSWORD = 'fixture'; APP_DOMAIN = 'merchant.test'; BACKEND_IMAGE = 'fixture'
    IMAGE_TAG = 'local'; CORS_ALLOWED_ORIGINS = 'https://merchant.test'
    SPRING_PROFILES_ACTIVE = 'prod'; APP_PAYMENT_MOCK_ENABLED = 'false'
}
foreach ($key in $settings.Keys) { [Environment]::SetEnvironmentVariable($key, $settings[$key]) }

function Assert-Readiness([int]$expected, [string]$case) {
    $result = & $readiness
    if ($LASTEXITCODE -ne $expected) { throw "Unexpected readiness result for $case" }
    foreach ($sensitive in @($fixture.VNPAY_TMN_CODE, $fixture.VNPAY_HASH_SECRET, 'https://', 'private')) {
        if (($result -join ' ').Contains($sensitive)) { throw "Sensitive output for $case" }
    }
}

Assert-Readiness 0 'complete fixture'
$json = docker @compose config --format json 2>$null
if ($LASTEXITCODE -ne 0) { throw 'Compose rejected complete fixture' }
$services = ($json | ConvertFrom-Json -AsHashtable).services
if ($services.backend.environment.SPRING_PROFILES_ACTIVE -cne 'prod' -or
    $services.backend.environment.Contains('APP_PAYMENT_MOCK_ENABLED')) { throw 'Unexpected profile or MOCK flag' }
foreach ($key in $names) {
    if ($services.backend.environment[$key] -cne $fixture[$key]) { throw "Incorrect backend mapping for $key" }
    foreach ($service in $services.Keys) {
        if ($service -ne 'backend' -and $services[$service].environment.Contains($key)) {
            throw "Unexpected $key outside backend"
        }
    }
    [Environment]::SetEnvironmentVariable($key, $null)
    Assert-Readiness 1 $key
    $diagnostic = docker @compose config --quiet 2>&1
    if ($LASTEXITCODE -eq 0 -or ($diagnostic -join ' ') -notmatch $key) { throw "Check required mapping for $key" }
    [Environment]::SetEnvironmentVariable($key, $fixture[$key])
}
Write-Output 'Compose prod PASS. 12/12 backend settings, 12/12 missing cases rejected. No stack started.'

$invalid = @{
    VNPAY_CONTRACT_VERSION = @('2.0.1')
    VNPAY_CURRENCY = @('vnd')
    VNPAY_HASH_SECRET = @(' ', '${UNSET}')
    VNPAY_PAYMENT_URL = @('https://live.test/pay', 'https://sandbox.vnpayment.vn/other')
    VNPAY_RETURN_URL = @($fixture.VNPAY_IPN_URL, 'https://user@merchant.test/api/payments/vnpay/return')
    VNPAY_IPN_URL = @('http://merchant.test/api/payments/vnpay/ipn', ($fixture.VNPAY_IPN_URL + '?private'),
        'https://localhost/api/payments/vnpay/ipn', 'https://127.0.0.1/api/payments/vnpay/ipn',
        'https://localhost./api/payments/vnpay/ipn', 'https://merchant.LOCALHOST/api/payments/vnpay/ipn',
        'https://[::1]/api/payments/vnpay/ipn', 'https://backend/api/payments/vnpay/ipn',
        'https://merchant.test:0/api/payments/vnpay/ipn', 'https://merchant.test:65536/api/payments/vnpay/ipn',
        ($fixture.VNPAY_IPN_URL + '#private'), 'https://merchant.test/a/../api/payments/vnpay/ipn')
    VNPAY_CHECKOUT_DURATION = @('0m', '-1s', 'invalid', '9999999999999999999d')
    VNPAY_RESPONSE_SUCCESS_CODE = @(' 00')
    SPRING_PROFILES_ACTIVE = @('demo', 'prod,test')
    APP_PAYMENT_MOCK_ENABLED = @('true')
}
$count = 0
foreach ($key in $invalid.Keys) {
    foreach ($bad in $invalid[$key]) {
        [Environment]::SetEnvironmentVariable($key, $bad)
        Assert-Readiness 1 $key
        $count++
    }
    [Environment]::SetEnvironmentVariable($key, $settings[$key])
}
Write-Output "Readiness PASS. 1 positive, 12 missing and $count invalid cases. Synthetic configuration only."
exit 0
