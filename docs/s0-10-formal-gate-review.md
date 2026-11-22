# S0-10 — Formal Production Implementation Gate Re-Review

Date: 2026-09-13  
Scope: documentation/planning re-review only  
Result: **GATE OPEN**

Không production code, test, migration, enum hoặc runtime behavior nào được thay đổi trong re-review này. Kết quả này cho phép bắt đầu production implementation theo backlog; nó không tuyên bố Stage 1/2 đã được implement hoặc Pilot 0 đã sẵn sàng.

## 1. Formal gate status

**GATE OPEN.** Tất cả exit criteria của S0-10 đã đạt:

- không còn unresolved P0 business hoặc architecture decision trong phạm vi implementation Stage 1–3;
- invariant A–O đều có accepted decision/design, implementation task, acceptance criteria, test strategy/layer và merge gate;
- dependency graph không còn inversion hoặc owner gap;
- S0-09 runtime baseline đáng tin và M0-01 đã đưa full backend suite về 160/160;
- S0-13 là design có thể triển khai và không còn design-level bypass;
- authorization, financial, temporal và legacy semantics đều có một canonical interpretation;
- residual risks và các dependency chỉ cần trước provider/Pilot được ghi rõ, không bị diễn giải thành evidence đã implement.

Production implementation **được phép bắt đầu**. Task đầu tiên là **S1-00A — Immutable booking snapshot foundation**. Re-review này không bắt đầu S1-00A.

## 2. Stage 0 completeness

- S0-09: **CLOSED** với Java 21, Maven, Docker/Testcontainers, PostgreSQL 17, fresh/upgrade migrations, `btree_gist`/GiST capability, package, current fixed-slot concurrency và full-suite evidence.
- S0-11 đến S0-16: accepted; state, payment/refund, occupancy, cancellation, money và canonical time đã khóa.
- DEC-005: accepted hoàn chỉnh cho mandatory snapshot, immutability và legacy provenance/fail-closed.
- M0-01: **CLOSED**; R-025 resolved, backend 160/160.
- S0-10: formal re-review hiện tại **GATE OPEN**. Stage 0 implementation-planning gate hoàn tất; các operational/Pilot gates ở Stage 3/4 vẫn độc lập.

## 3. Cross-document consistency

Không còn contradiction P0 giữa `DECISION_LOG.md`, `IMPLEMENTATION_BACKLOG.md`, `docs/p0-test-traceability.md` và `docs/occupancy-postgresql-design.md` sau re-review. Canonical rules nhất quán:

- Booking mới fixed-slot: `PENDING_PAYMENT -> CONFIRMED` chỉ sau verified payment; không Owner manual-confirm online unpaid; `PENDING_CONFIRMATION` là legacy-only; expiry 10 phút; completion tại/sau `endAt`.
- Payment: `UNPAID`, `PENDING`, `PAID`, `FAILED`, `NEEDS_REVIEW`. Refund là lifecycle riêng: `REFUND_PENDING`, `REFUNDED`, `REFUND_FAILED`, `NEEDS_REVIEW`.
- Cancellation: snapshot tại booking creation; tier 0h bắt buộc; inclusive cutoff; Owner cancel trước start hoàn 100% nếu paid; normal cancellation bị cấm tại/sau `startAt`.
- Late payment: booking `CANCELLED/EXPIRED` không revive; late `PAID` tạo refund obligation.
- Financial: integer VND, `HALF_UP`, platform fee bằng 0, gateway fee do platform chịu, hold 24h, Owner Adjustment Ledger là source of truth, owner-scoped serialized allocation và không double deduction.
- Time/legacy: `Asia/Ho_Chi_Minh`, immutable `Instant`/`TIMESTAMPTZ`, `[startAt,endAt)`, known legacy range bảo vệ overlap, unknown range/snapshot fail closed.

Các tài liệu mô tả API/code hiện hành có thể còn liệt kê legacy/current statuses; chúng là inventory của implementation hiện tại, không override accepted target decisions. Mapping downstream bị gắn nhầm trong occupancy design đã được sửa để trỏ đúng S1-05/S1-06/S1-07/S2-05A.

## 4. Traceability completeness

| Invariant | Accepted decision/design | Implementation owner | Required test layer | Merge gate |
|---|---|---|---|---|
| A Booking state | DEC-001/S0-11 | S2-02, S2-07, S2-08, S3-01 | Unit + PostgreSQL API | Có |
| B Payment state | DEC-002/S0-12 | S2-01, S2-02, S2-02A, S2-04 | Unit + PostgreSQL + provider contract | Có |
| C Refund state | DEC-002/S0-12 | S2-01, S2-02A, S2-05, S2-06 | Unit + PostgreSQL + provider contract | Có |
| D Cancellation/refund arithmetic | DEC-004/S0-14 | S1-00A, S2-05, S2-05A | Unit + PostgreSQL API/concurrency | Có |
| E Occupancy invariant | DEC-010/S0-13 | S1-01..S1-04, S3-02 | Migration + direct SQL + PostgreSQL concurrency | Có |
| F Cross-source concurrency | DEC-010/S0-13 | S1-06, S1-07, S1-08, S3-02 | PostgreSQL multi-connection/API | Có |
| G Expiry | DEC-001/DEC-005/S0-16 | S1-00B, S2-04, S3-02 | Clock + PostgreSQL concurrency | Có |
| H Late payment | DEC-002/S0-12 | S2-02A, S2-05, S2-06 | PostgreSQL + provider contract | Có |
| I Admin override | DEC-001 | S3-01, S3-02 | API + PostgreSQL | Có |
| J Settlement | DEC-003/S0-15 | S1-00B, S2-09 | Clock + PostgreSQL | Có |
| K Adjustment | DEC-003/S0-15 | S2-10 | PostgreSQL concurrency | Có |
| L Payout | DEC-003/S0-15 | S2-11, S2-12 | PostgreSQL + adapter contract | Có |
| M Canonical time | DEC-005/DEC-006/S0-16 | S1-00B | Unit + JSON + PostgreSQL | Có |
| N Legacy protection | DEC-005/DEC-010/S0-13/S0-16 | S1-02, S1-03, S1-05, S3-02 | Fresh/upgrade migration + PostgreSQL | Có |
| O Authorization | DEC-001/DEC-004/DEC-009 | S1-07, S1-08, S2-05A, S2-08, S3-01 | API integration | Có |

Không item A–O nào còn `TBD`, “test later” hoặc thiếu implementation owner. Các test chưa tồn tại vì feature chưa implement phải được thêm trong cùng slice và là merge gate, không phải deferred evidence.

## 5. Occupancy/database readiness

S0-13 target dùng `field_occupancy_days` làm deterministic day guard và `field_slot_occupancies` làm canonical lifecycle ledger. `released_at` giữ history; partial unique active-slot constraint và GiST active-range exclusion bảo vệ cả exact key và overlap; domain rows có mandatory reference/composite ownership integrity; deferred validation giữ domain/occupancy state đồng bộ.

Target invariant bao phủ online/online, online/offline, online/block, online/closure, legacy-range/new-booking và overlapping ranges có `slotTemplateId` khác nhau. Mọi active source dùng cùng ledger/predicate, nên không còn design-level bypass. Unknown legacy scope fail closed.

Existing V1–V25 migrations và `btree_gist` capability đã runtime-proven. Future occupancy migrations **chưa tồn tại và chưa được chứng minh**; S1-01..S1-03 phải có fresh/representative-upgrade, preflight/quarantine, direct-DML, constraint-name/SQLSTATE, rerun/checksum và rollback evidence trước merge/cutover.

## 6. Payment/refund/financial readiness

Không còn nhiều cách diễn giải hợp lệ cho payment idempotency, refund idempotency/cap/reservation, settlement blocker, payout dispatch boundary, unknown provider outcome, exactly-once allocation, adjustment ledger, post-payout refund, outstanding adjustment hoặc no-double-deduction.

- Payment/refund persistence: S2-01.
- Central transition guards: S2-02.
- Official VNPay merchant/signature/event/idempotency foundation: S2-02A.
- Provider-confirmed refund execution: S2-05.
- Policy/snapshot/calculation/cancellation orchestration: S2-05A.
- Settlement/adjustment/payout: S2-09..S2-12.

VNPay merchant sandbox credentials/network contract remains an execution dependency for S2-02A, not a missing P0 semantics decision. Raw-event retention was accepted on 2026-09-29: normalized evidence follows payment history, while redacted raw IPN evidence is purged after exactly 180 days.

## 7. Time/legacy readiness

Canonical zone is `Asia/Ho_Chi_Minh`; backend derives immutable `startAt/endAt`, persists `Instant`/`TIMESTAMPTZ`, uses `[startAt,endAt)`, creates online `expiresAt = createdAt + 10 phút`, and evaluates completion/cancellation through an injectable server `Clock`.

Legacy exact facts use `LEGACY_EXACT` or deterministic/versioned `LEGACY_DERIVED_EXACT`; mutable current price/policy must never be used as historical backfill. `LEGACY_UNKNOWN` remains readable/auditable but fails closed for authoritative financial/cancellation/recovery work. Known ranges protect overlaps; unknown range uses field/date quarantine, and unknown scope prevents rollout enablement. Migration must not silently delete, truncate, remap or choose a winner; S1-02 owns report/manual review.

## 8. Authorization readiness

Explicit server-side ownership exists in decisions/backlog/tests for:

- only Owner creates offline/cash bookings;
- Owner cannot mutate another Owner's field/booking;
- Customer cannot operate another Customer's booking;
- S2-05A owns customer cancellation object authorization;
- S3-01 requires `ADMIN`, preview, reason, immutable audit and guarded recovery;
- Admin cannot bypass money/refund/occupancy integrity;
- frontend role/action visibility is never the security boundary.

Authorization implementation is incomplete by design before the slices run, but ownership and merge coverage are complete.

## 9. Runtime baseline assessment

Runtime baseline is acceptable:

- Temurin Java 21.0.12.1; Maven 3.9.11;
- Docker Server 28.0.4; Testcontainers 2.0.5; PostgreSQL 17;
- PostgreSQL smoke, fresh/upgrade migrations and `btree_gist`/GiST capability PASS;
- current online fixed-slot concurrency PASS;
- backend package PASS;
- full backend suite **160/160**, 0 failures, 0 errors, 0 skipped.

On-disk Surefire reports also total 160 tests with zero failures/errors/skips. Current concurrency evidence proves only the existing online path; it does not prove the future unified occupancy implementation.

## 10. R-025 disposition

**RESOLVED / CLOSED by M0-01.** Root cause was test-side access to LAZY `Stadium.evidences` after the persistence session. The test reload/assert now occurs inside a local `TransactionTemplate`; production mapping/service behavior remains unchanged. Evidence: isolated 1/1 PASS, Stadium-related 29/29 PASS, full backend 160/160 PASS and package BUILD SUCCESS. No EAGER, OSIV, global transaction, skip or weakened assertion was used.

## 11. Playwright disposition

R-023 is a tracked P1 residual and does **not** block this gate:

- customer `/account` assertion is obsolete; current authenticated customer route is `/fields`;
- owner test body passes against prebuilt preview; default stall is web-server/build startup, while its `PENDING_CONFIRMATION` journey is obsolete;
- both specs mock API and are not real backend/PostgreSQL/VNPay/cross-stack P0 evidence.

Assertions/harness must be updated with their downstream frontend behavior slices, and real integration/provider evidence remains mandatory at the applicable merge/release gates.

## 12. Remaining residual risks

- R-012 Java/Docker/PostgreSQL capability regression; keep CI/release evidence.
- R-013 Windows Maven wrapper portability.
- R-019 one-replica/in-memory realtime scaling boundary.
- R-021 correlation/history completeness; R-022 production admin-secret hardening.
- R-023 mocked/default Playwright limitations.
- R-024 dirty-worktree/commit-isolation risk; preserve existing changes and review scope before commit.
- Update 2026-09-29: DEC-002 retention and DEC-007 contract semantics are accepted. S2-02A PostgreSQL execution evidence is PASS; only the merchant-approved Sandbox credentials/network contract test remains before closure. DEC-008 remains a Stage-4 Pilot gate.
- Project-owner-approved update 2026-10-07 (DEC-007): S2-03 local implementation/test may start on the passing S2-02A foundation before Sandbox execution. Merchant-approved Sandbox contract evidence remains mandatory for S2-02A closure and before real-payment/Pilot activation; S3-02 retains this release gate. This exception does not waive provider verification, PostgreSQL integrity, policy gates or other task dependencies.

Open P0 entries R-001..R-011 and R-014..R-018 are implementation/operational risks owned by the approved backlog; they do not represent unresolved Stage-0 semantics. They must be closed by their merge/Pilot gates before real-money or Pilot operation.

## 13. Dependency order assessment

Không còn real dependency violation. Canonical order là:

1. S1-00A snapshot foundation.
2. S1-00B canonical time foundation.
3. S1-01 → S1-02 → S1-03 → S1-04 occupancy/schema foundation.
4. S1-05/S1-06/S1-07 Stage-1 read/write slices.
5. S2-01 payment/refund schema, rồi S1-08 offline booking.
6. S2-02 central transition guard → S2-02A VNPay foundation → S2-03/S2-05.
7. S2-05A cancellation policy/orchestration → S2-04 expiry → S2-06 late callback; S2-07/S2-08 lifecycle consumers theo dependency chi tiết.
8. S2-09 settlement → S2-10 adjustment → S2-11 allocation → S2-12 dispatch/reconciliation.
9. S3-01 admin recovery → S3-02 final cross-stack/concurrency gate.

S1-06 có thể merge sau occupancy foundations nhưng flow booking mới không được enable/cut over cho stadium thiếu policy hợp lệ; S2-05A là enablement gate, không phải dependency vòng khiến S2-02 không thể triển khai.

## 14. First production implementation task

**S1-00A — Immutable booking snapshot foundation.** Bắt đầu bằng additive persistence/compatibility cho authoritative `bookingPrice/grossAmount`, VND, full cancellation-policy snapshot, actual Pilot-0 pricing components và provenance. Không bắt đầu S1-00B hoặc behavioral Stage-1/2 slice trước khi S1-00A đạt merge gate của chính nó.

## 15. Documentation/backlog changes made

Re-review chỉ cập nhật tài liệu:

- formal result/current state từ blocked sang open;
- backlog S0-10/dependency order/first task;
- risk register disposition cho R-026 và residual retention/worktree risks;
- traceability status từ “ready for re-review” sang gate-open;
- Decision Log thêm formal re-review outcome mà không tạo business decision mới;
- occupancy downstream task labels được sửa cho đúng ownership.

Không production code, test, migration, enum hoặc runtime behavior nào được sửa trong S0-10 re-review.

## Previous blocker closure record

| Previous blocker | Re-review evidence |
|---|---|
| DEC-005 incomplete | Accepted mandatory snapshots, immutability and four-value legacy provenance |
| Cancellation ownership | S1-00A + S2-05 + S2-05A |
| Canonical timestamp ownership | S1-00B |
| VNPay foundation missing | S2-02A |
| Customer cancellation authorization | S2-05A API/object-authorization AC |
| S1-08/S2-01 inversion | S1-08 explicitly depends on S2-01 |
| Backend 159/160 | M0-01 closed; 160/160 PASS |
| R-025 unowned/open | M0-01 owner/AC/evidence; R-025 closed |

No blocker from the previous S0-10 remains open.
