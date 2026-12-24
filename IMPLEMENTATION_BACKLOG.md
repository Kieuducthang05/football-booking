# Implementation Backlog theo Final Master Plan

## Phạm vi đã chốt ngày 23/12/2026

[DEC-013](DECISION_LOG.md#dec-013) ghi nhận [11 lựa chọn](docs/production-srs.md#truy-vết) và [22 ca nghiệm thu](docs/production-srs.md#nghiệm-thu). Yêu cầu mới áp dụng cho phần việc còn lại, không đổi kết quả lịch sử. Hai việc bổ sung nằm ở [S2-03A và S2-04A](#bổ-sung-theo-dec-013). Bản báo cáo dùng mock theo DEC-012, giữ phạm vi [BD-00..10](docs/booking-demo-implementation-plan.md) và bằng chứng riêng.

Thứ tự thực hiện, điều kiện dừng và hồ sơ theo từng phiên nằm trong [kế hoạch DF](docs/booking-demo-deferred-work.md#thứ-tự-thực-hiện) và [nhật ký production](docs/production-execution-log.md). Các kết quả S1, S2 ghi theo ngày phản ánh phạm vi tại mốc đó. BD-10 đã hoàn tất riêng với MOCK.

Backlog này ưu tiên invariant P0 về booking, tiền và khả năng vận hành. Trạng thái dùng `BLOCKED`, `READY`, `PARTIAL`, `CLOSED`, `LATER`; `PARTIAL` nghĩa là đã có một phần implementation nhưng chưa đạt acceptance criteria.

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
- **Phạm vi:** payment `UNPAID/PENDING/PAID/FAILED/NEEDS_REVIEW`; refund record riêng `REFUND_PENDING/REFUNDED/REFUND_FAILED/NEEDS_REVIEW`; duplicate/out-of-order callback, late paid callback và booking exception handling.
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

- **Status:** CLOSED 2026-09-13 — Java 21, Docker/Testcontainers, PostgreSQL 17.10 smoke/migrations, `btree_gist`/GiST capability, full-suite execution và current fixed-slot concurrency đã có runtime evidence; mọi failure đã phân loại.
- **Mục tiêu:** biến invariants thành bộ test gate lặp lại được.
- **Phạm vi:** unit, PostgreSQL integration, concurrency, API auth, gateway sandbox E2E, frontend critical flow, restore rehearsal.
- **File hoặc module dự kiến:** backend/frontend tests, Playwright, CI workflow, Testcontainers bootstrap, Maven wrapper.
- **Dependency:** state/policy decisions để khóa expected behavior.
- **Acceptance criteria:** mỗi invariant map tới implementation/test/gap/risk/downstream task; CI Java 21 khởi động được Docker/PostgreSQL; full/fresh migration suite xanh; test failure phân biệt product defect/environment/obsolete behavior; Playwright baseline được triage.
- **Test cần chạy:** frontend 97 tests + build; backend full `mvn test`; Playwright booking/payment; fresh migration; restore smoke.
- **Rủi ro tại thời điểm S0-09 đóng:** full suite còn một deterministic P1 lazy-loading integration error (R-025, nay đã resolved bởi M0-01); Playwright mặc định chưa xanh và vẫn mock API (R-023). Không được suy rộng current online constraint thành unified S0-13 invariant.
- **Definition of Done:** đạt theo owner exit criteria ngày 2026-09-13: traceability A–O cập nhật; Java 21/Docker/PostgreSQL/migration/capability/concurrency evidence có thật; full suite đã chạy; error duy nhất đã tái lập và phân loại B; Playwright outcomes resolved. R-025/R-023 là follow-up rõ ràng, không bị skip/che giấu.
- **Follow-up:** R-025 đã được xử lý bởi M0-01 với full suite 160/160; ổn định Playwright web-server startup và thay obsolete assertions chỉ cùng downstream behavioral task tương ứng.

### S0 10 Gate review và backlog approval

- **Status:** CLOSED — **GATE OPEN** sau formal re-review 2026-09-13; xem `docs/s0-10-formal-gate-review.md`.
- **Mục tiêu:** chỉ mở Stage 1 implementation sau khi các decision và P0 strategy đủ rõ.
- **Phạm vi:** review bốn tài liệu, phê duyệt decisions, sắp thứ tự Stage 1–3, đóng hoặc nhận rủi ro.
- **File hoặc module dự kiến:** `CURRENT_STATE.md`, `IMPLEMENTATION_BACKLOG.md`, `RISK_REGISTER.md`, `DECISION_LOG.md`.
- **Dependency:** S0-01 đến S0-09.
- **Acceptance criteria:** state machines approved; money flow recorded; P0 test strategy approved; Stage 1–3 backlog có AC và dependency.
- **Test cần chạy:** document consistency check; trace mỗi P0 risk đến task/test/decision.
- **Rủi ro:** bắt đầu code trước khi quyết định tiền/trạng thái sẽ tạo rework và migration khó.
- **Definition of Done:** Stage 0 gate có chữ ký/ngày; unresolved blocker được giữ `BLOCKED`, không ngầm giả định.
- **Planning/decision blockers:** RESOLVED 2026-09-13 bởi DEC-005 final và các task `S1-00A`, `S1-00B`, `S2-02A`, `S2-05A`; dependency S1-08/S2-01 và traceability A–O đã sửa.
- **Formal re-review:** `M0-01` đã hoàn tất với full backend suite 160/160 PASS; mọi blocker cũ đã được kiểm tra lại và không còn blocker mở. Production implementation được phép bắt đầu với `S1-00A`; re-review không bắt đầu task đó.

### M0-01 — R-025 backend baseline maintenance

- **Status:** CLOSED 2026-09-13; accepted as S0-10 re-review evidence.
- **Stage:** 0 maintenance trước S0-10 re-review
- **Task ID:** M0-01
- **Tên task:** Khôi phục full backend suite green cho Stadium application integration test
- **Mục tiêu:** xử lý deterministic `LazyInitializationException` trong `StadiumApplicationIntegrationTests.adminApprovalChangesRoleAndFinishedRequestCannotBeProcessedAgain` mà không thay đổi booking/payment behavior.
- **Priority:** P1 defect, P0 formal-gate prerequisite
- **Scope:** xác nhận fetch/test transaction boundary của `Stadium.evidences`; sửa đúng root cause tối thiểu; không disable/skip test, không mở persistence session tùy tiện và không dùng unrelated workaround để che exception.
- **Acceptance criteria:** root cause được ghi rõ; isolated failing test PASS; Java 21 full backend suite trên PostgreSQL/Testcontainers đạt 160/160 PASS, 0 failure/error/skipped; không đổi booking/payment business behavior.
- **Dependency:** S0-09 evidence; phải hoàn tất trước S0-10 re-review.
- **Files likely affected:** stadium application repository/service mapping hoặc đúng integration test fixture/transaction contract; không chạm booking/payment.
- **Migration impact:** none.
- **Test cần có:** isolated failing test và full backend suite Java 21/PostgreSQL/Testcontainers.
- **Risk nếu triển khai sai:** che lazy-loading defect, làm fetch graph quá rộng hoặc tạo regression ngoài stadium application.
- **Root cause/fix:** `Stadium.evidences` chủ đích là LAZY. MockMvc approval transaction đã kết thúc; derived repository method trong test cũng kết thúc transaction trước AssertJ `satisfies`, nên entity bị detached khi `getEvidences()` được gọi. Test nay reload và assert aggregate trong một `TransactionTemplate` cục bộ; production mapping/query/service không đổi.
- **Verification:** targeted 1/1 PASS; `*Stadium*Tests` 29/29 PASS; full Java 21/PostgreSQL 17/Testcontainers suite 160/160 PASS, 0 failures/errors/skipped; `mvn.cmd -DskipTests package` PASS.
- **Regression assessment:** không thay đổi booking/payment/refund/occupancy, authorization ngoài Stadium approval, migration hoặc production persistence behavior.

## Stage 4 đến Stage 7

- **Stage 4 theo DEC-008 và DEC-013** — Sau khi qua Stage 0–3, S2-02A và DF-10, không còn lỗi P0 và được duyệt, mở trong một khu vực với 1–3 sân và tối đa 50 tài khoản mời. Quyết toán tuần tự động, chuyển khoản thủ công có duyệt chéo và đối soát.
- **Stage 5:** đóng P0 theo root cause và regression test; security/dependency review; core load test; gateway timeout/retry; structured metrics; restore/migration/rollback rehearsal; privacy/retention; CI/CD smoke.
- **Stage 6:** cohort 5–10 owner, 50–100+ user; đo funnel, repeat booking, refund, calendar freshness, zero result; game day payment/refund outage và restore; weekly go/no-go.
- **Stage 7:** chốt địa lý/capacity/support/SLO/launch owner; freeze high-risk changes; full smoke; rollback/status/incident command; review 24h, 72h và 2 tuần.

## Detailed implementation backlog sau Audit Task 0.2

Phần này là backlog source of truth có thứ tự dependency cho booking/payment core. Không task production nào dưới đây được bắt đầu trước các decision-gate mà task đó phụ thuộc. Thứ tự liệt kê là thứ tự triển khai đề xuất; P0 đi trước P1/P2.

### S0-11 — Khóa booking transition matrix

- **Stage:** 0
- **Task ID:** S0-11
- **Status:** DECIDED bởi Stage 0 P0 Decision Package.
- **Tên task:** Khóa booking transition matrix sau Audit 0.2
- **Mục tiêu:** chuyển DEC-001 thành ma trận duy nhất cho online, offline, cancel, reject, expire, complete và recovery.
- **Priority:** P0 blocker
- **Scope:** booking statuses; source/actor; from/to; guard thời gian/payment/source; occupancy effect; reason/audit; giữ/bỏ `PENDING_CONFIRMATION`; booking-level `NEEDS_REVIEW` nếu có.
- **Acceptance criteria:** owner phê duyệt mọi row; không còn wildcard transition; system completion và offline Owner completion có guard chính xác; Admin chỉ gọi transition hợp lệ.
- **Dependency:** DEC-001, DEC-009; Audit 0.2.
- **Files likely affected:** `DECISION_LOG.md`, tài liệu transition matrix mới nếu cần.
- **Migration impact:** none trong task decision.
- **Test cần có:** review matrix mapping sang unit/API/integration test cases.
- **Risk nếu triển khai sai:** booking xác nhận chưa trả tiền, complete sớm, release/chiếm slot sai.

### S0-12 — Khóa payment/refund transition matrix

- **Stage:** 0
- **Task ID:** S0-12
- **Status:** DECIDED bởi Stage 0 P0 Decision Package; raw gateway-event retention đã được chốt ngày 2026-09-29 và triển khai trong S2-02A.
- **Tên task:** Khóa guard cho payment và refund lifecycle
- **Mục tiêu:** định nghĩa transition hợp lệ cho tập status đã duyệt mà không bổ sung status mới.
- **Priority:** P0 blocker
- **Scope:** payment `UNPAID/PENDING/PAID/FAILED/NEEDS_REVIEW`; refund `REFUND_PENDING/REFUNDED/REFUND_FAILED/NEEDS_REVIEW`; không persist `NONE`; booking cancel/expire giữ payment `PENDING`; duplicate/out-of-order callback; retry; late payment; điều kiện vào/ra review.
- **Acceptance criteria:** mỗi transition có trigger, actor, idempotency key, provider evidence và booking effect; cấm đánh dấu refund success trước provider ack; không có refund record trước refund intent; payment/refund failure dùng tên riêng biệt; late outcome không revive booking và `PAID` không downgrade.
- **Dependency:** DEC-002, DEC-003, DEC-007, DEC-009.
- **Files likely affected:** `DECISION_LOG.md`, payment/refund matrix document.
- **Migration impact:** none trong task decision.
- **Test cần có:** callback order matrix, refund retry matrix, cash mark-paid matrix.
- **Risk nếu triển khai sai:** sai tiền, duplicate refund, callback hợp lệ bị bỏ hoặc callback replay đổi kết quả.

### S0-13 — Khóa occupancy matrix và PostgreSQL design

- **Stage:** 0
- **Task ID:** S0-13
- **Status:** DECIDED; canonical PostgreSQL design accepted ngày 2026-09-12, đủ điều kiện chuyển S0-09.
- **Tên task:** Chốt active occupancy và range invariant
- **Mục tiêu:** biến DEC-010 thành thiết kế DB có thể migration an toàn.
- **Priority:** P0 blocker
- **Scope:** fixed-slot key/type/status của online, offline, block, closure; canonical occupancy ledger/history; full-day/legacy ranges; atomic release; day-lock order; exact-key unique + range exclusion; legacy quarantine; availability/error contract.
- **Acceptance criteria:** owner-approved matrix được version hóa; mọi active source claim cùng canonical table; named partial unique enforce `(field,date,slot)` và named GiST exclusion enforce `[startAt,endAt)` cross-source overlap; full-day closure và legacy quarantine chặn đúng scope; state/release atomic; deterministic lock order; preflight/cutover/rollback strategy không chọn legacy winner.
- **Dependency:** DEC-010, S0-11.
- **Files likely affected:** `DECISION_LOG.md`, `docs/occupancy-postgresql-design.md`, migration plan và downstream task AC.
- **Migration impact:** none trong task decision; xác định migration tương lai.
- **Test cần có:** matrix trong design doc bằng PostgreSQL thật/multiple connections: online/offline/block/closure, release races, expiry/callback, adjacent slots, full-day, legacy range/quarantine, direct constraint violation và lifecycle consistency.
- **Risk nếu triển khai sai:** double booking hoặc constraint chặn nhầm slot liền kề.

### S0-14 — Khóa cancellation/refund calculation

- **Stage:** 0
- **Task ID:** S0-14
- **Status:** DECIDED bởi S0-14 Final Cancellation/Refund Decisions.
- **Tên task:** Chốt tier, tỷ lệ và cash-cancellation outcome
- **Mục tiêu:** cung cấp công thức refund deterministic cho `CONFIRMED -> CANCELLED`.
- **Priority:** P0 blocker
- **Scope:** số tier/cutoff/rate; owner-caused 100%; cash chưa thu/đã thu; closure; admin exception; rounding/currency reference tới DEC-003.
- **Acceptance criteria:** mỗi actor/source/time boundary có refundable amount xác định; policy snapshot version rõ; inclusive tier và mandatory zero tier được khóa; cash acknowledgement rõ; cumulative invariant dùng phép cộng; booking cancel/expire không giả lập payment outcome.
- **Dependency:** DEC-004, DEC-009, booking matrix S0-11.
- **Files likely affected:** `DECISION_LOG.md`, cancellation decision table.
- **Migration impact:** none trong task decision; xác định fields/migration tương lai.
- **Test cần có:** ví dụ số tại từng cutoff, exact boundary, owner cancel, offline unpaid/paid.
- **Risk nếu triển khai sai:** hoàn sai tiền hoặc cùng booking cho kết quả khác nhau theo code path.

### S0-15 — Khóa money arithmetic và settlement detail

- **Stage:** 0
- **Task ID:** S0-15
- **Status:** DECIDED bởi S0-15 Final Settlement/Payout Decisions và clarification package.
- **Tên task:** Chốt VND rounding, hold và refund funding
- **Mục tiêu:** hoàn tất các chi tiết DEC-003 cần cho payment/refund schema và payout safety.
- **Priority:** P0 blocker
- **Scope:** currency/rounding; gateway fee refundability; hold period; settlement schedule; refund funding sau payout; Pilot 0 manual payout procedure.
- **Acceptance criteria:** integer VND/HALF_UP; receivable/refund reserve; 24h anchor/hold; settlement, payout item và adjustment state machines; ledger-derived balance; FIFO allocation; failure/retry/reconcile và race boundary đều được owner khóa, không còn công thức tiền ngầm định.
- **Dependency:** DEC-003, S0-14.
- **Files likely affected:** `DECISION_LOG.md`, money-flow decision table.
- **Migration impact:** none trong task decision; khóa schema fields cho S2-01.
- **Test cần có:** rounding, full/partial refund, fee, settlement-before/after-refund examples.
- **Risk nếu triển khai sai:** sai ledger, over-refund hoặc payout sai owner.

### S0-16 — Khóa canonical booking time persistence

- **Stage:** 0
- **Task ID:** S0-16
- **Status:** DECIDED bởi S0-16 Canonical Time Decisions và Final Clarification ngày 2026-09-12.
- **Tên task:** Chốt `startAt/endAt/expiresAt` và timezone contract
- **Mục tiêu:** tạo time model duy nhất cho timeout 10 phút, cancellation cutoff và completion.
- **Priority:** P0 blocker
- **Scope:** canonical `Instant`/PostgreSQL `TIMESTAMPTZ`; `Asia/Ho_Chi_Minh` business date; fixed-slot derivation; `[startAt,endAt)`; expiry; completion; cancellation clock; closure; API serialization; legacy provenance/protective occupancy.
- **Acceptance criteria:** backend derive immutable `startAt/endAt` từ `fieldId + bookingDate + slotTemplateId`; expiry đúng `createdAt + 10 phút` và condition inclusive; completion chỉ từ `CONFIRMED` khi `now >= endAt`; financial/recovery issue không chặn completion nhưng chặn settlement; legacy active range chặn mọi overlapping slot và dữ liệu không xác định fail closed; date/time boundary không phụ thuộc browser/server timezone.
- **Dependency:** DEC-005, DEC-006, fixed-slot matrix S0-13.
- **Files likely affected:** `DECISION_LOG.md`, canonical-time contract.
- **Migration impact:** none trong task decision; xác định additive fields/backfill strategy.
- **Test cần có:** midnight/date boundary, server timezone variation, exact 10-minute expiry, exact completion/cancellation boundary, frozen/advanced `Clock`, adjacent half-open slots, legacy overlap và unknown-range fail-closed.
- **Risk nếu triển khai sai:** expire/complete sớm hoặc muộn, sai cancellation cutoff và slot date.

### S1-00A — Immutable booking snapshot foundation

- **Status:** CLOSED 2026-09-14 — V26 additive migration, immutable financial/policy snapshot storage, component-specific provenance, server-authoritative financial write, legacy compatibility/backfill, API contract và PostgreSQL evidence đều đạt AC. Mandatory authoritative policy write vẫn mở đúng owner `S2-05A + cutover`.
- **Stage:** 1
- **Task ID:** S1-00A
- **Tên task:** Persistence và compatibility cho authoritative booking snapshots
- **Mục tiêu:** persist/freeze đúng DEC-005 và giữ legacy readable mà không bịa historical facts.
- **Priority:** P0
- **Scope:** expand-compatible schema cho authoritative `bookingPrice/grossAmount`, VND, cancellation-policy snapshot payload/version/tiers, actual Pilot-0 pricing components và component-specific provenance `NATIVE/LEGACY_EXACT/LEGACY_DERIVED_EXACT/LEGACY_UNKNOWN`; financial write-at-create, immutable update guard, read/API compatibility; presentation snapshots optional và không authoritative. S1-00A không implement policy configuration/source/orchestration của S2-05A và không fabricate default/current policy.
- **Acceptance criteria:** snapshot persistence model và future-compatible policy storage shape tồn tại; current new booking ghi immutable authoritative financial snapshot/currency với `financialSnapshotProvenance=NATIVE`; `financialSnapshotProvenance` và `cancellationPolicySnapshotProvenance` độc lập; canonical IDs không bị duplicate thành snapshot authority; mutation source không đổi booking cũ; derived component bắt buộc ghi rule/version; current price/policy không được dùng backfill; operation cần authority trên component `LEGACY_UNKNOWN` fail closed theo downstream rule; historical rows vẫn đọc/audit được. Trong expand phase, current legacy flow được phép có policy snapshot absent + policy provenance `LEGACY_UNKNOWN`; final mandatory new-flow policy write không được coi là CLOSED bởi S1-00A.
- **Dependency:** DEC-005 final, S0-14, S0-15.
- **Files likely affected:** booking snapshot domain/DTO/repository, migration mới, booking create assembler, compatibility readers.
- **Migration impact:** có; additive expand/backfill/provenance, không destructive.
- **Test cần có:** fresh/upgrade migration; source mutation; immutable financial write; component-specific provenance và derived rule/version; forbidden current-value policy/price backfill; unknown financial/cancellation fail-closed contract; absent policy không được coi authoritative; API compatibility.
- **Risk nếu triển khai sai:** sai historical amount/policy, rewrite evidence hoặc cho phép money operation trên dữ liệu không authoritative.
- **Verification:** targeted snapshot/booking/payment/API 19/19 PASS; fresh/upgrade migration 5/5 PASS trên PostgreSQL 17.10; full Java 21/Testcontainers suite 167/167 PASS, 0 failure/error/skipped; Java 21 package PASS; canonical `frontend/openapi.json` regenerated; frontend 97/97 và production build 446 modules PASS.

### S1-00B — Canonical booking timestamp persistence

- **Status:** CLOSED 2026-09-14 — V27/V28 additive migrations, canonical booking/lifecycle timestamps, deterministic HCM resolution/backfill, immutable database guards, injected-clock write paths and additive API/OpenAPI contract all meet the task AC. Expiry scheduling, unified occupancy and downstream state-machine enforcement remain outside this task.
- **Stage:** 1
- **Task ID:** S1-00B
- **Tên task:** Canonical `Instant`/`TIMESTAMPTZ` booking lifecycle timestamps
- **Mục tiêu:** cung cấp một time contract duy nhất trước expiry, cancellation, completion và settlement.
- **Priority:** P0
- **Scope:** `startAt`, `endAt`, `expiresAt`, `completedAt`, `cancelledAt` khi applicable; Java `Instant`, PostgreSQL `TIMESTAMPTZ`, backend fixed-slot derivation trong `Asia/Ho_Chi_Minh`, immutable start/end, legacy deterministic backfill/provenance và API read/write compatibility.
- **Acceptance criteria:** frontend không gửi authoritative range; booking mới persist canonical time; server timezone không đổi instant; legacy chỉ derive khi deterministic; unknown không bị đoán; lifecycle consumers dùng injected `Clock`; expand/read/write/backfill/contract rollout và rollback rõ.
- **Dependency:** S0-16, DEC-005 final.
- **Files likely affected:** booking entity/DTO/mapper/repository, fixed-slot resolver, Flyway migration, JSON contract/configuration.
- **Migration impact:** có; additive timestamp columns/indexes và bounded legacy backfill.
- **Test cần có:** fresh/upgrade migration, HCM midnight/server-zone matrix, JSON offset/UTC, immutability, legacy exact/unknown, rollback compatibility.
- **Risk nếu triển khai sai:** expire/cancel/complete/settle sai thời điểm hoặc thay đổi lịch sử.
- **Verification:** targeted temporal/booking/payment/API selection 28/28 PASS; fresh/upgrade migration 6/6 PASS on PostgreSQL 17.10 for V1 and representative V14/V18/V20/V25/V26 starts through V28; full Java 21/Testcontainers suite 172/172 PASS, 0 failures/errors/skipped; Java 21 package PASS; `frontend/openapi.json` regenerated; frontend 97/97 and production build 446 modules PASS.

### S1-01 — Tạo occupancy persistence model

- **Status:** CLOSED 2026-09-15 — V29 additive foundation, Java mappings/repositories và PostgreSQL integration evidence hoàn tất; chưa bật production write path hoặc active conflict constraints.
- **Stage:** 1
- **Task ID:** S1-01
- **Tên task:** Persistence foundation cho unified occupancy
- **Mục tiêu:** biểu diễn online/offline/block/closure bằng model phù hợp DEC-010.
- **Priority:** P0
- **Scope:** `field_occupancy_days`, canonical occupancy lifecycle/history, source/type/reference, `TSTZRANGE`, domain `occupancy_id`, commit-time consistency validation; chưa chuyển write path production.
- **Acceptance criteria:** schema biểu diễn đủ matrix S0-13; preallocated source identity và mandatory domain FK không tạo orphan; plan/template thuộc đúng field được enforce bằng composite FK chain; canonical date/range và active/inactive consistency có DB validation; deploy theo expand phase và tương thích dữ liệu hiện có.
- **Dependency:** S0-13, S1-00A, S1-00B.
- **Files likely affected:** booking/occupancy domain và repository mới, Flyway migration mới, schema tests.
- **Migration impact:** có; additive expand migration.
- **Test cần có:** fresh migration, entity mapping, DB checks, legacy compatibility.
- **Risk nếu triển khai sai:** mất dữ liệu, range/timezone sai, không thể rollback an toàn.
- **Verification:** occupancy persistence integration 6/6 PASS; focused booking/temporal/fixed-slot/occupancy regression 17/17 PASS; fresh/representative upgrade migration 7/7 PASS through V29 on PostgreSQL 17.11; full Java 21/Testcontainers suite 179/179 PASS with 0 failures/errors/skipped; Java 21 package PASS. V29 chủ đích chưa có `ux_field_slot_occupancies_active_slot` hoặc `ex_field_slot_occupancies_active_range`; S1-03 sở hữu hai constraint này sau S1-02.

### S1-02 — Preflight và backfill occupancy legacy

- **Stage:** 1
- **Task ID:** S1-02
- **Tên task:** Phát hiện conflict và backfill occupancy hiện hữu
- **Mục tiêu:** đưa booking/override hiện có vào model mới mà không bịa historical data hoặc âm thầm bỏ conflict.
- **Priority:** P0
- **Status:** **CLOSED 2026-09-16** — V30 implements deterministic preflight/backfill, durable conflict quarantine and the S1-03 readiness gate; `FreshDatabaseMigrationTests` passes 7/7 through Testcontainers.
- **Scope:** deterministic canonical-time backfill; protective occupancy cho mọi legacy range active; connected conflict-group quarantine; fail-closed field/date scope cho range không xác định; report/manual resolution; idempotent rerun.
- **Acceptance criteria:** range hợp lệ chặn mọi slot overlap dù không map 1:1; legacy-vs-legacy conflict tạo linked quarantine protection và không chọn winner; unknown range chặn `field + bookingDate` hoặc ngăn enable flow cho phạm vi chưa xác định; cutover fail khi coverage chưa đủ; count/checksum trước-sau; rerun không nhân đôi dữ liệu.
- **Dependency:** S1-01, S1-00A, S1-00B.
- **Files likely affected:** Flyway/data migration, migration integration tests, operational runbook.
- **Migration impact:** có; data migration.
- **Test cần có:** empty/fresh DB, representative legacy rows, conflicting legacy rows, rerun/rollback rehearsal.
- **Risk nếu triển khai sai:** mất booking lịch sử hoặc hợp thức hóa double booking hiện hữu.

### S1-03 — Bật PostgreSQL active-slot constraint

- **Stage:** 1
- **Task ID:** S1-03
- **Tên task:** PostgreSQL final guard cho active slot/range
- **Mục tiêu:** bảo đảm DB từ chối active occupancy thứ hai trên cùng fixed-slot key hoặc overlap cùng field/time range.
- **Priority:** P0
- **Status:** **CLOSED 2026-09-16** — V31 activates the two named guards only after the strict per-target S1-02 readiness precondition succeeds; negative readiness aborts transactionally before extension/index/constraint DDL and preserves quarantine/history unchanged.
- **Scope:** strict `s1_03_ready = true` gate; named partial unique exact-key constraint; named GiST active-range exclusion và `btree_gist`; active predicate; SQLSTATE/constraint error mapping; chưa đổi frontend.
- **Acceptance criteria:** từng target phải có readiness true; false/missing/stale-live evidence dừng an toàn trước DDL và không tự sửa legacy/quarantine; đúng một transaction thành công khi race; online/offline/block/closure/full-day/legacy đều được bảo vệ; adjacent half-open slots cùng tồn tại; overlapping template IDs khác nhau bị chặn; released rows không giữ key/range; DB direct insert không bypass; only named `23505/23P01` map HTTP 409.
- **Dependency:** S1-02.
- **Files likely affected:** Flyway migration, repository exception mapping, PostgreSQL integration tests.
- **Migration impact:** có; V31 transactional constraint/index migration. Không dùng `CREATE INDEX CONCURRENTLY` vì activation phải rollback nguyên khối khi readiness false.
- **Test cần có:** ready=true/false và no-partial-DDL/data-mutation; concurrent same slot/different occupancy types; neighboring slots; cancelled/expired/completed/released rows; legacy compatibility; selective named-constraint HTTP mapping.
- **Risk nếu triển khai sai:** production double booking hoặc false conflict diện rộng.
- **Verification:** `FreshDatabaseMigrationTests` 7/7 PASS trên PostgreSQL 17.11/Testcontainers: fresh `0:0:0:true` lên V31 và fixture âm `3:3:3:false` bị reject, vẫn ở V30, không có `btree_gist`/unique/GiST và checksum/quarantine/history không đổi. `OccupancyPersistenceIntegrationTests` 7/7 PASS, gồm direct exact/range reject, adjacency/released coexistence và online-vs-owner-block race đúng một winner. `GlobalExceptionHandlerTests` 5/5 PASS cho cả named `23505`, named `23P01` và unrelated integrity violation. Full Java 21/PostgreSQL 17/Testcontainers suite 183/183 PASS; package PASS.

### S1-04 — Unified occupancy command service

- **Status:** **CLOSED 2026-09-17** — additive V32 source-generation history, unified transaction/lock boundary và PostgreSQL concurrency/rollback evidence đều đạt acceptance criteria; production adapter cutover vẫn thuộc S1-06/S1-07.
- **Stage:** 1
- **Task ID:** S1-04
- **Tên task:** Một write boundary cho reserve/release
- **Mục tiêu:** mọi use case dùng cùng transaction/lock order và DB error mapping.
- **Priority:** P0
- **Project-owner decision 2026-09-16:** replace/update giữ nguyên booking/override identity. Một domain aggregate có thể có nhiều occupancy generation; generation cũ được release nhưng không bị xóa hoặc mất source attribution. Không được giả lập replace bằng cách tạo booking/override business identity mới.
- **Scope:** reserve, release, replace/update; day-guard upsert/lock; global order `day -> booking/domain -> payment/refund -> occupancy`; atomic history/state/release; idempotent command contract.
- **Acceptance criteria:** multi-key locks sort `(field,date)`; mọi command re-read sau lock; không service nào tự ghi active occupancy ngoài boundary; rollback giữ domain/occupancy nhất quán; PostgreSQL violation trả domain conflict ổn định; không phụ thuộc Redis/frontend.
- **Dependency:** S1-03.
- **Files likely affected:** booking application/infrastructure, override service, transaction tests.
- **Migration impact:** **có, additive tối thiểu.** Assumption “none dự kiến” bị invalidated vì V29 chỉ cho domain row giữ một `occupancy_id`, trong khi deferred source-consistency trigger yêu cầu mọi occupancy lịch sử vẫn được domain source nhận diện và occupancy identity/range lại immutable. V32 phải thêm source→occupancy generation history, backfill current links, giữ current reference tương thích và không redesign model.
- **Test cần có:** unit guards; concurrent reserve/release/update; deadlock/timeout mapping.
- **Risk nếu triển khai sai:** bypass constraint workflow, deadlock hoặc release nhầm reservation.
- **Implementation evidence 2026-09-17:** V32 fresh/V31-upgrade migration 8/8 PASS; unified-command PostgreSQL transaction/concurrency suite 10/10 PASS, gồm B100 `O1 ACTIVE -> O1 RELEASED + O2 ACTIVE` và aggregate-create-after-day-lock; unit guards/error classification 4/4, occupancy persistence 7/7, selective mapping 5/5 và full backend clean suite 198/198 PASS. Reserve work trả aggregate identity sau callback nên S1-06/S1-07 có thể persist domain row sau day lock trong cùng transaction, không pre-create shell. Static audit xác nhận chỉ `UnifiedOccupancyCommandService` inject `FieldSlotOccupancyRepository`; legacy `BookingService`/`FieldSlotOverrideService` chưa ghi ledger và cutover vẫn do S1-06/S1-07 sở hữu. Java 21 package và final diff check PASS.

### S1-05 — Chuyển availability sang unified occupancy

- **Status:** **CLOSED 2026-09-17** — field/stadium availability dùng configured fixed-slot candidates và canonical PostgreSQL active-range anti-join; không có migration hoặc cache correctness dependency.
- **Stage:** 1
- **Task ID:** S1-05
- **Tên task:** PostgreSQL-backed unified availability query
- **Mục tiêu:** availability đọc cùng source of truth với write invariant.
- **Priority:** P0
- **Scope:** field/stadium availability bằng active range anti-join; exact-key optimization; full-day/legacy/quarantine compatibility; không thêm cache correctness.
- **Acceptance criteria:** online/offline/block/closure/full-day/legacy protection đều làm mọi overlapping slot unavailable; adjacent slot không bị chặn; cancel/release chỉ visible sau commit; query không dựa frontend hoặc Redis.
- **Dependency:** S1-04.
- **Files likely affected:** `BookingAvailabilityRepository`, availability services, pricing resolution integration.
- **Migration impact:** none dự kiến.
- **Test cần có:** occupancy-type matrix, boundary, cancel/reopen, query plan/performance baseline.
- **Risk nếu triển khai sai:** UI bán slot đã bị chiếm hoặc che slot còn trống.
- **Implementation evidence 2026-09-17:** `BookingAvailabilityRepository` nhận toàn bộ candidate `SlotTemplate` đã resolve sang canonical `Instant` trong `Asia/Ho_Chi_Minh`, dùng một set-based PostgreSQL query với exact-key blocking fast path và authoritative `occupied_during && tstzrange(..., '[)')` `NOT EXISTS`. Field và stadium endpoint cùng đi qua read path này. Template bookability vẫn quyết định candidate eligibility; override price có thể enrich response, nhưng restrictive override status chỉ là presentation cho canonical occupancy tương ứng và không tự chặn slot nếu canonical claim không tồn tại. PostgreSQL targeted regression 51/51 PASS; S1-05 canonical suite 6/6 chứng minh six-source matrix, full-day/quarantine, legacy multi-slot range, different-template overlap, adjacency, released history, release/replace visibility trước/sau commit và rollback, cùng EXPLAIN index eligibility; field/stadium API suite 4/4 gồm orphan legacy override protection. Full backend 205/205 và Java 21 package PASS; migration NONE. S1-06/S1-07 vẫn chưa bắt đầu.

### S1-06 — Chuyển online booking create sang occupancy boundary

- **Status:** **CLOSED 2026-09-18** — online create đi qua unified occupancy boundary trong một transaction; production endpoint fail closed cho tới khi S2-05A cung cấp cancellation policy hợp lệ.
- **Project-owner P0 decision 2026-09-17:** DEC-011 khóa online-create idempotency: required UUID `Idempotency-Key`; uniqueness theo `(customer_id, create_command_key)`; normalized client-intent fingerprint; `201` first commit, `200` committed replay, `409 IDEMPOTENCY_KEY_REUSE_CONFLICT`, stable `400` cho missing/malformed key; rolled-back attempt không consume key. Key có thể là occupancy correlation nhưng không phải occupancy/source identity.
- **Stage:** 1
- **Task ID:** S1-06
- **Tên task:** Online booking atomic reserve
- **Mục tiêu:** tạo booking online và occupancy trong cùng transaction.
- **Priority:** P0
- **Scope:** server-side slot/price resolution, booking insert, occupancy reserve, history/event; duplicate command contract theo decision đã khóa.
- **Acceptance criteria:** booking không commit nếu reserve thất bại và ngược lại; client không quyết định amount/status; concurrent overlap có một success.
- **Dependency:** S1-04, S0-11, S1-00A, S1-00B. Production cutover không được nhận online booking khi stadium chưa có cancellation policy hợp lệ theo S0-14/S2-05A.
- **Files likely affected:** `BookingService`, booking domain/repository, API error handling, tests.
- **Migration impact:** có; project owner authorise một additive compatibility migration tối thiểu cho nullable legacy `create_command_key` + `create_command_fingerprint`, pair consistency và customer-scoped unique command key. Assumption “none dự kiến” bị DEC-011 invalidated; không thêm schema ngoài contract này.
- **Test cần có:** same-slot race, overlapping template/range, retry, rollback after intermediate failure.
- **Risk nếu triển khai sai:** orphan occupancy, booking không có slot hoặc double booking.
- **Implementation evidence 2026-09-18:** `BookingService` resolve fixed slot/price/status/policy server-side rồi tạo booking `PENDING_PAYMENT`, canonical occupancy, source generation, creation history và synchronous event trong transaction `UnifiedOccupancyCommandService`. V33 thêm đúng compatibility metadata/constraint/index của DEC-011; frontend gửi UUID header và reuse key cho retry không có phản hồi. PostgreSQL tests chứng minh first/replay `201/200`, concurrent same key cùng booking, customer-scoped key không cross-replay, same-slot và overlapping-range đúng một winner, block/closure/full-day/quarantine fail closed, rollback sau booking persistence và sau occupancy mutation không để lại booking/occupancy/history/event, client không điều khiển time/price/status, field/template mismatch bị từ chối, production policy gate trả `CANCELLATION_POLICY_REQUIRED`. Targeted S1-06 18/18, migration/OpenAPI/unit 10/10, full backend 215/215, Java 21 package, frontend booking 6/6, full frontend 98/98 và production build đều PASS. Production online booking vẫn cố ý disabled bởi policy gate đến S2-05A; S1-07 không nằm trong scope.

### S1-07 — Chuyển owner block và closure sang occupancy boundary

- **Status:** **CLOSED 2026-09-18** — production owner override create/update/delete đã cut over sang unified occupancy; V34 tombstone giữ immutable generation history.
- **Stage:** 1
- **Task ID:** S1-07
- **Tên task:** Atomic owner block/closure
- **Mục tiêu:** block và closure cạnh tranh với booking dưới cùng DB invariant.
- **Priority:** P0
- **Scope:** create/update/delete block/closure; owner object authorization; reason/audit; conflict handling với booking hiện hữu theo matrix đã duyệt.
- **Acceptance criteria:** block-vs-book race chỉ một valid outcome; foreign owner không thao tác được; update/delete không bypass lock/invariant.
- **Dependency:** S1-04, S0-13.
- **Files likely affected:** slot override/domain/services/controllers, audit, owner frontend.
- **Migration impact:** phụ thuộc occupancy mapping; không thêm ngoài S1-01..03 nếu đủ.
- **Test cần có:** block-vs-book race, full-day closure, update/delete race, object authorization.
- **Risk nếu triển khai sai:** closure đè booking hoặc booking xuyên qua block.
- **Implementation evidence 2026-09-18/19:** `FieldSlotOverrideService` resolve slot/full-day range ở server và dùng `UnifiedOccupancyCommandService` cho active block/maintenance/closure reserve, replace và release; lock order là sorted day guard → persisted owner/domain re-read → occupancy. Booking/block/closure/quarantine cùng matrix conflict 409, không source precedence hay silent booking mutation. Full-day closure dùng `[startOfDay(D),startOfDay(D+1))` tại `Asia/Ho_Chi_Minh`; S1-05 phản ánh block/closure và reopen chỉ sau commit. V34 thêm `deleted_at`, active-only override uniqueness và lifecycle validation: delete giữ row + V32 generation history, release atomically, repeated delete `204`, retired update `404`, recreate tạo identity mới. PostgreSQL S1-07 suite 7/7 và cross-cutting targeted regression 38/38 chứng minh object authorization, block-vs-book và full-day-closure-vs-book one-winner, existing-booking/full-day/legacy/quarantine conflict, adjacency, replace rollback, update/delete race, delete rollback/idempotency/history, migration/unified-boundary/S1-05/S1-06 regressions và availability. Full backend clean suite 222/222 và Java 21 package PASS. Frontend/API contract không đổi; S1-08 chưa bắt đầu.

### S1-08 — Owner-only offline/cash booking create

- **Status:** **CLOSED 2026-09-20** — owner API/UI tạo fixed-slot offline booking, cash payment `UNPAID` và canonical occupancy trong một unified transaction.
- **Stage:** 1
- **Task ID:** S1-08
- **Tên task:** Tạo offline booking với payment `UNPAID`
- **Mục tiêu:** chỉ Owner tạo offline/cash booking và reserve slot atomically.
- **Priority:** P0
- **Scope:** owner API/use case, customer/contact/source snapshot, `CASH/OFFLINE`, payment `UNPAID`, occupancy, audit; không gồm mark-paid.
- **Acceptance criteria:** Customer/foreign Owner bị từ chối; amount do backend tính; booking/payment/occupancy/audit cùng transaction; online/offline race có một success.
- **Dependency:** S1-04, S1-06, S0-12, **S2-01**.
- **Files likely affected:** booking/payment owner API, domain/services/repositories, owner frontend.
- **Migration impact:** dùng schema payment/occupancy mới; có thể cần additive booking-source fields.
- **Test cần có:** role/object auth, same-slot online/offline race, rollback, server amount/source.
- **Risk nếu triển khai sai:** user tự tạo cash flow, sai tiền hoặc double booking.
- **Implementation evidence 2026-09-21:** `POST /api/owner/bookings` chỉ nhận customer/field/date/template/contact/notes; Security chặn non-Owner, service re-read field ownership và active CUSTOMER sau day lock. Backend resolve slot/time/price, tạo booking `CONFIRMED`, payment `CASH/UNPAID`, source `OFFLINE_BOOKING`, occupancy reference và owner-attributed status history trong cùng `UnifiedOccupancyCommandService` transaction; customer cash-create cũ trả `CASH_PAYMENT_OWNER_ONLY` 403. Không thêm migration vì V29–V35 đã đủ; source được persist qua canonical occupancy reference và payment method/status giữ tách biệt. PostgreSQL S1-08 suite 5/5 chứng minh server authority, role/object auth, online-vs-offline exactly-one-success, block/closure/legacy-quarantine conflict và rollback tại payment/post-occupancy failure. Cross-cutting targeted suite 41/41 và contract selection 12/12 PASS; full Java 21/PostgreSQL/Testcontainers suite 233/233, fresh/upgrade migration 8/8 và backend package PASS. OpenAPI snapshot là 109 paths/137 operations/124 schemas; frontend 32/32 files, 101/101 tests và production build 447 modules PASS. Mark-paid vẫn ngoài scope và thuộc S2-08.

### S2-01 — Payment/refund schema theo status đã khóa

- **Status:** CLOSED 2026-09-20
- **Stage:** 2
- **Task ID:** S2-01
- **Tên task:** Tách payment và refund lifecycle persistence
- **Mục tiêu:** persist đúng DEC-002, không dùng payment `REFUNDED` thay refund record.
- **Priority:** P0
- **Scope:** payment statuses; refund entity/status; provider references; amounts; optimistic version; compatibility/read path; source/method riêng với status.
- **Acceptance criteria:** DB check đúng tập enum; không có `PAID_OFFLINE`, refund `FAILED` hoặc persisted `NONE`; refund có attempt/reference/amount; refund record đầu tiên là `REFUND_PENDING`; không thể ghi `REFUNDED` thiếu provider evidence; expand/migrate/contract plan rõ.
- **Dependency:** S0-12, S0-15, DEC-003.
- **Files likely affected:** payment/refund domain/repositories/DTO, Flyway migrations.
- **Migration impact:** có; nhiều phase, không destructive trong expand.
- **Test cần có:** migration compatibility, status checks, refund amount constraints, concurrent update.
- **Risk nếu triển khai sai:** mất payment history hoặc báo sai trạng thái tiền.
- **Implementation:** V35 tạo canonical `refunds`, exact payment/refund checks, provider evidence guard, whole-VND/amount bounds, optimistic version và additive API/read compatibility. Legacy payment `REFUNDED/CANCELLED` được migrate fail closed, không dựng provider acknowledgement giả; legacy refund columns được giữ cho contract phase. Chi tiết expand/migrate/contract tại `docs/payment-refund-persistence.md`.
- **Verification:** V34→V35 compatibility 1/1; refund/payment persistence constraints và optimistic concurrency 5/5; fresh/representative migration 8/8; payment integration 6/6; OpenAPI 1/1; full Java 21/PostgreSQL 17.11 suite 228/228, frontend 31 files/98 tests, backend package và frontend production build đều PASS.
- **Residual ownership:** cumulative multi-refund reservation/concurrency thuộc S2-05; provider identity/execution/reconcile thuộc S2-02A/S2-05; không bắt đầu S1-08 hoặc S2-02A trong task này.

### S2-02 — Central booking transition guard

- **Status:** CLOSED 2026-09-23
- **Stage:** 2
- **Task ID:** S2-02
- **Tên task:** Enforce booking state machine tại backend
- **Mục tiêu:** loại bỏ transition rải rác/unrestricted theo matrix S0-11.
- **Priority:** P0
- **Scope:** transition policy/service; actor/source/time/payment guards; history/correlation; chưa làm scheduler/provider adapter.
- **Acceptance criteria:** mọi production transition đi qua một guard; invalid transition atomic failure; history có actor/system, reason và correlation.
- **Dependency:** S0-11, S1-06, S1-00B, S2-01.
- **Files likely affected:** `Booking`, booking/payment services, history model, controllers.
- **Migration impact:** có thể cần history actor/correlation/source fields.
- **Test cần có:** exhaustive transition table unit tests và API authorization tests.
- **Risk nếu triển khai sai:** bypass payment, complete/cancel sai hoặc mất audit trail.
- **Implementation:** `BookingTransitionPolicy` khóa allow-list theo DEC-001; `BookingTransitionService` là production mutation boundary và gắn trusted actor/source/reason/correlation. Payment prototype không còn tự đổi booking; legacy `PENDING_CONFIRMATION/REJECTED` chỉ đọc và fail closed. V36 mở rộng history theo kiểu legacy-safe, giữ metadata cũ là `NULL` nhưng dùng `NOT VALID` checks để bắt buộc audit đầy đủ cho mọi row mới. Chi tiết tại `docs/booking-transition-guard.md`.
- **Verification:** exhaustive matrix 49/49 pairs; transition policy/service unit 61/61; PostgreSQL migration 9/9; booking API authorization/rollback 6/6; targeted booking/payment/owner regressions 20/20; OpenAPI 1/1; full Java 21/PostgreSQL 17.11/Testcontainers suite 296/296 và backend executable package PASS. Frontend không chạy lại vì API/schema không đổi.
- **Residual ownership:** official VNPay evidence/event thuộc S2-02A; atomic paid-to-confirmed thuộc S2-03; expiry/release thuộc S2-04; cancellation policy/refund/release thuộc S2-05/S2-05A; system completion và offline lifecycle orchestration thuộc S2-07/S2-08; Admin recovery thuộc S3-01.

### S2-02A — Official VNPay adapter and idempotent event foundation

- **Stage:** 2
- **Task ID:** S2-02A
- **Tên task:** VNPay merchant, signature, identity và durable payment-event foundation
- **Mục tiêu:** thay generic HMAC prototype bằng contract VNPay chính thức trước callback/refund orchestration.
- **Priority:** P0
- **Scope:** gateway abstraction + VNPay adapter; merchant configuration; checkout/request/reference identity; official callback/IPN signature verification; merchant/account/currency/amount/booking reference validation; persisted provider transaction/reference/raw evidence theo retention policy; idempotent event processing và duplicate/out-of-order strategy.
- **Acceptance criteria:** invalid signature/merchant/amount/reference không đổi money/booking state; cùng provider event/reference không xử lý hai lần; out-of-order không downgrade `PAID`; secrets không log/persist plaintext; timeout/unknown có durable evidence để reconcile; callback handler chỉ gọi central payment/booking guards. Q1 yêu cầu kiểm thử cả tiếp nhận IPN lẫn kết quả cuối của đơn hợp lệ trên bản tích hợp. Return không thể tự xác nhận đơn. Xem T01–03, T17.
- **Dependency:** S2-01, S2-02, DEC-007; merchant Sandbox credentials/network contract là execution dependency cho S2-02A closure và real-payment/Pilot release, không chặn S2-03 local implementation theo clarification 2026-10-07.
- **Files likely affected:** payment gateway ports/adapter/config, checkout/callback API, provider-event repository, secret configuration, observability.
- **Migration impact:** có thể có; durable provider event/reference/idempotency tables/indexes.
- **Test cần có:** official signature fixtures/sandbox contract, merchant/account/currency/amount/reference mismatch, duplicate/concurrent/out-of-order callback, timeout/unknown, secret/logging checks, PostgreSQL uniqueness.
- **Risk nếu triển khai sai:** giả callback, confirm sai merchant/amount, double processing hoặc mất evidence reconciliation.
- **Implementation 2026-09-29:** V37 thêm immutable `payment_attempts` (PostgreSQL trigger từ chối mọi update), normalized `payment_provider_events` và raw-evidence table tách riêng; adapter VNPay 2.1.0 ký/xác minh HMAC-SHA512, amount ×100, merchant/reference/relation/currency/amount verification; PostgreSQL unique fingerprint là idempotency authority. Exact duplicate chỉ tăng receipt count, observation khác cùng TxnRef được giữ. Valid verified success chỉ được đánh dấu `PENDING_S2_03`, không mutate Payment/Booking. Raw payload redact credential, giới hạn 32 KiB và purge sau đúng 180 ngày; normalized event giữ cùng payment history. Generic callback prototype đã bị loại khỏi production surface. Chi tiết tại `docs/vnpay-integration.md`.
- **Verification 2026-09-29:** deterministic adapter/service 5/5; VNPay PostgreSQL integration 5/5; Admin notification regression 4/4; V37 fresh/upgrade migration 9/9; OpenAPI 1/1; full Java 21/PostgreSQL 17/Testcontainers suite 305 tests, 0 failure/error (6 obsolete generic-callback tests disabled); backend package, frontend payment component 1/1 và frontend production build đều PASS. Merchant-approved Sandbox environment variables chưa được cung cấp, vì vậy sandbox contract test chưa chạy.
- **Status:** **IMPLEMENTED; LOCAL FOUNDATION PASS; CLOSURE BLOCKED** chỉ bởi merchant-approved VNPay Sandbox contract test. Local foundation đủ điều kiện bắt đầu S2-03 theo DEC-007 clarification 2026-10-07; real-payment/Pilot release vẫn BLOCKED. Không được đổi S2-02A thành CLOSED chỉ dựa trên public example hoặc test credentials giả.
- **Closure preparation 2026-10-07:** project owner xác nhận chưa có tài khoản/cấu hình merchant Sandbox. Đã xóa disabled generic callback suite và sáu shim; coverage về payment authority/authorization, attempt reuse/new identity, forged-delivery anti-poisoning, unknown evidence và exact raw-purge boundary chuyển sang VNPay suite đang chạy. `VnPayProperties.toString()` redact merchant configuration. `tools/Test-VnPaySandboxReadiness.ps1` và `docs/vnpay-sandbox-closure-runbook.md` chuẩn bị secure-config preflight/real checkout-IPN execution; preflight không phải Sandbox contract evidence. Task giữ closure BLOCKED đến khi có merchant account và execution record thật.
- **Verification 2026-10-07:** full Java 21/PostgreSQL/Testcontainers backend suite 304/304 PASS, 0 failure/error/skipped; VNPay integration 9/9, adapter 5/5 và payment service 1/1 PASS. Adapter unit rerun sau checkout/payment-response diagnostic redaction và backend executable package đều PASS. Secure-config preflight kiểm tra cả missing configuration và synthetic ready configuration, không in credential. Merchant Sandbox contract vẫn NOT EXECUTED.
- **DF-01 · 24/12/2026 · BLOCKED** — [Kiểm tra cục bộ T01–T03](docs/production-execution-log.md#df-01) trên Compose, Spring và PostgreSQL đã bao phủ cấu hình, Return, IPN, phát lại và phân loại. Thiếu hợp đồng, tài khoản, HTTPS đã đăng ký, quyền kết nối và kết quả từ Sandbox merchant. Giữ S2-02A chưa đóng theo DEC-013 và [runbook](docs/vnpay-sandbox-closure-runbook.md).

### S2-03 — Verified online payment tự confirm booking

- **Stage:** 2
- **Task ID:** S2-03
- **Status:** **CLOSED (LOCAL CODE/TEST SCOPE)** ngày 2026-10-07 theo project-owner approval/DEC-007. Full local implementation/validation đã PASS; S2-02A merchant Sandbox closure vẫn pending và real-payment/Pilot release gate vẫn BLOCKED.
- **Tên task:** Atomic paid-to-confirmed transition
- **Mục tiêu:** callback hợp lệ chuyển payment `PAID` và booking `CONFIRMED` trong cùng transaction.
- **Priority:** P0
- **Scope:** consume durable verified-success events từ S2-02A; atomic payment/booking guard và event business-effect claim; duplicate/concurrent event idempotency; không gồm late callback. Local tests dùng synthetic signed observations đi qua adapter/event foundation thật trên PostgreSQL, mock provider delivery chỉ ở test boundary.
- **Acceptance criteria:** không Owner confirmation; invalid callback không đổi state; duplicate trả cùng outcome; payment và booking không lệch nhau.
- **Dependency để triển khai/code-test:** S2-02 CLOSED và S2-02A local foundation PASS (đã đạt). Không yêu cầu S2-02A CLOSED để bắt đầu/completion code-test slice này. **Dependency để release real payments/Pilot:** merchant-approved Sandbox contract PASS, S2-02A CLOSED và các downstream P0/release gates.
- **Files likely affected:** payment callback/application, booking transition service, gateway event repository.
- **Migration impact:** dùng S2-01; gateway-event migration có thể cần riêng.
- **Test cần có:** valid/invalid/duplicate/concurrent/out-of-order synthetic signed callback đi qua durable VNPay foundation, PostgreSQL atomicity/idempotency và rollback injection. Synthetic success phải thỏa full verification trước business effect; không inject PAID hoặc bypass signature trong runtime. Sandbox E2E là release evidence riêng do S2-02A closure/S3-02 giữ.
- **Risk nếu triển khai sai:** confirm unpaid booking hoặc paid booking không được giữ slot đúng.

- **Implementation 2026-10-07:** production IPN commits S2-02A evidence before a separate atomic business transaction. Persisted event UUID drives Event → Attempt → Payment → Booking validation, exact VND/snapshot/references and unchanged active online occupancy/source generation. Locks: day guard → booking → payment → occupancy → event. Existing Payment domain + SYSTEM booking guard, authoritative history, synchronous persisted notifications, V38 completion ledger and APPLIED/ALREADY_APPLIED event finalization commit/rollback together. Exact pending duplicates and a bounded scheduled persisted-evidence worker retry the same processor; distinct same-charge observations remain separate without repeated effects. Failed/late/ineligible/split/missing/released state retains evidence and explicit errors, with no revival/refund/repair. Contract/audit/required-test map: `docs/atomic-paid-to-confirmed.md`.
- **Verification:** orchestration 20/20 + VNPay foundation 9/9; selected regressions 94/94; fresh/representative migration 9/9 + V37→V38 preserved-evidence upgrade 1/1; full clean Java 21/PostgreSQL/Testcontainers backend 325/325, 0 failures/errors/skipped; executable package, OpenAPI 1/1 and diff check PASS. Independent exact/distinct/retry transactions, provider-charge uniqueness, day-lock ordering, history/finalization rollback and durable worker recovery are proven. Frontend tests/build not run because public frontend contract/code is unchanged.
- **Residual:** S2-02A remains IMPLEMENTED/LOCAL FOUNDATION PASS/CLOSURE BLOCKED by merchant Sandbox contract. Local S2-03 does not enable real-payment/Pilot or production policy source. Downstream ownership/dependencies remain unchanged; no next task, credentials, commit or push was started.

### S2-04 — Payment expiration và slot release

- **Stage:** 2
- **Task ID:** S2-04
- **Tên task:** Idempotent expiration job
- **Mục tiêu** — Hết hạn đơn và trả sân an toàn. Không suy ra kết quả thanh toán từ việc đơn đã hết hạn.
- **Priority:** P0
- **Scope:** `expiresAt`, batch/job claim, transition guard, occupancy release, metrics; không xử lý late paid refund.
- **Acceptance criteria:** job rerun an toàn; không expire payment đã paid; release cùng transaction; callback-vs-expiry race có một kết quả theo matrix. Q2 giữ chính xác 10 phút theo thời điểm tạo ban đầu. Kiểm tra hạn trên đường tạo giao dịch, thử lại và áp dụng IPN dù tác vụ quét chưa chạy. T04, T05, T20.
- **Dependency:** S2-02, S1-04, S1-00B, S2-05A, S0-12.
- **Files likely affected:** booking/payment application, scheduler/config, repositories, metrics.
- **Migration** — Giữ mốc thời gian và ràng buộc 10 phút V27. Kiểm tra nhu cầu chỉ mục quét đơn và cấu hình đặt trước riêng của S2-04A.
- **Test cần có:** boundary time, batch retry, concurrent callback/expiry, crash-after-claim.
- **Risk nếu triển khai sai:** giữ slot vô hạn hoặc release booking đã thanh toán.

### S2-05 — Provider-confirmed refund execution

- **Stage:** 2
- **Task ID:** S2-05
- **Tên task:** Refund intent, attempt và acknowledgement
- **Mục tiêu:** chỉ ghi `REFUNDED` sau khi cổng xác nhận hoàn thành công. Phản hồi tiếp nhận chưa đủ.
- **Priority:** P0
- **Scope:** `REFUND_PENDING`; provider call; retry/idempotency; `REFUND_FAILED`/`NEEDS_REVIEW` outcome; amount invariant; không gồm late-callback orchestration.
- **Nghiệm thu Q4** — Theo DEC-002/004, `totalRefundedAmount + reservedRefundAmount <= originalPaidAmount`. Giữ cả yêu cầu chờ, thất bại và cần xem xét còn nghĩa vụ. Khóa khi kiểm tra tổng, không tính trùng lần gửi lại. Chỉ cấp phần quyền lợi còn dư. Phải đối soát khi chưa rõ kết quả. Lưu bằng chứng theo chính sách. T07–08.
- **Dependency:** S2-01, S2-02A, DEC-003/DEC-004.
- **Files likely affected:** refund domain/service/repository, VNPay adapter, worker/outbox, audit/metrics.
- **Migration impact:** dùng S2-01; có thể cần attempt/event tables.
- **Test cần có:** success, reject, timeout-then-success, duplicate retry, concurrent over-refund.
- **Risk nếu triển khai sai:** mất tiền hoặc refund hai lần.

### S2-05A — Cancellation policy, calculation và customer orchestration

- **Stage:** 2
- **Task ID:** S2-05A
- **Tên task:** Versioned cancellation policy và guarded cancellation execution
- **Mục tiêu:** implement trọn S0-14 từ Owner configuration đến backend refund entitlement và customer cancellation.
- **Priority:** P0
- **Scope:** Owner-configurable per-stadium policy; validation/normalization/versioning; mandatory 0h tier; inclusive largest-qualified cutoff; monotonic 0–100%; snapshot integration với S1-00A; VND `HALF_UP`; cumulative target/new refund calculation; reservedRefundAmount theo Q4; customer/Owner pre-start cancellation; atomic booking `CANCELLED` + occupancy release; create refund intent qua S2-05 khi amount > 0.
- **Acceptance criteria:** authoritative versioned policy persistence/configuration/source được implement; Customer chỉ cancel booking của chính mình và foreign booking bị server từ chối; frontend không phải security boundary; exact cutoff đúng; Owner cancellation trước start trả 100% nếu paid; từ `startAt` normal cancel bị từ chối; amount không nhận từ client; zero refund không tạo intent; repeated/concurrent cancel idempotent; booking/occupancy transition atomic; refund cap giữ dưới concurrency. Cutover chỉ enable new fixed-slot production flow sau khi booking creation atomically ghi complete policy snapshot với component provenance `NATIVE`; stadium thiếu policy hợp lệ bị từ chối và database/application enforcement được verify. Q5 áp dụng phiên bản tại thời điểm đặt cả online và tại quầy. Hiển thị số tiền dự kiến, tính lại khi xác nhận và yêu cầu khách duyệt lại nếu thay đổi. T06–07.
- **Dependency:** S1-00A, S1-00B, S1-04, S2-01, S2-02, S2-05.
- **Files likely affected:** cancellation-policy domain/API/repository, booking command/authorization, snapshot assembler, refund integration, owner/customer frontend consumers.
- **Migration impact:** có; versioned policy/tier và booking snapshot support nếu S1-00A chưa đủ.
- **Test cần có:** policy validation/property tests; exact boundary; HALF_UP; snapshot immutability; customer/foreign-customer API auth; Owner timing/100%; zero/partial/full refund; duplicate/concurrent cancel/refund; atomic release rollback; fresh/upgrade migration.
- **Risk nếu triển khai sai:** sai entitlement, IDOR, over-refund hoặc release slot không atomic.

### S2-06 — Late callback recovery

- **Stage:** 2
- **Task ID:** S2-06
- **Tên task:** Auto-refund late paid callback không reclaim slot
- **Mục tiêu:** xử lý payment đến sau cancel/expire theo DEC-002.
- **Priority:** P0
- **Scope:** detect late paid; giữ booking/occupancy released; tạo refund; chuyển review khi refund failed/anomalous.
- **Acceptance criteria:** không tái chiếm slot; refund đi qua S2-05; duplicate late callback idempotent; failure vào đúng `NEEDS_REVIEW` theo matrix. Phân biệt kết quả mới với bản gửi lại của khoản đã thu, kể cả sau hoàn một phần. Không tăng tiền hoàn khi gửi lại. Kết quả khác mã cần đối soát theo lần thử. T09–10.
- **Dependency:** S2-04, S2-05, S2-05A, S0-12.
- **Files likely affected:** payment callback orchestration, refund service, review/alert data.
- **Migration impact:** none ngoài dependency dự kiến.
- **Test cần có:** cancel/expire late paid, slot đã được booking khác chiếm, refund fail/retry, duplicate/concurrent callbacks.
- **Risk nếu triển khai sai:** double booking hoặc ghi refunded khi tiền chưa hoàn.

### S2-07 — System auto-completion

- **Status:** CLOSED (LOCAL CODE/TEST SCOPE) 2026-10-08.
- **Stage:** 2
- **Task ID:** S2-07
- **Tên task:** Idempotent booking completion job
- **Mục tiêu:** system chuyển eligible booking sang `COMPLETED` sau `endAt`.
- **Priority:** P1
- **Scope:** scheduler/worker, canonical time, batch claim, transition guard, metrics; không payout.
- **Acceptance criteria:** chỉ booking còn `CONFIRMED` được complete tại/sau `endAt`; payment `UNPAID/NEEDS_REVIEW`, unresolved refund/recovery/dispute không chặn completion; các issue đó vẫn chặn settlement; rerun không thêm duplicate history/event và `completedAt` là commit time thực tế.
- **Dependency:** S2-02, S1-00B, S0-16.
- **Files likely affected:** booking scheduler/application/repository, configuration, metrics.
- **Migration impact:** có thể cần canonical `end_at` và completion index.
- **Test cần có:** exact boundary, timezone, retry, concurrent manual/system command, completion có từng financial/recovery blocker và settlement vẫn `BLOCKED`.
- **Risk nếu triển khai sai:** payout eligibility sớm hoặc booking không bao giờ complete.
- **Dependency audit:** S2-02 và S1-00B CLOSED; S0-16 DECIDED. Dependency order rút gọn explicitly giữ dependency chi tiết, nên không thêm S2-04/05/06 hoặc Sandbox vào dependency S2-07. Không dùng DEC-007 exception để mở task này.
- **Implementation:** finite configurable scheduler → proxied central transition → sorted existing day guards → booking re-read → occupancy/source-generation validation. Status/completedAt/history/synchronous persisted publication/release cùng một business transaction; actual Clock timestamp, no backdate, no financial writes. Existing Owner canonical completion shares the same boundary for manual/system concurrency; S2-08 mark-paid/remaining surface stays open. V42 adds only bounded retry metadata and completion lookup index.
- **Scope limits:** Payment/refund blockers remain byte-for-byte; no settlement/recovery/dispute persistence exists, so production settlement BLOCKED is not claimed or mocked. S2-09 owns independent blocker/24h-anchor/eligibility evaluation. Terminal S2-03 replay contract remains fail closed (`99`), with immutable ledger and pending distinct evidence retained. Unknown/missing canonical legacy evidence is skipped with reason; no repair/reclaim. Contract and named tests: `docs/system-auto-completion.md`.
- **Historical verification** (see [V42](docs/evidence/s2-07/README.md) for the current run) — final clean targeted 28/28; related regression subset 120/120; full clean backend 347/347 across 58 suites, all 0 failures/errors/skipped (2026-10-07). Fresh/representative and V38 preserved-evidence upgrades 11/11 are included in those counts. Java 21 executable package PASS 2026-10-08; `git diff --check` PASS. Frontend checks not run because frontend/public contract is unchanged. This closure proves the representable model's completion scope; settlement integration, merchant Sandbox and actual-target/Pilot evidence remain downstream.

### S2-08 — Owner mark-paid và manual completion cho offline booking

- **Stage:** 2
- **Task ID:** S2-08
- **Tên task:** Guarded offline payment/completion actions
- **Mục tiêu:** Owner quản lý `UNPAID -> PAID` và complete thủ công đúng phạm vi đã khóa.
- **Priority:** P1
- **Scope:** owner-only object authorization; source guard; after-end guard; reason/reference/audit/idempotency.
- **Acceptance criteria:** online booking không dùng được Owner action; foreign Owner bị từ chối; offline `UNPAID` vẫn có thể complete tại/sau `endAt`; complete trước end bị từ chối; repeated command trả cùng outcome và không nhân audit. Q6 chỉ chủ sân xác nhận thu, hoàn tiền mặt có lưu vết. Báo cáo riêng và loại CASH khỏi số nền tảng phải trả. T11.
- **Dependency:** S1-08, S2-02, S1-00B, S0-12.
- **Files likely affected:** owner payment/booking controllers/services, audit, owner frontend.
- **Migration impact:** none ngoài audit/source fields từ dependencies.
- **Test cần có:** role/object/source/time matrix, repeated/concurrent calls.
- **Risk nếu triển khai sai:** giả thu tiền hoặc complete booking chưa diễn ra.
- **Đối chiếu ngày 23/12/2026** — Đã có API markCashPaid và cơ chế hoàn tất tại quầy dùng chung với S2-07. Kiểm tra nguồn đơn, quyền, ghi lịch sử, giao diện, xác nhận hoàn tiền mặt và tính lặp an toàn trước khi đóng S2-08.

### S2-09 — Settlement ledger và eligibility

- **Stage:** 2
- **Task ID:** S2-09
- **Tên task:** Persist settlement lifecycle và 24h eligibility
- **Mục tiêu:** theo dõi entitlement độc lập với booking/payment và chỉ mở payout khi đủ điều kiện.
- **Priority:** P0
- **Scope:** settlement statuses, anchor, hold, blocker evaluation, remaining amount, immutable transitions/audit; chưa dispatch payout.
- **Acceptance criteria:** cancelled partial-refund dùng original `endAt`; completed dùng actual `completedAt`; payment/recovery/refund/support blocker giữ settlement `BLOCKED` dù booking đã `COMPLETED`; blocker revoke availability trước dispatch; zero entitlement thành `NO_PAYOUT`; không suy luận settlement từ payment status. Q7 phân biệt khoản bị chặn trước quyết toán với điều chỉnh sau chi. Q8 giữ nguyên thời gian chờ 24 giờ, sau đó khoản đủ điều kiện mới được xét vào kỳ tuần. T12.
- **Dependency:** S0-15, S1-00B, S2-01, S2-02, S2-05, S2-05A, S2-07.
- **Files likely affected:** settlement domain/application/repository, booking/refund events, scheduler, audit.
- **Migration impact:** có; settlement table, constraints và eligibility indexes.
- **Test cần có:** anchor/hold boundary, blocker open/resolve, revoke race, zero/partial/full entitlement.
- **Risk nếu triển khai sai:** payout sớm, payout khi refund đang mở hoặc mất Owner entitlement.

### S2-10 — Owner Adjustment Ledger

- **Stage:** 2
- **Task ID:** S2-10
- **Tên task:** Post-payout adjustment và allocation ledger
- **Mục tiêu:** giữ/offset refund liability sau payout mà không rewrite settlement lịch sử.
- **Priority:** P0
- **Scope:** `RESERVED/FINALIZED/RELEASED/NEEDS_REVIEW`; remaining amount; unique refund-owner-booking identity; immutable allocation/compensation.
- **Nghiệm thu Q7 B** — Mỗi khoản hoàn, chủ sân và đơn có tối đa một điều chỉnh. Giữ riêng phần tranh chấp và tiếp tục chi phần khả dụng. Theo dõi số đã giữ qua nhiều kỳ. Khi có kết quả, chỉ bù phần được xác nhận một lần và hoàn trả phần giữ dư vào nguồn chi. Dựng lại số dư từ sổ và kiểm tra T13, T21.
- **Dependency:** S0-15, S2-05, S2-09.
- **Files likely affected:** owner-finance domain/application/repositories, refund integration, audit/recovery.
- **Migration impact:** có; adjustment và adjustment-allocation tables/constraints.
- **Test cần có:** concurrent refund creation, finalize/release/review transitions, allocation uniqueness, ledger rebuild.
- **Risk nếu triển khai sai:** double deduction, Owner mất tiền vĩnh viễn hoặc platform overpay.

### S2-11 — Serialized payout claim và allocation

- **Stage:** 2
- **Task ID:** S2-11
- **Tên công việc** — Tự động quyết toán hằng tuần và phân bổ theo chủ sân.
- **Mục tiêu:** claim settlement và adjustment capacity exactly once trước dispatch.
- **Priority:** P0
- **Phạm vi Q7–8** — Tự chốt theo giờ Việt Nam, một bảng cho mỗi chủ sân và kỳ. Khóa theo chủ sân, phân bổ theo FIFO. Lưu các nguồn, khấu trừ, giữ, giải tỏa và phần chờ chi. Phiên chạy lại hoặc tiếp tục sau sự cố phải dùng cùng bảng. Hệ thống không tự gửi lệnh ngân hàng.
- **Nghiệm thu** — Áp dụng công thức DEC-003 cho từng phần tiền. Mỗi phần chỉ được phân bổ một lần. Không trừ phí cổng vào quyền nhận. Mốc tuần không rút ngắn thời gian chờ 24 giờ. Kỳ có số dư bằng 0 vẫn có bảng và không lập lệnh chuyển 0 đồng. Nếu điều kiện thay đổi trước khi gửi, hủy lệnh chưa gửi, giải phóng phân bổ của lệnh rồi tính và duyệt lại. T13, T21–22.
- **Dependency:** S2-09, S2-10.
- **Files likely affected:** payout domain/service/repositories, settlement/adjustment allocation repositories, batch job.
- **Migration impact:** có; payout item/batch và allocation tables, unique active-allocation constraints.
- **Test cần có:** concurrent Owner claims, FIFO determinism, negative balance carry-forward, pre-dispatch refund race, void/re-evaluate.
- **Risk nếu triển khai sai:** double payout, double deduction hoặc gửi amount cũ sau refund.

### S2-12 — Payout dispatch, failure và reconciliation

- **Stage:** 2
- **Task ID:** S2-12
- **Tên task:** Immutable payout dispatch lifecycle
- **Mục tiêu:** xử lý manual Pilot-0 payout item an toàn qua success, confirmed failure và unknown outcome.
- **Priority:** P0
- **Scope:** `CREATED/PROCESSING/PAID/FAILED/NEEDS_REVIEW/VOIDED`; dispatch boundary; stable idempotency; partial batch success; settlement release/re-evaluation.
- **Acceptance criteria:** processing amount/allocation/reference immutable; `PAID` settles; confirmed `FAILED` terminal và retry bằng item mới; unknown giữ settlement `IN_PAYOUT`; không blind retry; partial batch không rollback item paid. Q8 yêu cầu người lập và người duyệt khác nhau. Chuyển khoản thủ công trong Pilot, đối soát từng khoản bằng chứng từ trước khi ghi PAID. T14, T22.
- **Dependency:** S2-11, payout/bank operating procedure.
- **Files likely affected:** payout application/adapter, reconciliation worker, settlement integration, audit/metrics/admin support.
- **Migration impact:** dùng schema S2-11; có thể cần immutable attempt/provider-event table.
- **Test cần có:** success, confirmed failure, timeout/reconcile success/failure, new-item retry, partial batch, concurrent refund after `PROCESSING`.
- **Risk nếu triển khai sai:** chuyển tiền hai lần, settlement kẹt hoặc mất khả năng điều tra payout.

### S3-01 — Guarded Admin booking recovery

- **Stage:** 3
- **Task ID:** S3-01
- **Tên task:** Admin recovery commands có preview và audit
- **Mục tiêu:** hỗ trợ recovery mà không bypass invariant.
- **Priority:** P0 trước Pilot
- **Scope:** explicit commands theo S0-11; preview; mandatory reason; actor/correlation; payment/refund/occupancy guards; không có arbitrary status setter.
- **Acceptance criteria:** reason bắt buộc; immutable audit; command vi phạm slot/payment/refund bị từ chối; replay idempotent; authorization `ADMIN`. Q9 quy định xem trước, kiểm tra phiên bản khi thi hành và duyệt chéo các can thiệp tài chính thủ công. Cấm trực tiếp gán trạng thái đã thu, đã hoàn hoặc xóa lịch sử. T16.
- **Dependency:** S2-02, S2-05, S2-06, S1-04.
- **Files likely affected:** admin API/application/audit, booking/payment command services, admin frontend.
- **Migration impact:** có thể cần recovery-command/audit correlation table.
- **Test cần có:** allowed/denied command matrix, conflict invariant, duplicate request, audit completeness.
- **Risk nếu triển khai sai:** Admin tạo double booking, sửa sai tiền hoặc mất forensic trail.

### S3-02 — P0 concurrency và recovery gate

- **Stage:** 3
- **Task ID:** S3-02
- **Tên task:** PostgreSQL concurrency/payment/recovery release gate
- **Mục tiêu:** tạo bằng chứng runtime cho toàn bộ invariant trước Pilot.
- **Priority:** P0 gate
- **Scope:** Testcontainers/PostgreSQL; online/offline/block/closure races; callback/expiry/refund/admin races; migration fresh/upgrade.
- **Acceptance criteria:** CI chạy xanh lặp lại; mỗi P0 risk map tới test; exactly-one-success cho overlap; không test bằng H2 thay PostgreSQL.
- **Phụ thuộc** — S1-03..08, S2-03..08, S2-03A, S2-04A, S3-01. Trước Pilot có thu tiền cần thêm S2-02A CLOSED với chứng cứ merchant Sandbox, S2-09..12, các ca T01–22, DF-11/12 và diễn tập theo DEC-008. Nghiệm thu mã nguồn không tự cấp phép phát hành.
- **Files likely affected:** backend integration/concurrency tests, CI workflow, test fixtures/runbook.
- **Migration impact:** none production; test migration verification.
- **Test cần có:** toàn bộ matrix nêu trong scope, stress loop và failure diagnostics.
- **Risk nếu triển khai sai:** false confidence trước Pilot và race chỉ xuất hiện production.

## Dependency order rút gọn

P0 business/design decision gates đã khóa: `DEC-005`, `S0-11`, `S0-12`, `S0-13`, `S0-14`, `S0-15`, `S0-16`.

S0-09 và M0-01 đã CLOSED. Planning/decision blockers tìm thấy bởi S0-10 đã được resolve và formal re-review ngày 2026-09-13 kết luận **GATE OPEN**.

Thứ tự production implementation: `S1-00A -> S1-00B -> S1-01 -> S1-02 -> S1-03 -> S1-04 -> S1-05/S1-06/S1-07`; `S2-01 -> S1-08` đã hoàn tất. Từ BD-01, cả hai luồng tạo đơn đọc chính sách có phiên bản. Không gán chính sách hiện tại cho đơn cũ thiếu nguồn. Luồng hủy và hết hạn vẫn phải nghiệm thu riêng.

Thứ tự sau BD-10 theo DEC-013 dùng S2-02A → S2-03A → S2-05 → S2-05A → S2-04A → S2-04 → S2-06. S2-03 và S2-07 đã đóng trong phạm vi cục bộ, giữ hồi quy cả hai. Xác minh riêng S2-08 trước quyết toán.

S2-07 audit 2026-10-07: nhánh chi tiết `S2-02 + S1-00B + S0-16 -> S2-07` đã đủ prerequisite. Vị trí trong draft rút gọn không thêm dependency S2-04/05/06 hoặc Sandbox; S2-08 vẫn giữ dependency riêng. Đây là đối chiếu dependency hiện hành, không mở rộng DEC-007 exception hoặc đổi financial decision.

Sau S2-05, S2-05A và S2-07 cùng các điều kiện chi tiết bên trên, thực hiện S2-09 → S2-10 → S2-11 → S2-12 → S3-01 → DF-11 → DF-12 → S3-02.

Formal S0-10 re-review đã hoàn tất và cho phép production implementation. `S1-00A` through `S1-08` và `S2-01` đã CLOSED; availability, online/offline create và owner block/closure hiện cùng dùng canonical PostgreSQL occupancy, payment/refund persistence đã tách theo DEC-002. Chỉ tạo đơn khi có chính sách hợp lệ. Đánh giá điều kiện phát hành theo DEC-013. V31 chỉ được activate trên target có `s1_03_ready = true`; không có production/staging activation claim.

## Bổ sung theo DEC-013

Hai công việc P0 dưới đây mở rộng luồng đã có, không ghi đè các kết quả kiểm thử trước đây. Trạng thái ngày 23/12/2026 là **đã chốt thiết kế nghiệp vụ, chưa nghiệm thu triển khai**.

### S2-03A — Q3 · Thanh toán lại và đối soát

- Tận dụng lần thử VNPay và luồng xác nhận S2-03. Giữ một Payment cho một nghĩa vụ online. Lưu từng lần thử có mã riêng và kết quả bất biến. Khóa đơn và Payment khi tạo lần thử, chỉ một lần được mở.
- Chỉ chuyển `FAILED → PENDING` khi lần trước thất bại rõ ràng, đơn còn hạn và còn giữ sân. Timeout và phản hồi mâu thuẫn phải đối soát. Không mở lại đồng hồ thanh toán. Không tự xác nhận qua Return.
- Backend, frontend và QA kiểm tra T02–03, T09–10 cùng S2-04/06, gồm cả kết quả đến muộn của lần trước trong lúc lần sau đang xử lý. Chứng minh DB chống mở trùng khi bấm đồng thời và không ghi đè lịch sử.

### S2-04A — Q2 · Điều kiện nhận đặt trước từng sân

- Dựa trên S1-00B, S1-05 và S1-06. Cho chủ sân chỉnh điều kiện đặt sát giờ và thời gian tối thiểu phải đặt trước của sân mình. Lưu riêng với các mốc hoàn tiền. Không cho sửa thời gian giữ sân. Áp dụng khi xem lịch và kiểm tra lại khi đặt.
- Backend giữ `expiresAt = createdAt + 10 phút`. Thử lại và thay đổi cấu hình chỉ áp dụng theo phạm vi đã chốt tại [YC-02](docs/production-srs.md#yc-02). Không sửa V27 hay các đơn cũ. Ghi quy ước so sánh biên và cách áp dụng cho sân chưa cấu hình trong đặc tả triển khai.
- Kiểm tra T04–05, T20 với hai chủ sân, hai ngưỡng, điều kiện nhận đơn bị thay đổi giữa xem và đặt, nhận lại cùng mã lệnh và thanh toán lại trong khi sân đã ngừng nhận đơn mới.

### Vận hành Q10–11

- QA và vận hành chuẩn bị T17–19 với bản dựng ứng viên, sao lưu hằng ngày kèm nhật ký liên tục, sao chép ngoài máy chủ, khôi phục tách biệt và đối soát. Đo RPO DB 15 phút, RTO dịch vụ 2 giờ và thử dừng từng luồng.
- Hồ sơ mở Pilot ghi khu vực, 1–3 sân, tối đa 50 tài khoản mời, người trực, kênh liên hệ, người có quyền dừng và mở lại. Đánh giá sau 7 ngày hoạt động và kiểm chứng chu kỳ quyết toán tuần trước khi đề nghị mở rộng.
