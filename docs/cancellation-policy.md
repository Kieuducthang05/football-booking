# BD-01 — Versioned stadium cancellation policy

Implemented scope: policy configuration and booking creation only. Cancellation/refund execution belongs to later BD tasks. No payment provider is invoked by policy configuration, seed or these tests.

## Owner API

`GET /api/owner/stadiums/{id}/cancellation-policy` returns the latest committed version. `PUT` appends a version and returns `{id, stadiumId, version, createdAt, tiers}`. Both require OWNER and ownership of the stadium. Foreign and absent stadiums return 404; other roles 403; unauthenticated callers 401.

Example PUT body (explicit illustrative policy, never installed automatically):

```json
{"tiers":[{"cutoffMinutes":0,"refundPercentage":0},{"cutoffMinutes":1440,"refundPercentage":100}]}
```

Cutoffs are nonnegative integer minutes, unique and must include 0. Percentages are 0–100 with at most two decimal places and cannot decrease as cutoff increases. Up to 100 tiers. Input order is normalized ascending. Invalid input returns 400 (`VALIDATION_ERROR` for payload constraints, `CANCELLATION_POLICY_INVALID` for cross-tier rules). Missing policy returns 409 `CANCELLATION_POLICY_REQUIRED`. A corrupted stored policy is rejected with 409 `CANCELLATION_POLICY_INVALID`; DB insert guards prevent such data through normal writes.

The Owner stadium detail page loads the current version, allows adding/removing/editing tiers and explicitly choosing the example, validates and saves a new version. Failed saves preserve edits. See the checked-in OpenAPI contract at [frontend/openapi.json](../frontend/openapi.json).

## Persistence and creation boundary

V40 is additive after the existing local S2-07 V39, which must retain its original version and bytes. No migration V1–V39 is changed. Policy rows are append-only, with a unique stadium/version pair, owner attribution, backend timestamp and JSONB tiers validated by a PostgreSQL trigger. UPDATE/DELETE are rejected. No default policy, historical backfill or change to payment evidence.

Policy writers lock only the stadium row to serialize version allocation. They do not acquire day/field/payment/occupancy locks. Booking creation retains day guard → field/domain → occupancy/evidence order and reads exactly one immutable committed policy row without adding a stadium lock. A concurrent PUT may yield the preceding or newly committed version; either snapshot is complete and stays immutable.

Online and offline API creation require the stadium's policy through the same service. Source ID, version, schema and tiers are persisted before the reservation transaction commits; provenance is NATIVE. Offline remains CONFIRMED with CASH/UNPAID and no payment expiry. Online remains PENDING_PAYMENT with backend price/time and a ten-minute expiry. Replay resolves the existing command before reading today's policy. Historical LEGACY_UNKNOWN snapshots remain readable and are never filled from today's policy. The legacy offline domain factory remains for historical/test fixtures; request handlers use the policy-requiring factory.

Snapshot IDs are historical source references rather than a cascading foreign key: policy rows cannot be deleted or edited; copied tiers are the booking's authoritative values. Financial/cancellation operations needing a policy must continue to fail closed on historical unknown snapshots. No cancel/refund guard is relaxed by BD-01.

## Explicit seed

[Seed SQL](../scripts/demo/seed-cancellation-policy.sql) performs only an explicit policy append for the specified existing stadium/owner. It requires both a `football_booking_demo_*` database name and an existing `public.booking_demo_environment` table containing `environment = 'DEMO'`. It does not create the marker or reset data. Provisioning the isolated demo DB/marker is BD-02 work; until then this is intentionally refused on ordinary local/test/production databases.

Run against an already provisioned dedicated demo DB, using its local connection configuration (no production URL):

```powershell
psql -v ON_ERROR_STOP=1 -d football_booking_demo_report -c "SELECT set_config('app.seed.stadium_id','21',false), set_config('app.seed.owner_id','7',false)" -f scripts/demo/seed-cancellation-policy.sql
```

Replace 21/7 with the explicit existing stadium/owner IDs. A matching latest example is a no-op; a different latest policy produces a new version. PostgreSQL tests provision a disposable demo-named Testcontainer and verify refusal without marker, owner mismatch, explicit seed and repeated no-op. The application never calls this script automatically.

## Evidence

See [execution log](booking-demo-execution-log.md) and [BD-01 evidence](evidence/bd-01/). DT-01..05 coverage includes real PostgreSQL policy/version/auth, both creation paths, immutable snapshots after PUT/replay, contention, canonical blocks, and injected failures at booking/reservation/history/notification inserts. Migration verification compares V39 payment evidence and completion/history before and after V40. The full demo E2E gate remains BD-09.
