# S2-02A merchant Sandbox closure

**DF-01 · DEC-013 · BLOCKED · merchant run NOT EXECUTED.** No merchant account, approved contract, registered HTTPS endpoints or permission to connect have been supplied for this run. [Local evidence](production-execution-log.md#df-01) covers only synthetic tests. No production or Pilot authorization.

## Obtain merchant configuration

Register through the [official VNPay Sandbox developer registration page](https://sandbox.vnpayment.vn/devreg). The [official payment integration documentation](https://sandbox.vnpayment.vn/apis/docs/thanh-toan-pay/pay.html) identifies this registration route and says connection configuration is sent to the registered email. Keep that email/contract in a secure location outside Git.

Confirm the merchant-approved contract version, signing/canonicalization rules, exact success codes, payment URL and registered Return/IPN URLs. Current adapter supports version `2.1.0` only; a different approved contract requires adapter changes and fixtures before execution. Use the merchant's supplied configuration, never public demo credentials.

Use an isolated Sandbox application/database with no real payments. Return/IPN endpoints must be reachable by VNPay over registered HTTPS addresses:

- `/api/payments/vnpay/return`
- `/api/payments/vnpay/ipn`

Use registered DNS names with multiple labels and no trailing dot. Both preflight and application startup reject IP literals, single-label hosts and subdomains of localhost. Verify the actual destinations separately with the merchant. Publishing a local service or changing merchant registration requires deliberate setup. This runbook does not install a tunnel or change production.

## Configure safely and check readiness

Set every variable listed in [vnpay-integration.md](vnpay-integration.md#merchant-contract-và-cấu-hình) in the application process through a secret manager or a local secure launch environment. Do not paste credentials into source code, shell command history, screenshots, Git, or this document. The fake test profile does not load merchant credentials and must not be used as Sandbox evidence.

Use a dedicated stack and DB, with Spring profile `prod` only and MOCK disabled. Use separate admin credentials. Compare the registered callback DNS names and exact paths with the TLS proxy routes. Neither callback may contain userinfo, query or fragment. The adapter only supports the exact Sandbox endpoint in the configuration table. Stop if the approved contract differs. Verify the merchant rules for absent currency, status codes, signature input, IPN acknowledgments, delayed delivery, replay and lookup. Keep retry and refund workflows closed pending their own gates.

For local regression **without merchant configuration**, run in a fresh PowerShell 7 process from the repository root. This command replaces the child process settings with a synthetic fixture, skips default env files, checks Compose JSON in memory and never starts a service.

```powershell
pwsh -NoProfile -File tools/Test-VnPaySandboxConfiguration.ps1
```

Only after project-owner authorization, run these checks from the repository root with the same secure environment injected into both commands. Stop on any error. No live values go in test scripts. The PowerShell check reads process variables, not Compose env files.

```powershell
powershell -NoProfile -File tools/Test-VnPaySandboxReadiness.ps1
if ($LASTEXITCODE -ne 0) { throw 'Sandbox preflight failed' }
docker compose --env-file NUL -f backend/compose.yaml -f backend/compose.prod.yaml config --quiet
if ($LASTEXITCODE -ne 0) { throw 'Compose validation failed' }
```

Diagnostics name settings without printing their values. Use `/dev/null` in place of `NUL` on Linux. PASS only checks configuration. Confirm the running isolated application binds the approved values, advertises VNPAY with mock capabilities off and exposes both GET routes without demo handlers. Verify TLS and reachability with the merchant. Disable query and credential-bearing response logging, browser traces and network captures. Never save a full checkout URL.

## Execute the merchant contract

1. In the isolated merchant Sandbox, use an authorized test customer and a stadium with a valid versioned policy. Create a new online booking through the application. Check the price, policy snapshot, occupancy and payment deadline.
2. As that customer, select VNPay in the booking detail UI. Verify `POST /api/payments` with `bookingId` and `method: VNPAY`. Record only payment ID, attempt UUID, redacted TxnRef, expected integer VND and time. Read the same payment again and verify identical attempt identity and checkout URL privately.
3. Open the generated checkout URL and complete payment using the current [official Sandbox test data](https://sandbox.vnpayment.vn/apis/vnpay-demo/) or the merchant's approved test instructions. Confirm both registered Return and server IPN reach the application.
4. Verify the signed observation, merchant, attempt, payment, amount, currency and success codes. In an isolated ingestion test, `PENDING_S2_03` is the intermediate result and no business state changes in that transaction. In the integrated Q1 test, a verified, eligible, on-time success must result in `PAID` and `CONFIRMED`, exactly one completion record and the original slot still reserved. Verify the completed effect after processing. Do not require staff to observe a transient state. Reload `GET /api/bookings/{id}` as the customer and compare `paymentSummary.status` and `status` with the DB. The Return endpoint currently returns display JSON. It cannot confirm a booking. A browser journey back to the booking screen still requires validation.
5. Use separate bookings for merchant-approved failure, cancellation and unresolved scenarios. No unsuccessful observation may confirm a booking. Record the actual classification and retry eligibility. For Q3 acceptance, only a definitive failure permits a new attempt on the same Payment within its original booking deadline. Browser Return alone leaves the result unresolved until IPN or reconciliation.
6. Exercise provider replay through the merchant-approved SIT/retry mechanism where available. Compare normalized event count and receipt count. A local replay can check application idempotency but must be labelled local, not a provider-generated observation. Never put captured credential-bearing payloads in files or command history.
7. Run local mismatch/concurrency/retention tests and link their results to the Sandbox execution record. Do not submit tampered financial requests to live production.

Use read-only SQL to inspect normalized evidence without raw payload/credentials:

```sql
SELECT e.event_id, e.attempt_id, e.payment_id, e.signature_verified,
       e.verification_status, e.normalized_result, e.rejection_reason,
       e.effect_status, e.amount, e.currency, e.response_code,
       e.transaction_status, e.receipt_count, e.first_received_at,
       e.last_received_at, r.retained_at, r.purge_after
FROM payment_provider_events e
LEFT JOIN payment_provider_event_raw_evidence r ON r.event_id = e.event_id
ORDER BY e.first_received_at DESC;
```

Missing IPN requires investigation. Record the unresolved attempt and reconcile before allowing another attempt. Track late payments, mismatches and refunds separately from S2-03. See [the Q1–Q11 acceptance plan](production-srs.md#nghiệm-thu).

## Resume and stop conditions

Resume DF-01 in the same worktree. Recheck main and the candidate build. Record Return before and after IPN, authenticated booking reload and the final database state. Separate observed provider failure, cancellation, unknown result and missing IPN from synthetic tampering or replay. A `NON_SUCCESS` observation alone cannot authorize another attempt. If a delivery is missing or evidence conflicts, stop new checkouts while preserving IPN ingress, pending events and reconciliation records. Never replay a charge to repair missing evidence. Escalate retry, refund and late-payment gaps to DF-02, DF-03 and DF-05 respectively. Do not start those tasks here.

## Closure evidence

Save a redacted execution record containing environment name, execution UTC time, operator, merchant approval reference/version (no credential value), test case, payment/attempt/event IDs, expected amount/currency, actual response/status codes and assertions. Include observed IPN delivery, persisted verification, the expected and actual final Payment and Booking states for each scenario, replay result and local test report counts. Exclude signing secret, TmnCode, SecureHash, full checkout URLs, auth tokens and unredacted request data.

Mark S2-02A CLOSED only after reviewing a real merchant-approved checkout/IPN execution record and passing the local gates. Configuration preflight, a public sample or a synthetic signature is insufficient. Under the project-owner-approved DEC-007 clarification on 2026-10-07, S2-03 may already be implemented/tested locally against the passing foundation using synthetic signed observations on PostgreSQL. Pending Sandbox execution does not block that development work; it still blocks S2-02A closure and real-payment/Pilot activation, and S3-02 must verify this gate before release.
