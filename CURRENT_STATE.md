# Current State của Football Booking

Ngày audit: 2026-09-10  
Nguồn chỉ đạo: Football Booking Final Master Plan v1.0 ngày 2026-09-09  
Phạm vi: kiểm tra tĩnh repository và chạy build/test có thể thực hiện trong môi trường hiện tại. Tài liệu này không coi sự hiện diện của entity, controller hoặc UI là bằng chứng hoàn thành.

## Kết luận điều hành

Repository đã là một modular monolith có phạm vi chức năng rộng, frontend build và unit/component test sạch, backend đóng gói được. Một phần đáng kể của Stage 1 đã có implementation và test, đặc biệt fixed-slot, availability, row lock và unique index chống hai booking cùng slot. Tuy nhiên dự án chưa đạt gate Stage 0 và chưa sẵn sàng cho giao dịch tiền thật hoặc Pilot 0 vì money flow, cancellation/refund policy và state machine chưa được duyệt; payment còn là adapter nội bộ giả lập; expiration, late-callback review, reconciliation, offline booking, admin recovery và booking snapshot đầy đủ chưa có.

## Project structure

| Khu vực | Vai trò | Bằng chứng chính |
|---|---|---|
| `frontend/` | React SPA theo feature | React 19, TypeScript 5.9, Vite 7, React Router, TanStack Query, Axios, React Hook Form, Zod; Vitest và Playwright |
| `backend/` | Spring Boot modular monolith | Java 21 target, Spring Boot 4.1, MVC, Security, JPA, Flyway, WebSocket, Actuator, Prometheus |
| `backend/src/main/resources/db/migration/` | Schema PostgreSQL | 25 migration Flyway, từ users đến booking, payment, community, chat và fixed-slot |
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
| `auth`, `user`, `config/security` | đăng ký, đăng nhập, refresh token, Google login, reset password, profile, role guard, rate limit | Có unit/integration test; integration chưa chạy được ở audit này do Docker unavailable |
| `owner`, `stadium`, `field`, `pricing` | đăng ký owner/location, sân/field, opening hours, fixed-slot plan/template/override | Có service, migration, UI và integration test |
| `booking` | availability, tạo fixed-slot, list/detail/cancel, owner confirm/reject/complete, history | Có implementation; concurrency được thiết kế bằng lock + partial unique index và có integration test nguồn |
| `payment` | create payment, callback HMAC, amount/provider/reference validation, cash-paid, internal refund state | Chưa phải real gateway E2E; chưa có provider client, expiry, partial refund, reconciliation hoặc `NEEDS_REVIEW` |
| `admin`, `notification`, `review` | quản trị user/booking, audit một số action, notification, review | Có implementation/test nhưng chưa có operational recovery/timeline hợp nhất theo Master Plan |
| `file`, `storage`, `safety`, `community`, `chat` | upload, moderation, forum, direct chat, WebSocket | Phạm vi rộng hơn core booking; không được dùng để suy ra gate Stage 0–3 đã đạt |

## Trạng thái build và test

| Lệnh | Kết quả | Diễn giải |
|---|---|---|
| `npm.cmd test` tại `frontend/` | PASS | 31 test files, 97 tests pass |
| `npm.cmd run build` tại `frontend/` | PASS | TypeScript build và Vite production bundle thành công |
| `mvn.cmd -DskipTests package` tại `backend/` | PASS | Backend compile, test-compile và tạo Spring Boot JAR thành công |
| `mvn.cmd test` tại `backend/` | FAIL do môi trường | 160 tests được phát hiện; 31 test không cần PostgreSQL pass, 129 error vì Testcontainers không tìm thấy Docker. Không có failure assertion được báo, nhưng integration suite chưa được xác nhận xanh |
| `backend/mvnw.cmd test` | Không chạy được | Wrapper script lỗi `Cannot index into a null array`; Maven cài sẵn được dùng để kiểm tra thay thế |
| Playwright E2E | Chưa chạy | Cần stack/app và browser test environment; hai spec booking hiện có không đủ chứng minh payment gateway thật |

## Đối chiếu theo Stage

### Stage 0 Audit và Business Lock — Chưa đạt gate

- Audit code và risk/backlog: được thực hiện trong bộ tài liệu này.
- State machines: code hiện có nhưng lệch Master Plan; cần owner duyệt state machine đích.
- Money flow: chưa có decision record được duyệt; schema chưa có gross/payment/platform/owner receivable/settlement fields.
- Test strategy P0: được đề xuất trong backlog, nhưng integration suite chưa chạy xanh trong môi trường này.
- Backlog Stage 1–3: đã lập acceptance criteria, nhưng các quyết định về tiền và policy còn pending.

### Stage 1 Availability và Core Booking — Một phần đáng kể đã có, gate chưa đạt

Đã có bằng chứng:

- Search/filter text, location, field type, price và date; fixed-slot availability theo plan/day/override.
- Field/stadium active checks, opening hours/plan và block/maintenance/closed override.
- `BookingService.create` khóa row field, kiểm tra conflict, `saveAndFlush`; migration V19 có partial unique index `ux_bookings_active_fixed_slot`.
- Integration test nguồn `concurrentFixedSlotRequestsCreateOnlyOneBookingAndAdjacentSlotRemainsAvailable`.
- Frontend chặn double submit và xử lý HTTP 409 bằng test.

Khoảng trống:

- Không có offline booking entity/use case/UI; override chỉ block/close slot, không lưu khách/offline reservation.
- Unique index chỉ bảo vệ cùng `slot_template_id`, không chứng minh invariant cho mọi time range hoặc dữ liệu legacy/offline/manual block.
- Booking chỉ snapshot date/time/price/slot; tên sân, tên field và địa chỉ vẫn dereference quan hệ hiện tại.
- Thời gian lưu `DATE` + `TIME`; chưa có mô hình `startAt/endAt` timezone-aware cho toàn bộ lifecycle.
- Chưa có staging E2E được xác nhận trong audit này.

### Stage 2 Payment Cancellation Refund — Prototype nội bộ, chưa đạt

Đã có bằng chứng:

- Callback HMAC-SHA256, constant-time comparison, provider/amount/reference/transaction validation.
- Unique payment reference, provider transaction, refund reference và một active payment/booking.
- Duplicate callback cùng transaction là idempotent trong service; test nguồn mô tả các case success/fail/late/refund.
- Backend quản lý payment state; frontend chỉ gọi API.

Khoảng trống P0:

- `PaymentCheckoutUrlFactory`/callback là contract chung; không thấy SDK/client hoặc sandbox E2E của gateway thật.
- Payment state thiếu `CREATED`, `EXPIRED`, `PARTIALLY_REFUNDED`; booking thiếu `NEEDS_REVIEW`.
- Không có `expiresAt`, scheduler expiration hoặc idempotent release job.
- Late paid callback sau cancel được đánh dấu ngay `REFUNDED`, trái Master Plan yêu cầu booking `NEEDS_REVIEW`; “refund” chỉ cập nhật DB, không có provider call/ack/retry.
- Không có CancellationPolicy riêng; `Booking.isCancellable()` chỉ kiểm tra status và không xét thời gian/phí/actor.
- Không có refundable amount ledger, partial refund, refund attempt hoặc tổng refund constraint.
- Không có reconciliation job/report hoặc admin recheck mismatch.
- Booking được owner confirm từ `PENDING_CONFIRMATION` mà không có guard kiểm tra payment hợp lệ; cash/manual semantics chưa được khóa.

### Stage 3 Owner và Admin Operational MVP — Một phần, chưa đạt

- Owner có list/filter/detail booking và action confirm/reject/complete; có schedule/slot plan UI và override.
- Chưa có calendar day/week hợp nhất online/offline/block/closed/payment.
- Chưa có quick action tạo offline booking.
- Admin có các màn quản trị nhưng chưa thấy lookup hợp nhất bằng gateway reference, timeline booking/payment/refund, recovery command có preview/guard/reason/audit.
- Có email reset password, notification nội bộ, Actuator/Prometheus và một số alert gợi ý cho chat; chưa đủ bảy alert tối thiểu tập trung booking/payment/availability.
- Có backup/restore scripts và runbook, nhưng chưa có bằng chứng restore drill, RPO/RTO hoặc contact list.

### Stage 4 Controlled Pilot 0 — Chưa đủ điều kiện vào

Stage 0–3 chưa đạt và còn P0 về money integrity, offline reservation, snapshot, late callback/recovery. Production configuration có nền móng nhưng chưa có bằng chứng gateway thật, alert trực, backup gần nhất hay rehearsal.

### Stage 5 Production Hardening — Có nền móng, chưa đạt

Có Security, validation, CORS, rate limits, structured request ID, metrics, Docker/Caddy, CI file, backup/rollback documentation. Chưa có dữ liệu pilot để đóng P0/root cause; chưa có restore drill, RPO/RTO, dependency/security scan evidence, core load test, gateway timeout/retry hoặc audit/privacy review hoàn chỉnh.

### Stage 6 Beta Pilot — Chưa bắt đầu

Không có bằng chứng cohort 5–10 owner, 50–100+ user, game-day exercises hoặc weekly go/no-go dựa trên completed booking và money integrity.

### Stage 7 Public Launch — Chưa bắt đầu

Chưa chốt geography/capacity/support/SLO/launch owner; chưa có launch rehearsal, incident commander hoặc review 24h/72h/2 tuần.

## Bằng chứng không được diễn giải quá mức

- Test source cho concurrency/payment là bằng chứng thiết kế, chưa phải bằng chứng runtime pass ở lần audit này vì Docker không hoạt động.
- UI owner schedules không chứng minh offline booking hoặc unified calendar.
- DB field `refund_reference` không chứng minh tiền đã được gateway hoàn.
- Tài liệu backup không chứng minh restore đã được diễn tập.
- Payment callback HMAC chung không chứng minh tích hợp chuẩn chữ ký/IPN của VNPay, MoMo hoặc ngân hàng cụ thể.

