# S2-01 Payment/refund persistence

Trạng thái: **CLOSED 2026-09-20**. Tài liệu này mô tả boundary persistence đã triển khai; provider adapter, callback orchestration, refund execution/retry và cumulative reservation thuộc các task Stage 2 tiếp theo.

## Contract canonical

- Payment chỉ dùng `UNPAID`, `PENDING`, `PAID`, `FAILED`, `NEEDS_REVIEW`.
- Refund là record riêng và chỉ dùng `REFUND_PENDING`, `REFUNDED`, `REFUND_FAILED`, `NEEDS_REVIEW`.
- Không persist `NONE`: chưa có refund intent nghĩa là không có row trong `refunds`.
- Source/method (`CASH`, `BANK_TRANSFER`, `VNPAY`, `MOMO`) và provider là dữ liệu riêng, không encode trong status.
- Refund intent mới luôn được tạo ở `REFUND_PENDING`. Domain và database đều cấm ghi `REFUNDED` nếu thiếu acknowledgement/evidence; provider flow còn bắt buộc provider reference.
- Payment và refund đều dùng optimistic `version`.

## Audit trước migration

V34 lưu refund bằng payment status `REFUNDED` cùng các cột `refund_reference`, `refunded_at`, `refund_reason`; payment còn có `CANCELLED`. Refund reference được ứng dụng tự sinh nên chỉ là local marker, không phải provider acknowledgement. Payment đã có `method`, `provider`, provider transaction/reference và optimistic `version`, nhưng chưa có refund aggregate/version riêng. Amount dùng `NUMERIC(14,2)` dù quyết định canonical là whole VND.

Không có `PAID_OFFLINE` trong enum, DB CHECK hoặc write path lịch sử được hỗ trợ; V35 không thêm hay giữ status này. S1-08 hiện tạo offline/cash bằng payment `UNPAID` cộng method `CASH`, còn source `OFFLINE_BOOKING` nằm ở canonical occupancy reference. Transition `UNPAID -> PAID` vẫn chỉ thuộc guarded S2-08; create flow không tự đánh dấu đã thu tiền.

## V35 expand/migrate

V35 tạo additive table `refunds`, các named checks/indexes, composite foreign key `(payment_id, original_paid_amount) -> payments(id, amount)`, và giữ nguyên các cột `payments.refund_*` làm compatibility/audit evidence.

Mapping dữ liệu cũ là deterministic và fail closed:

| Dữ liệu V34 | Payment sau V35 | Refund sau V35 |
|---|---|---|
| `REFUNDED`, amount dương và whole-VND | `PAID` | Một row `NEEDS_REVIEW`, giữ amount/local reference/reason; không dựng provider evidence giả |
| `REFUNDED`, amount không hợp lệ cho canonical refund | `NEEDS_REVIEW` | Không tạo row; giữ nguyên legacy columns để review |
| `CANCELLED` | `NEEDS_REVIEW` | Không tạo row vì không có bằng chứng refund intent |
| Các status còn lại hợp lệ | Giữ nguyên | Không tự tạo refund |

Theo [YC-03](production-srs.md#yc-03), S2-03A phải giữ một Payment cho nghĩa vụ online, nhiều lần thử có mã riêng, tối đa một lần mở. Chỉ thử lại sau thất bại rõ khi còn hạn. Kết quả chưa rõ cần đối soát.

Partial unique index trên payment chỉ giới hạn một checkout đang mở (`UNPAID/PENDING`) cho mỗi booking. `PAID/NEEDS_REVIEW` không nằm trong index để migration không làm mất hoặc từ chối lịch sử nhiều charge/refund trên cùng booking. Application lock/read path vẫn chặn tạo obligation mới khi booking đã có payment không còn hợp lệ để retry.

Amount mới phải là whole VND. Check trên `payments` dùng `NOT VALID`: write mới bị enforce nhưng V35 không phá hủy hoặc âm thầm làm tròn row fractional cũ; row đó được giữ ở `NEEDS_REVIEW`. Refund bắt buộc dương, whole-VND và không lớn hơn `original_paid_amount`.

## Compatibility và contract phase

- Canonical read trả `PaymentResponse.refunds[]` và `version`; các flat legacy refund fields vẫn được trả tạm thời, ưu tiên derive từ refund mới nhất rồi fallback về cột cũ.
- Frontend đã hiểu status payment/refund canonical; không còn phụ thuộc payment `REFUNDED/CANCELLED`.
- Contract migration sau này chỉ được drop `payments.refund_reference/refunded_at/refund_reason` khi mọi reader, export và recovery tool đã chuyển sang `refunds`, target data đã được review, và rollback/read compatibility đã được chứng minh riêng.
- `ck_payments_amount_whole_vnd` chỉ được `VALIDATE` sau khi mọi fractional legacy row đã được resolve có audit; không rewrite trong expand phase.

## Boundary chưa thuộc S2-01

- V35 kiểm tra số tiền của từng dòng hoàn. Theo [DEC-013, Q4](../DECISION_LOG.md#dec-013), S2-05 phải kiểm tra `totalRefundedAmount + reservedRefundAmount <= originalPaidAmount` dưới khóa thanh toán. Tính một lần cho mỗi nghĩa vụ còn mở ở `REFUND_PENDING`, `REFUND_FAILED` hoặc `NEEDS_REVIEW`. Việc thử lại không tạo thêm hạn mức. S2-01 chưa xử lý tranh chấp đồng thời này.
- Provider/IPN identity, merchant verification, immutable attempts và durable normalized/raw event đã được S2-02A triển khai trong V37; PostgreSQL execution gate đã PASS, chỉ merchant Sandbox contract còn chờ trước closure. S2-03/V38 đã nối normal paid-to-confirmed vào IPN và persisted-evidence retry; contract tại `atomic-paid-to-confirmed.md`.
- Provider-confirmed refund execution, attempt/retry/reconcile và aggregate over-refund concurrency thuộc S2-05.
- Booking transition guard, expiry và late-callback orchestration lần lượt thuộc S2-02, S2-04 và S2-06.

## Verification

- `PaymentRefundMigrationTests`: V34 -> V35, preservation/fail-closed mapping, gồm nhiều historical `REFUNDED/CANCELLED` trên cùng booking.
- `PaymentRefundPersistenceIntegrationTests`: exact status checks, amount/evidence constraints và optimistic locking cho payment/refund.
- `FreshDatabaseMigrationTests`: 8/8 trên PostgreSQL 17.11, fresh và representative upgrades qua V35.
- `PaymentIntegrationTests`: payment giữ lifecycle riêng; refund intent đầu tiên là `REFUND_PENDING`; cash bắt đầu `UNPAID`.
- `OpenApiContractIntegrationTests`: exact enums và additive refund/version response contract.
- Full backend 228/228, persistence assertions 5/5 và backend package PASS ngày 2026-09-20; frontend 31/31 files, 98/98 tests và production build PASS ngày 2026-09-19.

## S2-03 additive completion contract

V38 adds technical `online_payment_completions` and provider-event APPLIED/ALREADY_APPLIED metadata, without overloading Payment.status or changing refund policy. Payment PENDING → PAID and guarded Booking PENDING_PAYMENT → CONFIRMED, history, synchronous persisted notifications, ledger and event completion are atomic. Payment/Booking snapshot exact whole-VND equality is checked again at the business boundary. Payment @Version, provider transaction uniqueness, historical payment/refund rows and V35 constraints remain intact. No late-success financial mutation/refund or cash mark-paid changes are included; S2-06/S2-05/S2-08 retain ownership.
