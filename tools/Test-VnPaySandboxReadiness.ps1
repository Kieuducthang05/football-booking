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
    if ([string]::IsNullOrWhiteSpace([Environment]::GetEnvironmentVariable($name))) {
        $issues.Add("Missing secure environment variable: $name")
    }
}
if ($issues.Count -eq 0) {
    if ($env:VNPAY_CONTRACT_VERSION -ne '2.1.0') {
        $issues.Add('Current adapter only supports approved contract version 2.1.0')
    }
    if ($env:VNPAY_CURRENCY -ne 'VND') {
        $issues.Add('Current adapter only supports VND')
    }
    foreach ($name in @('VNPAY_PAYMENT_URL', 'VNPAY_RETURN_URL', 'VNPAY_IPN_URL')) {
        $uri = $null
        $value = [Environment]::GetEnvironmentVariable($name)
        if (-not [Uri]::TryCreate($value, [UriKind]::Absolute, [ref]$uri) -or
            $uri.Scheme -ne 'https' -or [string]::IsNullOrWhiteSpace($uri.Host) -or
            -not [string]::IsNullOrEmpty($uri.UserInfo)) {
            $issues.Add("Sandbox contract execution requires a registered HTTPS URL without embedded credentials: $name")
        }
    }
    $paymentUri = $null
    if ([Uri]::TryCreate($env:VNPAY_PAYMENT_URL, [UriKind]::Absolute, [ref]$paymentUri) -and
        $paymentUri.Host -ne 'sandbox.vnpayment.vn') {
        $issues.Add('This preflight is for VNPay Sandbox only; verify the approved Sandbox payment endpoint')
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
