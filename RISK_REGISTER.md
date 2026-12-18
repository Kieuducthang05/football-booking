# Risk Register của Football Booking

## Phạm vi demo được bổ sung 2026-12-15

DEC-012 cho phép payment/refund mock để hoàn thiện booking cho báo cáo. [BD-01..10](docs/booking-demo-implementation-plan.md) xử lý policy/create/cancel/expiry/completion và kiểm thử; chưa task implementation nào được hoàn thành trong lượt cập nhật tài liệu. [DF-01..12](docs/booking-demo-deferred-work.md) giữ nguyên phần rủi ro chưa xử lý cho tiền thật.

| Risk mới | Trạng thái | Biện pháp và gate |
|---|---|---|
| DR-01: Mock bị bật trên dữ liệu/môi trường có tiền thật | OPEN — phải chặn trước DEMO_READY | Profile + flag + DB marker, provenance MOCK, startup-negative tests, không gọi network merchant; BD-02, DT-06/07/30 |
| DR-02: Demo PASS bị hiểu nhầm là payment/refund thật đã hoàn thành | OPEN | UI/runbook gắn nhãn mock, evidence tách riêng, không tự đóng task production; BD-09/10 + DF-01..12 |
| DR-03: Bỏ guard/policy/release hoặc intercept API để làm demo có vẻ chạy | OPEN | Backend/PostgreSQL thật, đủ snapshot/policy, atomic lifecycle, real-stack E2E và concurrency/rollback tests; DT-01..32 |
| DR-04: Mất việc hoãn hoặc ghi đè thay đổi S2-07 hiện có | OPEN | Không reset worktree; execution log có revision/diff và mapping task gốc; deferred ledger có điều kiện tiếp tục |

Các risk production bên dưới giữ nguyên cho đến khi có evidence đạt AC gốc; approval mock không giải quyết merchant Sandbox, reconciliation, settlement hoặc ops readiness.

Thang đánh giá: Impact và Likelihood từ 1 đến 5; Score = Impact × Likelihood. P0 là rủi ro có thể làm mất booking, sai tiền hoặc mất khả năng vận hành.

| ID | Risk | Stage | I | L | Score | Mức | Bằng chứng hiện tại | Mitigation và gate | Owner đề xuất |
|---|---|---:|---:|---:|---:|---|---|---|---|
| R-001 | Money flow đã khóa ở mức Pilot 0 nhưng schema/settlement detail chưa triển khai | 0/2 | 5 | 3 | 15 | P0 | DEC-003/S0-15 đã khóa arithmetic, hold và payout lifecycle; schema vẫn chỉ có `amount` | Implement ledger/amount fields, settlement/payout allocation và concurrency tests | Backend/data |
| R-002 | Booking state machine trong code chưa phản ánh quyết định mới | 0/1/2 | 5 | 1 | 5 | P0 residual | S2-02 CLOSED: exact transition allow-list, actor/source/time/payment guards và single mutation boundary đã có; new flow không còn đi qua Owner confirm; legacy confirm/reject fail closed. Scheduler/provider/release orchestration chưa nằm trong slice | S2-02A/S2-03/S2-04/S2-05A/S2-07/S2-08 phải gọi cùng guard trong transaction nghiệp vụ | Backend |
| R-003 | Refund được ghi `REFUNDED` mà chưa có provider execution/ack | 2 | 5 | 2 | 10 | P0 residual | S2-01 CLOSED: refund là ledger riêng, intent bắt đầu `REFUND_PENDING`; domain/DB cấm `REFUNDED` thiếu acknowledgement/evidence và không persist `NONE`. Provider execution/retry chưa tồn tại | S2-02A/S2-05 phải thêm provider adapter, durable event, retry/reconcile và sandbox evidence; không gọi là success trước ack | Backend/payment |
| R-004 | Late paid callback ghi refunded trước provider acknowledgement | 2 | 5 | 2 | 10 | P0 residual | S2-01 đã bỏ payment-level immediate refund: late `PAID` giữ payment `PAID` và tạo refund `REFUND_PENDING`; booking flow đầy đủ/callback races chưa cut over | S2-04/S2-06 orchestration và S2-05 provider ack/retry; `NEEDS_REVIEW` cho exception | Backend/payment |
| R-005 | Chưa có expiration scheduler/state transition | 2 | 5 | 3 | 15 | P0 | S1-00B đã persist `expiresAt = createdAt + 10 phút` và test boundary `now >= expiresAt`; scheduler, atomic occupancy release và callback/expiry race vẫn chưa implement | Implement idempotent scheduler, atomic release, metrics và callback/expiry race tests | Backend |
| R-006 | Production paths chưa cut over hoàn toàn sang unified occupancy | 1 | 5 | 1 | 5 | P0 residual | S1-06/S1-07/S1-08 CLOSED: availability, online/offline create và owner block/closure dùng canonical ledger/unified transaction; online-vs-offline exactly-one-success, exact/range conflicts, authorization, rollback và legacy/quarantine protection pass. Online endpoint vẫn fail closed chờ policy; actual target chưa có activation evidence | Implement policy source tại S2-05A; cut over release/expiry/cancel lifecycle theo S2 tasks; verify `s1_03_ready=true` trên actual target trước activation | Backend/data |
| R-007 | Offline/cash flow có thể bị bypass actor, source hoặc payment guard | 1/3 | 5 | 1 | 5 | Mitigated; residual S2-08 | S1-08 CLOSED: chỉ Owner tạo registered-customer offline booking; backend authority tạo `CONFIRMED` + `CASH/UNPAID` + `OFFLINE_BOOKING` occupancy/audit atomically; customer CASH bị 403; UI và PostgreSQL race/rollback evidence pass | S2-08 thêm guarded `UNPAID -> PAID` và completion source/time/idempotency guards; không mở customer cash path | Backend/frontend |
| R-008 | Booking snapshot foundation có thể thiếu authority tại policy cutover | 1/2 | 4 | 2 | 8 | P0 residual | S1-00A CLOSED 2026-09-14: immutable price/gross/VND, normalized policy snapshot shape, independent provenance, V26 backfill/guards và 167/167 suite đã có; current policy component chủ đích là `LEGACY_UNKNOWN` vì chưa có source | S2-05A cung cấp versioned policy source; cutover bắt buộc complete `NATIVE` policy snapshot và từ chối stadium thiếu valid policy | Backend/data |
| R-009 | Cancellation policy đã khóa ở mức business nhưng chưa có model/implementation | 0/2 | 5 | 4 | 20 | P0 | DEC-004/S0-14 đã khóa per-stadium snapshot, tier validation và refund rules; code chỉ xét status | Implement versioned policy/snapshot và boundary/race tests | Backend/data |
| R-010 | Chưa enforce cumulative partial-refund invariant dưới concurrency | 2 | 5 | 3 | 15 | P0 residual | S2-01 có refund ledger, positive whole-VND amount, per-row `amount <= original_paid_amount` và optimistic version; chưa serialize tổng `REFUNDED + REFUND_PENDING` | S2-05 lock payment, reserve cumulative amount atomically và chạy multi-connection over-refund tests | Backend/data |
| R-011 | Không có reconciliation và admin money recovery | 2/3 | 5 | 4 | 20 | P0 | Không thấy reconcile job/report/recheck command | Durable provider events, scheduled/manual reconcile, guarded recovery | Backend/admin |
| R-012 | Java/Docker/PostgreSQL runtime baseline có thể regress | 0/5 | 4 | 1 | 4 | P1 residual | Resolved 2026-09-13: Java/Maven 21, Docker Client/Server 28.0.4, Testcontainers smoke, PostgreSQL 17.10 migrations, `btree_gist`/GiST và current concurrency đều có runtime PASS | Giữ Java 21/Testcontainers gate trong CI và link evidence mỗi release; không suy rộng current constraint thành S0-13 implementation | Dev/CI |
| R-013 | Maven wrapper lỗi trên Windows | 0/5 | 3 | 4 | 12 | P1 | `mvnw.cmd test` lỗi; Maven cài sẵn package được | Sửa/regen wrapper có kiểm soát; CI dùng wrapper và pin version | Dev/CI |
| R-014 | Gateway contract chưa được chứng minh trên merchant VNPay Sandbox | 2 | 5 | 3 | 15 | P0 release blocker | S2-02A local foundation PASS; merchant-approved sandbox credentials/network chưa có. Project-owner approval 2026-10-07 cho phép S2-03 local code/test trong lúc chờ Sandbox | Merchant-approved Sandbox checkout + IPN contract PASS để đóng S2-02A, bắt buộc trước real-payment/Pilot activation và kiểm tra tại S3-02; synthetic tests không đóng risk này | Backend/payment |
| R-015 | Provider identity/merchant verification sai có thể chấp nhận callback giả | 1 | 5 | 2 | 10 | P0 residual | S2-02A verify signature, merchant fingerprint, immutable attempt/TxnRef, booking-payment relation, currency và exact amount; PostgreSQL VNPay suite 9/9 PASS ngày 2026-10-07; S2-03 local tests phải đi qua full verification rồi mới apply business effect | Giữ full verification cho synthetic/local tests; chạy merchant-approved Sandbox callback contract trước S2-02A closure và real-payment/Pilot activation | Backend/payment |
| R-016 | Recovery command có thể phá invariant nếu làm ad hoc | 3 | 5 | 3 | 15 | P0 | Chưa có preview/guard/reason/correlation workflow | Command handlers có dry-run, guard, immutable audit và dual review cho tiền | Admin/backend |
| R-017 | Backup có script nhưng chưa có restore evidence | 3/5 | 5 | 3 | 15 | P0 | Runbook tồn tại; chưa có timestamp/checksum/RPO/RTO từ drill | Restore isolated env, smoke test, record evidence và remediation | Ops |
| R-018 | Alert tập trung chat, chưa bao phủ booking/payment P0 | 3/4 | 5 | 4 | 20 | P0 | Metrics/alert gợi ý chủ yếu chat/readiness | Tối thiểu 7 alert booking/payment/refund/expiry/reconcile/backup/5xx | Ops/backend |
| R-019 | Single-replica in-memory realtime bị scale nhầm | 4–7 | 3 | 3 | 9 | P1 | Deploy doc nêu simple broker/presence in-memory | Giữ one replica đến khi có ADR/bằng chứng; PostgreSQL không phụ thuộc realtime | Ops |
| R-020 | Canonical-time foundation có thể regress hoặc bị downstream bypass | 1/2 | 4 | 1 | 4 | P1 residual | S1-00B CLOSED 2026-09-14: V27/V28, immutable `Instant`/`TIMESTAMPTZ`, HCM derivation, expiry/lifecycle timestamps, injected `Clock`, legacy provenance and 172/172 suite all pass | Giữ canonical fields/Clock làm source of truth trong occupancy, expiry, cancellation, completion và settlement tasks; duy trì timezone/boundary tests | Backend/data |
| R-021 | Audit history thiếu correlation/reference cho mọi transition | 0/2 | 4 | 1 | 4 | P1 residual | S2-02/V36 đã thêm booking actor/source/reason/correlation; S2-02A/V37 thêm immutable attempt/reference và normalized provider-event timeline. Unified recovery view chưa có | S3-01 hợp nhất booking/payment/provider recovery timeline | Backend/admin |
| R-022 | Default admin credentials nguy hiểm nếu cấu hình sai | 5 | 5 | 2 | 10 | P1 | `application.yml` có default email/password dễ đoán | Production profile fail-fast, no password default, secret rotation test | Security/ops |
| R-023 | Mocked Playwright chưa xanh mặc định và không chứng minh payment sandbox | 2/4 | 4 | 3 | 12 | P1 residual | Customer assertion obsolete đã phân loại; owner test body pass trên prebuilt preview, stall do web-server startup; cả hai intercept toàn bộ API | Cập nhật obsolete assertions cùng downstream behavior task; ổn định web-server startup; thêm real backend/PostgreSQL và VNPay sandbox E2E | QA/backend/frontend |
| R-024 | Dirty worktree có thể làm lẫn scope hoặc ghi đè thay đổi đang có | 0 | 3 | 2 | 6 | P1 residual | Re-review thấy các planning docs và test-boundary fix M0-01 đang modified/untracked; không còn bằng chứng hiện hành cho mô tả cũ về workflow deletion | Không reset/ghi đè; review diff và tách đúng scope khi commit | Repository owner |
| R-025 | Full backend suite có deterministic lazy-loading integration error | 0/5 | 2 | 1 | 2 | P1 resolved | CLOSED 2026-09-13 bởi M0-01: test giữ detached `Stadium` sau Spring Data repository transaction rồi đọc collection `evidences` LAZY; assertion reload/read nay chạy trong `TransactionTemplate` cục bộ. Targeted 1/1, Stadium 29/29 và full suite 160/160 đều PASS, 0 failure/error/skipped | Giữ association LAZY và DTO mapping trong application transaction; không EAGER/OSIV/skip. Duy trì full-suite CI gate | Backend/QA |
| R-026 | Formal backlog có thể mất ownership/dependency của P0 invariant | 0/1/2 | 5 | 1 | 5 | P1 resolved | Formal S0-10 re-review 2026-09-13 xác nhận S1-00A/S1-00B/S2-02A/S2-05A, S2-01 → S1-08 và traceability A–O đầy đủ | Giữ A–O/AC/test/merge-gate mapping khi thay đổi backlog; re-review nếu graph đổi materially | Product/backend/data/QA |
| R-027 | Raw provider-event retention hoặc access có thể làm lộ dữ liệu nhạy cảm | 0/2 | 3 | 1 | 3 | P1 mitigated | Resolution 2026-09-29: normalized evidence giữ cùng history; raw redact credential, giới hạn 32 KiB, chỉ audit/reconciliation và purge đúng 180 ngày; secret không persist/log | Xác nhận production access control/cleanup metrics tại Pilot gate | Product/security/ops |

## S0-14 decision update

- **R-009 remains open as implementation risk, decision blocker closed:** cancellation policy đã khóa inclusive tier `remainingTime >= cutoff`, mandatory zero tier, monotonic percentage, immutable booking snapshot, pre-`startAt` normal cancellation và Owner-caused 100% refund. Code hiện chưa enforce.
- **R-010 remains open as residual implementation risk, decision blocker closed:** S2-01 đã có refund ledger và per-row amount constraints; mọi refund intent vẫn phải giữ `totalRefundedAmount + activeRefundPendingAmount <= originalPaidAmount` bằng serialized application boundary tại S2-05.
- **Payment-cancellation coupling persistence mitigated by S2-01:** booking cancel/expire không còn đổi payment `PENDING` thành payment-level `CANCELLED`; late `PAID` tạo refund intent riêng. Scheduler/callback order matrix và atomic occupancy orchestration vẫn thuộc S2-04/S2-06.

## S0-15 decision update

- **R-001 decision blocker closed, implementation risk remains:** integer VND, `HALF_UP`, platform fee 0, gateway fee expense, receivable/refund reserve và hold 24 giờ đã khóa; schema hiện chưa persist/reconstruct các đại lượng này.
- **Double-deduction/double-payout risk:** Owner Adjustment Ledger là source of truth; cached negative balance không được deduct lần hai. Payout claim phải serialize theo Owner và allocation phải unique/idempotent.
- **Unknown payout risk:** payout `NEEDS_REVIEW` giữ settlement `IN_PAYOUT`; không retry hoặc reuse item. `FAILED`/`VOIDED` release allocations rồi re-evaluate; retry tạo item mới sau recompute.
- **Post-payout refund risk:** refund obligation sau dispatch phải tạo adjustment riêng; không rollback `SETTLED`, không mutate payout `PAID`, và không vượt phần đã payout cho Owner.

## S0-16 decision update

- **R-020 foundation mitigated by S1-00B:** canonical business zone, absolute timestamps, fixed-slot derivation, half-open boundary, expiry foundation và injectable `Clock` đã được implement/test. Residual risk là downstream worker/occupancy/state-machine code bypass canonical fields.
- **Completion/settlement coupling risk:** financial or recovery issue không chặn `CONFIRMED -> COMPLETED` sau `endAt`, nhưng phải atomically/durably khiến settlement `BLOCKED`; test cần chứng minh không có cửa sổ `AVAILABLE_FOR_PAYOUT` sai.
- **Legacy overlap risk:** legacy active booking phải tiếp tục giữ sân. Range xác định được chặn mọi slot overlap; range không xác định phải fail closed theo `field + bookingDate` hoặc giữ flow disabled cho phạm vi dữ liệu chưa xác định. Không được enable constraint/write path mới trước preflight và manual-resolution gate.

## S0-13 design update

- **R-006 database enforcement implemented, cutover risk remains:** Option C canonical occupancy ledger đã được chọn. V31 cài named partial unique exact-key và named GiST cross-source/full-day/legacy exclusion chỉ sau strict readiness gate.
- **S1-01 foundation implemented 2026-09-15:** V29 tạo day guard, immutable occupancy lifecycle/history, six source types, generated `[start,end)` `TSTZRANGE`, composite plan/template ownership FKs, expand-compatible booking/override references và durable legacy quarantine mapping. Deferred constraint triggers từ chối orphan/source mismatch và active/inactive drift tại commit.
- **Cross-table drift risk:** domain detail phải có mandatory occupancy reference và deferred commit-time consistency validation; release và domain state transition cùng transaction. Chỉ convention ở service layer không đủ.
- **Residual migration/conflict risk:** V30 liên kết conflicting legacy rows với `LEGACY_QUARANTINE` protection, giữ unknown scope closed và persist coverage/count/checksum/readiness. V31 yêu cầu `s1_03_ready=true` và live evidence sạch trên từng target, nếu không rollback trước mọi enforcement DDL. Domain reference vẫn nullable trong expand phase; không được suy test fixture ready thành production target ready.
- **Operational contention/deadlock risk:** day guard được lock theo `(field_id,booking_date)` tăng dần; downstream payment paths phải giữ order `day guard -> booking -> payment/refund -> occupancy`. Constraint vẫn là correctness layer khi pre-check/Redis sai.

## S0-09 baseline update

- **Traceability coverage complete:** các invariant A–O đều có current implementation/test classification, missing-test layer và downstream owner trong `docs/p0-test-traceability.md`.
- **R-012 P0 gate resolved:** Java 21, Docker/Testcontainers, PostgreSQL 17.10 smoke/migrations, `btree_gist`/GiST và current online concurrency đều PASS. Residual risk là CI/runtime regression và không được hiểu nhầm là S0-13 đã implement.
- **R-023 downgraded to residual P1:** customer failure là obsolete route assertion; owner stall là web-server build/startup issue và test body pass trên prebuilt preview. Mocked Playwright vẫn không phải real backend/provider evidence.
- **R-025 opened as P1 maintenance risk tại thời điểm S0-09:** full suite có một deterministic lazy-loading integration error đã giải thích; risk này sau đó được đóng bởi M0-01 với full-suite 160/160.
- **Obsolete-test risk:** nhiều test runtime đang xanh nhưng assert `PENDING_CONFIRMATION`, Owner confirm online, future manual complete, DB-only `REFUNDED` và customer cash flow. Chỉ cập nhật cùng behavioral implementation task, không sửa riêng để làm baseline xanh.

## S0-10 initial formal gate update — historical

- **Historical result trước blocker resolution: BLOCKED.** S0-13 occupancy design và runtime database capability đạt design gate, nhưng formal traceability/backlog gate lúc đó chưa đạt.
- **R-008 tại thời điểm formal review là decision blocker:** DEC-005 khi đó chưa khóa snapshot/provenance. Resolution update bên dưới đã đóng decision blocker; implementation risk vẫn mở.
- **R-026 được mở tại formal review:** khi đó cancellation, VNPay và canonical time chưa có owner đúng và S1-08 còn dependency inversion. Resolution update bên dưới đã sửa planning gap này.
- **R-025 formal disposition tại initial review: blocks gate opening (A), dù severity vẫn P1.** Downstream DoD yêu cầu full backend suite; baseline 159/160 khi đó làm mất tín hiệu merge rõ ràng. M0-01 sau đó đã đóng risk và formal re-review đã chấp nhận 160/160 làm gate evidence.
- **R-023 không block Stage 1:** mocked Playwright không phải cross-stack evidence; harness/assertion maintenance phải đi cùng frontend slice liên quan và real PostgreSQL/provider E2E vẫn là downstream merge/release evidence.

## S0-10 blocker resolution update

- **DEC-005 decision blocker closed 2026-09-13:** authoritative snapshot list, immutability và `NATIVE/LEGACY_EXACT/LEGACY_DERIVED_EXACT/LEGACY_UNKNOWN` đã khóa. R-008 vẫn mở là implementation risk và thuộc S1-00A.
- **R-026 planning gap mitigated:** S1-00A sở hữu snapshot, S1-00B sở hữu canonical timestamps, S2-02A sở hữu VNPay foundation, S2-05A sở hữu cancellation/customer authorization; S1-08 nay phụ thuộc S2-01. Traceability A–O đã remap và mỗi task có AC/test/merge gate.
- **R-025 resolved 2026-09-13:** M0-01 sửa đúng test transaction boundary; targeted test đã pass qua ba independent runs (isolated, Stadium group, full suite), Stadium group 29/29 và Java 21/PostgreSQL/Testcontainers full suite 160/160. Không đổi production code, mapping, migration hoặc business behavior.
- **Prerequisites complete:** planning blockers và M0-01 đã resolved; formal re-review sau đó được ghi ở phần dưới.

## S0-10 formal re-review update — current

- **Gate status 2026-09-13: OPEN.** Không còn unresolved P0 business/architecture/traceability/dependency blocker; production implementation được phép bắt đầu theo backlog.
- **R-026 resolved:** A–O đều có accepted decision/design, implementation owner, AC, required test layer và merge gate; S1-08 phụ thuộc S2-01.
- **First implementation task:** S1-00A. Gate mở không đóng các P0 implementation risks và không phải Pilot authorization.
- **R-023 remains P1 residual/non-blocking:** mocked Playwright không được dùng làm cross-stack/provider evidence.
- **R-027 tracked:** raw provider-event retention phải được chốt trước destructive retention job/Pilot, nhưng không tạo ambiguity cho S1-00A hoặc target payment state semantics.

## S1-00A implementation update

- **R-008 foundation mitigated 2026-09-14:** V26 bổ sung immutable whole-VND `bookingPrice/grossAmount/currency`, normalized cancellation-policy snapshot tiers/version, và provenance độc lập cho financial/policy. New booking price được resolve server-side và ghi `NATIVE` atomically.
- **Legacy handling:** exact historical whole-VND `total_price` được copy thành `LEGACY_EXACT`; fractional/insufficient evidence giữ legacy columns readable và component mới là `LEGACY_UNKNOWN`. Migration không đọc current field price hoặc fabricate current/default policy.
- **Fail-closed evidence:** payment creation kiểm tra financial provenance cần thiết; financial `LEGACY_UNKNOWN` trả `BOOKING_FINANCIAL_SNAPSHOT_REQUIRES_REVIEW`. Policy unknown không làm mất authoritative financial operation.
- **Residual gate:** S1-00A không đóng final DEC-005 mandatory-policy-write invariant. R-008 residual cùng R-009 chỉ được giảm tiếp khi S2-05A cung cấp source/version/config và cutover enforce complete `NATIVE` policy snapshot.
- **Verification:** targeted 19/19, migration 5/5, full Java 21/PostgreSQL 17/Testcontainers 167/167 và package đều PASS.

## S1-00B implementation update

- **R-020 foundation mitigated 2026-09-14:** V27/V28 bổ sung immutable `startAt/endAt`, conditional `expiresAt`, actual `completedAt/cancelledAt`, temporal provenance và audited derivation rule/version bằng PostgreSQL `TIMESTAMPTZ`.
- **Deterministic resolution/backfill:** new fixed slots resolve in `Asia/Ho_Chi_Minh` independently of JVM/database session timezone. Legacy local ranges derive only when exactly one HCM offset exists and the range is valid; gaps, overlaps, missing or invalid evidence remain `LEGACY_UNKNOWN` without fabricated instants.
- **Clock/API evidence:** booking, cancellation, owner completion and payment-driven transitions share injected `Clock` instants with history; API/OpenAPI expose additive ISO-8601 canonical fields while legacy local fields remain compatible.
- **Residual scope:** R-005 remains P0 until expiry scheduler/atomic release/race behavior exists. R-006 remains P0 until unified occupancy consumes canonical ranges; payment/refund/cancellation/completion/settlement orchestration remains with the named downstream tasks.
- **Verification:** targeted 28/28, migration 6/6 on PostgreSQL 17.10, full Java 21/Testcontainers 172/172, package, frontend 97/97 and frontend build 446 modules all PASS.

## S1-01 implementation update

- **R-006 foundation mitigated 2026-09-15:** V29 và occupancy domain/repository mappings đã implement persistence shape của DEC-010 mà không đổi production behavior.
- **Database evidence:** occupancy integration 7/7 kiểm tra foundation, direct unique/GiST rejection, adjacency, released-row coexistence và online-vs-owner-block race một winner. Fresh/upgrade migration 7/7 kiểm tra ready=true activation và `3:3:3:false` rollback/no mutation; full suite 183/183 PASS trên PostgreSQL 17.11/Testcontainers.
- **R-006 S1-04 mitigation CLOSED 2026-09-17:** V32 giữ immutable source attribution qua nhiều generation; unified boundary serialize bằng sorted day guards và atomic reserve/release/replace. Migration 8/8, command PostgreSQL 10/10 và full backend 198/198 pass. R-006 vẫn P0 vì S1-06/S1-07 chưa cut over legacy production services, actual-target readiness chưa được đánh giá và không có production/staging activation claim.
- **R-006 S1-05 read mitigation CLOSED 2026-09-17:** production field/stadium availability không còn đọc booking-only truth; configured fixed slots được anti-join với active canonical ranges. Six-source/full-day/legacy/quarantine, orphan restrictive override, half-open boundary, release/replace transaction visibility và plan evidence pass; full backend 205/205. Risk vẫn P0 cho đến S1-06/S1-07 writer cutover và actual-target readiness.
- **R-006 S1-06 online-write mitigation CLOSED 2026-09-18:** online create dùng unified transaction và mandatory canonical reference; exact/range race, block/closure/quarantine, rollback trước/sau occupancy và replay đều pass. Risk giảm còn residual cho S1-07/S1-08, S2-05A policy enablement và actual-target readiness; không có production/staging activation claim.
- **R-006 S1-07 owner-override mitigation CLOSED 2026-09-18:** owner block/closure reserve/replace/release dùng unified transaction, persisted object authorization và sorted day locks. V34 tombstone giữ immutable V32 history; block-vs-book one-winner, closure/full-day/legacy/quarantine conflict, update/delete race, delete idempotency/rollback và availability đều có PostgreSQL evidence. S2-01 prerequisite đã CLOSED; risk vẫn P0 residual cho offline S1-08, S2-05A policy enablement và actual-target readiness; không có production/staging activation claim.
- **R-006/R-007 S1-08 mitigation CLOSED 2026-09-21:** owner-only offline create dùng day guard → field/customer re-read → backend slot/price resolve → booking/payment/occupancy/history/event trong một transaction. Online-vs-offline race exactly one success; payment/post-occupancy failure rollback toàn graph; block/closure/legacy-quarantine và foreign-owner/customer paths fail closed. R-006 vẫn P0 residual cho lifecycle releases, S2-05A policy enablement và actual-target readiness; R-007 create risk đã mitigated nhưng mark-paid/completion guard vẫn thuộc S2-08.

## S2-01 implementation update

- **R-003/R-004 persistence mitigation CLOSED 2026-09-20:** V35 tách payment/refund lifecycle, cấm refund success thiếu evidence, giữ legacy evidence fail closed và không còn ghi payment `REFUNDED/CANCELLED` trong write path. Provider execution/reconcile và callback ordering vẫn là residual P0 của S2-02A/S2-05/S2-06.
- **R-010 partial mitigation:** refund có amount/original amount, whole-VND bounds và optimistic version. Aggregate cap dưới concurrent intents chưa được tuyên bố hoàn thành; S2-05 phải lock payment và chứng minh one-winner bằng independent connections.
- **Migration risk:** V35 additive; legacy refund columns giữ nguyên. Exact legacy refunded rows thành payment `PAID` + refund `NEEDS_REVIEW`; ambiguous amount/cancelled rows thành payment `NEEDS_REVIEW`. Multiple historical finalized payments trên cùng booking được giữ, không bị unique index làm mất lịch sử.

## S2-02 implementation update

- **R-002 mitigation CLOSED 2026-09-23:** `BookingTransitionPolicy` khóa 5 pair hợp lệ và guard actor/source/identity/canonical time/payment evidence; `BookingTransitionService` là existing-booking mutation boundary. Owner confirm/reject legacy và mọi terminal revival fail closed.
- **R-021 booking-audit mitigation:** V36 thêm actor/source/correlation, cho system actor không cần user, dùng `old_status = NULL` cho initial state và không backfill metadata giả. `NOT VALID` checks giữ legacy rows nhưng reject mọi insert mới thiếu audit metadata.
- **Atomicity evidence:** invalid guard không mutate; PostgreSQL trigger cưỡng bức history insert failure chứng minh booking status/timestamp rollback. Customer/Owner object authorization giữ non-disclosing 404/403 behavior.
- **R-006 impact:** S2-02 không tuyên bố lifecycle release đã cut over. Guard chặn direct cancellation/Owner completion khi booking có canonical occupancy, nên không tạo thêm state/occupancy drift; residual release/expiry/cancel cutover vẫn thuộc S2-05A/S2-04/S2-08 và actual-target activation evidence vẫn còn mở.
- **Residual:** S2-02 không bật scheduler, VNPay adapter, callback orchestration, cancellation policy/refund hoặc occupancy release. Direct canonical cancellation/completion fail closed cho đến S2-05A/S2-08 orchestration; expiry/system completion/release và Admin recovery vẫn thuộc các task đã định danh.

## S2-03 local implementation update — 2026-10-07

- **R-002/R-015 normal-flow mitigation:** production IPN consumes persisted verified evidence through Event → Attempt → Payment → Booking, rechecks exact whole-VND/snapshot/merchant/reference/relation and active online occupancy, then atomically commits Payment PAID, guarded Booking CONFIRMED, SYSTEM history, persisted notifications and technical completion. V38 and PostgreSQL aggregate locks prevent repeated exact/distinct same-charge effects; source observations remain separate and immutable.
- **Atomicity/idempotency evidence:** S2-03 PostgreSQL orchestration 20/20 and VNPay foundation 9/9 PASS, including independent exact/distinct/retry races, cross-payment provider-charge uniqueness, day-before-booking lock proof, trigger-injected history/finalization rollback, worker recovery after ingestion-only commit, mismatch/security/Return and unchanged occupancy. Final full-suite/package evidence is recorded in CURRENT_STATE.md.
- **R-004/R-006 residual:** terminal/legacy/ineligible or split state, missing/released occupancy and different charge on finalized payment keep pending evidence and explicit failure codes. They do not revive/reclaim, independently mark PAID or create refund. Financial/recovery handling remains S2-06/S3-01; release/expiry/policy tasks remain unchanged.
- **Retry/operational residual:** the persisted-evidence worker retries eligible pending rows in bounded batches, preserves errors and rotates failed attempts; permanently ineligible rows remain visible pending downstream handling. Alerting/operational triage remains R-018/S3-02. No QueryDr/reconciliation subsystem is added.
- **R-014 remains P0 release blocker:** S2-02A Sandbox closure is still pending. Local S2-03 success does not open real-payment/Pilot gate, configure merchant credentials or establish actual-target migration readiness. Production online-create policy gate remains closed until S2-05A.

## S2-07 local closure update — 2026-10-08

- **Dependency audit:** S2-02, S1-00B và S0-16 là dependency chi tiết và đều CLOSED/Accepted. Reduced diagram giữ dependency từng task; không thêm S2-04/05/06 hoặc sử dụng DEC-007 exception.
- **R-002/R-006/R-020 completion mitigation:** bounded scheduler calls central guard with existing sorted day locks → booking re-read → occupancy/generation validation. CONFIRMED-only, canonical now >= endAt; actual transition timestamp/history/synchronous persisted notifications/release commit atomically. Rerun and concurrent workers/manual commands preserve one committed history/publication/release and immutable source history; no legacy repair/reclaim.
- **R-007 partial integration:** existing canonical Owner completion shares the same atomic boundary and checks CASH plus OFFLINE/legacy source, time, ownership and replay. A CASH row cannot authorize manual completion of ONLINE_BOOKING. S2-08 mark-paid and remaining surface remain open.
- **R-018 observation/retry:** V39 technical attempts rotate skipped/failed rows behind unattempted work; finite configurable batch and cadence, bounded business and metadata lock waits, completed/skipped/retry/failure counters and fixed reason logs. Operational alert thresholds/runbooks and actual-target monitoring still belong to Stage 3.
- **R-001/R-003/R-004/R-015 financial and replay residual:** completion does not alter payment/refund/normal online completion ledger. Exact signed VNPay duplicate after completion remains fail closed (`99`); distinct same-charge evidence remains pending with explicit failure. Existing payment retry can keep retrying these terminal observations until downstream review. No acknowledgment contract/financial policy change is introduced.
- **Evidence limit:** settlement/recovery/dispute persistence does not exist. Preserving representable payment/refund blockers is demonstrated on PostgreSQL; production settlement BLOCKED/24h eligibility/dispatch revocation is **not implemented or claimed**. S2-09 must independently re-read blockers and use actual completedAt; no mocked settlement proof. Merchant Sandbox, cancellation-policy enablement and actual-target/Pilot gates remain unchanged.
- **Migration:** V39 adds attempts/index only; V38 applied payment ledger/observations/raw evidence and unknown legacy time are preserved. Fresh/representative and preserved-evidence upgrades pass 11/11, included in regression/full counts.
- **Executed closure evidence:** S2-07 CLOSED (LOCAL CODE/TEST SCOPE); final clean targeted 28/28, related regression subset 120/120, full clean backend 347/347 across 58 suites (0 failures/errors/skipped); Java 21 executable package PASS 2026-10-08. This closes the tested completion mitigation only; financial, operational and real-payment/Pilot residuals above remain open. Details: CURRENT_STATE.md and docs/p0-test-traceability.md.

## Top risks cần xử lý trước mọi giao dịch thật

1. R-001, R-002, R-003, R-004, R-005: money/state/refund/expiry.
2. R-006, R-007, R-008: reservation integrity, offline booking và snapshot.
3. R-009, R-010, R-011: cancellation/refundable amount/reconciliation.
4. R-014, R-015: gateway thật và merchant/provider identity.
5. R-016, R-017, R-018: recovery, restore và alert.

## Cách cập nhật

- Mỗi task phải ghi risk IDs bị giảm hoặc phát sinh.
- Chỉ đóng risk khi có bằng chứng test/drill/decision, không đóng vì đã có file hoặc UI.
- P0 chỉ được Accepted Risk khi có owner, thời hạn, stop condition và rollback/recovery rõ.
- Trước Pilot 0, không được còn P0 blocker mở.
