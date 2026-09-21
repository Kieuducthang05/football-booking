# S0-13 — Canonical Occupancy Matrix & PostgreSQL Design

Status: **Accepted design; S1-01 through S1-08 implemented and verified**
Date: 2026-09-12; implementation evidence updated 2026-09-21
Scope: Pilot 0 fixed-slot booking, offline booking, owner block, closure và legacy protection.  
Source decisions: Final Master Plan, DEC-001, DEC-005, DEC-009, DEC-010, S0-16.

Tài liệu này khóa design target. V29 implement persistence foundation, V30 preflight/backfill legacy và V31 strict-gated active conflict constraints; production command/write paths chưa cut over.

## S1-03 Implementation Boundary (V31)

- Project-owner decision ngày 2026-09-16 yêu cầu `s1_03_ready = true` trên từng actual database/environment. Ready false, missing evidence, live open case hoặc active source coverage drift đều abort activation trước enforcement DDL.
- V31 lock các bảng readiness/case/domain/occupancy liên quan trong transaction, kiểm tra persisted readiness và live evidence, sau đó mới tạo `btree_gist`, `ux_field_slot_occupancies_active_slot` và `ex_field_slot_occupancies_active_range`. Không dùng `CREATE INDEX CONCURRENTLY`; PostgreSQL/Flyway failure rollback nguyên migration, không partial activation.
- Gate không update/delete/truncate/remap/release legacy rows, không chọn winner và không mark case resolved. Fixture `3:3:3:false` phải fail và giữ V30/quarantine/history/checksum; fresh fixture `0:0:0:true` lên V31 thành công.
- Backend chỉ map SQLSTATE `23505` + exact unique name hoặc `23P01` + exact GiST name thành `SLOT_OCCUPANCY_CONFLICT` HTTP 409 từ PostgreSQL constraint metadata. Integrity violation khác không bị phân loại nhầm.
- V31 existence trong repository không chứng minh production target ready. Trước production activation phải query/evaluate chính target; nếu false thì report unresolved cases và giữ blocked, không invent remediation.

## S1-02 Implementation Boundary (V30)

- V30 persists an `S1-02-V1` preflight report with deterministic candidate checksum and classification counts before any occupancy/domain mutation, for S1-03 readiness review.
- Active legacy booking ranges with a proven fixed-slot identity are linked as `LEGACY_BOOKING`; proven ranges without one unambiguous source identity remain protective range claims.
- A recursive graph covers active booking, owner block and closure ranges. Each connected overlap component becomes exactly one `LEGACY_QUARANTINE` conflict case with durable booking/override membership; no legacy record is selected as a winner.
- Missing, invalid or ambiguous booking evidence and invalid override template ownership produce a fail-closed full-day `LEGACY_QUARANTINE` fence for the known field/date.
- Readiness tuple format is `active_non_quarantined_rows:active_non_quarantined_represented_rows:unresolved_quarantine_cases:s1_03_ready`. Therefore `3:3:3:false` means three active non-quarantined candidates, all three represented, three unresolved quarantine cases and readiness false. It is an intentionally constructed migration fixture, not an observation of production data.
- V30 intentionally creates no S1-03 exact-key or GiST active conflict constraint. `FreshDatabaseMigrationTests` passes 7/7 on PostgreSQL 17.11 through Testcontainers, including the V28 fixture and readiness gate.

## S1-01 Implementation Boundary (V29)

- `field_occupancy_days` cung cấp guard identity `(field_id, booking_date)` và repository primitive để upsert/lock deterministic.
- `field_slot_occupancies` dùng UUID preallocated cho occupancy/source/correlation, generated stored `TSTZRANGE` theo `[start_at,end_at)`, six source types, actor metadata và one-way release history. Update identity/range/source và hard delete bị database trigger từ chối.
- Composite plan/template ownership FKs và canonical date/range/source-shape checks enforce cấu trúc tại DB. Booking và override có nullable composite `occupancy_id/source_id/source_type` references trong expand phase; `MATCH FULL`, unique reference và deferred source/lifecycle validation ngăn partial/orphan/mismatch khi reference được gắn.
- `legacy_occupancy_cases` cùng `legacy_occupancy_case_bookings` cung cấp durable quarantine identity/mapping. V29 không tạo case, chọn winner hoặc backfill dữ liệu lịch sử.
- V29 chỉ có non-unique lookup indexes và source-lifecycle idempotency. Named active exact-slot partial unique và active-range GiST exclusion chưa tồn tại; S1-03 sở hữu activation sau S1-02 preflight/protection.

## 1. Final Occupancy Matrix

| Source | Status/Condition | Active occupancy? | Slot identity / protected range | Release condition |
|---|---|---:|---|---|
| Online booking | `PENDING_PAYMENT` | Có | `field + bookingDate + slotTemplateId`; canonical `[startAt,endAt)` | Cùng transaction với `CANCELLED` hoặc `EXPIRED` |
| Online booking | `CONFIRMED` | Có | Cùng fixed-slot identity/range đã snapshot | Cùng transaction với `CANCELLED` hoặc `COMPLETED` |
| Online booking | `CANCELLED`, `EXPIRED`, `COMPLETED` | Không | Giữ historical reference/range, không giữ slot | Đã release; không xóa history |
| Legacy booking | `PENDING_CONFIRMATION` | Có trong compatibility period | Range legacy đã resolve; block mọi fixed slot overlap | Khi record được migrate/resolved hoặc chuyển inactive bằng flow hợp lệ |
| Legacy booking | `REJECTED` | Không | Historical only | Đã release/inactive |
| Offline/cash booking do Owner tạo | `CONFIRMED` | Có | `field + bookingDate + slotTemplateId`; canonical `[startAt,endAt)` | Cùng transaction với `CANCELLED` hoặc `COMPLETED` |
| Offline/cash booking | `CANCELLED`, `COMPLETED` | Không | Historical only | Đã release |
| Owner block theo slot | Block chính thức đang active (`BLOCKED`, `MAINTENANCE` hoặc trạng thái block đích tương đương) | Có | `field + bookingDate + slotTemplateId`; canonical slot range | Cùng transaction với deactivate/remove chính thức |
| Owner block theo slot | Removed/cancelled/inactive/`AVAILABLE` | Không | Historical only | Đã release |
| Slot closure | Closure đang active | Có | Slot identity và slot range | Cùng transaction khi closure không còn active |
| Full-day closure | Closure ngày D đang active | Có | Một canonical full-day range `[startOfDay(D),startOfDay(D+1))`; conflict với mọi slot trong ngày | Cùng transaction khi closure không còn active |
| Legacy range hợp lệ | Booking legacy thuộc active status | Có | Mọi slot thỏa `slotStart < legacyEnd AND slotEnd > legacyStart` | Chỉ sau migrate/manual resolution hợp lệ |
| Legacy range không map 1:1 | Range vẫn xác định an toàn | Có | Một protective range occupancy; có thể overlap nhiều fixed slots | Chỉ sau manual resolution |
| Legacy records conflict nhau | Hai hay nhiều active ranges conflict | Có, qua quarantine occupancy | Conservative union của từng connected conflict group hoặc full-day fence; không chọn winner | Manual resolution, có audit |
| Legacy không xác định range nhưng biết field/date | Invalid/missing/ambiguous time | Có, fail closed | Full-day quarantine range cho `field + bookingDate` | Manual review xác định outcome |
| Legacy không xác định được field/date an toàn | Ambiguous scope | Fixed-slot flow không được enable cho scope liên quan | Rollout/recovery gate, không giả lập key | P0 review xác định scope và protection trước enable |

`PENDING_PAYMENT`, legacy `PENDING_CONFIRMATION` và `CONFIRMED` là active booking states. `CANCELLED`, `EXPIRED`, `REJECTED`, `COMPLETED` không active. Payment/refund/settlement status không tự tạo hoặc release occupancy.

## 2. Current Remaining Implementation Gap

- `bookings` đã có canonical `start_at/end_at` cùng compatibility `booking_date + start_time + end_time`; production occupancy writers vẫn chưa cut over sang unified command boundary.
- Partial unique index `ux_bookings_active_fixed_slot` chỉ bảo vệ active booking rows có cùng `slot_template_id`. Nó không giao cắt với `field_slot_overrides`, offline use case tương lai hoặc một canonical closure table.
- Booking creation đang khóa row `fields`, chạy overlap `SELECT`, rồi insert booking. Đây giúp serialize path hiện tại nhưng không biến block/closure ở bảng khác thành cùng DB invariant.
- Availability overlap query chỉ đọc `bookings` ở ba active status. Block/closure đến từ slot-resolution projection riêng.
- Override uniqueness chỉ ngăn duplicate override cùng scope. Nó không ngăn active booking và active block/closure tồn tại cùng slot.
- `FULL_DAY` override là một row với `slot_template_id = NULL`; unique index booking không thể thấy hoặc conflict với row này.
- Cancellation/owner transition vẫn update booking status theo path cũ; canonical occupancy release chưa được orchestrate atomically trong production command.
- V31 đã cài final unique/GiST guards trên ready schema và error mapping dùng constraint metadata/SQLSTATE; nullable expand references vẫn cho phép path cũ không ghi canonical occupancy cho đến cutover.
- PostgreSQL integration đã chứng minh direct exact/range conflict, adjacency/released coexistence và online-vs-owner-block race. Full production source-pair, release/callback/expiry races còn thuộc các cutover/lifecycle task.

## 3. PostgreSQL Design Options

| Option | Correctness / concurrency | Migration complexity | Query complexity | FK / auditability | Release / legacy compatibility |
|---|---|---|---|---|---|
| A. Bảng `field_slot_occupancies` chỉ giữ active claims | Một unique key chung tốt cho fixed slots; cần thêm range exclusion để xử lý full-day/legacy | Trung bình; phải dual-write/cutover các source | Availability đơn giản | Polymorphic reference khó có FK; xóa row làm mất occupancy history | Release bằng delete đơn giản nhưng audit yếu; legacy unknown cần sentinel/fence |
| B. Constraint trực tiếp trên các bảng domain hiện tại | Không có declarative unique/exclusion constraint xuyên nhiều bảng. Trigger/advisory lock phức tạp vẫn dễ có bypass | Thấp ban đầu, cao khi thêm source | Nhiều union/query riêng | FK tự nhiên trong từng table | Release phân tán; legacy/cross-table race khó chứng minh |
| C. Canonical occupancy ledger có lifecycle và domain detail references | Mạnh nhất: mọi source claim chung một table; partial unique + range exclusion là final guard | Cao hơn A nhưng phù hợp expand/migrate/contract | Một projection canonical; query có thể index | Domain row bắt buộc tham chiếu occupancy; history/reason/correlation giữ được | Release one-way, không delete; legacy range/quarantine biểu diễn tự nhiên |

### Kết luận option

Chọn **Option C**. Option A nếu chỉ xóa active row không đủ audit/history. Option B bị loại vì PostgreSQL không có declarative unique constraint xuyên các table độc lập; mỗi write path mới có thể bypass source khác.

## 4. Recommended Canonical Design

`field_slot_occupancies` là source of truth cho câu hỏi “field/time này đang bị giữ hay không”. Booking, offline booking, owner block và closure là domain details/sources; tất cả phải tạo một occupancy root và giữ reference bắt buộc tới root đó.

Design dùng cả key và range:

1. Fixed-slot identity `(field_id, booking_date, slot_template_id)` phục vụ invariant và lookup nhanh.
2. Snapshot range `[start_at,end_at)` phục vụ stronger invariant cho template IDs khác nhau, full-day closure và legacy.
3. `released_at IS NULL` nghĩa là active. Release là one-way; reactivation tạo lifecycle row mới thay vì xóa hoặc mở lại history cũ.
4. Domain status và occupancy lifecycle được đổi trong cùng transaction. Deferred consistency validation phải từ chối commit nếu active/inactive domain state lệch occupancy state.
5. Một `field_occupancy_days` guard row theo `(field_id,booking_date)` chuẩn hóa lock order và tránh khóa “row chưa tồn tại”. Guard không phải correctness layer cuối; unique/exclusion constraints mới là final guard.

Owner block/closure activation trên slot đang có active booking bị reject như occupancy conflict. Không tự cancel booking, không tự chọn winner. Domain workflow muốn xử lý booking hiện hữu phải hoàn tất bằng command riêng trước khi activation được phép commit.

## 5. Proposed Schema Shape

Đây là shape logic, không phải migration SQL cuối cùng.

### `field_occupancy_days`

- `field_id BIGINT NOT NULL`
- `booking_date DATE NOT NULL`
- `created_at TIMESTAMPTZ NOT NULL`
- primary key `(field_id, booking_date)`
- FK `field_id -> fields(id)` với delete restricted

Row được tạo idempotently (`INSERT ... ON CONFLICT DO NOTHING`) rồi khóa `FOR UPDATE` trước mọi reserve/release trên field/date.

### `field_slot_occupancies`

- `id BIGSERIAL/UUID PRIMARY KEY`
- `field_id BIGINT NOT NULL`
- `booking_date DATE NOT NULL`
- `slot_plan_id BIGINT NULL`; snapshot reference hỗ trợ declarative ownership FK
- `slot_template_id BIGINT NULL`; null cho full-day/legacy range/quarantine
- `start_at TIMESTAMPTZ NOT NULL`
- `end_at TIMESTAMPTZ NOT NULL`
- `occupied_during TSTZRANGE` generated từ `tstzrange(start_at,end_at,'[)')`, hoặc expression index tương đương
- `source_type VARCHAR NOT NULL`: `ONLINE_BOOKING`, `OFFLINE_BOOKING`, `OWNER_BLOCK`, `CLOSURE`, `LEGACY_BOOKING`, `LEGACY_QUARANTINE`
- `source_id BIGINT/UUID NOT NULL`: stable domain/migration-review reference
- `created_at TIMESTAMPTZ NOT NULL`
- `created_by BIGINT NULL`, system action cho phép null kèm actor type
- `released_at TIMESTAMPTZ NULL`
- `released_by BIGINT NULL`
- `release_reason VARCHAR NULL`
- `correlation_id VARCHAR/UUID NOT NULL`
- `version BIGINT NOT NULL`

Source/domain identifiers phải được preallocate (application UUID hoặc sequence value) trước insert để occupancy root và domain detail có thể tham chiếu nhau trong cùng transaction; không dùng insert thiếu reference rồi sửa ngoài transaction.

Checks/FKs:

- `start_at < end_at`.
- `booking_date = (start_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::date` cho normal/full-day dated occupancy.
- `slot_template_id` bắt buộc cho new fixed-slot sources; null chỉ cho full-day, legacy range/quarantine.
- Slot template phải thuộc đúng field bằng declarative FK chain: thêm unique keys `(id,field_id)` trên plan và `(id,slot_plan_id)` trên template; occupancy FK `(slot_plan_id,field_id) -> field_slot_plans(id,field_id)` và `(slot_template_id,slot_plan_id) -> field_slot_templates(id,slot_plan_id)`. New fixed-slot source bắt buộc cả plan/template; full-day/legacy range cho phép cả hai null. Chỉ kiểm tra ownership ở application là không đủ.
- Slot template đã được reference phải soft-delete/version hoặc `ON DELETE RESTRICT`; không được cascade xóa occupancy history.
- Domain detail tables có `occupancy_id NOT NULL UNIQUE REFERENCES field_slot_occupancies(id)` cho target fixed-slot booking/block/closure rows. Legacy review mapping có durable relation table.
- Deferred constraint trigger/validation tại commit bảo đảm active domain state tương ứng `released_at IS NULL`, inactive state tương ứng đã release. Không cho early release hoặc active domain row trỏ tới released occupancy.

### History model

Không delete occupancy row khi release. `released_at/reason/actor/correlation` giữ lifecycle; booking/status history vẫn giữ business transition. Reactivation tạo occupancy row mới. Nếu payload audit lớn, có thể bổ sung immutable occupancy event table, nhưng không thay source-of-truth row.

S1-04 làm rõ rằng một booking/override identity có thể có nhiều occupancy generation khi replace/update. Assumption ban đầu rằng command boundary không cần migration không còn đúng: V29 chỉ lưu một current `occupancy_id` trên domain row, đồng thời deferred validation yêu cầu từng occupancy tìm được source bằng chính ID đó. Repoint sang generation mới vì vậy sẽ làm generation cũ mất attribution.

V32 bổ sung duy nhất source→occupancy generation history cần thiết, theo các invariant:

1. Mỗi occupancy booking/override có đúng một immutable generation link tới đúng domain aggregate.
2. `source_id` ổn định qua mọi generation của cùng aggregate; không dùng mutable UI data làm idempotency/source identity.
3. Domain row tiếp tục giữ current occupancy reference để tương thích và để lock/re-read nhanh.
4. Generation không current bắt buộc đã release; generation current active/inactive phải khớp domain status như trước.
5. Generation number tăng đơn điệu trong từng aggregate và unique; occupancy ID chỉ xuất hiện một lần trong history.
6. Replace cùng transaction: lock mọi day key đã sort → lock domain → lock old occupancy → release old → insert/link new generation → đổi domain current reference → commit. Bất kỳ failure nào rollback toàn bộ.
7. History link không update/delete. Upgrade backfill mọi booking/override current link thành generation 1; không sửa occupancy identity/range/source hoặc legacy quarantine mapping.

## 6. Constraint / Invariant Design

Canonical constraints có stable names:

1. `ux_field_slot_occupancies_active_slot`
   - Partial unique trên `(field_id, booking_date, slot_template_id)`.
   - Predicate: `released_at IS NULL AND slot_template_id IS NOT NULL`.
   - Chứng minh fixed-slot key có tối đa một active claim.

2. `ex_field_slot_occupancies_active_range`
   - GiST exclusion: `field_id WITH =, occupied_during WITH &&`.
   - Predicate: `released_at IS NULL`.
   - Cần PostgreSQL `btree_gist` cho equality của `field_id` nếu dùng shape này.
   - Chặn overlap giữa template khác ID, online/offline/block/closure, full-day range và legacy protection. Adjacent `[a,b)` và `[b,c)` không conflict.

3. `ux_field_slot_occupancies_source_lifecycle` (hoặc idempotency constraint tương đương)
   - Ngăn cùng source/correlation tạo trùng active claim do retry.

Unique key là bằng chứng đúng theo business identity; exclusion constraint là stronger safety invariant. `SELECT` pre-check, day lock, Redis và frontend chỉ giúp UX/contention, không thay hai constraints này.

## 7. Transaction + Deterministic Lock Order

Mọi command có thể thay đổi occupancy dùng cùng thứ tự:

1. Resolve immutable target keys/ranges bằng read-only lookup; không tin range từ frontend.
2. Upsert rồi lock `field_occupancy_days` theo thứ tự tăng `(field_id, booking_date)`; multi-day/multi-field command phải sort toàn bộ keys trước khi lock.
3. Lock domain aggregates theo thứ tự cố định: `booking -> payment/refund` cho booking/payment race; block/closure row theo ID khi applicable. Không path nào được lock payment trước day guard rồi quay lại lock booking/day.
4. Lock existing occupancy row theo `occupancy.id` khi release/replace.
5. Re-read active occupancy và current domain state sau khi có locks; availability response trước đó không được dùng làm quyết định.
6. Ghi domain state/history và insert/release occupancy trong cùng transaction.
7. Flush để constraint chạy; commit. Side effects chỉ sau commit/outbox.

Operation mapping:

| Operation | Occupancy action trong transaction |
|---|---|
| Online create | Lock day → validate booking/payment prerequisites → insert booking detail + active occupancy |
| Offline create | Lock day → verify Owner/object scope → insert offline booking + active occupancy |
| Owner block | Lock day → insert block + active occupancy; conflict với booking/closure trả 409 |
| Slot/full-day closure | Lock day(s) sorted → insert closure + slot/full-day range occupancy |
| Customer/Owner cancel | Resolve key → lock day → lock booking → transition `CANCELLED` + set `released_at` |
| Expiry | Resolve key → lock day → lock booking → lock payment theo common Stage-2 order → re-evaluate outcome → `EXPIRED` + release nếu eligible |
| Payment callback | Resolve booking key → lock day → lock booking → lock payment → re-evaluate booking/expiry boundary; không revive cancelled/expired occupancy |
| Completion | Lock day → lock booking → `COMPLETED` + release; financial blocker chỉ tác động settlement |
| Unblock/closure removal | Lock day(s) → lock source + occupancy → deactivate source + release |
| Legacy migration | Lock day keys sorted → write resolved/protective/quarantine occupancy + mapping/report atomically per bounded batch |

Release và state transition phải cùng commit. Rollback phục hồi cả hai; không publish availability invalidation trước commit.

### S1-04 command boundary implementation

`UnifiedOccupancyCommandService` là write boundary duy nhất hiện có quyền ghi `field_slot_occupancies`. Boundary sở hữu transaction commit để deferred source/lifecycle validation và named PostgreSQL occupancy constraints được quan sát, phân loại ngay trong command. Domain adapter chỉ được ghi qua callback của cùng transaction, sau khi day guard đã lock; callback reserve có thể persist aggregate mới hoặc lock/re-read aggregate hiện có rồi mới trả database identity, claim và current reference cho boundary. Vì vậy S1-06/S1-07 không cần pre-create booking/override ngoài transaction để có ID.

- `reserve`: upsert/lock day keys đã sort, create hoặc lock/re-read aggregate, lấy aggregate identity authoritative, lock current/replay occupancy, validate correlation intent, insert occupancy + generation link và attach current reference trong một commit.
- `release`: resolve immutable day key, lock day → aggregate → expected occupancy, re-read current reference, apply domain transition và release one-way. Retry cùng release correlation trả `REPLAYED`; correlation khác là stale command và không mutate history.
- `replace`: lock union old/new day keys theo `(field_id, booking_date)`, lock/re-read aggregate và occupancy IDs theo thứ tự ổn định, release generation cũ, insert generation mới với cùng `source_id`, repoint current reference. Conflict/failure rollback cả old release, new generation và domain update.
- Idempotency dùng explicit occupancy ID + stable source identity + correlation ID; replay phải khớp field/date/plan/template/range, không suy ra từ UI state mutable.
- Chỉ named `23505`/`23P01` của active occupancy được map thành `SLOT_OCCUPANCY_CONFLICT`; `40P01` và `55P03` được phân loại riêng là deadlock/lock timeout và không auto-retry mù.

S1-04 cung cấp boundary và chứng minh nó với booking/override adapters trong PostgreSQL integration tests. S1-06 đã cut over production `BookingService`; S1-07 đã cut over production `FieldSlotOverrideService` cho active block/maintenance/closure; S1-08 đã cut over `OwnerOfflineBookingService`. Không production class nào ngoài boundary inject/ghi `FieldSlotOccupancyRepository`.

### S1-07 owner override lifecycle

- `BLOCKED`/`MAINTENANCE` slot override claim `OWNER_BLOCK`; slot/full-day `CLOSED` claim `CLOSURE`. Partial shape luôn resolve từ authoritative `SlotTemplate`; full-day range là `[startOfDay(D),startOfDay(D+1))` trong `Asia/Ho_Chi_Minh`.
- Matrix không có source precedence: booking, block, slot closure, full-day closure, legacy range và quarantine đều conflict khi overlap. Owner command không cancel/release/rewrite booking; named unique/GiST violation trả `SLOT_OCCUPANCY_CONFLICT` 409.
- Create persist override rồi reserve occupancy/generation trong cùng callback transaction sau day lock. Replace lock union old/new day keys đã sort, giữ stable source identity, release generation cũ và tạo generation mới atomically. Conflict rollback giữ domain/current generation cũ.
- V34 thêm `field_slot_overrides.deleted_at`. `AVAILABLE` vẫn là active business override, không phải delete. DELETE đúng owner tombstone domain và release đúng current generation trong cùng transaction; retry trả no-op `204`, history không nhân đôi. Retired rows bị loại khỏi active list/uniqueness, không update/resurrect; recreate cùng business key tạo aggregate/source identity mới.
- Tombstone là compatibility bắt buộc với V32 append-only `occupancy_source_generations.field_slot_override_id ... ON DELETE RESTRICT`; không hard-delete/reassign generation hoặc xóa occupancy history.

### S1-08 owner offline booking create

- Owner command chỉ nhận registered `customerId`, field/date/template và contact/notes snapshot; không nhận amount, time, booking/payment status hoặc source. Sau sorted day lock, adapter re-read authoritative field ownership, active stadium/field và active CUSTOMER, rồi resolve fixed slot/time/price tại server.
- Cùng reserve transaction tạo booking `CONFIRMED`, payment `CASH/UNPAID`, `OFFLINE_BOOKING` occupancy/generation, booking reference và owner-attributed status history; synchronous event failure hoặc payment insert failure rollback toàn graph.
- Không source precedence: online booking, offline booking, block, closure, legacy range và quarantine vẫn dùng cùng exact/range constraints. Independent online-vs-offline same-slot test chứng minh đúng một `201`, một `409`, một active occupancy và không orphan.
- S1-08 không thêm migration: V29–V35 đã có source type/reference và canonical payment method/status. Mark-paid/release/completion lifecycle không thuộc create boundary và vẫn do S2-08/các lifecycle task sở hữu.

## 8. Race-Condition Analysis

| Race | Required outcome / protection |
|---|---|
| Online vs online cùng slot | Cùng day lock serialize; unique/exclusion vẫn bảo đảm đúng một commit; loser 409 |
| Online vs offline | Cùng canonical table và constraints; source type không tạo namespace riêng |
| Online vs owner block | Cùng day lock/range exclusion; một commit, một 409 |
| Online vs closure | Slot closure conflict theo key/range; full-day range conflict mọi slot |
| Offline vs block | Cùng range exclusion, không bypass bằng domain table khác |
| Cancellation/release vs new booking | Day lock xác định commit order. Nếu cancellation commit trước, create mới được claim; nếu create giữ lock trước khi booking cũ release, create nhận conflict/409 và cancellation sau đó release. Không có hai active claims |
| Expiry vs callback vs new booking | Cùng order day → booking → payment. Callback PAID trước expiry giữ booking/occupancy; expiry trước late PAID release slot, late callback không revive và đi refund; new booking chỉ claim sau committed release |
| Block removal vs booking create | Nếu removal commit trước, booking được claim; nếu create kiểm tra trước removal, exclusion reject/409. Không dùng stale UI state |
| Full-day closure vs concurrent booking | Một full-day range và slot range cùng exclusion constraint; không thể cùng commit |
| Legacy protective occupancy vs new booking | Protective range/quarantine nằm cùng table/predicate; new booking bị DB reject |

PostgreSQL deadlock vẫn có thể xảy ra do operational mistake; retry chỉ được phép ở command boundary với cùng idempotency key và bounded policy. Không retry blind sau ambiguous external/payment action. Stable lock order là primary mitigation.

## 9. Legacy Migration Strategy

Áp dụng expand → preflight/protect → validate → cutover → contract:

1. **Inventory/preflight:** snapshot counts/checksums; phân loại active/inactive, valid range, deterministic 1:1, multi-slot overlap, conflict group, unknown time/date/field. Persist report và migration case IDs.
2. **Expand:** V29 tạo canonical tables, structural/deferred consistency constraints và nullable/compatible references nhưng chưa đổi production write path. Active exact-key/GiST conflict constraints được hoãn đến sau preflight.
3. **Clean 1:1:** tạo occupancy theo exact slot key/range và mapping deterministic.
4. **Valid multi-slot range:** tạo một legacy range occupancy; GiST range tự chặn mọi overlapping fixed slot.
5. **Legacy-vs-legacy conflict:** không insert các conflicting claims như các “winner”. Tạo `LEGACY_QUARANTINE` protective union cho từng connected conflict group (hoặc full-day fence khi cần conservative protection), link mọi source record vào review case, report/manual review.
6. **Unknown range, known field/date:** tạo full-day quarantine occupancy.
7. **Unknown field/date:** không enable fixed-slot flow cho affected rollout scope cho đến khi P0 manual review xác định được protection. Không ignore row.
8. **Reconcile:** counts, checksums, active-source-to-protection coverage và orphan references phải bằng kỳ vọng; rerun idempotent.
9. **Constraint activation:** chỉ chạy V31 trên target có persisted và live `s1_03_ready = true`, coverage đủ và không còn open quarantine case. Ready false dừng trước DDL; fail-closed quarantine không thay thế global readiness precondition.
10. **Cutover:** sau successful V31 activation, chuyển availability/write paths sang canonical table theo S1-04..S1-08.
11. **Contract later:** chỉ bỏ old correctness paths sau observation window và rollback evidence; không xóa raw legacy/history.

Exclusion constraint không được tạo trên một tập dữ liệu readiness false theo kiểu “chạy và hy vọng”. Quarantine protection giữ scope fail closed trong giai đoạn review nhưng mọi open case vẫn chặn V31 toàn cục trên target. Chỉ evidence-backed manual resolution có thể làm readiness true; V31 không chọn winner hay sửa dữ liệu. Activation failure phải rollback toàn transaction và giữ schema V30 hợp lệ.

## 10. Availability Query Strategy

S1-05 đã implement strategy này cho cả field và stadium availability. Candidate vẫn chỉ đến từ published/configured `SlotTemplate`; service resolve local slot time bằng canonical `Asia/Ho_Chi_Minh` rule rồi gửi toàn bộ candidate vào một set-based PostgreSQL query. Query dùng exact `(field_id, booking_date, slot_template_id)` như blocking fast path; nếu fast path không match, candidate vẫn bắt buộc qua active range `NOT EXISTS`. Vì vậy exact key không bao giờ có quyền kết luận available hoặc bypass range protection. Template bookability tiếp tục quyết định candidate eligibility; override price có thể enrich response, nhưng restrictive override status chỉ mô tả một canonical claim đang chặn và không được tự tạo unavailable verdict nếu claim đó không tồn tại.

Availability là projection từ published/resolved fixed slots:

```sql
SELECT s.slot_template_id,
       s.start_at,
       s.end_at,
       NOT EXISTS (
           SELECT 1
           FROM field_slot_occupancies o
           WHERE o.field_id = :field_id
             AND o.released_at IS NULL
             AND o.occupied_during && tstzrange(s.start_at, s.end_at, '[)')
       ) AS available
FROM resolved_slots s
WHERE s.field_id = :field_id
  AND s.booking_date = :booking_date;
```

Exact key anti-join có thể là fast path/index aid, nhưng range anti-join là canonical read rule vì nó thấy full-day closure, legacy multi-slot và template-version overlap. `AVAILABLE` iff không có active overlapping occupancy và slot/business plan tự nó bookable. Redis cache chỉ cache projection; invalidation xảy ra after commit. Booking command luôn re-read/insert dưới transaction và dựa final constraint, không tin cache/frontend result.

### S1-05 query-plan baseline (2026-09-17)

- Fixture: PostgreSQL 17.11/Testcontainers, một field, ba configured hourly candidates và một active canonical claim; six-source correctness fixtures được chạy riêng để không vi phạm active GiST invariant.
- Shape: CTE `VALUES` cho bounded candidate set, exact-key `EXISTS` short-circuit, sau đó active range `NOT EXISTS` bằng `occupied_during && tstzrange(candidate.start_at,candidate.end_at,'[)')`.
- Evidence: `EXPLAIN` với sequential scan disabled xác nhận principal/branch queries index-eligible; range branch dùng `ex_field_slot_occupancies_active_range`. Trên fixture rất nhỏ, PostgreSQL có thể chọn GiST index cả cho exact predicate thay vì partial unique index; planner choice này không đổi semantics.
- Không có SLA nhân tạo. Baseline chỉ chứng minh query set-based, không N+1 và tận dụng được V31 active indexes. Full backend 205/205 pass.

## 11. Database Error Contract

- Stable constraint names: `ux_field_slot_occupancies_active_slot` và `ex_field_slot_occupancies_active_range`.
- PostgreSQL expected SQLSTATE: `23505` cho unique violation, `23P01` cho exclusion violation.
- Backend map chỉ hai named occupancy constraints (và wrapped root constraint metadata) thành business code `SLOT_OCCUPANCY_CONFLICT`, HTTP 409.
- Không parse human-readable database message và không map mọi `DataIntegrityViolationException` thành slot conflict.
- Response không lộ SQL/schema detail; correlation ID được log/audit.
- Expected conflict không trả 500. Không auto-retry insert conflict; client phải refresh availability. Deadlock/serialization retry nếu có là bounded/idempotent và tách khỏi external side effect.

## 12. Required PostgreSQL Test Matrix

Tất cả concurrency tests dùng PostgreSQL thật/Testcontainers, tối thiểu hai independent connections/transactions và barrier/latch để tạo overlap thực:

1. Hai online customers cùng fixed slot: đúng một commit, một 409.
2. Online vs offline: đúng một active occupancy.
3. Online vs owner block.
4. Online vs slot closure.
5. Offline vs block.
6. Full-day closure vs mọi slot trong ngày; closure và concurrent booking không cùng commit.
7. Cancellation + release vs new booking, kiểm tra cả hai commit orders.
8. Expiry vs PAID callback vs new booking với ba order quan trọng; cancelled/expired booking không revive occupancy.
9. Block removal vs create.
10. Adjacent `[a,b)` và `[b,c)` cùng tồn tại; overlapping templates khác ID bị reject.
11. Legacy range overlap nhiều slots làm tất cả unavailable.
12. Legacy conflict group tạo quarantine, không chọn winner.
13. Legacy invalid range known field/date tạo full-day fail-closed protection.
14. Legacy unknown scope ngăn rollout enable.
15. Direct occupancy insert vi phạm exact key/range bị PostgreSQL reject, không phụ thuộc service.
16. Deferred lifecycle validation từ chối active booking + released occupancy và inactive booking + active occupancy.
17. Release rollback giữ occupancy active; state rollback cùng transaction.
18. Retry/idempotency không tạo duplicate source lifecycle.
19. Fresh migration và upgrade fixture xác nhận extension, indexes, constraints, FKs và names thực tế.
20. Availability projection khớp write invariant trước/sau commit; cache không ảnh hưởng correctness.

Unit tests vẫn cần cho matrix/status mapping, nhưng không thay các DB concurrency tests trên.

## 13. Risks / Trade-offs

- GiST exclusion và `btree_gist` tăng migration/index complexity nhưng là lớp duy nhất trong ba option biểu diễn tốt fixed slot, full-day và legacy range trong cùng invariant.
- Day guard tăng một row/field/date và write contention, đổi lại lock order rõ, race dễ test hơn; lock quá rộng trên `fields` sẽ giảm concurrency giữa các ngày nên không phải target lâu dài.
- Hai constraints exact-key + range có chi phí write cao hơn một unique index, nhưng cho error identity rõ và bảo vệ template-version overlap.
- Deferred lifecycle validation/trigger cần thiết kế và test kỹ; trigger tùy tiện có thể tạo hidden behavior. Nó chỉ enforce consistency, không được chứa business decision/refund logic.
- Polymorphic `source_type/source_id` đơn thuần không có FK safety. Vì vậy domain detail phải giữ mandatory `occupancy_id` FK, slot ownership dùng composite FK chain đã khóa, và migration case mapping phải durable.
- Conservative legacy quarantine có thể tạo false unavailability. Đây là fail-closed trade-off đã được owner khóa, không phải lý do tự release data.
- Không delete active rows giữ audit tốt nhưng table/index cần retention/partition review về sau; Pilot 0 chưa cần partition nếu chưa có evidence.

## 14. Files Affected During Implementation

S1-01..S1-03 đã thêm V29–V31, occupancy domain/repositories, nullable booking/override references, legacy backfill/readiness, active constraints, selective error mapping và PostgreSQL migration/integration tests. Các file/path còn lại tiếp tục được sửa bởi task downstream tương ứng:

- Flyway V29 tạo day guards/occupancies/structural constraints/domain references/case tables; V30 backfill/readiness; V31 strict-gated `btree_gist` và active constraints. V8/V19 vẫn là legacy baseline, không sửa hồi tố.
- `booking/domain/Booking.java`, `booking/application/BookingService.java`, `OwnerBookingManagementService.java` và các expiry/completion/callback coordinators tương lai.
- `booking/infrastructure/BookingRepository.java`, `BookingAvailabilityRepository.java` và occupancy repositories mới.
- `field/infrastructure/FieldRepository.java` khi thay coarse field lock bằng day guard.
- `pricing/domain/FieldSlotOverride.java`, slot plan/template mappings, `pricing/application/FieldSlotOverrideService.java` và override repositories cho block/closure.
- Offline booking use case/controller và Owner object authorization.
- `common/exception/GlobalExceptionHandler.java` cùng PostgreSQL constraint metadata mapping.
- Legacy preflight/backfill tooling, migration issue mapping và rollout/rollback runbook.
- `FixedSlotBookingIntegrationTests`, `FixedSlotAvailabilityIntegrationTests`, `FreshDatabaseMigrationTests` và PostgreSQL concurrency suites mới.
- Frontend availability/error consumers chỉ hiển thị projection/409; frontend không trở thành correctness layer.

## 15. Downstream Dependencies

- **S0-09:** trace toàn bộ invariant/race/error contract trong tài liệu này sang test owner/frequency/evidence.
- **S0-10:** formal Stage 0 gate review.
- **S1-01:** CLOSED 2026-09-15 — canonical persistence/deferred consistency foundation trong V29.
- **S1-02:** CLOSED 2026-09-16 — preflight, deterministic protective/quarantine legacy backfill and readiness gate in V30.
- **S1-03:** CLOSED 2026-09-16 — V31 strict readiness gate, exact-key/range constraints, metadata error mapping và PostgreSQL race/rollback evidence.
- **S1-04:** CLOSED 2026-09-17 — V32 append-only generation attribution and unified transaction/lock command boundary; PostgreSQL command 10/10 and full backend 198/198 pass.
- **S1-05:** CLOSED 2026-09-17 — field/stadium canonical active-range availability, fixed-slot candidates, transaction visibility và query-plan evidence; migration NONE.
- **S1-06:** CLOSED 2026-09-18 — online create atomically persists booking, occupancy/source generation, history and event; DEC-011 replay and rollback semantics are PostgreSQL-proven; production acceptance remains policy-gated.
- **S1-07:** CLOSED 2026-09-18, verified 2026-09-19 — owner block/closure create/update/delete dùng unified boundary; V34 tombstone lifecycle giữ generation history; PostgreSQL owner suite 7/7, cross-cutting regression 38/38, full backend 222/222 và Java 21 package pass.
- **S1-08:** CLOSED 2026-09-21 — owner-only offline create ghi `CONFIRMED` booking, `CASH/UNPAID` payment, `OFFLINE_BOOKING` occupancy và audit atomically; PostgreSQL 5/5 và online-vs-offline one-winner pass; migration NONE.
- **S2-03/S2-04/S2-05A/S2-06/S2-07:** verified-payment confirmation, expiry, cancellation, late callback và completion phải release/retain occupancy đúng transaction order.
- **S3-01/S3-02:** admin recovery và final concurrency gate không được bypass canonical table.

## 16. Design Conclusion

- **PostgreSQL target có enforce unified invariant không?** Ready schema sau V31 enforce mọi claim đã ghi vào canonical ledger: partial unique chứng minh exact fixed-slot key và GiST exclusion chứng minh không có active temporal overlap. Production invariant end-to-end chỉ hoàn tất sau khi các write paths cut over và bắt buộc ghi occupancy.
- **Có path online/offline/block/closure bypass constraint không?** Không trong các Stage-1 production writers đã cut over: S1-06/S1-07/S1-08 bắt buộc canonical reference trong cùng unified transaction. Lifecycle release/expiry/cancellation tiếp tục phải giữ boundary này trong các task downstream.
- **Legacy có fail closed không?** Có. Known range dùng protective range; unknown time dùng full-day quarantine; unknown scope chặn rollout enable.
- **Còn decision P0 cần owner khóa trong S0-13 không?** Không. Conflict khi activation gặp active claim được reject, không auto-cancel/auto-resolve; đây là hệ quả trực tiếp của invariant đã khóa.
