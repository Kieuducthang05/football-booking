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

1. In the isolated merchant Sandbox, use an authorized test customer and a stadium with a valid versioned policy. For the integrated test create a new online booking through the application. Check the price, policy snapshot, occupancy and payment deadline. A fixture for an adapter-only test cannot establish end-to-end readiness.
2. As that customer, call `POST /api/payments` with `bookingId` and `method: VNPAY`. Record only payment ID, attempt UUID, TxnRef, expected integer VND and time. Read the same payment again and verify identical attempt identity and checkout URL privately.
3. Open the generated checkout URL and complete payment using the current [official Sandbox test data](https://sandbox.vnpayment.vn/apis/vnpay-demo/) or the merchant's approved test instructions. Confirm both registered Return and server IPN reach the application.
4. Verify the signed observation, merchant, attempt, payment, amount, currency and success codes. In an isolated ingestion test, `PENDING_S2_03` is the intermediate result and no business state changes in that transaction. In the integrated Q1 test, a verified, eligible, on-time success must result in `PAID` and `CONFIRMED`, exactly one completion record and the original slot still reserved. Verify the completed effect after processing. Do not require staff to observe a transient state.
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

## Closure evidence

Save a redacted execution record containing environment name, execution UTC time, operator, merchant approval reference/version (no credential value), test case, payment/attempt/event IDs, expected amount/currency, actual response/status codes and assertions. Include observed IPN delivery, persisted verification, the expected and actual final Payment and Booking states for each scenario, replay result and local test report counts. Exclude signing secret, TmnCode, SecureHash, full checkout URLs, auth tokens and unredacted request data.

Mark S2-02A CLOSED only after reviewing a real merchant-approved checkout/IPN execution record and passing the local gates. Configuration preflight, a public sample or a synthetic signature is insufficient. Under the project-owner-approved DEC-007 clarification on 2026-10-07, S2-03 may already be implemented/tested locally against the passing foundation using synthetic signed observations on PostgreSQL. Pending Sandbox execution does not block that development work; it still blocks S2-02A closure and real-payment/Pilot activation, and S3-02 must verify this gate before release.
