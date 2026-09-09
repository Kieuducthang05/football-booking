# Implementation Backlog theo Final Master Plan

Backlog này ưu tiên invariant P0 về booking, tiền và khả năng vận hành. Trạng thái dùng `BLOCKED`, `READY`, `PARTIAL`, `LATER`; `PARTIAL` nghĩa là đã có một phần implementation nhưng chưa đạt acceptance criteria.

## Stage 0 task breakdown

### S0 01 Chốt booking state machine

- **Mục tiêu:** duyệt một state machine duy nhất cho online payment, cash/offline, cancellation, expiration, completion và late callback.
- **Phạm vi:** trạng thái, transition, actor, guard, reason, correlation/reference; đối chiếu Master Plan với code hiện tại.
- **File hoặc module dự kiến:** `booking/domain/BookingStatus.java`, `Booking.java`, `BookingService.java`, `OwnerBookingManagementService.java`, `payment/application/PaymentService.java`, migration V8–V10/V19, frontend booking types/actions.
- **Dependency:** quyết định cash/offline semantics và admin override.
- **Acceptance criteria:** bảng transition được owner phê duyệt; không có transition mơ hồ; mỗi transition nêu source, event, target, guard, actor và audit data; xác định rõ `PENDING_CONFIRMATION` có giữ hay bỏ.
- **Test cần chạy:** review test matrix; sau implement phải có unit transition tests, PostgreSQL integration tests và API authorization tests.
- **Rủi ro:** đổi enum/schema ảnh hưởng migration, frontend badges và dữ liệu hiện có.
- **Definition of Done:** decision `DEC-001` chuyển sang Accepted; transition matrix được version hóa; impact list và migration/test strategy được duyệt. Không yêu cầu đổi code trong Stage 0.

### S0 02 Chốt payment state machine và late callback

- **Mục tiêu:** xác định lifecycle payment/refund tương thích gateway thật và recovery.
- **Phạm vi:** `CREATED/PENDING/PAID/FAILED/EXPIRED/PARTIALLY_REFUNDED/REFUNDED`, duplicate/out-of-order callback, late paid callback và booking `NEEDS_REVIEW`.
- **File hoặc module dự kiến:** toàn bộ `payment/`, booking status/history, Payment API DTO, migration V10 và migration mới tương lai.
- **Dependency:** chọn gateway, money flow, refund responsibility.
- **Acceptance criteria:** policy cho mọi callback order; cấm `PAID -> FAILED`; late callback không tự chiếm lại slot; định nghĩa idempotency và unique keys.
- **Test cần chạy:** callback duplicate/concurrent/out-of-order; same transaction/different transaction; late callback sau expire/cancel; crash-retry.
- **Rủi ro:** đánh dấu refund trước provider acknowledgement gây sai tiền; thiếu raw gateway event làm mất khả năng điều tra.
- **Definition of Done:** `DEC-002` được chấp thuận; có sequence diagram/test matrix và danh sách dữ liệu cần persist.

### S0 03 Khóa money flow và settlement

- **Mục tiêu:** xác định ai thu tiền, ai giữ tiền, phí và thời điểm owner được nhận tiền.
- **Phạm vi:** merchant of record, beneficiary, gross amount, gateway fee, platform fee/commission, owner receivable, refund funding, settlement timing/status, tax/invoice responsibility.
- **File hoặc module dự kiến:** payment domain/schema/service, admin reporting, owner dashboard; chưa sửa trong task Stage 0.
- **Dependency:** quyết định kinh doanh/pháp lý của chủ dự án và điều khoản gateway.
- **Acceptance criteria:** một sơ đồ dòng tiền cho online và cash; công thức làm tròn/tiền tệ; owner receivable và settlement invariants; xử lý charge/refund fee.
- **Test cần chạy:** examples theo bảng số tiền; rounding; full/partial refund; fee non-refundable; settlement before/after refund.
- **Rủi ro:** sai beneficiary hoặc ghi nhận doanh thu có thể gây tổn thất và nghĩa vụ pháp lý.
- **Definition of Done:** `DEC-003` Accepted với owner, ngày hiệu lực và ví dụ số; các task phụ thuộc được unblock.

### S0 04 Chốt cancellation và refund policy

- **Mục tiêu:** biến “có thể cancel” thành policy nghiệp vụ rõ và thay đổi được.
- **Phạm vi:** actor, cutoff, timezone, fee, refundable amount, owner reject/closure, admin override, no-show ngoài phạm vi nếu chưa cần.
- **File hoặc module dự kiến:** booking/payment application, policy component mới trong Stage 2, frontend action visibility, admin audit.
- **Dependency:** money flow, business timezone, pilot SLA.
- **Acceptance criteria:** decision table cho user/owner/admin/system theo status và thời gian; công thức refund; policy version được snapshot vào booking/cancellation.
- **Test cần chạy:** boundary cutoff, DST/timezone assumption, repeated cancel, cancel/payment race, owner reject, field closure.
- **Rủi ro:** hard-code controller/UI tạo hành vi khác nhau và tranh chấp hoàn tiền.
- **Definition of Done:** `DEC-004` Accepted; policy examples và exception paths được duyệt.

### S0 05 Audit availability và reservation invariant

- **Mục tiêu:** chứng minh hoặc chỉ ra lỗ hổng của invariant “một field/time range, tối đa một reservation hiệu lực”.
- **Phạm vi:** fixed slots, legacy ranges, override block/closed, offline booking, status nào chiếm chỗ, transaction isolation.
- **File hoặc module dự kiến:** `booking/application/BookingConflictService.java`, repositories, field slot override, V8/V19, availability services/tests.
- **Dependency:** state machine và mô hình offline booking.
- **Acceptance criteria:** occupancy matrix đầy đủ; nêu phạm vi partial index hiện tại; chọn DB enforcement cho mọi reservation type; không dựa Redis/frontend.
- **Test cần chạy:** two concurrent same slot, overlapping different templates/ranges, block-vs-book race, cancel/reopen, legacy data.
- **Rủi ro:** partial unique hiện tại không bảo vệ mọi overlap; application lock có thể bị bypass bởi use case mới.
- **Definition of Done:** audit report gắn bằng chứng file/test; design option và migration strategy được duyệt cho Stage 1.

### S0 06 Audit booking snapshot và timezone

- **Mục tiêu:** xác định dữ liệu lịch sử bất biến và canonical time model.
- **Phạm vi:** stadium/field/address/date/time/price/discount/final amount; UTC/timestamptz và Asia/Ho_Chi_Minh.
- **File hoặc module dự kiến:** Booking entity/DTO/migrations, stadium/field rename/address flows, pricing, API/frontend formatters.
- **Dependency:** discount scope (nếu chưa có thì snapshot bằng 0/none), cancellation cutoff.
- **Acceptance criteria:** snapshot schema và population point rõ; đổi tên/địa chỉ/giá không đổi booking cũ; API timezone contract rõ.
- **Test cần chạy:** mutate source after booking; JSON serialization; date boundary; database timezone; migration backfill.
- **Rủi ro:** lịch sử hiện tại phụ thuộc entity live; local date/time không đủ cho cross-boundary operations.
- **Definition of Done:** `DEC-005` Accepted; field list, backfill rule và compatibility plan sẵn sàng.

### S0 07 Audit gateway integration và idempotency keys

- **Mục tiêu:** phân biệt prototype callback với tích hợp gateway production.
- **Phạm vi:** create checkout, provider request/response, signature/IPN standard, identity, replay protection, idempotency key, provider references, timeout/retry.
- **File hoặc module dự kiến:** payment controller/service/signature/config/repository, `.env.example`, frontend payment panel.
- **Dependency:** chọn gateway và merchant account.
- **Acceptance criteria:** gap analysis theo tài liệu gateway; key taxonomy cho create/callback/refund/recovery; secret rotation và raw event retention policy.
- **Test cần chạy:** official sandbox E2E; invalid signature/amount/reference/merchant; duplicate delivery; timeout; replay; concurrent callbacks.
- **Rủi ro:** HMAC payload tự định nghĩa có thể không tương thích provider; retry không có durable attempt log.
- **Definition of Done:** provider decision và contract được duyệt; danh sách Stage 2 vertical slices có AC.

### S0 08 Audit refund và reconciliation

- **Mục tiêu:** xác định dữ liệu và thao tác cần để refund thật, retry an toàn và đối soát.
- **Phạm vi:** refund intent/attempt/result, partial refund, refundable amount, provider ack, orphan/mismatch, admin recheck.
- **File hoặc module dự kiến:** payment domain/repository/service, admin module, audit log, metrics/alerts.
- **Dependency:** S0-02, S0-03, S0-04, gateway contract.
- **Acceptance criteria:** invariant tổng refund; reconciliation cases `PAID/PENDING`, `REFUNDED/PAID`, duplicate/orphan; recovery guard/preview/reason/audit.
- **Test cần chạy:** duplicate refund request, provider timeout then success, partial sequence, over-refund rejection, reconcile mismatches.
- **Rủi ro:** schema một `refund_reference`/payment không biểu diễn nhiều attempt hoặc partial refund.
- **Definition of Done:** data model proposal, commands, alerts và Stage 2/3 AC được duyệt.

### S0 09 Lập P0 test strategy và build baseline

- **Mục tiêu:** biến invariants thành bộ test gate lặp lại được.
- **Phạm vi:** unit, PostgreSQL integration, concurrency, API auth, gateway sandbox E2E, frontend critical flow, restore rehearsal.
- **File hoặc module dự kiến:** backend/frontend tests, Playwright, CI workflow, Testcontainers bootstrap, Maven wrapper.
- **Dependency:** state/policy decisions để khóa expected behavior.
- **Acceptance criteria:** mỗi invariant map tới ít nhất một test; CI khởi động được Docker/PostgreSQL; test failure phân biệt product defect và environment defect.
- **Test cần chạy:** frontend 97 tests + build; backend full `mvn test`; Playwright booking/payment; fresh migration; restore smoke.
- **Rủi ro:** hiện full backend suite không chạy nếu Docker unavailable; wrapper đang lỗi.
- **Definition of Done:** test matrix có owner/frequency/evidence; CI run xanh được liên kết; known flaky tests bằng 0 hoặc có quarantine có hạn.

### S0 10 Gate review và backlog approval

- **Mục tiêu:** chỉ mở Stage 1 implementation sau khi các decision và P0 strategy đủ rõ.
- **Phạm vi:** review bốn tài liệu, phê duyệt decisions, sắp thứ tự Stage 1–3, đóng hoặc nhận rủi ro.
- **File hoặc module dự kiến:** `CURRENT_STATE.md`, `IMPLEMENTATION_BACKLOG.md`, `RISK_REGISTER.md`, `DECISION_LOG.md`.
- **Dependency:** S0-01 đến S0-09.
- **Acceptance criteria:** state machines approved; money flow recorded; P0 test strategy approved; Stage 1–3 backlog có AC và dependency.
- **Test cần chạy:** document consistency check; trace mỗi P0 risk đến task/test/decision.
- **Rủi ro:** bắt đầu code trước khi quyết định tiền/trạng thái sẽ tạo rework và migration khó.
- **Definition of Done:** Stage 0 gate có chữ ký/ngày; unresolved blocker được giữ `BLOCKED`, không ngầm giả định.

## Stage 1 backlog

| ID | Task | Trạng thái | Acceptance criteria chính | Dependency |
|---|---|---|---|---|
| S1-01 | Chuẩn hóa occupancy model cho online, offline, block, closed | BLOCKED | Một query/source PostgreSQL hợp nhất mọi reservation hiệu lực; matrix status được test | S0-01, S0-05 |
| S1-02 | Owner block/unblock và temporary closure end-to-end | PARTIAL | UI/API có permission, audit/reason; block-vs-book race chỉ một outcome hợp lệ | S1-01 |
| S1-03 | Owner tạo và quản lý offline booking | BLOCKED | Lưu customer/contact/source; chiếm slot như online; cancel/reopen; audit | S0-01, S0-05 |
| S1-04 | DB constraint bảo vệ mọi overlap | PARTIAL | Hai transaction đồng thời cho mọi reservation type cho đúng một success | S1-01 |
| S1-05 | Booking snapshot đầy đủ và backfill | BLOCKED | Snapshot tên sân/field/địa chỉ/time/price/discount/final amount bất biến | S0-06 |
| S1-06 | Canonical timezone contract | BLOCKED | UTC instant cho lifecycle, Asia/Ho_Chi_Minh cho business rules/display; boundary tests | S0-06 |
| S1-07 | Search availability đầy đủ theo time/price/area | PARTIAL | Filter trả đúng và không N+1; zero-result/error state; availability từ PostgreSQL | S1-01 |
| S1-08 | Staging E2E và concurrency gate | BLOCKED | search → availability → booking pass; exactly one success under race | S0-09, S1-02..07 |

## Stage 2 backlog

| ID | Task | Trạng thái | Acceptance criteria chính | Dependency |
|---|---|---|---|---|
| S2-01 | Adapter gateway sandbox thật | BLOCKED | Official create/redirect/IPN/verify success và failure E2E | S0-03, S0-07 |
| S2-02 | Durable idempotency và gateway event log | PARTIAL | Unique keys cho create/callback/refund/recovery; replay trả cùng outcome | S0-02, S0-07 |
| S2-03 | Payment expiration job | BLOCKED | Configurable `expiresAt`; idempotent job; release slot; metrics | S0-01, S0-02 |
| S2-04 | Late callback to `NEEDS_REVIEW` | BLOCKED | Không reclaim slot; tạo review case/alert; admin xử lý có audit | S0-02, S2-03 |
| S2-05 | Versioned CancellationPolicy | BLOCKED | Policy độc lập controller; cutoff/actor/refund amount được snapshot/test | S0-04 |
| S2-06 | Refund ledger và provider execution | BLOCKED | Attempt/reference/status/retry; partial/full; không over-refund | S0-03, S0-04, S0-08 |
| S2-07 | Reconciliation | BLOCKED | Phát hiện mismatch/duplicate/orphan; rerun idempotent; report/alert | S0-08 |
| S2-08 | Admin recheck money mismatch | BLOCKED | Preview/guard/reason/audit; không sửa tiền tùy ý | S2-07 |
| S2-09 | Payment E2E gate | BLOCKED | success/fail/duplicate/timeout/late/refund pass trên sandbox | S2-01..08 |

## Stage 3 backlog

| ID | Task | Trạng thái | Acceptance criteria chính | Dependency |
|---|---|---|---|---|
| S3-01 | Owner day/week unified calendar | BLOCKED | Online/offline/block/closed/payment status cùng view; timezone đúng | Stage 1, S2 states |
| S3-02 | Owner quick actions | PARTIAL | block/offline/detail/cancel/close có permission, confirm và error handling | S1-02, S1-03, S2-05 |
| S3-03 | Supply quality checklist | PARTIAL | phone/address/map/price/hours/photos/slot sync/responsiveness có validation và readiness status | Stage 1 |
| S3-04 | Admin universal lookup và timeline | BLOCKED | tìm theo booking/payment/gateway/user/owner; timeline immutable | Stage 2 |
| S3-05 | Guarded recovery commands | BLOCKED | preview, invariant guard, mandatory reason, audit/correlation | S3-04 |
| S3-06 | Booking/payment alerts | BLOCKED | ít nhất 7 alert P0/P1, route đúng người, runbook và noise control | Stage 2 |
| S3-07 | Backup restore drill và RPO/RTO | PARTIAL | restore DB+files vào isolated env, checksum/smoke pass, elapsed time recorded | Ops decision |
| S3-08 | Incident runbook và contact list | PARTIAL | booking/payment/refund/outage scenarios, escalation owner, support channel | S3-05..07 |

## Stage 4 đến Stage 7

- **Stage 4:** chỉ mở cohort 3–5 sân, 20–30 user, một khu vực sau khi Stage 0–3 gate xanh và không còn P0 blocker. Settlement/refund thủ công chỉ được phép có owner, runbook và audit.
- **Stage 5:** đóng P0 theo root cause và regression test; security/dependency review; core load test; gateway timeout/retry; structured metrics; restore/migration/rollback rehearsal; privacy/retention; CI/CD smoke.
- **Stage 6:** cohort 5–10 owner, 50–100+ user; đo funnel, repeat booking, refund, calendar freshness, zero result; game day payment/refund outage và restore; weekly go/no-go.
- **Stage 7:** chốt địa lý/capacity/support/SLO/launch owner; freeze high-risk changes; full smoke; rollback/status/incident command; review 24h, 72h và 2 tuần.

