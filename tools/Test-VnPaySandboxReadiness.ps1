param()

$ErrorActionPreference = 'Stop'
$required = @(
    'VNPAY_CONTRACT_VERSION', 'VNPAY_TMN_CODE', 'VNPAY_HASH_SECRET',
    'VNPAY_PAYMENT_URL', 'VNPAY_RETURN_URL', 'VNPAY_IPN_URL',
    'VNPAY_CURRENCY', 'VNPAY_RESPONSE_SUCCESS_CODE', 'VNPAY_TRANSACTION_SUCCESS_CODE',
    'VNPAY_ORDER_TYPE', 'VNPAY_LOCALE', 'VNPAY_CHECKOUT_DURATION'
)
$issues = [System.Collections.Generic.List[string]]::new()
foreach ($name in $required) {
    $value = [Environment]::GetEnvironmentVariable($name)
    if ([string]::IsNullOrWhiteSpace($value) -or $value.Contains('${') -or $value.Trim() -cne $value) {
        $issues.Add("Missing or invalid secure environment variable: $name")
    }
}
if ($issues.Count -eq 0) {
    if ($env:VNPAY_CONTRACT_VERSION -cne '2.1.0') {
        $issues.Add('Current adapter only supports approved contract version 2.1.0')
    }
    if ($env:VNPAY_CURRENCY -cne 'VND') {
        $issues.Add('Current adapter only supports VND')
    }
    if (($env:SPRING_PROFILES_ACTIVE -and $env:SPRING_PROFILES_ACTIVE -cne 'prod') -or
        ($env:APP_PAYMENT_MOCK_ENABLED -and $env:APP_PAYMENT_MOCK_ENABLED -ne 'false')) {
        $issues.Add('Require the prod Compose profile without MOCK for Sandbox execution')
    }
    if ($env:VNPAY_PAYMENT_URL -cne 'https://sandbox.vnpayment.vn/paymentv2/vpcpay.html') {
        $issues.Add('Unsupported VNPay Sandbox payment endpoint')
    }
    foreach ($route in @('return', 'ipn')) {
        $name = 'VNPAY_' + $route.ToUpperInvariant() + '_URL'
        $uri = $null
        $value = [Environment]::GetEnvironmentVariable($name)
        # Check the original path too. System.Uri normalizes dot segments and escapes.
        if ($value -cnotmatch "^https://[a-zA-Z0-9.-]+(:[0-9]+)?/api/payments/vnpay/$route$" -or
            -not [Uri]::TryCreate($value, [UriKind]::Absolute, [ref]$uri) -or
            $uri.Port -le 0 -or $uri.HostNameType -ne [UriHostNameType]::Dns -or
            $uri.Host -notlike '*.*' -or $uri.Host.EndsWith('.') -or $uri.Host -like '*.localhost') {
            $issues.Add("Expected registered HTTPS callback route: $name")
        }
    }
    # A conservative subset of Spring Boot duration syntax for Sandbox launches.
    $quantity = 0L
    $unitSeconds = @{ s=1; m=60; h=3600; d=86400 }
    if ($env:VNPAY_CHECKOUT_DURATION -cnotmatch '^([0-9]+)(s|m|h|d)$' -or
        -not [long]::TryParse($Matches[1], [ref]$quantity) -or $quantity -le 0 -or
        $quantity -gt [long]::MaxValue / $unitSeconds[$Matches[2]]) {
        $issues.Add('VNPAY_CHECKOUT_DURATION must be a positive whole duration with unit s, m, h or d')
    }
}
if ($issues.Count -gt 0) {
    $issues | ForEach-Object { Write-Output $_ }
    Write-Output 'NOT READY. No credential values were printed. This is not a Sandbox contract test.'
    exit 1
}
Write-Output 'Configuration preflight PASS. Credential values were not printed.'
Write-Output 'Merchant approval, registered endpoint reachability and real checkout/IPN evidence still require the Sandbox runbook.'
exit 0
