# S2-02A merchant Sandbox closure

Status on 2026-10-07: **NOT EXECUTED**. Project owner has confirmed that no Sandbox merchant account/configuration is available. Local PostgreSQL tests are evidence for implementation only.

## Obtain merchant configuration

Register through the [official VNPay Sandbox developer registration page](https://sandbox.vnpayment.vn/devreg). The [official payment integration documentation](https://sandbox.vnpayment.vn/apis/docs/thanh-toan-pay/pay.html) identifies this registration route and says connection configuration is sent to the registered email. Keep that email/contract in a secure location outside Git.

Confirm the merchant-approved contract version, signing/canonicalization rules, exact success codes, payment URL and registered Return/IPN URLs. Current adapter supports version `2.1.0` only; a different approved contract requires adapter changes and fixtures before execution. Use the merchant's supplied configuration, never public demo credentials.

Use an isolated Sandbox application/database with no real payments. Return/IPN endpoints must be reachable by VNPay over registered HTTPS addresses:

- `/api/payments/vnpay/return`
- `/api/payments/vnpay/ipn`

Publishing a local service or changing merchant registration requires deliberate setup; this runbook does not install a tunnel or change production.

## Configure safely and check readiness

Set every variable listed in [vnpay-integration.md](vnpay-integration.md#merchant-contract-và-cấu-hình) in the application process through a secret manager or a local secure launch environment. Do not paste credentials into source code, shell command history, screenshots, Git, or this document. The fake test profile does not load merchant credentials and must not be used as Sandbox evidence.

From the repository root, run:

```powershell
powershell -NoProfile -File tools/Test-VnPaySandboxReadiness.ps1
```

This prints missing variable names only; PASS means configuration is present, not that the contract is verified. Keep HTTP request/query logging and credential-bearing response logging disabled at the application, proxy and tunnel. Checkout URLs contain the protocol's TmnCode/signature; do not commit or log them.

## Execute the merchant contract

1. Prepare an authorized test customer and an existing payable booking with an authoritative financial snapshot in the isolated database. Production online creation intentionally remains policy-gated until S2-05A; do not disable that gate or fabricate policy to run this test. An approved test fixture can seed the isolated environment.
2. As that customer, call `POST /api/payments` with `bookingId` and `method: VNPAY`. Record only payment ID, attempt UUID, TxnRef, expected integer VND and time. Read the same payment again and verify identical attempt identity and checkout URL privately.
3. Open the generated checkout URL and complete payment using the current [official Sandbox test data](https://sandbox.vnpayment.vn/apis/vnpay-demo/) or the merchant's approved test instructions. Confirm both registered Return and server IPN reach the application.
4. Inspect the persisted observation. Require `signature_verified = true`, `verification_status = VERIFIED`, `normalized_result = SUCCESS`, `effect_status = PENDING_S2_03`, matching attempt/payment relation, amount, currency and exact approved response/status codes. Payment and Booking must remain unchanged in this slice.
5. Run the merchant-approved failed/cancelled scenario with a separate fixture. Require a durable non-success observation, no pending success effect and no Payment/Booking mutation. If browser return occurs without IPN, report the attempt as unresolved; a browser result alone does not meet the IPN gate.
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

No callback after checkout leaves the persisted attempt as durable unresolved evidence; it is not success. Query-provider reconciliation/timeout workers and paid-to-confirmed orchestration are downstream tasks.

## Closure evidence

Save a redacted execution record containing environment name, execution UTC time, operator, merchant approval reference/version (no credential value), test case, payment/attempt/event IDs, expected amount/currency, actual response/status codes and assertions. Include observed IPN delivery, persisted verification, absence of Payment/Booking mutation, replay result and local test report counts. Exclude signing secret, TmnCode, SecureHash, full checkout URLs, auth tokens and unredacted request data.

Mark S2-02A CLOSED only after reviewing a real merchant-approved checkout/IPN execution record and passing the local gates. Configuration preflight, a public sample or a synthetic signature is insufficient. Under the project-owner-approved DEC-007 clarification on 2026-10-07, S2-03 may already be implemented/tested locally against the passing foundation using synthetic signed observations on PostgreSQL. Pending Sandbox execution does not block that development work; it still blocks S2-02A closure and real-payment/Pilot activation, and S3-02 must verify this gate before release.
