# Current State của Football Booking

## Production sau BD-10

[DEC-013](DECISION_LOG.md#dec-013) chốt ngày 23/12/2026. Đọc [SRS và truy vết Q1–Q11](docs/production-srs.md#truy-vết), [rà soát](docs/production-readiness-review.md), [thứ tự DF](docs/booking-demo-deferred-work.md#thứ-tự-thực-hiện) và [nhật ký production](docs/production-execution-log.md). **Chưa cho phép tiền thật hoặc Pilot.** DF-01 bị chặn ở bước xác minh merchant Sandbox. DF-02 đến DF-12 chưa triển khai trong đợt này.

Tại `1ec9679` có 45 migration runtime, V40 cho chính sách, V42 cho hoàn tất và V43–V47 cho các bước sau. Cả hai luồng tạo đơn lấy chính sách có phiên bản. Đã có API thu tiền mặt, hủy, hết hạn và thử nghiệm hoàn trong phạm vi BD. Còn phải nghiệm thu production, gồm S2-03A, S2-04A, chi trả và khôi phục. Các nhận định thiếu nguồn chính sách hoặc chưa có tác vụ trong phần audit cũ chỉ đúng tại ngày ghi nhận.

## BD-10 • 16/12/2026

**DEMO_READY — payment/refund MOCK**

[Runbook tiếng Việt](docs/booking-demo-runbook.md) và [bằng chứng](docs/evidence/bd-10/README.md) cho build ứng dụng 7846ea93a5af16bb38c338e6827f2347ab32768b cùng seed và trình diễn BD-10. Đã diễn tập hai lần trên DB mới, dừng và mở lại JAR cùng PostgreSQL, đọc lại đúng đơn và ca trống. DT-25..29 qua 5/5 trên cùng mã, dùng Clock inject trong test. Hồi quy đạt 456 backend, 132 frontend và 2 Playwright cũ.

Chỉ áp dụng cho demo cô lập. Chưa kiểm chứng VNPay thật, hoàn tiền thật, Pilot hoặc production. V39 chỉ có bằng chứng so sánh fixture tổng hợp trên DB riêng. Xem [các việc hoãn](docs/booking-demo-deferred-work.md). Các mốc bên dưới phản ánh thời điểm audit trước demo.

## Phạm vi audit lịch sử

Ngày audit ban đầu: 2026-09-10; runtime/implementation evidence cập nhật: 2026-10-08
Nguồn chỉ đạo: Football Booking Final Master Plan v1.0 ngày 2026-09-09  
Phạm vi: kiểm tra tĩnh repository và chạy build/test có thể thực hiện trong môi trường hiện tại. Tài liệu này không coi sự hiện diện của entity, controller hoặc UI là bằng chứng hoàn thành.

## Kết luận điều hành

Repository đã là một modular monolith có phạm vi chức năng rộng. Đến 2026-10-08, S0-09, M0-01, `S1-00A` through `S1-08`, `S2-01` và `S2-02` đã CLOSED; `S2-02A` đã IMPLEMENTED nhưng chưa CLOSED do còn thiếu merchant-approved Sandbox contract test. Online create, owner block/closure và owner offline create dùng canonical occupancy boundary; V35 đã tách payment/refund persistence; V36 bổ sung transition audit; V37 bổ sung immutable VNPay attempts và durable provider-event evidence. Existing-booking status mutation đã gom vào một guard theo DEC-001; generic payment prototype đã bị loại khỏi production surface. S2-03 đã CLOSED cho local code/test slice theo DEC-007 exception; V38 nối atomic verified paid-to-confirmed và durable retry vào IPN. S2-07 đã CLOSED (LOCAL CODE/TEST SCOPE): bounded completion worker dùng central guard và atomic canonical occupancy release; bản thử ngày 2026-12-15 dùng V42 cho retry metadata/index sau V40. Xem [kiểm chứng V42](docs/evidence/s2-07/README.md). Backend có 40 migration. Production online endpoint vẫn cố ý fail closed với `CANCELLATION_POLICY_REQUIRED` vì S2-05A chưa có authoritative policy source; expiry/cancellation occupancy release, refund execution/reservation và late-callback orchestration vẫn là downstream. Kết quả này không phải production/staging activation hoặc Pilot 0 readiness.

**Sequencing update — project owner approved 2026-10-07:** S2-03 đã hoàn tất local implementation/test trên S2-02A local foundation PASS bằng synthetic signed provider observations đi qua actual adapter trên PostgreSQL; full backend 325/325 và Java 21 package PASS. S2-02A vẫn chưa CLOSED do chưa có merchant Sandbox execution. Đây là exception cho dependency code/test của S2-03; merchant Sandbox PASS vẫn bắt buộc trước real-payment activation/Pilot và không mở runtime mock-success flow.

## Project structure

| Khu vực | Vai trò | Bằng chứng chính |
|---|---|---|
| `frontend/` | React SPA theo feature | React 19, TypeScript 5.9, Vite 7, React Router, TanStack Query, Axios, React Hook Form, Zod; Vitest và Playwright |
| `backend/` | Spring Boot modular monolith | Java 21 target, Spring Boot 4.1, MVC, Security, JPA, Flyway, WebSocket, Actuator, Prometheus |
| `backend/src/main/resources/db/migration/` | Schema PostgreSQL | 40 migration Flyway, gồm immutable snapshots, canonical timestamps, occupancy persistence/backfill/constraints/source generations, online-create idempotency, owner-override tombstones, payment/refund lifecycle, booking transition audit, VNPay attempt/event evidence, atomic online payment completion ledger và S2-07 completion retry metadata/index |
| `backend/deploy/` | Tài liệu và cấu hình deploy | Docker, Caddy, staging/production/rollback, chat load test |
| `.github/workflows/ci.yml` | CI | Workflow tồn tại; cần đối chiếu kết quả thực tế trên remote CI trước khi dùng làm gate |
| `docs/` | Contract và kế hoạch kỹ thuật hiện có | WebSocket contract, fixed-slot booking, frontend API map, production scale plan |

## Công nghệ và nguyên tắc kiến trúc quan sát được

- Kiến trúc là Spring Boot monolith chia package theo module nghiệp vụ; không thấy microservice hoặc queue.
- PostgreSQL/JPA/Flyway đang lưu booking, payment, slot, stadium, owner và audit. Đây phù hợp nguyên tắc source of truth.
- Backend hiện không có dependency Redis. Chat presence/typing và simple broker chạy in-memory, được tài liệu deploy giới hạn một replica. Việc chưa dùng Redis không vi phạm nguyên tắc “Redis chỉ hỗ trợ”, nhưng giới hạn scale ngang phải được giữ rõ.
- Frontend không có API cho phép tự gán `PAID`, `REFUNDED` hoặc `CONFIRMED`; thay đổi tiền nằm ở backend callback/owner cash action.
- Docker Compose, Caddy TLS, health/readiness, Prometheus endpoint và backup container đã có cấu hình/tài liệu.

## Module backend

| Module | Implementation đã tìm thấy | Mức chứng minh |
|---|---|---|
| `auth`, `user`, `config/security` | đăng ký, đăng nhập, refresh token, Google login, reset password, profile, role guard, rate limit | Có unit/integration test; full Java 21/PostgreSQL suite đã chạy trong S0-09 runtime baseline |
| `owner`, `stadium`, `field`, `pricing` | đăng ký owner/location, sân/field, opening hours, fixed-slot plan/template/override | Có service, migration, UI và integration test |
| `booking` | availability, tạo fixed-slot, list/detail/cancel, guarded completion và history | S2-07 implements bounded auto-completion, guarded actual timestamp/history/publication và atomic occupancy release; existing canonical manual completion shares the boundary. Expiry/cancellation release, policy và financial orchestration còn downstream |
| `payment` | canonical payment/refund entities, V35 constraints, V37 VNPay 2.1.0 adapter, immutable attempt/TxnRef, signed checkout và durable IPN evidence | S2-02A foundation và S2-03 atomic normal effect/retry PostgreSQL PASS; còn thiếu merchant-approved Sandbox contract, expiry, cumulative refund reservation và late/reconciliation handling |
| `admin`, `notification`, `review` | quản trị user/booking, audit một số action, notification, review | Có implementation/test nhưng chưa có operational recovery/timeline hợp nhất theo Master Plan |
| `file`, `storage`, `safety`, `community`, `chat` | upload, moderation, forum, direct chat, WebSocket | Phạm vi rộng hơn core booking; không được dùng để suy ra gate Stage 0–3 đã đạt |

## Trạng thái build và test

| Lệnh | Kết quả | Diễn giải |
|---|---|---|
| `npm.cmd test -- --maxWorkers=4` tại `frontend/` | PASS 2026-09-14 | 31 test files, 97 tests pass; worker cap tránh timeout do host contention; một số booking/owner assertions encode behavior cũ |
| `npm.cmd run build` tại `frontend/` | PASS 2026-09-14 | `tsc -b` và Vite production build, 446 modules transformed sau khi regenerate OpenAPI |
| `mvn.cmd -DskipTests package` tại `backend/` | PASS 2026-09-16 | Backend compile, test-compile và tạo Spring Boot JAR bằng Temurin Java 21.0.12.1 sau S1-03 changes |
| Isolated backend non-DB tests | PASS 2026-09-12 | 31 tests, 0 failure/error |
| PostgreSQL/Testcontainers smoke | PASS 2026-09-13 | PostgreSQL 17 container start/connect và cleanup bình thường; 1/1 integration test pass |
| `FreshDatabaseMigrationTests` | PASS 2026-09-16 | 7/7 trên PostgreSQL 17.11; fresh/ready targets lên V31 với named unique/GiST guards; fixture `3:3:3:false` bị V31 reject, giữ V30, không cài partial DDL và không đổi quarantine/history/checksum |
| `FreshDatabaseMigrationTests` S1-04 rerun | PASS 2026-09-16/17 | 8/8 trên PostgreSQL 17.11; fresh/upgrade lên V32, fixture V31 có current closure được backfill generation 1 mà occupancy/domain row không đổi; history update bị reject |
| `UnifiedOccupancyCommandIntegrationTests` | PASS 2026-09-17 | 10/10 real PostgreSQL scenarios pass: reserve/release/reactivate/replay, replace/rollback, injected failure rollback, aggregate-create-after-day-lock, B100 multi-generation attribution, reserve races, reserve-release, reserve-replace, opposite multi-key order và booking-vs-owner-block |
| S1-04 unit + selective mapping | PASS 2026-09-17 | command guards/error classification 4/4; named occupancy mapping regression 5/5; relevant booking unit/domain regression 9/9 |
| S1-05 canonical availability | PASS 2026-09-17 | canonical repository 6/6; field/stadium API 4/4; six-source matrix, boundary, released history, orphan legacy override protection, real commit/rollback visibility, replace atomicity và EXPLAIN index evidence |
| S1-01..S1-05 targeted regression | PASS 2026-09-17 | 51/51 trên PostgreSQL 17.11/Testcontainers |
| `mvn.cmd -DskipTests package` sau S1-04 | PASS 2026-09-17 | Java 21 compile, test-compile và Spring Boot JAR pass |
| `mvn.cmd -DskipTests package` sau S1-05 | PASS 2026-09-17 | Java 21 compile, test-compile và Spring Boot JAR pass; không có migration mới |
| `mvn.cmd -DskipTests package` sau S1-06 | PASS 2026-09-18 | Java 21 compile, test-compile và Spring Boot executable JAR/repackage pass |
| `btree_gist`/GiST capability probe | PASS 2026-09-13 | Extension 1.7 tạo được; adjacent `[start,end)` ranges pass, overlap bị named exclusion constraint reject |
| `mvn.cmd clean test` tại `backend/` | PASS 2026-09-18 (S1-06) | Java 21/PostgreSQL 17.11/Testcontainers: 215 tests, 0 failures, 0 errors, 0 skipped |
| S1-06 targeted PostgreSQL/API suite | PASS 2026-09-18 | 18/18: atomic success, replay/concurrent retry/customer scope, exact/range races, canonical protections, both rollback directions, tampering, ownership mismatch và production policy gate |
| S1-06 migration/OpenAPI/unit regression | PASS 2026-09-18 | 10/10; V33 fresh/representative upgrades, idempotency constraints/index và required header/200+201 contract |
| S1-06 frontend booking/full test/build | PASS 2026-09-18 | Booking page 6/6; full suite 31 files, 98/98; TypeScript/Vite production build pass; client reuses command key after unknown network outcome |
| S1-07 owner override PostgreSQL/API | PASS 2026-09-19 | 7/7: ownership, block/full-day closure races, existing booking, full-day availability, adjacency, legacy/quarantine, replace/delete rollback, update/delete race và tombstone history/idempotency |
| S1-07 cross-cutting PostgreSQL regression | PASS 2026-09-19 | 38/38: V34 fresh/upgrade, S1-04 unified boundary, S1-05 canonical availability, slot-plan cleanup và S1-06 fixed-slot/policy gate |
| `mvn clean test` sau S1-07 | PASS 2026-09-19 | Java 21/PostgreSQL 17/Testcontainers: 222/222, 0 failures, 0 errors, 0 skipped |
| `mvn -DskipTests package` sau S1-07 | PASS 2026-09-19 | Java 21 compile/test-compile và Spring Boot executable JAR/repackage pass |
| S2-01 migration/persistence/payment/OpenAPI targeted | PASS 2026-09-19 | V34→V35 1/1; constraints/concurrency 5/5; payment integration 6/6; OpenAPI 1/1; fresh/representative migration 8/8 trên PostgreSQL 17.11 |
| `mvn.cmd clean test` sau S2-01 | PASS 2026-09-20 | Java 21/PostgreSQL 17.11/Testcontainers: 228/228, 0 failures, 0 errors, 0 skipped |
| `mvn.cmd -DskipTests package` sau S2-01 | PASS 2026-09-20 | Java 21 compile/test-compile và Spring Boot executable JAR/repackage pass |
| S2-01 frontend/OpenAPI | PASS 2026-09-19 | Canonical `frontend/openapi.json` regenerated; 31/31 test files, 98/98 tests; TypeScript/Vite build, 446 modules transformed |
| `mvn.cmd clean test` sau S1-08 | PASS 2026-09-21 | Java 21/PostgreSQL 17/Testcontainers: 233/233, 0 failures, 0 errors, 0 skipped; fresh/upgrade migration 8/8 |
| `mvn.cmd -DskipTests package` sau S1-08 | PASS 2026-09-21 | Java 21 compile/test-compile và Spring Boot executable JAR/repackage pass |
| S1-08 frontend/OpenAPI | PASS 2026-09-21 | Snapshot 109 paths/137 operations/124 schemas; 32/32 test files, 101/101 tests; TypeScript/Vite production build, 447 modules transformed |
| S2-02 transition/migration/API targeted | PASS 2026-09-23 | Policy/service 61/61; V36 fresh/upgrade 9/9; booking authorization + forced-history rollback 6/6; booking/payment/owner regression 20/20 trên PostgreSQL 17.11 |
| `mvn.cmd test` sau S2-02 final | PASS 2026-09-23 | Java 21/PostgreSQL 17.11/Testcontainers: 296/296, 0 failures, 0 errors, 0 skipped; gồm OpenAPI contract 1/1 và V36 migration 9/9 |
| `mvn.cmd -DskipTests package` sau S2-02 | PASS 2026-09-23 | Java 21 compile/test-compile và Spring Boot executable JAR/repackage pass |
| S2-02A targeted backend | PASS 2026-09-29 | Adapter/service 5/5; VNPay PostgreSQL integration 5/5; Admin notification regression 4/4; V37 fresh/upgrade migration 9/9; OpenAPI 1/1 |
| `mvn -q test` sau S2-02A | PASS 2026-09-29 | Java 21/PostgreSQL 17/Testcontainers: 305 tests, 0 failures, 0 errors, 6 obsolete generic-callback tests disabled |
| S2-02A package/frontend | PASS 2026-09-29 | Backend executable package, frontend payment component 1/1 và TypeScript/Vite production build PASS; full frontend có 2 unrelated pre-existing timing failures ngoài payment slice |
| S2-02A cleanup/hardening full backend | PASS 2026-10-07 | 304/304, 0 failures/errors/skipped; VNPay integration 9/9, adapter 5/5 và payment service 1/1. Generic disabled suite/shims đã xóa; thêm reuse/new attempt identity, authorization, unknown/anti-poisoning và exact raw-purge boundary. Merchant account/configuration chưa có nên Sandbox closure vẫn BLOCKED |
| Current fixed-slot concurrent booking | PASS 2026-09-13 | Hai request đồng thời trả 201+409, một booking persist; adjacent slot vẫn thành công |
| `backend/mvnw.cmd test` | Không chạy được | Wrapper script lỗi `Cannot index into a null array`; Maven cài sẵn được dùng để kiểm tra thay thế |
| `npm.cmd run test:e2e` | Default command chưa xanh; đã triage 2026-09-12 | Customer `/account` assertion obsolete vì current route chủ đích là `/fields`; owner test body pass 1/1 trong 39.3s trên prebuilt preview, stall do build ~77s vượt web-server startup window. Hai spec mock API nên không chứng minh backend/gateway |

## Đối chiếu theo Stage

### Stage 0 Audit và Business Lock — COMPLETE, S0-10 GATE OPEN

- Audit code và risk/backlog: được thực hiện trong bộ tài liệu này.
- State machines, occupancy matrix và canonical PostgreSQL design đã được khóa. S0-13 chọn lifecycle ledger chung; S1-01 triển khai persistence foundation, S1-02 preflight/backfill và S1-03 bật partial unique exact-slot cùng GiST active-range exclusion sau strict readiness gate.
- Money flow: platform merchant, platform chịu gateway fee, commission bằng 0 trong Pilot 0, payout sau completed/hold và settlement blockers đã được duyệt; schema chưa có gross/payment/platform/owner receivable/settlement fields.
- Test strategy P0: invariant A–O, obsolete assertions và missing tests đã map trong `docs/p0-test-traceability.md`; Java 21/PostgreSQL runtime baseline đã xác minh ngày 2026-09-13.
- S0-16 đã khóa `Asia/Ho_Chi_Minh`, canonical `TIMESTAMPTZ`/`Instant`, fixed-slot derivation, `[startAt,endAt)`, expiry 10 phút, authoritative `Clock`, completion và legacy fail-closed occupancy.
- Playwright đã triage; smoke, migrations, capability, full suite và current concurrency đã chạy. Mocked Playwright không được coi là cross-stack/provider evidence và thuộc downstream slices.
- Resolution package ngày 2026-09-13 đã khóa DEC-005 non-temporal snapshots/provenance và sửa ownership/dependency/traceability. M0-01 đã CLOSED với full backend suite 160/160. Formal S0-10 re-review đã xác nhận không còn P0 planning/decision/dependency blocker và mở production implementation gate.
- `S1-00A` đã CLOSED ngày 2026-09-14 với migration V26, snapshot/provenance/API/write-path và PostgreSQL evidence. Kết quả này không đóng mandatory cancellation-policy-write invariant của `S2-05A` và không mở Pilot 0.
- `S1-00B` đã CLOSED ngày 2026-09-14 với V27/V28, `Instant`/`TIMESTAMPTZ`, HCM fixed-slot resolution, 10-minute expiry foundation, actual transition timestamps, injected `Clock`, deterministic legacy provenance, immutable guards và API/OpenAPI evidence. Kết quả này không triển khai scheduler hoặc unified occupancy.
- `S1-01` đã CLOSED ngày 2026-09-15 với V29, day guard, canonical occupancy ledger/history, six source types, generated half-open `TSTZRANGE`, composite plan/template ownership FKs, nullable expand-compatible domain references, durable legacy quarantine mapping và deferred commit-time consistency validation. Tại boundary S1-01, production write paths/backfill/active constraints chưa bật; V30/V31 sau đó đã hoàn tất phần backfill và schema constraints.
- `S1-02` đã CLOSED ngày 2026-09-16 với V30 deterministic preflight/backfill, protective/quarantine coverage, durable case mapping và readiness report. Fixture âm có chủ đích tạo `3:3:3:false`; tuple này không mô tả dữ liệu production.
- `S1-03` đã CLOSED ngày 2026-09-16 với V31. Mỗi target bắt buộc có `s1_03_ready = true`; false/missing hoặc live evidence không khớp làm migration rollback trước `btree_gist`, unique index và GiST constraint. Migration không sửa, release hay resolve legacy/quarantine. Named `23505/23P01` được map chọn lọc thành `SLOT_OCCUPANCY_CONFLICT` 409. Production database chỉ được activate sau khi đánh giá readiness trên chính target đó.
- `S1-04` đã CLOSED ngày 2026-09-17 với V32 append-only source-generation history và `UnifiedOccupancyCommandService`. Boundary sở hữu reserve/release/replace transaction, sorted day locks, post-lock domain/occupancy re-read, explicit correlation replay, selective conflict mapping và deadlock/timeout classification không blind retry. Migration 8/8, command PostgreSQL 10/10, occupancy 7/7, mapping 5/5 và full backend 198/198 đều pass.
- `S1-05` đã CLOSED ngày 2026-09-17. Field và stadium availability giữ candidate fixed-slot từ published `SlotTemplate`, resolve `[startAt,endAt)` bằng `Asia/Ho_Chi_Minh`, rồi dùng một batch PostgreSQL query trên active `field_slot_occupancies`. Exact `(field,date,template)` chỉ short-circuit sang unavailable; range overlap vẫn authoritative cho closure/full-day/legacy/quarantine và different-template ranges. Template bookability quyết định candidate eligibility, nhưng restrictive override không có canonical claim không được tự chặn slot; override price vẫn enrich response. Release/replace chỉ đổi projection sau commit; rollback giữ projection cũ. Không Redis/frontend correctness, không migration.
- `S1-06` đã CLOSED ngày 2026-09-18. Online create dùng sorted day guard và unified reserve transaction, resolve slot/time/price/status/policy ở server, ghi immutable booking snapshot + occupancy/source generation + history + synchronous event atomically. DEC-011 replay trả cùng booking mà không nhân effect; V33 giữ key/fingerprint nullable cho legacy và unique theo customer. Same-slot/range overlap, block/closure/quarantine, rollback trước/sau occupancy và tampering đều có PostgreSQL evidence. Do S2-05A chưa tồn tại, production gate không fabricate policy và từ chối mọi online create; test-only valid policy seam chỉ chứng minh future valid path.
- `S1-07` đã CLOSED ngày 2026-09-18. Owner block/maintenance/closure dùng unified reserve/replace/release với sorted day guards và post-lock ownership/domain re-read. Slot override giữ fixed-slot; full-day closure dùng HCM day range; booking/block/closure/quarantine conflict không có precedence và trả stable 409. V34 thêm active-only tombstone lifecycle để delete atomically release nhưng giữ V32 generation history; repeated delete idempotent, retired update bị từ chối và recreate dùng identity mới. PostgreSQL suite chứng minh authorization, block-vs-book one-winner, closure/full-day conflict, adjacency, legacy/quarantine, replace rollback, update/delete race, delete rollback và S1-05 availability.
- `S1-08` đã CLOSED ngày 2026-09-21. `POST /api/owner/bookings` và owner UI chỉ gửi customer/field/date/fixed-slot/contact/notes; backend khóa day, re-read ownership/customer, resolve time/price, rồi ghi booking `CONFIRMED`, payment `CASH/UNPAID`, `OFFLINE_BOOKING` occupancy và owner audit atomically. Customer không còn tự chọn CASH. Online-vs-offline race có đúng một success; conflict/rollback/source/amount có PostgreSQL evidence. Full backend 233/233, frontend 101/101 và cả hai production package/build đều xanh. Mark-paid không thuộc slice này và vẫn do S2-08 sở hữu.

### Stage 1 Availability và Core Booking — Các writer S1-05..S1-08 đã hoàn tất; online enablement còn policy-gated

Đã có bằng chứng:

- Search/filter text, location, field type, price và date; fixed-slot availability theo plan/day/override.
- Field/stadium active checks, opening hours/plan và block/maintenance/closed override.
- `BookingService.create` đi qua `UnifiedOccupancyCommandService`; PostgreSQL exact-slot unique và GiST range exclusion là lớp bảo vệ cuối cùng.
- API yêu cầu `Idempotency-Key` UUID; first commit trả 201, committed replay trả 200, key reuse khác intent trả 409.
- Frontend chặn double submit, gửi header và giữ cùng key qua retry khi chưa nhận được phản hồi server.
- S1-00A lưu immutable `bookingPrice`, `grossAmount`, `currency=VND`; booking mới lấy giá server-side và ghi `financialSnapshotProvenance=NATIVE`. Legacy exact whole-VND totals được copy deterministically; evidence không đủ giữ `LEGACY_UNKNOWN`.
- Cancellation-policy snapshot đã có normalized tier storage, schema/policy version fields và provenance độc lập. Legacy booking có thể giữ `LEGACY_UNKNOWN`; S1-06 production online path không fabricate policy và fail closed, còn valid-policy seam ghi complete `NATIVE` snapshot.
- Booking mới persist immutable `startAt/endAt` resolved từ local slot trong `Asia/Ho_Chi_Minh`; online pending-payment booking persist `expiresAt = createdAt + 10 phút`; completion/cancellation hiện có ghi actual transition instant. API expose các timestamp canonical bằng ISO-8601 và write paths dùng injected `Clock`.
- V29 tạo `field_occupancy_days` và `field_slot_occupancies`, lưu source/domain identity preallocated, audit/correlation và release history bất biến. Booking/override có nullable composite occupancy reference cho expand phase; DB từ chối orphan, sai field/plan/template, sai date/range/source hoặc active/inactive lifecycle drift tại commit.

Contract và giới hạn còn lại:

- Offline booking dùng cùng `Booking` aggregate và canonical occupancy thay vì entity song song. Owner create API/UI đã có; schema hiện hành yêu cầu registered active CUSTOMER cùng immutable contact snapshot. Guest/walk-in không có customer account không nằm trong contract đã duyệt.
- Production `BookingService`, `OwnerOfflineBookingService` và `FieldSlotOverrideService` đã cut over sang unified occupancy cho online booking, offline booking và active owner block/closure. Các source khác và lifecycle release vẫn theo task downstream tương ứng.
- Production availability không còn dựng occupancy từ `bookings` hoặc cache/frontend; cả field và stadium read cùng canonical ledger. Online create cũng dùng ledger này và không còn dựa vào legacy conflict pre-check làm correctness boundary.
- DEC-010 đã khóa rằng online booking, offline booking, owner block và closure phải dùng chung occupancy rule. V29 có canonical ledger/consistency layer; V30 preflight/backfill; V31 cài active exact-slot/GiST overlap guards khi readiness true; V32 giữ attribution qua nhiều generation. Các writer Stage 1 hiện đều đi qua unified boundary; lifecycle release còn theo các task Stage 2.
- Target mới là fixed-slot-only: occupancy key `field + booking_date + slot`; frontend không được gửi arbitrary time range. Full-day closure chặn mọi slot trong ngày. Legacy active range phải chặn mọi fixed slot overlap; record không xác định được range phải fail closed bằng cách chặn `field + bookingDate` hoặc giữ flow disabled cho phạm vi chưa xác định đến khi P0 review hoàn tất.
- S0-13 target design dùng `field_slot_occupancies` làm canonical lifecycle/history table và `field_occupancy_days` làm deterministic lock guard; V32 thêm generation attribution và S1-04 boundary implement atomic orchestration primitive. S1-06/S1-07/S1-08 đã wire online, owner block/closure và offline create; lifecycle tasks còn lại vẫn phải dùng cùng boundary.
- Booking đã có authoritative immutable financial snapshot và expand-compatible cancellation-policy snapshot storage. Tên sân, tên field và địa chỉ vẫn dereference quan hệ hiện tại; presentation snapshots không thuộc S1-00A bắt buộc.
- Legacy `bookingDate/startTime/endTime` vẫn được giữ để compatibility; canonical timestamps, occupancy foundation, V30 protective/quarantine backfill và V31 gated constraints đã tồn tại. S2-07 completion worker dùng canonical model; expiry/cancellation workers và các lifecycle slice còn lại chưa cut over.
- Chưa có authoritative cancellation-policy persistence/configuration/source. S1-06 đã enforce bằng fail-closed production gate; online booking chỉ được nhận sau khi S2-05A cung cấp complete valid policy snapshot.
- Chưa có staging E2E được xác nhận trong audit này.

### Stage 2 Payment Cancellation Refund — S2-01/S2-02 CLOSED, orchestration còn mở

Đã có bằng chứng:

- V35 tách canonical `refunds` khỏi payment. Payment chỉ persist `UNPAID/PENDING/PAID/FAILED/NEEDS_REVIEW`; refund chỉ persist `REFUND_PENDING/REFUNDED/REFUND_FAILED/NEEDS_REVIEW`; không có persisted `NONE`.
- Refund giữ attempt reference, amount/original amount, method/provider, evidence/acknowledgement, timestamps và optimistic version. Payment cũng giữ optimistic version.
- Refund intent mới luôn bắt đầu `REFUND_PENDING`; domain và DB cấm `REFUNDED` thiếu acknowledgement/evidence, và provider refund còn bắt buộc provider reference.
- Whole-VND/per-row amount constraints đã có. Legacy `REFUNDED` exact được giữ thành payment `PAID` + refund `NEEDS_REVIEW`; ambiguous/cancelled được fail closed; không dựng provider evidence giả và không xóa legacy refund columns.
- Booking cancellation/rejection không còn ghi payment-level `CANCELLED/REFUNDED` hoặc suy payment outcome; cash payment bắt đầu `UNPAID`. S2-03 chỉ apply normal success, late financial/refund orchestration vẫn do S2-06/S2-05 sở hữu.
- API/OpenAPI trả refund collection và versions theo kiểu additive; frontend hiểu status canonical. Expand/migrate/contract plan nằm tại `docs/payment-refund-persistence.md`.
- S2-07 implements configurable finite completion worker, authoritative Instant/endAt, actual completedAt/history/publication và atomic occupancy release qua central guard. Online/offline financial blockers không chặn completion và không bị sửa; canonical manual completion shares the boundary. V42 chỉ thêm retry metadata/index; settlement BLOCKED/hold chưa có persistence và vẫn do S2-09 sở hữu. Verification/contract: `docs/system-auto-completion.md`.

Khoảng trống P0 còn lại:

- S2-02A đã thay generic checkout/callback production surface bằng VNPay 2.1.0 adapter, immutable PaymentAttempt/TxnRef và durable normalized IPN events trong V37. Signature/merchant/reference/relation/currency/exact amount được verify; mismatch không mutate Payment/Booking. PostgreSQL fingerprint unique là idempotency authority; raw evidence được redact và purge sau 180 ngày, normalized evidence giữ cùng payment history.
- DEC-013 Q4 cập nhật giới hạn thành `totalRefundedAmount + reservedRefundAmount <= originalPaidAmount`. V35 kiểm tra từng dòng. S2-05 phải chứng minh giới hạn tổng dưới khóa cho mọi nghĩa vụ còn mở.
- `expiresAt` đã persist nhưng scheduler expiration, atomic occupancy release và callback-vs-expiry race thuộc S2-04/S2-06.
- S2-02 đã gom existing-booking mutation vào `BookingTransitionService`, khóa exact matrix/actor/source/time/payment, ghi actor/reason/correlation và giữ legacy status read-only. Generic callback đã bị loại; S2-02A cung cấp official verified evidence và S2-03 đã atomically chuyển Payment PAID + Booking CONFIRMED qua guard, SYSTEM history và persisted completion.
- Cancellation-policy authoritative source/calculation/customer authorization thuộc S2-05A. Offline owner-only create đã đóng ở S1-08; guarded cash mark-paid vẫn thuộc S2-08. Offline create không fabricate policy snapshot trong lúc S2-05A chưa tồn tại.
- Settlement, payout, adjustment và admin recovery vẫn chưa triển khai; thuộc S2-09–S2-12/S3-01.

S0-15 money arithmetic vẫn authoritative: integer VND, `HALF_UP`, platform fee 0, gateway fee là platform expense, hold 24 giờ và ledger-derived payout. S2-01 chỉ hoàn thành payment/refund persistence foundation; không tuyên bố provider execution, settlement hoặc Pilot readiness.

### Stage 3 Owner và Admin Operational MVP — Một phần, chưa đạt

- Owner có list/filter/detail booking, quick action tạo offline cash booking từ canonical availability và các action confirm/reject/complete legacy hiện hành; có schedule/slot plan UI và override.
- Chưa có calendar day/week hợp nhất online/offline/block/closed/payment.
- Chưa có customer search/autocomplete cho quick action; contract hiện nhận registered customer ID. Mark-paid và remaining offline payment surface thuộc S2-08; completion source/time/ownership/idempotency và canonical release đã dùng shared S2-07 boundary.
- Admin có các màn quản trị nhưng chưa thấy lookup hợp nhất bằng gateway reference, timeline booking/payment/refund, recovery command có preview/guard/reason/audit.
- Có email reset password, notification nội bộ, Actuator/Prometheus và một số alert gợi ý cho chat; chưa đủ bảy alert tối thiểu tập trung booking/payment/availability.
- Có backup/restore scripts và runbook, nhưng chưa có bằng chứng restore drill, RPO/RTO hoặc contact list.

### Stage 4 Controlled Pilot 0 — Chưa đủ điều kiện vào

Stage 0–3 chưa đạt và còn P0 về money integrity, policy snapshot cutover, late callback/recovery và lifecycle release. Offline reservation create đã có; production configuration vẫn chưa có bằng chứng gateway thật, alert trực, backup gần nhất hay rehearsal.

### Stage 5 Production Hardening — Có nền móng, chưa đạt

Có Security, validation, CORS, rate limits, structured request ID, metrics, Docker/Caddy, CI file, backup/rollback documentation. Chưa có dữ liệu pilot để đóng P0/root cause; chưa có restore drill, RPO/RTO, dependency/security scan evidence, core load test, gateway timeout/retry hoặc audit/privacy review hoàn chỉnh.

### Stage 6 Beta Pilot — Chưa bắt đầu

Không có bằng chứng cohort 5–10 owner, 50–100+ user, game-day exercises hoặc weekly go/no-go dựa trên completed booking và money integrity.

### Stage 7 Public Launch — Chưa bắt đầu

Chưa chốt geography/capacity/support/SLO/launch owner; chưa có launch rehearsal, incident commander hoặc review 24h/72h/2 tuần.

## Bằng chứng không được diễn giải quá mức

- Online-vs-online và online-vs-offline fixed-slot concurrency có runtime PASS trên PostgreSQL; target ledger persistence/deferred consistency, cross-source runtime orchestration và active exact-slot/GiST conflict đều có evidence cho các writer Stage 1 đã cut over. Final lifecycle matrix vẫn thuộc S3-02.
- Playwright outcomes đã được giải thích nhưng default command chưa xanh và chỉ mock API; không được dùng làm bằng chứng E2E backend/payment dù test body pass.
- Quick action owner chứng minh create offline qua API/component tests; UI schedules vẫn không phải unified calendar online/offline/block/payment.
- DB field `refund_reference` không chứng minh tiền đã được gateway hoàn.
- Tài liệu backup không chứng minh restore đã được diễn tập.
- S2-02A code-level contract đã có deterministic VNPay HMAC-SHA512 fixtures và PostgreSQL duplicate/concurrency/out-of-order/retention evidence 5/5 PASS. Merchant-approved Sandbox contract test chưa chạy vì credentials/network configuration chưa được cung cấp; đây là closure blocker duy nhất còn lại.

## S2-03 local closure evidence — 2026-10-07

Status: **CLOSED (LOCAL CODE/TEST SCOPE)** theo DEC-007 clarification. Implementation contract/audit/required-case map tại `docs/atomic-paid-to-confirmed.md`. S2-02A vẫn IMPLEMENTED; LOCAL FOUNDATION PASS; CLOSURE BLOCKED bởi merchant-approved Sandbox test. Local S2-03 success không mở real-payment/Pilot gate.

- Production IPN ingest/verify/persist evidence trong transaction riêng trước khi gọi atomic processor bằng event UUID. Return vẫn display-only. Business re-read Event → Attempt → Payment → Booking và exact VND/snapshot/identity/active online occupancy; SYSTEM transition qua existing guard.
- Lock order: day guard → booking → payment → occupancy → event. Payment, Booking, history, synchronous persisted notifications, completion ledger và event APPLIED/ALREADY_APPLIED cùng commit/rollback; không REQUIRES_NEW business partial commits.
- Exact duplicate vẫn retry pending effect; distinct same-charge evidence giữ riêng và link completion gốc. Worker retry chỉ đọc persisted trusted evidence; failure trả IPN 99/HTTP error, giữ pending evidence và technical error metadata. Không dùng receivedAt precedence, không downgrade PAID.
- Occupancy giữ ACTIVE → ACTIVE, cùng row/source/generation; terminal/legacy/ineligible/split/missing/released state không revive/reclaim/refund/repair. Different charge identity trên finalized payment giữ pending cho downstream review. S2-06 sở hữu late handling; S2-04/S2-05/S2-05A/S3-01 dependencies không đổi.

| Validation executed | Actual result |
|---|---|
| Final targeted S2-03 orchestration + VNPay foundation | 29/29: 20 orchestration + 9 foundation; 0 failures/errors/skipped |
| Selected migration/payment/booking/trust/OpenAPI regressions | 94/94; 0 failures/errors/skipped |
| V38 fresh/representative upgrade + V37 evidence-preservation upgrade | 10/10: FreshDatabaseMigrationTests 9 + OnlinePaymentCompletionMigrationTests 1; included in regression/full suite |
| `mvn -q clean test` | 325/325; 0 failures, 0 errors, 0 skipped; Java 21.0.12.1 + PostgreSQL 17/Testcontainers |
| `mvn -q -DskipTests package` | PASS; executable Spring Boot JAR |
| OpenAPI contract | 1/1 PASS; no endpoint/schema addition |
| Frontend tests/build | NOT RUN: no frontend code/public frontend contract change |
| `git diff --check` | PASS |

Independent PostgreSQL transactions prove exact/distinct/retry concurrency, provider-charge uniqueness across payments and day-before-booking lock order. Trigger-induced history failure rolls back the prior Payment mutation; event-finalization failure rolls back Payment/Booking/history/notifications/completion. Duplicate receipt and scheduled worker each recover pending durable evidence exactly once; ingestion-only crash window is also covered. Initial test-fixture errors (detached User token construction and invalid unknown-policy shape) were corrected before the final green executions; no production workaround/skip was added.

Remaining evidence gaps: merchant-approved Sandbox contract NOT EXECUTED; no actual-target activation or Pilot claim; production online creation still fails closed pending S2-05A policy source. No credentials/configuration enablement, commit/push or downstream task implementation was performed.

## S2-07 local closure evidence — 2026-10-08 (historical counts, see [V42](docs/evidence/s2-07/README.md) for the current run)

Status: **CLOSED (LOCAL CODE/TEST SCOPE)**. Detailed dependencies S2-02/S1-00B are CLOSED and S0-16 is DECIDED; the reduced diagram preserves detailed dependencies. No S2-04/05/06/Sandbox dependency or DEC-007 exception was added. Contract, configuration, legacy handling and named test map: `docs/system-auto-completion.md`.

- Finite scheduled batches call the proxied central transition guard. Existing day guards are locked in stable order before booking re-read, optional Owner CASH facts and occupancy validation. System completion does not read financial status as an eligibility gate. Canonical Instant/endAt governs inclusive completion; completedAt is the actual Clock transition timestamp, never backdated to endAt.
- Status, completedAt, history, synchronous persisted publication and canonical occupancy release commit/rollback together. Current source/generation history stays immutable. Duplicate workers, commands and Owner/System/IPN races commit one completion and cannot release another booking's claim. Technical attempt metadata is written separately after the business transaction, with bounded lock waits and failure observation.
- The historical V39 fixture only adds completion attempts/index. Unknown or missing canonical legacy evidence is skipped with explicit reason; no time fabrication, repair or reclaim. Payment/refund blockers and the applied online-payment ledger remain unchanged.

| Validation executed | Actual result |
|---|---|
| Final clean targeted completion/migration/service | 28/28: 21 completion + 1 migration + 6 service; 0 failures/errors/skipped |
| Related regression subset | 120/120; 0 failures/errors/skipped |
| Fresh/representative and preserved-evidence upgrades | 11/11: fresh/representative 9 + online-payment completion migration 1 + booking completion migration 1; included in other counts |
| `mvn -q clean test` | 347/347 across 58 suites; 0 failures/errors/skipped; Java 21.0.12.1 + PostgreSQL 17/Testcontainers; executed 2026-10-07 |
| `mvn -q -DskipTests package` | PASS 2026-10-08; executable Spring Boot JAR |
| Frontend tests/build | NOT RUN: no frontend or endpoint/schema contract change |
| `git diff --check` | PASS |

Exact signed VNPay duplicates after completion preserve S2-03's fail-closed `99 / ONLINE_COMPLETION_INCONSISTENT` contract; distinct same-charge evidence stays pending with failure metadata for downstream handling. No reapplication, revival, reclaim or ledger rewrite occurs. These rows may continue rotating in the existing payment retry worker until reviewed.

Settlement/recovery/dispute persistence is absent, so production settlement BLOCKED, dispatch revocation and recovery/dispute preservation are not claimed or mocked. S2-09 must independently re-read blockers and use actual completedAt + 24h; completion alone gives no payout eligibility. S2-08 mark-paid and remaining API/frontend work stay open. Merchant Sandbox, authoritative cancellation-policy, actual-target and Pilot gates remain unchanged; no credentials enablement, commit/push or payout implementation was performed.
