# S2-07 system auto-completion

For the V42 candidate, see the [upgrade runbook and verification results](evidence/s2-07/README.md). A database with historical V39 must stop before rollout.

Authority: DEC-001/005/006/009/010 and S0-16. Detailed dependencies are **S2-02, S1-00B, S0-16**, CLOSED/CLOSED/DECIDED respectively. The shortened dependency order explicitly preserves each task's detailed dependencies; its drawing is not an extra dependency on S2-04/05/06 or merchant Sandbox closure. The DEC-007 exception authorizes only S2-03 and is not used to authorize this task.

## Business transaction and locks

`BookingAutoCompletionJob` discovers scalar booking IDs and invokes the separately proxied `BookingTransitionService.completeDueBySystem` for each ID. `completeBySystem` uses the same boundary; existing Owner offline manual completion also shares this boundary for canonical bookings. Each invocation has one REQUIRED business transaction. No business mutation is split into REQUIRES_NEW transactions.

`BookingCompletionBoundary` discovers scalar booking/occupancy day scopes without caching unlocked JPA entities, sorts/deduplicates day keys with the existing unified service's ordering, locks existing day guards, then locks/re-reads the booking. It verifies the scope and current occupancy reference again. System completion needs no payment/refund lock or read because no financial state is consulted or changed. Manual completion reads immutable CASH method evidence after the booking lock to enforce the existing Owner restriction. Occupancy is locked last and checked against canonical interval, source ID/type, current reference and immutable source generation.

Only CONFIRMED can transition through `BookingTransitionPolicy`. The policy checks authoritative Clock time at the actual transition and rejects `now < endAt`. A concurrent COMPLETED result is idempotent only with a valid timestamp and already released matching historical occupancy. Other statuses remain guarded failures. Online Owner completion and foreign Owner commands fail closed, including replay. Completion writes COMPLETED, actual `completedAt`, SYSTEM/Owner history metadata, synchronous status publication/persisted notifications, and occupancy release in one commit/rollback. Release uses the same transition timestamp. `completedAt` is sampled from Clock immediately before guarded mutation, never backdated to endAt or the batch discovery time; it is not a measurement of the physical PostgreSQL commit acknowledgment.

The current reference and generation remain attached as historical evidence. Occupancy release is an update of release metadata, never delete/replace/reclaim. Canonical exact-slot/GiST constraints stop conflicting active claims and permit a new independent claim after release; this does not relax the create endpoint's booking-time/policy eligibility.

Business zone remains Asia/Ho_Chi_Minh; date/slot derivation remains in the S1-00B snapshot. Worker eligibility compares persisted TIMESTAMPTZ with Clock Instant, independent of host/browser timezone. Discovery cutoff truncates downward to PostgreSQL microsecond precision, preventing rounding `endAt - 1ns` up to endAt and recording a premature skip/backoff. Guard still rechecks Clock after locks.

## Worker, retry and observation

| Configuration | Default | Meaning |
|---|---|---|
| `app.booking.completion.delay-ms` | 60000 | Initial/fixed delay between scheduler runs |
| `app.booking.completion.batch-size` | 100 | Finite 1..1000 IDs per run |
| `app.booking.completion.retry-delay` | 60s | Minimum delay after a recorded attempt |
| `app.booking.completion.lock-timeout` | 5s | Transaction-local PostgreSQL lock timeout |

The discovery query selects due CONFIRMED rows plus unknown-time CONFIRMED rows for observable review, orders unattempted then oldest attempts before endAt/ID, and uses a finite LIMIT. No booking/event lock is claimed before day locks. Multiple instances may discover the same ID; aggregate locks and the post-lock transition guard serialize the business effect. A failed/unsupported row rotates behind other rows, so it cannot occupy the head of every small batch. There is no blind immediate retry of deadlocks/timeouts.

After each business commit/rollback, V42 `booking_completion_attempts` records last attempt, count, fixed reason and COMPLETED/SKIPPED/RETRY/FAILED through the separately proxied `BookingCompletionAttemptStore` in a REQUIRES_NEW **technical metadata** transaction. The same transaction-local lock timeout bounds its FK/UPSERT waits. Database deadlock/lock timeout is RETRY; guard/evidence rejection is SKIPPED; other transaction failures are FAILED. All remain eligible for a later attempt if still CONFIRMED and the backoff has elapsed. This table is operational metadata, never completion/financial authority. Crash before commit rolls back; crash after commit but before metadata is harmless because discovery excludes COMPLETED and direct replay validates the released historical claim. Metadata failure is logged/countable and does not undo an already committed booking or stop later IDs. Concurrent metadata may describe the latest caller's skip instead of the winning transition; authoritative booking/history/occupancy determine business outcome.

Metrics: `booking.completion.attempts{outcome,reason}` and `booking.completion.metadata.failures`. Job logs booking ID, outcome and fixed reason only, without payloads/credentials/exception text. History, release metadata and technical attempts provide correlation and retry investigation. Existing email delivery remains after-commit, with its existing delivery semantics.

## Migration and legacy

V42 adds only retry metadata and a partial `(end_at,id)` index for CONFIRMED. No applied migration is edited. V38 payment ledger/provider observations/raw retention and previous snapshots/occupancy/source history are untouched; no legacy `endAt` or completion timestamp is fabricated.

System completion accepts authoritative native/exact/derived temporal provenance and a matching ONLINE_BOOKING/OFFLINE_BOOKING or LEGACY_BOOKING generation. Unknown canonical time, missing guard/occupancy/generation, inconsistent/released claims or quarantine cannot be repaired by this job and remain visible with reason codes. Exact legacy protective ranges need no fabricated template. The pre-existing manual legacy Owner path without occupancy is retained for authoritative non-native snapshots with CASH evidence; it is not used by auto-completion. No silent migration/recovery/upsert is introduced.

## S2-03 replay and financial boundary

S2-03's accepted replay contract remains unchanged. An exact signed duplicate of an already APPLIED payment after booking completion returns `99` / `ONLINE_COMPLETION_INCONSISTENT`: the booking has left CONFIRMED and occupancy is released. Receipt metadata/evidence is retained; the original payment ledger and APPLIED effect cannot be rewritten. A distinct signed same-charge observation stays PENDING_S2_03 with explicit failure metadata and may continue rotating in the existing payment retry job until downstream review handles it. This operational residual is not a second payment and is not called a successful replay.

When duplicate IPN wins the day lock before completion, it may return `02`; after completion wins, it returns `99`. Both leave exactly one confirmation, one completion and one payment ledger with released occupancy. If first normal payment success arrives while the booking is PENDING_PAYMENT at/after endAt, existing S2-03 rules still apply; completion follows on the next eligible worker run. S2-07 does not invent late-payment policy, refund or reconciliation. A future change to acknowledge a historical applied charge after terminal booking state requires an explicit S2-03/S2-06 replay decision and evidence; it is not implemented here.

Completion neither changes Payment/Refund nor clears blockers, calculates owner entitlement, starts a hold, creates settlement or exposes payout eligibility. PostgreSQL tests preserve PAID, CASH UNPAID, online/cash NEEDS_REVIEW and unresolved REFUND_PENDING/REFUND_FAILED/NEEDS_REVIEW rows byte-for-byte. The model currently has **no settlement/recovery/dispute persistence**, so these tests cannot establish production settlement BLOCKED, recovery/dispute preservation or dispatch revocation. No mocked settlement is used to claim them.

**S2-09 contract:** completed booking uses immutable actual completedAt as the 24-hour hold anchor. It must re-read independent payment/refund/recovery/reconciliation/support-dispute evidence and retain/revoke BLOCKED while any financial blocker exists; completion alone cannot cause AVAILABLE_FOR_PAYOUT. The absence of blockers/entitlement cannot be inferred from COMPLETED or from this event. S2-09/S3-01 own missing persistence and the real PostgreSQL blocker/hold/dispatch tests. S2-08 still owns mark-paid and its remaining API/frontend/audit work; only its existing completion command shares this necessary concurrency boundary.

## Executable traceability

`BookingAutoCompletionIntegrationTests` uses a primary mutable authoritative Clock, actual Spring proxies, PostgreSQL/Testcontainers, independent thread transactions and bounded barriers. Test-only triggers inject history/notification/release failures. There are no production failure switches or mock financial settlements.

| Acceptance case | Named executable test |
|---|---|
| Before/exact/after end; HCM day differs from UTC; actual timestamp | beforeExactAndAfterEndUseCanonicalInstantAndActualTransitionTime |
| Online PAID; original ledger/generation immutable; exact/distinct IPN after completion | paidOnlineCompletionPreservesLedgerAndDuplicateSignedIpnFailsClosed |
| CASH UNPAID/review and unresolved pending/failed/review refunds unchanged | unpaidReviewAndUnresolvedRefundEvidenceCannotBlockOrBeChangedByCompletion |
| Online review unchanged | onlinePaymentReviewRemainsUnresolvedAfterCompletion |
| Rerun/multi-instance/direct-command idempotency | duplicateRunsAndConcurrentWorkersPublishAndReleaseOnlyOnce; concurrentDistinctSystemCommandsCreateOneTransition |
| Owner/System race; online/foreign Owner restriction including replay | concurrentManualAndSystemCompletionShareGuardAndAtomicRelease; ownerCannotCompleteOnlineOrForeignBookingEvenAfterSystemCompletion |
| History failure, healthy row continues, backoff retry | historyFailureRollsBackAndRetryRotatesWithoutLosingOtherBooking |
| Release/publication failure rolls back timestamp/history/notification/occupancy | occupancyReleaseFailureRollsBackHistoryTimestampAndPublicationThenRetrySucceeds; synchronousPublicationFailureRollsBackAllBusinessEffects |
| Post-commit crash before metadata | crashAfterBusinessCommitBeforeAttemptMetadataIsHarmlessOnRerun |
| Metadata FK lock failure bounded; healthy row continues | attemptMetadataLockFailureIsBoundedAndDoesNotStopRemainingBatch |
| Finite batch and failed-row rotation | finiteBatchAndDurableRetryRotationDoNotStarveHealthyRows |
| Unknown/missing canonical legacy evidence, no repair | legacyUnknownTimeAndMissingOccupancyRemainObservableWithoutRepair; authoritativeLegacyWithoutCanonicalClaimIsSkippedAndNeverFabricated |
| Released claim permits independent canonical claim; old replay cannot release it | completedClaimReleasesCanonicalConflictForNewBookingWithoutRewritingGeneration |
| Duplicate/first signed payment versus completion | duplicateIpnAndCompletionRaceCannotReviveOrReleaseOtherClaim; firstVerifiedPaymentAndWorkerRaceCompleteOnNextRunWithoutReapplication |
| Day-before-booking order; timeout rolls back and retries | dayGuardIsAcquiredBeforeWaitingForBookingLockAndStateIsReread; lockTimeoutRollsBackOneBookingAndRetriesAfterLockIsReleased |
| V38 and clean V40 applied-ledger/unknown-time/raw evidence preservation | BookingCompletionMigrationTests.upgradePreservesAppliedPaymentLedgerAndUnknownLegacyTimes |
| Fresh/representative upgrades to V42 | FreshDatabaseMigrationTests and BookingCompletionMigrationTests.freshInstallHasOrderedHistoryAndCanRestart |
| Historical V39 and V40 validation stop | CancellationPolicyMigrationTests.v39UpgradePreservesPaymentEvidenceCompletionHistoryAndUnknownSnapshots |
| Scheduler registration and live Owner HTTP | registeredSpringTaskCompletesDueBookingOnlyOnce and [ScheduledHttpSmoke](evidence/s2-07/ScheduledHttpSmoke.java) |

Historical results before V40. S2-07 is CLOSED (LOCAL CODE/TEST SCOPE) 2026-10-08. Final executed evidence: clean targeted 28/28; related regression subset 120/120; full clean backend 347/347 across 58 suites, all 0 failures/errors/skipped; Java 21 executable package PASS. Fresh/representative and preserved-evidence migration tests total 11/11, included in those counts. Full tests executed 2026-10-07; package executed 2026-10-08. CURRENT_STATE.md and p0-test-traceability.md record commands and limits. Frontend/public contract is unchanged, so frontend checks were not run. Merchant Sandbox, actual-target readiness and real-payment/Pilot gates remain unchanged.
