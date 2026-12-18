# S0-09 — P0 Test Traceability & Build Baseline

> Nhánh báo cáo 2026-12-15 theo DEC-012: ma trận [DT-01..32](booking-demo-implementation-plan.md) và [execution log](booking-demo-execution-log.md) tách riêng booking core thật + payment/refund MOCK. Các ID này là yêu cầu chưa chạy, không phải PASS. DT-30/31 phải giữ migration và VNPay/S2-03/S2-07 regression hiện có. Demo gate không đóng merchant Sandbox hoặc P0 production release gate; phần còn thiếu theo [DF-01..12](booking-demo-deferred-work.md).

Status: **S0-09 CLOSED; M0-01 CLOSED; S0-10 GATE OPEN; S1-00A through S1-08, S2-01 and S2-02 CLOSED**
Baseline date: 2026-09-13; latest implementation evidence update: 2026-09-23
Scope: traceability/baseline plus immutable booking snapshot, canonical time, S1-01..S1-08 occupancy evidence, S2-01 payment/refund persistence and S2-02 guarded booking transitions.

## 1. Baseline Summary

- Frontend unit/component baseline is green: 32 files, 101 tests.
- Frontend TypeScript/production build is green.
- Backend production package with tests skipped is green on Temurin Java 21.0.12.1.
- Backend isolated non-PostgreSQL test set is green: 31 tests, zero failure/error.
- M0-01 resolved the sole deterministic baseline defect. `Stadium.evidences` remains LAZY; the integration test now performs its repository reload and collection assertion inside a narrow `TransactionTemplate`, matching the persistence boundary instead of dereferencing a detached entity. Targeted 1/1, Stadium-related 29/29 and full Java 21/PostgreSQL 17/Testcontainers suite 160/160 pass with zero failures, errors or skipped tests.
- S1-00A adds V26 immutable financial/policy snapshot storage, independent provenance, exact/unknown legacy handling, server-authoritative financial writes and additive API fields. Targeted 19/19, migration 5/5 and full Java 21/PostgreSQL 17/Testcontainers suite 167/167 pass with zero failures, errors or skipped tests; package also passes.
- S1-00B adds V27/V28 canonical `Instant`/`TIMESTAMPTZ` booking timestamps, HCM fixed-slot derivation, expiry and actual lifecycle timestamps, temporal provenance, immutable guards and additive API/OpenAPI fields. Targeted 28/28, migration 6/6 and full Java 21/PostgreSQL 17/Testcontainers suite 172/172 pass with zero failures, errors or skipped tests; package also passes.
- S1-01 adds V29 canonical occupancy/day-guard persistence, generated half-open `TSTZRANGE`, source and audit identity, immutable release history, composite ownership FKs, nullable expand references, durable quarantine mapping and deferred commit-time consistency validation. Occupancy integration 6/6, migration 7/7 and full Java 21/PostgreSQL 17/Testcontainers suite 179/179 pass with zero failures, errors or skipped tests; package also passes.
- S1-02 adds V30 deterministic preflight/backfill, fail-closed protective/quarantine coverage, durable case membership and per-target readiness evidence without selecting a legacy winner.
- S1-03 adds V31 transactional strict readiness activation, named active exact-slot/GiST constraints and selective metadata-based 409 mapping. Migration 7/7, occupancy integration 7/7, exception mapping 5/5 and full Java 21/PostgreSQL 17/Testcontainers suite 183/183 pass. The `3:3:3:false` fixture is intentionally rejected at V31 with no partial DDL/data mutation; fresh `0:0:0:true` activates successfully.
- S1-06 adds V33 customer-scoped create-command identity/fingerprint and cuts online create over to the unified occupancy transaction. Targeted PostgreSQL/API 18/18, migration/OpenAPI/unit 10/10, frontend booking 6/6 and frontend production build pass. Production creation remains deliberately fail-closed until S2-05A provides an authoritative valid policy.
- S1-07 adds V34 owner-override tombstones and cuts block/maintenance/closure create/update/delete over to unified reserve/replace/release. Owner authorization, block/full-day-closure booking races, legacy/quarantine protection, replace/delete rollback, update/delete serialization and canonical availability are PostgreSQL-proven; frontend contract is unchanged.
- S2-01 adds V35 canonical refund persistence and exact payment/refund status checks, preserves legacy evidence with fail-closed migration, requires acknowledgement/evidence before refund success, and adds whole-VND/per-row amount plus optimistic-lock guards. Targeted migration/persistence/payment/OpenAPI suites and full 228/228 backend suite pass; cumulative refund reservation and provider execution remain S2-05/S2-02A.
- S1-08 adds owner-only offline create on the existing fixed-slot/occupancy/payment model: server-resolved amount/time/source, `CONFIRMED` booking, `CASH/UNPAID` payment, owner audit and `OFFLINE_BOOKING` claim commit atomically. PostgreSQL 5/5 proves authority, role/object authorization, online-vs-offline one-winner, protection sources and rollback. Owner UI component coverage adds success and stale-slot 409 refresh; customer cash-create is explicitly forbidden. Final full evidence is backend 233/233, frontend 101/101, fresh/upgrade migration 8/8, package and production build green.
- S2-02 centralizes every production mutation of an existing booking in `BookingTransitionService`, exhaustively denies all non-DEC-001 pairs, verifies actor/source/time/payment facts, and records reason/correlation. V36 preserves legacy history while enforcing complete metadata for new rows. Generic payment callback and legacy Owner confirm/reject no longer bypass the guard. Policy/service 61/61, migration 9/9, booking API 6/6, targeted regressions 20/20, OpenAPI 1/1 and full backend 296/296 pass; package is green.
- Playwright default command is not green, but both outcomes are now classified. Customer mocked flow has an obsolete post-login assertion: current routing intentionally sends `CUSTOMER` to `/fields`, also covered by `LoginPage.test.tsx`, while the spec expects `/account`. Owner test body passes (1/1 in 39.3s) when run against a prebuilt preview; the apparent hang occurs before test execution because the configured web server rebuild takes about 77 seconds in this environment and exceeds Playwright's startup window, causing repeated restarts. The owner scenario itself also encodes obsolete `PENDING_CONFIRMATION -> CONFIRMED` behavior.
- There is no lint script in `frontend/package.json`; typecheck is part of `npm run build`.
- Official baseline runtime is Temurin Java 21.0.12.1 at `C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot`; Maven 3.9.11 uses that same runtime. Docker Client/Server 28.0.4 and Docker Desktop 4.40.0 are reachable in the host execution context.

Historical result before S2-03: the runtime baseline is trustworthy through closed S1-08, S2-01 and S2-02. Canonical online/offline/block/closure occupancy paths, separated payment/refund persistence and centralized guarded booking transitions have green constraint, authorization, audit, rollback and compatibility evidence. Provider execution, cumulative refund reservation, policy enablement, lifecycle release and actual-target activation remain downstream; no production/staging activation is claimed.

## 2. Commands and Results

Project-owner-approved sequencing clarification on 2026-10-07 (DEC-007): passing S2-02A local foundation is sufficient to begin S2-03 implementation/test with synthetic signed VNPay observations on PostgreSQL. S2-02A closure still requires merchant Sandbox execution; real-payment/Pilot activation remains blocked by R-014 and the S3-02 release gate. This changes the S2-03 development dependency only and does not claim provider contract evidence.

| Command | Result | Evidence / limitation |
|---|---|---|
| `java -version` | PASS | Temurin Java 21.0.12.1 |
| `mvn.cmd -version` | PASS | Maven 3.9.11 using Java 21.0.12.1 at the expected JDK path |
| `docker version`, `docker info` in host context | PASS | Client/Server 28.0.4; Docker Desktop 4.40.0, Linux engine reachable |
| `mvn.cmd -Dtest=OpenApiContractIntegrationTests test` | PASS | Testcontainers 2.0.5 starts PostgreSQL 17, Spring connects, 1/1 passes; Ryuk and PostgreSQL containers removed after JVM exit |
| `mvn.cmd -Dtest=FreshDatabaseMigrationTests test` | PASS | 7/7; PostgreSQL 17.11 through Testcontainers; ready fresh/upgrade schemas reach V31; V28 fixture remains `3:3:3:false`, V31 is rejected, schema history stays V30, no extension/unique/GiST is partially installed and quarantine/history/checksum remain unchanged |
| S1-06 targeted PostgreSQL/API selection | PASS | 18/18; atomic booking/occupancy/history/event, replay/concurrency/customer scope, exact/range races, protection sources, rollback seams, authority and policy gate |
| S1-06 migration/OpenAPI/unit selection | PASS | 10/10; V33 fresh/upgrades and metadata, required idempotency header, 200/201 contract and service validation |
| S1-06 frontend booking selection/build | PASS | 6/6 booking page tests and production build; same command key survives unknown network outcome |
| S1-07 owner override PostgreSQL/API suite | PASS 7/7 | Authorization, block-vs-book and full-day-closure-vs-book one-winner races, existing booking conflicts, full-day availability, adjacency, legacy/quarantine, replace rollback, update/delete race, tombstone idempotency/history and injected delete rollback |
| S1-07 cross-cutting PostgreSQL regression | PASS 38/38 | V34 fresh/upgrade, S1-04 unified boundary, S1-05 canonical availability, slot-plan cleanup and S1-06 fixed-slot/policy gate |
| S1-00A targeted snapshot/booking/payment/API selection | PASS | 19/19, 0 failures/errors/skipped; includes NATIVE write, source/tamper immutability, component provenance, complete future policy shape and unknown-financial fail closed |
| Ephemeral PostgreSQL 17 `btree_gist`/GiST capability probe | PASS | `btree_gist` 1.7 created; named GiST exclusion accepts adjacent `[start,end)` ranges and rejects overlap; temporary container removed |
| `mvn.cmd -Dtest=StadiumApplicationIntegrationTests#adminApprovalChangesRoleAndFinishedRequestCannotBeProcessedAgain test` | PASS | M0-01 isolated regression: 1/1, 0 failures/errors/skipped |
| `mvn.cmd -Dtest=*Stadium*Tests test` | PASS | 29/29 Stadium-related tests, 0 failures/errors/skipped |
| S1-00B targeted temporal/booking/payment/API selection | PASS | 28/28, 0 failures/errors/skipped; includes HCM resolution, DB timezone round-trip, `[start,end)`, expiry boundary, immutability, lifecycle timestamps and ISO-8601 API fields |
| S1-01..S1-03 occupancy persistence/constraint integration | PASS | 7/7, 0 failures/errors/skipped; foundation plus direct unique/GiST reject, half-open adjacency, released coexistence and online-vs-owner-block concurrent one-winner verified |
| S1-03 constraint error mapping | PASS | 5/5; exact `23505` unique and `23P01` GiST names return stable 409; unrelated integrity violation stays generic 500 |
| S1-01 focused booking/temporal/fixed-slot/occupancy regression | PASS | 17/17, 0 failures/errors/skipped |
| `mvn.cmd clean test` | PASS | Java 21/PostgreSQL 17.11/Testcontainers: 215/215, 0 failures/errors/skipped through S1-06 |
| `mvn clean test` after S1-07 | PASS | Java 21/PostgreSQL 17/Testcontainers: 222/222, 0 failures/errors/skipped |
| S2-01 targeted migration/persistence/payment/OpenAPI | PASS | V34→V35 1/1; constraint/optimistic concurrency 5/5; payment integration 6/6; OpenAPI 1/1; fresh/representative migrations 8/8 |
| `mvn.cmd clean test` after S2-01 | PASS | Java 21/PostgreSQL 17.11/Testcontainers: 228/228, 0 failures/errors/skipped |
| S1-08 targeted PostgreSQL/API regression | PASS | Owner offline suite 5/5; combined online/override/availability/payment/refund/OpenAPI selection 41/41; notification regression 4/4 |
| S1-08 owner frontend selection/build | PASS | Owner booking component 8/8 including create and 409 refresh; TypeScript/Vite production build 447 modules |
| `mvn.cmd clean test` after S1-08 | PASS | Java 21/PostgreSQL 17/Testcontainers: 233/233, 0 failures/errors/skipped; fresh/upgrade migration 8/8 |
| `mvn.cmd -DskipTests package` after S1-08 | PASS | Java 21 compile/test-compile and executable Spring Boot JAR/repackage succeed |
| S1-08 full frontend/OpenAPI | PASS | 32/32 files, 101/101 tests; production build 447 modules; generated contract 109 paths/137 operations/124 schemas |
| S2-02 transition/migration/API selection | PASS | Policy/service 61/61; V36 migration 9/9; booking authorization/rollback 6/6; booking/payment/Owner regression 20/20; OpenAPI 1/1 |
| `mvn.cmd test` after final S2-02 change | PASS | Java 21/PostgreSQL 17.11/Testcontainers: 296/296, 0 failures/errors/skipped |
| `mvn.cmd -DskipTests package` after S2-02 | PASS | Java 21 compile/test-compile and executable Spring Boot JAR/repackage succeed |
| Pre-M0-01 isolated rerun (historical) | FAIL (classified B) | Reproduced the original defect outside full-suite order; superseded by the passing M0-01 runs above |
| Isolated current fixed-slot concurrency test | PASS | 1/1; concurrent same-slot requests return 201+409, one row persists, adjacent slot succeeds |
| Explicit 16-class backend non-DB test selection | PASS | 31/31 pass |
| `mvn.cmd -DskipTests package` | PASS | Java 21 compile, test-compile, JAR/repackage succeed |
| `mvn -DskipTests package` after S1-07 | PASS | Java 21 compile/test-compile and executable Spring Boot JAR/repackage succeed |
| `mvn.cmd -DskipTests package` after S2-01 | PASS | Java 21 compile/test-compile and executable Spring Boot JAR/repackage succeed |
| `npm.cmd test -- --maxWorkers=4` | PASS | 31 files, 98/98 tests through S1-06; worker cap avoids host-contention timeouts seen with unrestricted parallelism |
| `npm.cmd run build` | PASS | 31 files/98 tests remain green; `tsc -b` and Vite production build transform 446 modules after S2-01 OpenAPI regeneration |
| `npm.cmd run test:e2e` | FAIL/non-terminating | Default run is not green; customer assertion and owner startup stall are classified below |
| Prebuilt preview + owner Playwright spec, 15s test timeout | PASS | 1/1 in 39.3s; proves owner test body does not hang. It remains a mocked obsolete flow, not cross-stack evidence |
| Prebuilt preview + customer Playwright spec, 15s test timeout | FAIL (obsolete assertion) | Expected `/account`, received deliberate default CUSTOMER route `/fields`; fails at line 157 before booking steps |
| Frontend lint | N/A | No lint script configured |

## 3. P0 Traceability Matrix

“Missing” means the target invariant has no current implementation/test. Runtime PASS below only describes current behavior and does not imply compliance with the superseding Master Plan.

| Decision / invariant | Current implementation | Existing test | Runtime evidence | Missing P0 test | Risk | Downstream task |
|---|---|---|---|---|---|---|
| A. Booking state machine | S2-03 now atomically invokes S2-02 for verified online confirmation; S2-02 central service/policy owns existing-booking mutation; new online/offline initial states are canonical; legacy `PENDING_CONFIRMATION/REJECTED` is read-only and Owner confirm/reject fail closed | `BookingTransitionPolicyTests`, `BookingTransitionServiceTests`, booking/owner/payment API integration, V36 migration tests | 7×7 pair matrix, actor/source/time/payment guards, object authorization, complete audit and forced-history rollback PASS | Atomic lifecycle release, expiry/completion/cancellation workers and Admin recovery | Wrong release or downstream bypass | **S2-02 CLOSED 2026-09-23; S2-03 LOCAL CLOSED 2026-10-07**; S2-04/S2-05A/S2-07/S2-08/S3-01 |
| B. Payment state machine | S2-01 enum/DB checks remain canonical; S2-02A ingestion adds immutable VNPay attempts and durable verified/rejected observations; S2-03 consumes verified success and atomically commits Payment/Booking/history/effect completion | `VnPayPaymentGatewayTests`, `VnPayEventIntegrationTests`, `PaymentServiceTests`, migration/OpenAPI tests | Adapter/service 6/6, PostgreSQL VNPay 9/9, migration/OpenAPI and full backend 304/304 with 0 failure/error/skipped PASS on 2026-10-07; obsolete generic callback suite/shims removed | Execute merchant-approved Sandbox contract using closure runbook; late/expiry/refund orchestration remains downstream | Incorrect monetary truth | **S2-02A IMPLEMENTED, closure BLOCKED**; no merchant account/configuration as of 2026-10-07; S2-03/S2-04 |
| C. Refund state machine | Separate `Refund` aggregate/table; intent starts pending; evidence guard before success; legacy markers migrate to review | `PaymentRefundMigrationTests`, `PaymentRefundPersistenceIntegrationTests` | Historical S2-01 migration 1/1/persistence 5/5 PASS; current full backend 304/304 PASS. Obsolete generic callback effect assertions removed on 2026-10-07; official orchestration tests remain downstream | Provider execution/retry/reconcile and cumulative cap under concurrent intents | False refund success/double refund | **S2-01 CLOSED 2026-09-20**; S2-02A, S2-05, S2-06 |
| D. Cancellation policy/refund arithmetic | S2-02 removes the unrestricted status-only cancellation predicate; pending cancellation is guarded and leaves payment unchanged; confirmed/canonical lifecycle cancellation fails closed pending orchestration | Booking/payment integration and transition policy/service tests | Pending customer ownership/audit/rollback and payment non-mutation PASS; S1-00A snapshot storage/provenance remains intact | S2-05A tier validation/boundaries, mandatory policy write, VND HALF_UP, confirmed cancellation authorization/refund/release; S2-05 cumulative invariant | Wrong entitlement/amount or treating absent policy as valid | **S2-02 CLOSED** foundation; **S2-05A + cutover**, S2-05 |
| E. Fixed-slot occupancy invariant | V29–V35 plus S1-05 canonical reads and S1-06/S1-07/S1-08 atomic online/offline/override writes | Migration, occupancy command/persistence, availability, fixed-slot booking, owner override and offline integration suites | Exact/range/online-offline one-winner, canonical protections, tombstone lifecycle and rollback directions pass | Final lifecycle release matrix | Cancellation/expiry releases remain | **S1-08 CLOSED**; S2 lifecycle tasks, S3-02 |
| F. Online/offline/block/closure concurrency | Online, offline and owner override paths share unified sorted day locks/ledger | Online exact/range, online-vs-offline, block-vs-book and full-day-closure-vs-book races; update/delete race; legacy/quarantine rejection | Production create adapters proven with one coherent winner/final state | Remaining offline-vs-block/closure stress matrix and downstream cancellation/expiry races | Final exhaustive pair/stress matrix and downstream releases remain | **S1-08 CLOSED**; S3-02 |
| G. Payment expiry 10 minutes | S1-00B persists `expiresAt = createdAt + 10 minutes` for online pending-payment bookings and defines inclusive expiry | `BookingTemporalSnapshotTests`, `FixedSlotBookingIntegrationTests` | Exact offset and `now >= expiresAt` boundary pass; no worker runs yet | PAID-before-expiry, expiry-before-late-PAID, concurrent new booking, idempotent scheduler/release | Slot held forever or released incorrectly | S2-04, S3-02 |
| H. Late payment | Persistence path keeps late payment `PAID` and creates separate `REFUND_PENDING`; no booking revive | `PaymentIntegrationTests.cancellationLeavesPaymentPendingAndLatePaidCreatesPendingRefundWithoutRevive` | S2-01 PostgreSQL assertion PASS | Expiry/cancel race, provider ack/reconcile and duplicate/out-of-order orchestration | Revived slot or fake refund | S2-06, S2-05 |
| I. Admin override/audit | Admin audit exists for some moderation; no guarded booking/payment recovery command | `AdminNotificationIntegrationTests` covers unrelated/current admin flows | Source-only | Preview, mandatory reason, object/financial/occupancy guard, replay and immutable correlation audit | Admin bypasses integrity | S3-01, S3-02 |
| J. Settlement eligibility | No settlement model | None | None | Actual `completedAt`/cancelled anchor, 24h boundary, blocker open/resolve/revoke race, `NO_PAYOUT` | Early/wrong payout | S2-09 |
| K. Owner adjustment ledger | Not implemented | None | None | Reserve/finalize/release/review, unique refund-owner-booking, rebuild balance, allocation uniqueness | Double deduction/platform loss | S2-10 |
| L. Payout idempotency/reconciliation | Not implemented | None | None | Owner-scoped concurrent claim, FIFO, immutable dispatch, unknown outcome, new-item retry, partial batch | Double payout/blind retry | S2-11, S2-12 |
| M. Canonical time/timezone | S1-00B persists immutable `startAt/endAt`, conditional `expiresAt` and actual `completedAt/cancelledAt` as `Instant`/`TIMESTAMPTZ`; legacy local fields remain compatibility-only | `BookingTemporalSnapshotTests`, fixed-slot/owner/payment/API integration and migration tests | HCM derivation, non-HCM JVM/DB session round-trip, half-open adjacency, expiry boundary, actual transition/history equality, legacy exact/unknown and DB immutability all pass | Downstream expiry/cancellation/completion/settlement workers must consume canonical fields without fallback | Early/late lifecycle decisions if consumers bypass contract | **S1-00B — CLOSED 2026-09-14**, then S2-04/S2-05A/S2-07/S2-09 consumers |
| N. Legacy occupancy protection | V30/V31 protection plus S1-05 production availability range anti-join; known legacy range blocks every overlap and quarantine full-day fence fails closed | migration fixtures + `CanonicalAvailabilityRepositoryIntegrationTests` | Migration readiness evidence retained; S1-05 legacy/quarantine availability PASS | Evaluate actual target readiness | Target with unresolved case must remain at V30; no production activation claim | **S1-05 CLOSED 2026-09-17**, then S3-02 operational evidence |
| O. Authorization/object ownership | S1-07/S1-08 guard override/offline create; S2-02 locks/re-reads customer/Owner-owned booking before exposed transitions and validates actor identity inside policy | Booking/payment/owner integration auth cases; foreign customer/Owner transition cases; frontend route guards | Pending cancellation and Owner completion return non-disclosing 404 for foreign objects; wrong role is 403; invalid commands do not mutate | Confirmed cancellation policy/refund, guarded mark-paid and Admin recovery matrices | Remaining downstream commands could mutate wrong object | **S2-02 CLOSED** for current transition boundary; S2-05A, S2-08, S3-01 |

## 4. Concurrency Baseline

| Scenario | Existing evidence | Baseline classification |
|---|---|---|
| Online vs online same slot/range | `FixedSlotBookingIntegrationTests` uses independent transactional API requests for exact slot and configured 18:00–20:00 vs 19:00–21:00 ranges | PASS on PostgreSQL 17.11: exactly 201+409 and one atomic result persists |
| Current PostgreSQL locking / independent connections | S1-04 proves the boundary; S1-06 online, S1-07 override and S1-08 offline adapters use sorted day locks and post-lock re-read | Online, offline and owner override production adapters PASS |
| Current constraint-conflict mapping | V31 unique/GiST use stable names; translator inspects PostgreSQL SQLSTATE + constraint metadata | PASS: both named violations map to `SLOT_OCCUPANCY_CONFLICT` 409; unrelated `23505` is not misclassified |
| Online vs offline | Independent concurrent API requests through online and owner offline writers target the same fixed slot | PASS: exactly 201+409, one booking and one active occupancy, no orphan payment/history |
| Online vs block | Independent unified booking reserve and owner API block race | PASS: exactly one commits; loser gets stable occupancy conflict; no orphan domain/occupancy |
| Online vs closure | Independent unified booking reserve and owner full-day closure API race | PASS: exactly one commits; full-day range cannot bulldoze booking |
| Adjacent slots | Same online concurrency test and strict-edge unit test | PASS: adjacent slot remains available and persists after the race |
| Cancel/release vs create | Sequential reopen test only | Concurrent case missing |
| Expiry vs callback | Expiry absent | Missing |
| Duplicate callback | Current integration test checks sequential idempotency | Current PostgreSQL test PASS; concurrent/out-of-order target cases missing |
| Cancel vs callback | Current late-paid test exists | Current PostgreSQL test PASS with obsolete semantics; concurrent order matrix missing |
| Refund retry | Current payment retry is not refund-attempt reconciliation | Missing |
| Payout retry/reconciliation | Feature absent | Missing |
| Legacy protective occupancy | V30 preflight/backfill and durable quarantine mapping exist; V31 activation is blocked until no unresolved case remains | Per-target operational readiness review and downstream availability/concurrency remain |

## 5. Tests Encoding Obsolete Behavior

Do not “fix” these independently. They must change with their mapped implementation task:

| Test | Obsolete assertion | Superseding decision | Update task |
|---|---|---|---|
| Former payment callback booking-state assertion | Generic callback directly changed booking to `PENDING_CONFIRMATION` | S2-02 removed the bypass; S2-03 atomically confirms only persisted trusted online success through the guard | **Backend resolved S2-02; S2-03 LOCAL CLOSED** |
| Former Owner confirm/early-complete assertions | Owner confirmed legacy-style pending booking and completed future booking | Confirm/reject are legacy fail-closed; manual complete requires offline cash and `now >= endAt` | **Backend resolved S2-02**; S2-08 adds lifecycle release orchestration |
| `VnPayEventIntegrationTests.paymentAuthorityOwnershipAndUnavailableMethodsRemainEnforced` | Active replacement asserts Customer cannot create cash, unavailable online methods are denied, amount is server-authoritative and foreign payment access is denied | Only Owner creates offline/cash booking; status/source separated | **S1-08 CLOSED**; S2-02A cleanup 2026-10-07; S2-08 owns mark-paid |
| Frontend `OwnerBookingManagement.test.tsx` action tests | `PENDING_CONFIRMATION` exposes confirm/reject; every `CONFIRMED` exposes complete | New online has no owner confirm; manual completion restricted to offline and `now >= endAt` | S2-02, S2-08 |
| `frontend/e2e/owner-booking-flow.spec.ts` | Main owner journey is confirming `PENDING_CONFIRMATION` | Superseded new-flow state machine | S2-02/frontend slice |
| `bookingActions.test.ts` | `PENDING_CONFIRMATION` treated as normal customer-cancellable status | Legacy-only status; new customer flow is policy/time guarded | S2-05A/frontend slice |
| Booking/availability fixtures retaining `LocalDate/LocalTime` | Compatibility fields remain, but S1-00B fixtures now also establish canonical snapshots | Downstream occupancy and lifecycle consumers must use `startAt/endAt` as authority | S1-01/S1-05/S1-06 consumers |

## 6. Missing P0 Test Register

Every item is mandatory before merge of the named implementation task; S3-02 reruns the integrated matrix before Pilot.

| Gap | Required layer | Dependency | Merge gate? |
|---|---|---|---:|
| Canonical booking transition/actor/source/time matrix | Unit + PostgreSQL API integration | **S2-02 CLOSED 2026-09-23** for matrix/guard/audit/authorization; S2-07/S2-08 retain worker/release adapters | Yes — policy/service 61/61, V36 migration 9/9, booking API 6/6, targeted regression 20/20 |
| Payment/refund separate persistence lifecycles and evidence guard | Unit + PostgreSQL migration/constraint/concurrency/API | **S2-01 CLOSED 2026-09-20** | Yes — migration 1/1, persistence 5/5, payment 6/6, OpenAPI 1/1, full 228/228 |
| VNPay identity, provider no-downgrade and refund execution/reconcile | PostgreSQL + official provider contract/sandbox | S2-02/S2-02A/S2-05 | Yes |
| Refund cumulative invariant under concurrent intents | PostgreSQL multi-connection | S2-05 | Yes |
| Snapshot storage, component-specific provenance and financial immutability | Unit + fresh/upgrade PostgreSQL migration + API | S1-00A — CLOSED 2026-09-14 | Yes — 19/19 targeted, 5/5 migration, 167/167 full |
| Authoritative policy source, mandatory complete policy snapshot at cutover, tier validation, exact cutoff, calculation and customer object authorization | Unit + PostgreSQL API/concurrency | S2-05A + cutover | Yes |
| Occupancy persistence shape, source/domain reference, ownership and deferred lifecycle consistency | Fresh/upgrade migration + JPA + direct SQL | S1-01 — CLOSED 2026-09-15 | Yes — occupancy 6/6, migration 7/7, full 179/179 |
| Exact-slot unique + GiST active-range exclusion | Fresh migration + direct SQL + multi-connection | S1-03 — CLOSED 2026-09-16 | Yes — migration 7/7, occupancy 7/7, mapping 5/5, full 183/183 |
| Remaining online/offline/block/closure race pairs | PostgreSQL multi-connection/API | S1-07 online-vs-block/closure and S1-08 online-vs-offline CLOSED; final exhaustive pair/stress matrix remains S3-02 | Yes |
| Atomic release vs create and rollback | PostgreSQL multi-connection | S1-04 boundary targeted PASS: concurrent reserve/release, replacement-conflict rollback and injected post-domain-write rollback; lifecycle-specific production adapters remain downstream | Yes |
| Expiry/callback/new-booking order matrix | PostgreSQL multi-connection | S2-04/S2-06 | Yes |
| Late PAID refund intent/ack/reconcile without revive | PostgreSQL + provider adapter contract | S2-02A/S2-05/S2-06 | Yes |
| Admin recovery reason/audit/guard/replay | API + PostgreSQL | S3-01 | Yes |
| Settlement hold/blocker/revoke race | Clock unit + PostgreSQL | S2-09 | Yes |
| Adjustment rebuild/concurrent allocation | PostgreSQL multi-connection | S2-10 | Yes |
| Payout concurrent claim/dispatch unknown/retry | PostgreSQL + adapter contract | S2-11/S2-12 | Yes |
| HCM canonical timestamps across server zones | Unit + JSON + PostgreSQL | S1-00B — CLOSED 2026-09-14 | Yes — targeted 28/28, migration 6/6, full 172/172 |
| Legacy map/range/conflict/quarantine/unknown scope | Fresh/upgrade migration + PostgreSQL query | S1-02/S1-03/S1-05 | Yes |
| New command object-level authorization | API integration | S1-07/S1-08 CLOSED for override/offline create; S2-05A/S2-08/S3-01 remain | Yes |

## 7. Environment, Failure Classification and CI Gaps

- Java 21 environment is resolved: Temurin 21.0.12.1 is used by both `java` and Maven.
- Docker environment is resolved in host execution context: Client/Server 28.0.4 and Docker Desktop 4.40.0. Testcontainers 2.0.5 starts/connects/cleans PostgreSQL normally.
- Fresh and representative upgrades pass through V36 on PostgreSQL 17.11. V36 preserves pre-existing history rows with unknown actor metadata and enforces complete actor/source/reason/correlation identity for every new row. The intentional readiness-false fixture remains at V30 with atomic rollback and cannot bypass V31.
- `btree_gist` and both named constraints are now verified in V31 on PostgreSQL 17.11, including direct conflicts, adjacency, released rows and concurrent cross-source claims.
- Former full-suite failure classification: **B — existing integration defect**, deterministic, now resolved by M0-01. Root cause was test-side access to lazy `Stadium.evidences` after the repository transaction returned a detached entity. The assertion now runs inside a narrow transaction; production code and LAZY mapping are unchanged.
- CI workflow runs backend `./mvnw -B clean test`, but current audit previously found the Windows wrapper broken and no remote CI run/evidence is linked here.
- CI has no Playwright job. Current Playwright specs mock all API calls and therefore cannot prove backend, PostgreSQL, gateway or authorization integration.
- No frontend lint command exists.
- Playwright customer mismatch is classified as an obsolete test assertion: `getDefaultAuthenticatedPath('CUSTOMER')` returns `/fields`, and current unit coverage expects that route. It belongs to downstream frontend baseline maintenance and was not edited here.
- Playwright owner non-termination is classified as a harness/environment startup issue: the test body passes against a prebuilt preview, while the configured `webServer` performs a slow rebuild that exceeds the startup window and restarts. Separately, its Owner-confirm scenario is obsolete and belongs to S2-02/frontend slice.

## 8. Downstream Definition of Done

For every downstream P0 task, merge requires all applicable items:

1. Acceptance criteria mapped to named test cases and risk IDs.
2. Unit test for deterministic domain rules.
3. PostgreSQL integration test for persistence/constraint/transaction behavior; never substitute H2 for the invariant.
4. Independent-connection barrier test for every concurrency claim.
5. Fresh migration plus representative upgrade fixture whenever schema changes.
6. Regression coverage for current supported behavior and explicit replacement/removal of obsolete assertions in the same implementation change.
7. Backend package and full suite; frontend test/build when API/UI contract changes.
8. Rollback or expand/migrate/contract verification for migration/write-path cutover.
9. Manual/provider sandbox evidence where automation cannot establish gateway/payout outcome.
10. Evidence link recorded in S3-02 before Pilot; “test exists” is not equivalent to “test passed”.

## 9. Remaining Risks

- R-012 environment gate remains resolved for Java 21 and Docker/Testcontainers. S1-07 targeted PostgreSQL suites pass; final clean full-suite count is recorded in the command evidence table.
- R-023 no longer blocks S0-09 because both observed outcomes are classified. Mocked Playwright still does not prove backend/gateway E2E and remains downstream coverage work.
- Current passing frontend tests include obsolete booking-owner actions; green status confirms current UI behavior only.
- Current backend evidence covers S1-01 persistence through S1-08 occupancy orchestration plus S2-01 payment/refund persistence. Lifecycle release, provider refund execution/cumulative reservation, settlement and payout remain downstream.
- Java-version drift can hide Java-21-specific CI/build problems.

## 10. S0-10 Formal Gate Conclusion

- **Baseline đáng tin?** Có cho current Java 21 build, Testcontainers/PostgreSQL 17.10, current migrations và current online fixed-slot concurrency. Không phải evidence rằng target unified occupancy/payment/refund design đã được implement.
- **Failing test chưa giải thích?** Không. Full-suite error duy nhất đã tái lập và phân loại B; Playwright outcomes cũng đã phân loại.
- **P0 invariant nào không có test strategy?** Không; tất cả A–O đã được map tới required layer và downstream task. Nhiều test chưa tồn tại vì implementation chưa tồn tại.
- **Migration/database capability blocker?** Không. PostgreSQL 17.10, fresh/upgrade migrations, `btree_gist` 1.7 and GiST exclusion behavior are verified.
- **S0-09 đóng được chưa?** Có — CLOSED ngày 2026-09-13 theo exit criteria; known deterministic defect được ghi rõ, không waive.
- **S0-10 planning/decision blockers:** resolved trong documentation ngày 2026-09-13. D → S1-00A/S2-05A; M → S1-00B; VNPay → S2-02A; customer cancellation auth → S2-05A; S1-08 phụ thuộc S2-01; DEC-005 Accepted. M0-01 đạt 160/160.
- **Trạng thái hiện tại:** formal S0-10 re-review giữ **GATE OPEN**. S1-00A through S1-08 và S2-01 đã CLOSED. Authoritative policy source vẫn thuộc S2-05A; S1-06 online production gate tiếp tục fail closed khi source đó chưa tồn tại. S1-08 offline create không bypass slot/price/occupancy authority và không mở mark-paid.

## S2-03 current local evidence — 2026-10-07

S2-03 is **CLOSED for local implementation/test scope** under DEC-007. The pre-S2-03 304-test baseline above remains historical. Current full clean backend is **325 tests, 0 failures, 0 errors, 0 skipped**, with Java 21.0.12.1/PostgreSQL 17/Testcontainers. Executable package and `git diff --check` PASS. OpenAPI remains 1/1 PASS without endpoint/schema addition. Frontend tests/build were not run because frontend code/public frontend contract is unchanged.

| Execution | Actual count | Evidence |
|---|---|---|
| Final targeted orchestration/foundation | 29/29, 0 F/E/S | OnlinePaymentEffectIntegrationTests 20 + VnPayEventIntegrationTests 9 |
| Selected domain/security/persistence/migration/trust/API regressions | 94/94, 0 F/E/S | Booking policy/service 61; booking/Owner API 10; S2-01 migration/persistence 6; fresh/upgrade 9 + V38 historical evidence 1; adapter/service 6; OpenAPI 1 |
| Fresh/representative upgrades and V37→V38 preserved-evidence upgrade | 10/10, 0 F/E/S | FreshDatabaseMigrationTests 9 + OnlinePaymentCompletionMigrationTests 1; included in regression/full counts |
| Full `mvn -q clean test` | 325/325, 0 F/E/S | Surefire reports; includes all S2-01/S2-02/S2-02A/S2-03 regressions |
| Java 21 executable package | PASS | `mvn -q -DskipTests package` |

Required-case A–Q mapping and production contract are in `atomic-paid-to-confirmed.md`. PostgreSQL independent transactions prove exact duplicate, distinct same-TxnRef success, worker/IPN and cross-payment provider-charge races, plus day-before-booking ordering. Exactly one confirmation history and committed confirmation notification occur; duplicate/distinct evidence is retained without second effect. DB history/finalization failures roll back Payment/Booking/history/notifications/ledger/effect completion. Duplicate retry, ingestion-only crash recovery and the production worker complete once. Active occupancy row/source/generation remains identical. Invalid trust/reference/merchant/provider/relation/amount/currency, terminal/legacy/ineligible/split state, missing/released occupancy and changed charge identity fail closed. Return remains display-only and Owner/Customer cannot inject trusted paid/confirmation state.

Scope gaps are explicit: **S2-02A merchant Sandbox contract NOT EXECUTED; closure remains BLOCKED**. Local S2-03 does not establish real-payment/Pilot readiness or actual-target activation. S2-04 release/expiry, S2-05 refunds, S2-05A policy/cancellation and S2-06 late-payment handling keep their original dependencies; no downstream task was begun.

## S2-07 local closure evidence — 2026-10-08

Dependency audit: S2-02/S1-00B CLOSED and S0-16 Accepted/CLOSED. The reduced order explicitly preserves detailed dependencies; no S2-04/05/06/Sandbox dependency or DEC-007 exception is added. Contract, locking design and named test mapping: [system-auto-completion.md](system-auto-completion.md).

| Executed verification | Actual evidence |
|---|---|
| Final clean targeted command | **28/28**, 0 failures/errors/skipped: BookingAutoCompletionIntegrationTests 21, BookingCompletionMigrationTests 1, BookingTransitionServiceTests 6 |
| Related regression subset of combined validation | **120/120**, 0 failures/errors/skipped: transition policy 55, booking/Owner API 10, canonical availability 6, unified occupancy 10, S2-03 effects 20, VNPay foundation 9, fresh/representative migration 9, V37 historical payment upgrade 1 |
| Full clean backend suite | **347/347 across 58 suites**, 0 failures/errors/skipped; `mvn -q clean test`, Java 21.0.12.1/PostgreSQL 17/Testcontainers, executed 2026-10-07 |
| Fresh/representative and preserved-evidence upgrades | **11/11**, 0 failures/errors/skipped: FreshDatabaseMigrationTests 9 + OnlinePaymentCompletionMigrationTests 1 + BookingCompletionMigrationTests 1; included in counts above |
| Java 21 executable package | **PASS** 2026-10-08; `mvn -q -DskipTests package`, executable Spring Boot JAR/repackage |
| `git diff --check` | **PASS** |

The combined validation command contained 148 tests: its 120-test regression subset passed, while the new metadata-contention fixture needed correction because Hibernate booking locks were compatible with FK key-share reads. The final **clean targeted** command above then passed all 28 using an explicit held audit-row lock. Earlier fixtures were corrected for 30-character booking code, PostgreSQL microsecond discovery boundary, and valid legacy/FK shapes. A pre-existing S2-03 negative release fixture now derives release time deterministically from createdAt, avoiding observed host/container skew of ~43ms while preserving the same release constraint and fail-closed assertion. Incremental class output briefly contained an unresolved-compile stub; clean Maven Java 21 compilation removed it. No production guard/constraint was weakened, no test disabled, and no financial settlement mocked.

PostgreSQL evidence proves actual canonical before/exact/after endAt, HCM day versus UTC, online/offline completion, unchanged payment/refund blocker rows, one committed completion/publication/release under worker/direct/manual/IPN races, history/release/notification rollback, lock retry, bounded metadata failure, finite rotation, post-commit crash/rerun, legacy unknown/missing evidence skip, and canonical reuse without releasing another booking's claim. V38 applied payment ledger/observations/raw evidence and unknown legacy times are unchanged by V39.

S2-07 is **CLOSED (LOCAL CODE/TEST SCOPE)** on the executed evidence above. Limit: the model has no settlement/recovery/dispute persistence. These tests establish representable financial evidence preservation, **not production settlement BLOCKED/eligibility/dispatch behavior**. S2-09 owns independent blockers and the actual completedAt + 24h anchor; S3-01 owns recovery/support persistence. Exact signed VNPay replay after completion retains the accepted S2-03 `99` failure contract; distinct evidence stays pending for downstream handling. Merchant Sandbox/Pilot and authoritative cancellation-policy gates remain unchanged. Frontend checks are not run because frontend code and endpoint/schema contract are unchanged.
