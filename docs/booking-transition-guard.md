# Central booking transition guard (S2-02)

> Kế hoạch bổ sung 2026-12-15: [BD-00..10](booking-demo-implementation-plan.md), theo [DEC-012](../DECISION_LOG.md), sẽ thêm source/evidence MOCK riêng cho nhánh demo và hoàn thiện cancellation/expiry atomic release. Các entry point mới chưa được triển khai. Matrix production dưới đây vẫn áp dụng cho VNPay; không đưa mock qua guard bằng cách giả mạo VERIFIED_PAYMENT_CALLBACK. Task production còn thiếu được ghi ở [deferred ledger](booking-demo-deferred-work.md).

Status: CLOSED 2026-09-23  
Authority: DEC-001, DEC-002, S0-11 and S0-16

## Boundary

`BookingTransitionService` is the only production boundary that mutates the status of an existing booking. It locks and re-reads the booking where the current command owns that responsibility, derives payment facts from persisted rows, validates through `BookingTransitionPolicy`, updates the booking, inserts history, and publishes the status event in one transaction.

Creating an aggregate in its initial state is not a transition. Online create starts at `PENDING_PAYMENT`; Owner offline create starts at `CONFIRMED`. Both write an honest initial history row with `old_status = NULL` and trusted creation source metadata.

The domain mutation hook is reserved for the central service. Repository-wide production search must show no other existing-booking status mutation.

## Accepted matrix

| From | To | Actor/source | Required guards |
|---|---|---|---|
| `PENDING_PAYMENT` | `CONFIRMED` | `SYSTEM` / `VERIFIED_PAYMENT_CALLBACK` | Persisted payment is `PAID`, online, method/provider consistent, nonblank payment and provider transaction references, same booking, and exact gross amount |
| `PENDING_PAYMENT` | `CANCELLED` | owning `CUSTOMER` / `CUSTOMER_CANCEL` | Object ownership; payment remains unchanged; canonical occupancy release is delegated atomically to S2-05A |
| `PENDING_PAYMENT` | `EXPIRED` | `SYSTEM` / `PAYMENT_EXPIRATION` | Authoritative `expiresAt`, `now >= expiresAt`, and no paid payment |
| `CONFIRMED` | `CANCELLED` | owning `CUSTOMER` / `CUSTOMER_CANCEL`, or owning `OWNER` / `OWNER_CANCEL` | Authoritative `startAt` and strictly `now < startAt`; policy/refund/release orchestration remains S2-05/S2-05A |
| `CONFIRMED` | `COMPLETED` | `SYSTEM` / `SYSTEM_COMPLETION` | Authoritative `endAt` and `now >= endAt` |
| `CONFIRMED` | `COMPLETED` | owning `OWNER` / `OWNER_OFFLINE_COMPLETION` | Authoritative `endAt`, `now >= endAt`, and persisted offline `CASH` payment evidence |

Every pair not listed is denied. This includes self-transitions, terminal-state revival, new transitions into or out of legacy `PENDING_CONFIRMATION`/`REJECTED`, Owner confirmation, early completion, cancellation at `startAt`, paid expiry, and unverified payment confirmation.

## Audit contract

Every new history row carries:

- old and new status; initial-state rows use `old_status = NULL`;
- actor type (`CUSTOMER`, `OWNER`, `SYSTEM`, or future `ADMIN`);
- nullable user identity only for `SYSTEM`, mandatory identity for user actors;
- trusted transition source;
- normalized nonblank reason;
- stable command/provider/scheduler correlation;
- the same authoritative `Clock` instant used for `completedAt` or `cancelledAt`.

V36 is additive and legacy-safe. Historical rows retain their original data and receive no fabricated actor/source/correlation. PostgreSQL `NOT VALID` checks allow those pre-V36 rows to remain while enforcing complete actor identity and audit metadata on every new insert.

## Compatibility and downstream ownership

- Existing legacy `PENDING_CONFIRMATION` and `REJECTED` values remain readable. Owner confirm/reject endpoints preserve object authorization but fail closed with `BOOKING_LEGACY_TRANSITION_UNAVAILABLE`.
- The generic callback surface was removed by S2-02A. S2-03 now consumes persisted verified VNPay evidence and invokes the guarded paid-to-confirmed command inside one payment/booking/history/completion transaction; see `atomic-paid-to-confirmed.md`.
- Direct cancellation and expiry fail closed with `BOOKING_LIFECYCLE_ORCHESTRATION_REQUIRED` when a canonical occupancy exists, pending S2-05A/S2-04 orchestration (shared demo work: BD-05/06). Owner offline completion already uses the S2-07 atomic completion/release boundary; see `system-auto-completion.md`. Remaining Owner mark-paid/API/UI work is S2-08 (demo work: BD-07).
- S2-04 owns the expiry worker and atomic release; S2-07 owns system completion; S2-05/S2-06 own refund and late-payment orchestration; S3-01 owns Admin recovery through the same invariant boundary.
- No scheduler, official provider adapter, refund execution, policy engine, or Admin recovery command is introduced by S2-02.

## Failure and transaction semantics

Policy and identity failures occur before mutation. Booking update and history insert share the transaction; a forced history-insert failure rolls the booking status and transition timestamp back. Payment rows are never inferred or rewritten by booking cancellation/expiry. Late `PAID` never revives a terminal booking.

## Verification map

- `BookingTransitionPolicyTests`: all 7 × 7 status pairs plus actor/source/payment/time boundary cases.
- `BookingTransitionServiceTests`: no-mutation failure, exact completion instant, full audit metadata, trusted paid evidence, amount mismatch, and lifecycle-orchestration fail-closed behavior.
- `BookingIntegrationTests`: customer role/object authorization, successful pending cancellation audit, terminal denial, and PostgreSQL rollback when history insertion fails.
- `OwnerBookingManagementIntegrationTests`: legacy fail-closed behavior, ownership, early/invalid denial, and offline completion audit.
- `PaymentIntegrationTests`: payment callback no longer bypasses the guard; pending payment survives cancellation and late paid does not revive the booking.
- `FreshDatabaseMigrationTests`: fresh/representative V36 migration, preservation of legacy null metadata, acceptance of system audit rows, and rejection of new incomplete audit rows.

Final verification on 2026-09-23: targeted policy/service 61/61, V36 migration 9/9, booking API authorization/rollback 6/6, booking/payment/Owner regression 20/20, OpenAPI contract 1/1, full Java 21/PostgreSQL 17.11/Testcontainers suite 296/296, and backend executable package all pass.

## S2-03 integration update — 2026-10-07

IPN ingestion commits evidence before a separate business transaction. The S2-03 orchestrator establishes day guard → booking → payment → occupancy → event locks, revalidates persisted identity/money and the active online occupancy/source generation, calls `Payment.markPaid`, then this service with SYSTEM/VERIFIED_PAYMENT_CALLBACK and backend event correlation. Existing synchronous persisted notifications join the transaction. History or event-finalization failure rolls back Payment, Booking, history, notifications and technical completion together. Exact/distinct same-charge duplicates do not invoke this transition again. Terminal/ineligible/split state remains fail closed; S2-06 recovery is not implemented. Browser Return and Owner/Customer are not trusted payment sources. Sandbox/Pilot release gates remain unchanged.
