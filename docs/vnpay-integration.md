# S2-02A VNPay event foundation

> Cập nhật 2026-12-15: [DEC-012](../DECISION_LOG.md) cho phép runtime payment/refund MOCK trong môi trường demo riêng để báo cáo; triển khai theo [BD-00..10](booking-demo-implementation-plan.md). Giới hạn mock chỉ trong test fixtures ở nội dung lịch sử bên dưới áp dụng cho VNPay/production path, không cấm nhánh demo mới. Mock có provenance riêng, không tạo signed VNPay evidence giả. Merchant Sandbox closure và real-payment gates trong tài liệu này vẫn chưa được thay bằng mock PASS; xem [DF-01..05/12](booking-demo-deferred-work.md).

Trạng thái: **IMPLEMENTED, closure BLOCKED**. Adapter và durable event foundation đã được triển khai theo contract 2.1.0; PostgreSQL/Testcontainers execution đã PASS. Closure chỉ còn chờ contract test với merchant-approved VNPay Sandbox credentials/network endpoints.

Project-owner approval ngày 2026-10-07 (DEC-007): local foundation PASS cho phép bắt đầu S2-03 code/test bằng synthetic signed observations trên PostgreSQL ngay khi Sandbox chưa có. S2-02A vẫn chưa CLOSED; merchant Sandbox contract test là gate bắt buộc trước real-payment activation/Pilot. Mock fixtures chỉ ở isolated tests; runtime verification và secure merchant configuration giữ nguyên.

## Merchant contract và cấu hình

Runtime chỉ chấp nhận contract version `2.1.0` và fail fast với version khác. Toàn bộ giá trị merchant-specific phải đến từ secure environment configuration:

| Biến | Ý nghĩa |
|---|---|
| `VNPAY_CONTRACT_VERSION` | Contract đã được merchant phê duyệt; hiện adapter chỉ hỗ trợ `2.1.0` |
| `VNPAY_TMN_CODE` | Terminal/merchant code |
| `VNPAY_HASH_SECRET` | HMAC secret; không được log, persist hoặc commit |
| `VNPAY_PAYMENT_URL` | Payment URL đã phê duyệt |
| `VNPAY_RETURN_URL` | Return URL đã đăng ký |
| `VNPAY_IPN_URL` | IPN URL đã đăng ký |
| `VNPAY_CURRENCY` | Phải là `VND` |
| `VNPAY_RESPONSE_SUCCESS_CODE` | Exact response success code của merchant contract |
| `VNPAY_TRANSACTION_SUCCESS_CODE` | Exact transaction success code của merchant contract |
| `VNPAY_ORDER_TYPE` | Order type đã phê duyệt |
| `VNPAY_LOCALE` | Locale đã phê duyệt |
| `VNPAY_CHECKOUT_DURATION` | Thời hạn checkout |

Không có public-example fallback cho TmnCode, secret, endpoint hay success code. Test profile chỉ dùng credential giả và endpoint giả để kiểm tra deterministic contract; đó không phải sandbox evidence.

## Chữ ký và số tiền

- Adapter sắp xếp các parameter `vnp_*` theo tên, bỏ `vnp_SecureHash` và `vnp_SecureHashType`, URL-encode UTF-8 rồi ký/xác minh bằng HMAC-SHA512.
- `vnp_Amount` là whole VND nhân `100`; callback phải decode về đúng whole VND.
- So sánh chữ ký dùng constant-time comparison.
- Merchant được so sánh bằng fingerprint SHA-256; TmnCode plaintext không được giữ trong event/raw evidence.
- Return URL chỉ là kết quả hiển thị. IPN server-to-server là observation được persist; S2-03 mới có quyền apply paid-to-confirmed business effect.

## PaymentAttempt và event identity

- Một `Payment` có thể có nhiều `PaymentAttempt`.
- Mỗi attempt có immutable UUID `attemptId` và immutable `vnp_TxnRef`; cùng attempt luôn dựng lại checkout URL từ cùng identity, attempt mới phải có identity mới. PostgreSQL trigger từ chối mọi update trên attempt, kể cả direct SQL ngoài application.
- `vnp_TxnRef` là attempt/reference identity, không phải event ID.
- Event fingerprint của observation có chữ ký hợp lệ là SHA-256 của canonical signed payload. PostgreSQL unique key `(provider, event_fingerprint)` là idempotency authority.
- Delivery không có chữ ký hợp lệ dùng fingerprint của toàn bộ raw delivery thay vì canonical signed fingerprint, ngăn payload giả chiếm identity của callback hợp lệ đến sau.
- Exact duplicate tăng `receipt_count` và không tạo business effect lần hai. Observation khác trên cùng TxnRef vẫn được giữ thành event riêng.

## Verification và boundary

Observation chỉ được coi là fully verified khi đồng thời đúng structure, signature, merchant, TxnRef/attempt, payment-booking relation, currency và exact amount. Success còn yêu cầu cả exact response success code và transaction success code. Mismatch được persist để audit nhưng không mutate `Payment` hoặc `Booking`.

S2-02A ingestion chỉ ghi success đã verify với `effect_status = PENDING_S2_03`. S2-03 hiện nối vào production IPN sau ingestion commit và sở hữu transaction apply business effect: Payment PAID + Booking CONFIRMED + history + persisted notifications + completion ledger + event completion. Negative observations không downgrade PAID. Chi tiết transaction/locks/idempotency/retry tại `atomic-paid-to-confirmed.md`.

## Retention và dữ liệu nhạy cảm

- Normalized event được giữ cùng payment history.
- Redacted raw IPN evidence nằm ở bảng riêng, có `purge_after = retained_at + 180 days`; scheduled cleanup chỉ xóa raw evidence đã hết hạn.
- Raw evidence chỉ dành cho audit/reconciliation và bị giới hạn 32 KiB.
- `vnp_SecureHash`, `vnp_SecureHashType` và `vnp_TmnCode` được redact. Signing secret không xuất hiện trong URL, event, raw evidence hoặc application log.

## Verification evidence

- Unit fixture độc lập kiểm tra exact HMAC-SHA512, amount ×100, tampering, redaction và fail-fast contract version.
- PostgreSQL integration suite 9/9 PASS ngày 2026-10-07, bao phủ immutable attempt, reuse/new identity, payment authority/authorization, verified/duplicate event, mismatch matrix, forged-delivery anti-poisoning, unknown evidence, concurrent duplicate, different observation on same TxnRef, PAID no-downgrade và exact raw-purge boundary.
- Full backend suite ngày 2026-10-07: 304 tests, 0 failures, 0 errors, 0 skipped. Disabled generic callback suite và sáu shim đã được xóa; các assertion về provider business effects chuyển đúng ownership S2-03/S2-05/S2-06.
- Diagnostic `toString()` của merchant configuration, checkout và payment response redact credentials/checkout URL; JSON response vẫn cung cấp checkout URL cho customer theo protocol.
- Merchant sandbox contract test là closure gate bắt buộc và chưa được claim khi môi trường không có merchant-approved credentials/network configuration.

## Sandbox closure preparation

Ngày 2026-10-07, project owner xác nhận chưa có tài khoản/cấu hình merchant Sandbox. Thực hiện theo [Sandbox closure runbook](vnpay-sandbox-closure-runbook.md); `tools/Test-VnPaySandboxReadiness.ps1` kiểm tra cấu hình mà không in credential. Preflight không thay thế real checkout/IPN execution evidence.


## S2-03 current production/local contract — 2026-10-07

Normal verified SUCCESS now triggers atomic business processing after evidence commit. Input is persisted event UUID; Event → Attempt → Payment → Booking and exact authoritative VND/snapshot/identity/occupancy are re-read under day → booking → payment → occupancy → event locks. V38 adds APPLIED/ALREADY_APPLIED, original applied-event correlation/time, technical retry-failure metadata and payment/booking/provider-charge completion uniqueness. IPN success acknowledgment waits for business commit; failure returns 99 or HTTP error and retains pending evidence. Exact pending duplicates retry processing; separate same-charge observations finalize without repeated financial/confirmation effects. Scheduled retry reads only existing trusted pending evidence, with no provider query or trust fallback. Browser Return stays display-only. Contract: `atomic-paid-to-confirmed.md`.

Actual final local evidence: S2-03 orchestration 20/20, VNPay foundation 9/9, selected regressions 94/94, fresh/representative/V37-preservation migrations 10/10, full clean backend 325/325, all 0 failures/errors/skipped; Java 21 executable package, OpenAPI 1/1 and diff check PASS. Historical S2-02A counts above are retained. No frontend code/schema change; frontend validation not run in this slice. Merchant-approved Sandbox test remains NOT EXECUTED; **S2-02A closure is pending and local S2-03 does not open real-payment/Pilot gate**. Late/refund/recovery cases remain downstream without revival, reclamation or guessed financial mutation.
