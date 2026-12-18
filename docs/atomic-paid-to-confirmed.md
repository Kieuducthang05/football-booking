# S2-03 atomic paid-to-confirmed

Authority: DEC-001/002/003/005/007/010, the 2026-10-07 DEC-007 local-development exception, closed S2-01/S2-02 and the S2-02A local verified-event foundation. No new financial decision is introduced. Merchant Sandbox closure remains pending; local completion does not authorize real-payment/Pilot activation.

## Audit and implementation plan

Before this slice, IPN verification and V37 ingestion persisted `PENDING_S2_03` but did not mutate money/booking. Exact duplicates stopped at receipt acknowledgment. Payment already had `markPaid`, optimistic version and provider-transaction uniqueness; booking already had the centralized SYSTEM/VERIFIED_PAYMENT_CALLBACK command, audit history and synchronous notification listeners. Canonical ordering was day guard → domain/booking → payment/refund → occupancy.

The implementation adds a persisted-event processor, additive completion identity, IPN orchestration and a small retry job. It retains the adapter's single cryptographic verification boundary, immutable attempt/reference model, existing lifecycle guards and canonical occupancy. Technical completion states and methods are implementation details of S2-03; late-payment/refund/recovery policy remains downstream.

## Production invocation and durability

`GET /api/payments/vnpay/ipn` → `VnPayEventService` → transactional `VnPayObservationService.recordIpn` verifies through the existing adapter and commits normalized/raw evidence. The facade itself has no transaction. After ingestion returns, `OnlinePaymentEffectDispatcher` calls the separately proxied transactional `OnlinePaymentEffectService.apply(eventId)`.

The business input is only the persisted event UUID. No client-supplied status, amount, actor/source or raw payload is accepted by the processor. Scalar discovery does not cache unlocked entities. Locked persisted facts are checked through Event → immutable Attempt → Payment → Booking: signature verified, VERIFIED/SUCCESS, eligible effect state, provider VNPAY, method VNPAY, correct attempt/payment/booking relation, attempt UUID, exact TxnRef and merchant fingerprint, positive nonzero provider transaction identity, payment reference, exact positive whole-VND amount matching attempt/payment/authoritative booking gross and VND currency throughout. The current merchant configuration is verified at ingestion; business processing compares persisted merchant identity and does not reverify/reparse raw data.

Normal success requires Payment PENDING, Booking PENDING_PAYMENT, authoritative financial snapshot, existing policy snapshot and matching active ONLINE_BOOKING occupancy/current source generation. The existing domain `markPaid` and central `confirmAfterVerifiedPayment` are used. History records SYSTEM, VERIFIED_PAYMENT_CALLBACK, `VERIFIED_ONLINE_PAYMENT_CONFIRMED` and backend correlation `VNPAY-EVENT-<eventId>`.

Evidence ingestion and business effect are **two sequential transactions**. Payment, Booking, authoritative history, synchronous persisted notifications, completion ledger and event finalization share **one business transaction**. No REQUIRES_NEW splits these mutations. Existing notification email delivery runs after commit and retains its existing delivery semantics; this slice does not redesign delivery.

`00` for successful online success is returned after the business transaction commits. Exact or distinct already-applied same-charge success returns `02`, with the same confirmed logical outcome. Non-success/rejected observations retain foundation acknowledgments. Processing failure returns `99` (or propagates a persistence/ingestion failure as HTTP error), never successful business processing. Evidence survives business rollback.

After rollback, the dispatcher logs event UUID + fixed error code only, and separately records `last_effect_attempt_at/effect_failure_code` as technical audit metadata while effect remains pending. Failure recording is not a Payment/Booking/history commit. A failure to record metadata propagates; it is not hidden as success. Metadata updates are conditional on pending state, so a concurrent success cannot be overwritten by a delayed failed caller.

## Combined locking and idempotency

Order: **existing day guard → booking → payment → current occupancy → provider event**. Scope is re-read and compared after locking. Immutable attempts and source generations are read after locks. No availability pre-check, in-memory synchronization, pre-claimed event lock, blind optimistic/deadlock retry or source precedence is used. Existing @Version fields and PostgreSQL constraints remain authoritative.

`online_payment_completions` has one row per payment, unique booking, unique applied event and unique provider/merchant/provider transaction identity. Existing payments provider-transaction uniqueness also remains. A composite FK protects payment-booking ownership. Completion records are immutable on update. Event completion references the same payment's ledger entry through a deferred composite FK, so event completion cannot commit without a ledger identity. These technical identities are inserted with all business mutations.

| Observation/effect | Persisted treatment | Logical result |
|---|---|---|
| VERIFIED/SUCCESS pending, normal preconditions | Transition money/booking; insert ledger; event APPLIED with self-reference/time | Confirmed |
| Exact duplicate still pending | Increment receipt count; invoke the same processor again | Apply once or explicit failure |
| Exact duplicate already completed | Verify persisted chain/ledger/current normal state; no mutation/publication | Already confirmed |
| Different signed observation, same TxnRef and same finalized provider charge | Keep separate event; ALREADY_APPLIED with original applied event/time | Already confirmed |
| Different charge identity on completed payment | Keep separate pending evidence; consistency failure | Requires review/downstream handling |
| Rejected/untrusted/non-success/unknown | NOT_APPLICABLE; retain evidence | No business mutation |
| Business/DB failure | Roll back all business changes; pending + technical failure metadata | Not completed; retry required |

TxnRef is not event identity. Provider + signed canonical fingerprint remains observation identity. Ordering is never inferred from receivedAt. Negative/stale events cannot downgrade PAID or undo confirmation. Unexpected PAID/PENDING_PAYMENT, PENDING/CONFIRMED, missing ledger, missing/released/mismatched occupancy or missing source generation fail closed rather than guessing repair.

## Production retry

`OnlinePaymentEffectRetryJob` runs at a default fixed delay of 60 seconds (`app.payment.online-effect-retry-delay-ms` controls cadence). It selects up to 100 persisted VERIFIED signed SUCCESS pending events that have not been attempted in the last 60 seconds, ordered by oldest attempt (null first), receipt time and UUID. Each event executes independently through the same dispatcher/atomic transaction. Multiple app workers, duplicate IPN and worker/IPN races serialize through database aggregate locks. Failed attempts rotate toward the end; an ineligible row does not prevent other eligible rows from running. This also recovers the crash window between ingestion commit and business invocation without depending on another provider receipt. Exact duplicates retry immediately through IPN.

The worker performs no provider query, QueryDr reconciliation, refund execution or trust upgrade. Permanently ineligible/late/consistency cases remain pending with explicit codes and warnings until their owning downstream task supplies the appropriate handling. This is an operational residual, not fabricated completion.

## Occupancy and downstream boundaries

Normal confirmation is ACTIVE → ACTIVE. Occupancy row, source ID, generation, template and canonical range remain unchanged. There is no second reserve, release, replacement or reclamation. Day guard must already exist; missing state is not repaired.

Late success for CANCELLED/EXPIRED/COMPLETED/legacy/ineligible bookings does not mark normal effect successful, mark Payment PAID independently, revive booking, reclaim occupancy, create refund or invent financial handling. S2-06 owns late-payment orchestration through S2-04/S2-05/S2-05A dependencies. A completed normal effect whose current booking has subsequently left CONFIRMED is treated as outside this slice's normal replay preconditions and surfaces a consistency/ineligible condition; it is never reapplied or revived. Recovery/Admin work remains S3-01. Production online creation still fails closed pending the S2-05A authoritative policy source.

S2-07 now exercises this accepted terminal replay contract with actual atomic booking completion/release. Exact signed duplicates after completion return `99` / `ONLINE_COMPLETION_INCONSISTENT`; a distinct same-charge observation retains pending evidence/failure metadata. Duplicate-IPN versus completion can return `02` before completion or `99` after it, while the original immutable ledger/payment and released occupancy remain unchanged. This intentionally does not broaden terminal replay acknowledgment or financial policy. Verification and operational limits: [system-auto-completion.md](system-auto-completion.md).

## Migration, API and security

V38 is additive, preserves historical V37 rows/raw evidence, adds APPLIED/ALREADY_APPLIED and technical audit/completion fields plus ledger/invariants. It does not rewrite V37, backfill applied effects, delete historical observations or encode new financial policy. Normalized observation identity/trust fields become immutable under UPDATE; completed effect state/link/time cannot be rewritten. Raw retention remains 180 days.

No endpoint/schema/frontend contract is added. IPN acknowledgment behavior now reflects business commit. Browser Return remains display-only and cannot ingest/apply effects. No runtime mock-success/fallback trust/credentials configuration is introduced. Synthetic keys, signed payloads and deliberately corrupt database fixtures exist only under test sources.

## Test traceability and evidence

`OnlinePaymentEffectIntegrationTests` runs synthetic signed IPN through the actual adapter/foundation and real PostgreSQL/Testcontainers. Independent threads invoke proxied services on separate transactions, with bounded timeouts. Database triggers force history/finalization failures; no production failure switches exist.

| Required cases | Executable evidence |
|---|---|
| A/D/M normal, sequential duplicate, occupancy unchanged | signedIpnAtomicallyConfirmsAndSequentialDuplicateDoesNotRepublish |
| B/C invalid trust and identity/amount/currency/relation/provider | invalidSignatureAndAdapterMismatchMatrixCannotMutateBusinessState; trustedPersistedBoundaryDefensivelyRejectsIdentityAndMoneyMismatch; persistedPaymentProviderMismatchFailsClosed; bookingFinancialSnapshotMustMatchAuthoritativePayment |
| E/F/G exact/distinct concurrency, separate evidence | concurrentExactIpnReceiptsUseIndependentDatabaseTransactions; distinctSuccessObservationsRetainEvidenceWithoutSecondEffect; concurrentDistinctSuccessObservationsSerializeOnePaymentEffect |
| H negative/stale | negativeObservationAfterPaidRetainsEvidenceAndCannotUndoConfirmation |
| I/J/K rollback, durable retry/crash, worker/IPN race | historyFailureRollsBackPaymentBookingHistoryAndCompletionThenDuplicateRetries; eventFinalizationFailureRollsBackSynchronousNotificationsAndJobRecovers; workerRecoversIngestionCommitBeforeBusinessProcessingCrash; concurrentRetryAndIpnDeliveryCompleteOnce |
| L/P authorization and Return | returnIsDisplayOnlyAndPublicCustomerOwnerCannotInjectPaidOrConfirmation + existing owner/payment API security regressions |
| N/O terminal/split/missing/released state | lateSuccessForTerminalAndLegacyBookingsNeverRevivesOrRefunds; splitStateMissingAndReleasedOccupancyFailClosed; ineligiblePaymentLifecycleAndMissingPolicySnapshotCannotUseNormalSuccess |
| Lock order and provider charge uniqueness | canonicalDayLockPrecedesBookingAndPaymentLocks; sameProviderChargeCannotConfirmTwoDifferentPaymentsConcurrently; differentProviderTransactionAfterCompletionIsNotCalledDuplicateSuccess |
| Q runtime trust | unchanged real adapter/configuration regressions, rejected signed-path tests, production surface audit |
| Upgrade/fresh/invariants | OnlinePaymentCompletionMigrationTests; FreshDatabaseMigrationTests |

Final execution counts are recorded in CURRENT_STATE.md and docs/p0-test-traceability.md after validation. Historical S2-02A baseline remains preserved separately. Merchant-approved Sandbox contract and actual-target migration/Pilot evidence are not supplied by synthetic local tests.
