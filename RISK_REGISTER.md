# Risk Register của Football Booking

Thang đánh giá: Impact và Likelihood từ 1 đến 5; Score = Impact × Likelihood. P0 là rủi ro có thể làm mất booking, sai tiền hoặc mất khả năng vận hành.

| ID | Risk | Stage | I | L | Score | Mức | Bằng chứng hiện tại | Mitigation và gate | Owner đề xuất |
|---|---|---:|---:|---:|---:|---|---|---|---|
| R-001 | Money flow/merchant/beneficiary/fee/settlement chưa khóa | 0/2 | 5 | 5 | 25 | P0 | Schema chỉ có `amount`; không có platform/owner settlement fields | Chấp thuận DEC-003 trước gateway/refund implementation | Product owner |
| R-002 | Booking state machine lệch Master Plan | 0/1/2 | 5 | 4 | 20 | P0 | Code có `PENDING_CONFIRMATION`, thiếu `NEEDS_REVIEW`; owner có thể confirm không guard payment | Duyệt DEC-001/002; central transition guards; DB/integration tests | Product + backend |
| R-003 | Refund được ghi `REFUNDED` mà chưa có provider execution/ack | 2 | 5 | 4 | 20 | P0 | `Payment.refund()` chỉ đổi DB state và tạo random reference | Refund ledger + provider adapter + retry/reconcile; không gọi là success trước ack | Backend/payment |
| R-004 | Late paid callback tự ghi refunded thay vì review | 2 | 5 | 3 | 15 | P0 | `recordLatePaidAndRefunded` trên CANCELLED; booking không có `NEEDS_REVIEW` | Durable gateway event; `NEEDS_REVIEW`; alert và admin resolution | Backend/payment |
| R-005 | Không có expiration job/config | 2 | 5 | 4 | 20 | P0 | Không thấy `expiresAt`/scheduler; PENDING có thể giữ slot vô hạn | Configured expiry, idempotent scheduler, metrics và race tests | Backend |
| R-006 | Invariant overlap chỉ chắc cho cùng fixed-slot template | 1 | 5 | 3 | 15 | P0 | Partial unique index `(field,date,slot_template)`; future offline/range path có thể bypass | Unified reservation model và DB exclusion/constraint strategy | Backend/data |
| R-007 | Offline booking chưa tồn tại | 1/3 | 5 | 4 | 20 | P0 | Có override block nhưng không có offline reservation/customer flow | Implement offline booking dùng cùng occupancy/constraint và owner UI | Backend/frontend |
| R-008 | Booking snapshot thiếu tên sân/field/địa chỉ | 1 | 4 | 4 | 16 | P0 | Booking response dereference entity live; chỉ snapshot time/price | Snapshot immutable + migration/backfill tests | Backend/data |
| R-009 | Cancellation policy chỉ dựa status | 0/2 | 5 | 5 | 25 | P0 | `Booking.isCancellable()` không xét cutoff, actor, fee, timezone | Duyệt DEC-004; versioned policy; boundary/race tests | Product + backend |
| R-010 | Không có partial refund/refundable amount invariant | 2 | 5 | 4 | 20 | P0 | Một refund reference/payment; không ledger/amount | Refund aggregate/ledger, DB checks và over-refund concurrency tests | Backend/data |
| R-011 | Không có reconciliation và admin money recovery | 2/3 | 5 | 4 | 20 | P0 | Không thấy reconcile job/report/recheck command | Durable provider events, scheduled/manual reconcile, guarded recovery | Backend/admin |
| R-012 | Backend integration tests chưa được chạy xanh tại audit | 0 | 4 | 3 | 12 | P0 gate | 129 errors vì Docker unavailable; source test có nhưng runtime chưa chứng minh | Khởi động Docker/CI; full suite và fresh migration xanh | Dev/CI |
| R-013 | Maven wrapper lỗi trên Windows | 0/5 | 3 | 4 | 12 | P1 | `mvnw.cmd test` lỗi; Maven cài sẵn package được | Sửa/regen wrapper có kiểm soát; CI dùng wrapper và pin version | Dev/CI |
| R-014 | Gateway contract là HMAC chung, chưa chứng minh chuẩn provider | 2 | 5 | 4 | 20 | P0 | Không có SDK/client/sandbox evidence | Chọn provider; implement official signature/IPN and merchant validation | Product/backend |
| R-015 | Provider identity/merchant không được verify rõ | 2 | 5 | 3 | 15 | P0 | Callback validate provider enum, amount, refs; không có merchant/account field | Verify merchant/account/currency/order ownership per gateway contract | Backend/payment |
| R-016 | Recovery command có thể phá invariant nếu làm ad hoc | 3 | 5 | 3 | 15 | P0 | Chưa có preview/guard/reason/correlation workflow | Command handlers có dry-run, guard, immutable audit và dual review cho tiền | Admin/backend |
| R-017 | Backup có script nhưng chưa có restore evidence | 3/5 | 5 | 3 | 15 | P0 | Runbook tồn tại; chưa có timestamp/checksum/RPO/RTO từ drill | Restore isolated env, smoke test, record evidence và remediation | Ops |
| R-018 | Alert tập trung chat, chưa bao phủ booking/payment P0 | 3/4 | 5 | 4 | 20 | P0 | Metrics/alert gợi ý chủ yếu chat/readiness | Tối thiểu 7 alert booking/payment/refund/expiry/reconcile/backup/5xx | Ops/backend |
| R-019 | Single-replica in-memory realtime bị scale nhầm | 4–7 | 3 | 3 | 9 | P1 | Deploy doc nêu simple broker/presence in-memory | Giữ one replica đến khi có ADR/bằng chứng; PostgreSQL không phụ thuộc realtime | Ops |
| R-020 | Local date/time gây lỗi ở lifecycle/cutoff | 1/2 | 4 | 3 | 12 | P0 | Booking dùng `LocalDate`/`LocalTime`; JPA UTC chỉ áp dụng instant fields | Chốt canonical instants và business timezone; boundary tests | Backend/product |
| R-021 | Audit history thiếu correlation/reference cho mọi transition | 0/3 | 4 | 4 | 16 | P1 | Booking history có actor/reason/time nhưng không correlation; payment không có immutable event history | Unified timeline/event log với request/provider refs | Backend/admin |
| R-022 | Default admin credentials nguy hiểm nếu cấu hình sai | 5 | 5 | 2 | 10 | P1 | `application.yml` có default email/password dễ đoán | Production profile fail-fast, no password default, secret rotation test | Security/ops |
| R-023 | E2E booking specs không chứng minh payment sandbox | 2/4 | 4 | 4 | 16 | P0 gate | Chỉ có customer/owner booking Playwright specs; chưa chạy audit | Bổ sung/ chạy gateway sandbox E2E và evidence | QA/backend/frontend |
| R-024 | Worktree có nhiều deletion/untracked change ngoài audit | 0 | 3 | 3 | 9 | P1 | `git status` báo nhiều file workflow deleted và `docs/production-scale-plan.md` untracked | Không reset/ghi đè; owner xác nhận trước commit; chỉ add bốn audit docs | Repository owner |

## Top risks cần xử lý trước mọi giao dịch thật

1. R-001, R-002, R-003, R-004, R-005: money/state/refund/expiry.
2. R-006, R-007, R-008: reservation integrity, offline booking và snapshot.
3. R-009, R-010, R-011: cancellation/refundable amount/reconciliation.
4. R-012, R-014, R-015: bằng chứng test và gateway thật.
5. R-016, R-017, R-018: recovery, restore và alert.

## Cách cập nhật

- Mỗi task phải ghi risk IDs bị giảm hoặc phát sinh.
- Chỉ đóng risk khi có bằng chứng test/drill/decision, không đóng vì đã có file hoặc UI.
- P0 chỉ được Accepted Risk khi có owner, thời hạn, stop condition và rollback/recovery rõ.
- Trước Pilot 0, không được còn P0 blocker mở.

