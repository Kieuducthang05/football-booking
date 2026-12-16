# Kế hoạch hoàn thiện vòng đời đặt sân cho báo cáo

Ngày lập: 2026-12-15 (Asia/Bangkok). Quyết định phạm vi: DEC-012 trong [Decision Log](../DECISION_LOG.md).

**Cập nhật 2026-12-16. BD-01 đến BD-08 DONE.** BD-09 đạt [32 mục kiểm thử local](evidence/bd-09/README.md) trên cùng mã. Kết quả CI của commit bàn giao được ghi riêng sau push. BD-08 trên f561014 giữ V47, đạt DT-23/24. Xem [bằng chứng đồng bộ UI](evidence/bd-08/README.md). BD-07 trên 926f33e, V47, đạt DT-20..22 trong demo. Xem [thu tiền mặt và hoàn tất](demo-offline.md) và [bằng chứng BD-07](evidence/bd-07/README.md). BD-06 trên 0e06f96, V46, đạt DT-16..19 trong demo. Xem [hết hạn và callback](demo-expiry.md) và [bằng chứng BD-06](evidence/bd-06/README.md). BD-05 trên ff9a408, giữ V45, đạt DT-10/11/12/15. Xem [hủy booking](demo-cancellation.md) và [bằng chứng BD-05](evidence/bd-05/README.md). BD-02 trên S2-07/V42 bf9e7e5 với V43 đạt 408/408, thử nghiệm V41/382 trước đó chỉ là lịch sử. BD-03 trên 74a30cc với V44 hoàn thành checkout MOCK và DT-08/09. BD-04 trên f6137b2 với V45 hoàn thành DT-13/14 và phần CASH ACK của DT-12. Xem [thứ tự khóa và transaction](demo-refunds.md), [bằng chứng local](evidence/bd-04/README.md) và [execution log](booking-demo-execution-log.md). Các bảng trạng thái ban đầu dưới đây ghi lại thời điểm lập BD-00.

## 1. Mục tiêu và phạm vi

Hoàn thiện luồng khách chọn sân → tạo booking → thanh toán giả lập → xác nhận → sử dụng → hoàn tất; đồng thời xử lý khách bỏ thanh toán, hủy trước/sau thanh toán và giải phóng chỗ. Chủ sân quản lý booking, tạo booking offline, ghi nhận thu tiền và hoàn tất đúng quyền/thời gian. Bản báo cáo phải demo được trên frontend + backend + PostgreSQL thật.

Chỉ giả lập tương tác với nhà cung cấp thanh toán và hoàn tiền. Booking, policy, thời gian, occupancy, số tiền, phân quyền, transaction, lịch sử và trạng thái hiển thị phải chạy thật. Không dùng API interception hoặc sửa DB trực tiếp để chứng minh luồng đã hoàn thành.

Không cần chờ merchant VNPay Sandbox để thực hiện nhánh này. Không đánh dấu các task thanh toán thật CLOSED bằng bằng chứng mock. Công việc sau báo cáo có trong [sổ việc hoãn lại](booking-demo-deferred-work.md).

## 2. Đối chiếu tài liệu đang có

| Tài liệu/task hiện có | Phần dùng lại | Điều chỉnh cho lần này |
|---|---|---|
| S1-06/S1-08, `fixed-slot-booking.md` | Online/offline create, fixed slot, idempotency, occupancy | Bổ sung policy thật để mở online create; giữ chống trùng và authority backend |
| S2-02, `booking-transition-guard.md` | Central guard, actor/source, audit | Thêm nguồn bằng chứng mock có provenance riêng; không giả mạo callback VNPay |
| S2-02A/S2-03, `vnpay-integration.md`, `atomic-paid-to-confirmed.md` | VNPay thật và atomicity đã có | Giữ contract VNPay; thêm adapter mock độc lập, dùng chung quy tắc nghiệp vụ phù hợp |
| S2-04/S2-05A | Hết hạn, policy, hủy và release | Triển khai shared booking core ngay; refund đi qua mock thay dependency provider thật |
| S2-05/S2-06 | Refund và callback muộn | Thực hiện hợp đồng tối thiểu trong demo; execution/reconcile VNPay thật hoãn |
| S2-07, `system-auto-completion.md` | Worker completion, release, retry | Tái sử dụng và kiểm thử hồi quy; không viết scheduler thứ hai |
| S2-08 | Thu tiền/hoàn tất offline | Đưa mark-paid và UI vào nhánh demo; cash refund cần Owner xác nhận thực sự theo contract |
| `p0-test-traceability.md` | Test invariant production | Thêm ma trận demo riêng ở mục 8; không thay bằng chứng production |
| `frontend-api-map.md`, Playwright hiện có | Client và smoke tests | Đồng bộ API/action/error; bổ sung E2E dùng backend thật |

Kế hoạch này điều chỉnh thứ tự của **nhánh demo**. Backlog Stage 2/3 vẫn là chuẩn cho release có tiền thật; phần shared được đánh dấu PARTIAL cho đến khi đạt toàn bộ AC gốc.

## 3. Hợp đồng nghiệp vụ cần đạt

| Tình huống | Kết quả booking | Payment/refund và occupancy |
|---|---|---|
| Khách tạo đơn hợp lệ | `PENDING_PAYMENT` | Lưu đủ snapshot policy/giá/thời gian và giữ chỗ atomically; hạn thanh toán 10 phút theo Clock backend |
| Thanh toán mock thành công khi `now < expiresAt` | `CONFIRMED` | Payment `PAID` có evidence MOCK; giữ nguyên chỗ; không chờ Owner duyệt |
| Mock thất bại rõ ràng | Giữ `PENDING_PAYMENT` đến khi hủy/hết hạn | Attempt/payment failure đúng lifecycle; được thử lại khi đơn còn hợp lệ, không sửa evidence cũ |
| Mock timeout/chưa rõ kết quả | Chưa xác nhận | Payment còn pending/review theo contract, không suy diễn thất bại hoặc tự tạo charge mới |
| Hết 10 phút chưa paid | `EXPIRED` | Status + release + history cùng transaction; payment pending không bị giả định FAILED |
| Khách hủy pending chưa paid | `CANCELLED` | Release atomically; payment đang pending giữ evidence; không tạo refund khi chưa có paid |
| Khách hủy confirmed trước `startAt` | `CANCELLED` | Tính refund bằng snapshot; release + refund intent nếu > 0 atomically; mock refund xử lý sau commit |
| Owner hủy confirmed thuộc sân, trước `startAt` | `CANCELLED` | Refund 100% phần đã paid, không refund quá tổng tiền; unpaid không tạo intent |
| Hủy tại/sau `startAt` | Từ chối | Không đổi payment/booking/occupancy; recovery ngoại lệ nằm ngoài demo |
| Charge mock lần đầu được xác nhận paid sau hủy/hết hạn | Giữ `CANCELLED/EXPIRED` | Ghi paid evidence và tạo refund toàn phần; không chiếm lại chỗ; không hồi sinh booking. Replay charge đã áp dụng trước khi hủy không thuộc trường hợp này |
| Callback mock thành công đúng/sau `expiresAt`, worker chưa chạy | `EXPIRED` | Trong cùng boundary xử lý hết hạn/release trước rồi áp dụng late-payment; không để tốc độ scheduler quyết định thắng/thua |
| Callback/refund trùng | Không nhân effect | Dùng immutable event/attempt identity, persisted idempotency, audit liên kết |
| Cùng charge mock đã áp dụng lặp lại sau hủy/hoàn tất | Giữ trạng thái hiện tại | Trả lại kết quả đã áp dụng, không confirm lại hoặc tạo thêm refund; không biến partial refund thành full refund. Contract VNPay terminal replay hiện tại không đổi |
| Đã confirmed và `now >= endAt` | `COMPLETED` | Dùng worker S2-07; timestamp thực tế, release/history một lần; không suy diễn đã thu tiền |
| Owner tạo booking offline cho khách có tài khoản | `CONFIRMED` | `CASH/UNPAID`, nguồn OFFLINE; giữ chỗ như hiện có |
| Owner ghi nhận thu tiền offline | Giữ trạng thái booking | `UNPAID -> PAID`, đúng Owner/source, amount backend, audit/idempotency; không áp dụng online |
| Owner hoàn tất offline tại/sau `endAt` | `COMPLETED` | Dùng boundary hiện có; chưa thu tiền vẫn complete được; không tự chuyển payment sang PAID |

Quy tắc chung:

- Chỉ fixed slot; thời gian `Instant/TIMESTAMPTZ`, business zone `Asia/Ho_Chi_Minh`, interval `[startAt,endAt)`; không đổi theo timezone máy demo.
- Policy có version theo stadium; tier duy nhất theo cutoff, có 0 phút, tỷ lệ 0–100% tăng hoặc giữ nguyên khi cutoff xa hơn. Chọn cutoff lớn nhất thỏa điều kiện, bao gồm bằng cutoff; số tiền VND làm tròn HALF_UP. Theo DEC-004, không tạo chính sách mặc định âm thầm.
- Owner phải cấu hình policy hợp lệ trước khi khách tạo đơn. Booking đóng băng policy/giá tại creation; policy mới không sửa đơn cũ. Seed demo có thể cấu hình ví dụ `>=24h:100%, >=0h:0%`, đây là dữ liệu minh họa có version, không phải policy toàn hệ thống.
- Để demo hủy offline có cùng policy contract, booking offline mới trong môi trường demo cũng phải snapshot policy hợp lệ của sân tại creation. Booking cũ policy unknown vẫn readable nhưng thao tác cần policy phải bị từ chối rõ; không backfill snapshot từ policy hiện tại. BD-01 cần bao phủ cả hai create paths này, không gán provenance NATIVE cho snapshot thiếu nguồn.
- Kiểm tra replay đã áp dụng trước khi phân loại observation mới là late payment. Cùng charge đã confirmed trước hủy chỉ replay, không nâng entitlement refund. Charge thứ hai khác identity trên obligation đã paid phải giữ evidence và chuyển review, không tự thêm tiền hoặc confirm/release lần nữa.
- Refund target trừ phần đã hoàn và đang reserve; lock/constraint bảo đảm không vượt original paid. Refund failed/review giữ obligation để retry/review không cấp trùng capacity. Trường hợp 0 đồng không tạo intent.
- Refund mock có success/failure/timeout và retry cùng intent; chỉ ghi `REFUNDED` sau mock acknowledgement. Refund tiền mặt dùng Owner xác nhận giao tiền, không tự áp dụng mock acknowledgement lên CASH.
- Completion độc lập với tiền; settlement/payout chưa có trong demo và luôn không được suy ra từ `COMPLETED`.
- Race payment/expiry/cancel/complete phải có một kết quả hợp lệ theo lock + re-read; rollback không để orphan booking, occupancy, refund intent hoặc history.

## 4. Ranh giới mock và thiết kế triển khai

Đây là thiết kế đích, chưa mô tả API/class/config đã tồn tại.

1. Profile riêng `demo` + cờ `app.payment.mock.enabled`, mặc định false. Chỉ đăng ký mock routes/beans khi cả hai bật; bật cờ ngoài demo hoặc trộn demo với staging/production phải fail startup. Mặc định profile local hiện có không đủ để bật mock.
2. Database/volume demo riêng, không dùng DB chứa giao dịch thật. Bootstrap có marker môi trường kiểm tra trước khi seed; seed idempotent, không truncate/delete dữ liệu tùy ý. Cấu hình demo không yêu cầu credentials merchant và không gửi request VNPay/bank thật hoặc email ra ngoài.
3. Thêm provenance `MOCK` rõ ràng vào method/provider/evidence bằng migration additive sau version cao nhất tại thời điểm code. Hiện repo tới V39; không sửa V35–V39 để nhét mock. Rà tất cả enum/switch/DB check/OpenAPI và giữ backward compatibility. Không gán mock thành VNPAY, CASH hoặc signed merchant event.
4. Lưu attempt/event identity, amount/currency, booking/payment relation, kết quả mô phỏng và correlation bất biến. Client chỉ chọn kịch bản kết quả, không gửi trạng thái đích hoặc số tiền authoritative. Backend tạo/lưu evidence rồi mới áp dụng business effect qua central guard với source mock rõ ràng.
5. Mock không gọi `confirmAfterVerifiedPayment` bằng cách bịa VNPay evidence. Bổ sung entry point/source được guard riêng; tái sử dụng transaction/occupancy/financial invariants. Production route vẫn giữ full verification hiện có.
6. Mock refund sau business commit dùng durable intent và bounded retry; không gọi network hoặc giữ transaction DB chờ tương tác người dùng. Nếu crash sau cancel, worker vẫn tìm được intent chưa xử lý. Cash acknowledgement đi qua command riêng có quyền Owner.
7. UI luôn có nhãn “Thanh toán mô phỏng — không phát sinh giao dịch thật”, hiển thị đúng trạng thái/refund/pending. Capability do backend trả; thiếu mock capability thì UI không hiện mock controls. Hiding UI không thay thế backend authorization.
8. Mock checkout thuộc customer sở hữu booking; Owner khác/customer khác không được quyết định outcome. Điều khiển Clock/chạy job thủ công chỉ trong test hoặc demo có quyền ADMIN, không sửa Clock máy hoặc cho customer chọn thời gian. Không có API setter booking/payment tùy ý.

Mọi command có occupancy dùng thứ tự lock chuẩn day guard → booking/domain → payment/refund → occupancy → evidence nếu có, re-read sau lock và kiểm tra lại Clock trước transition. Không tạo một lock order đối nghịch trong mock/cancel/expiry so với S2-03/S2-07. Refund provider effect không nằm trong transaction hủy; intent/reservation nằm cùng transaction hủy. BD-04/05 phải ghi lock/transaction map cụ thể và kiểm thử rollback ở cả hai phía boundary.

API dự kiến (BD-01/02 phải cập nhật OpenAPI và chốt shape trước khi làm frontend):

| API | Quyền/phạm vi |
|---|---|
| `GET /api/capabilities` | Trả payment mode, khả năng mock và demo label; không có secrets |
| `GET/PUT /api/owner/stadiums/{id}/cancellation-policy` | Owner đúng sân; PUT tạo version, validation; không sửa snapshot booking |
| `POST /api/demo/payments/{id}/observations` | Demo-only, customer sở hữu booking; kịch bản SUCCESS/FAILURE/TIMEOUT, command key; amount lấy server |
| `POST /api/demo/refunds/{id}/observations` | Demo-only ADMIN; mô phỏng ACK_SUCCESS/FAILURE/TIMEOUT cho refund MOCK, không cho customer tự tăng entitlement |
| `POST /api/demo/jobs/{job}/run` | Demo-only ADMIN, allowlist expiry/completion/refund; dùng cùng worker có giới hạn batch |
| `PUT /api/demo/clock` | Demo-only ADMIN, phạm vi môi trường demo riêng; thời điểm explicit ISO; ghi audit. Test dùng injected Clock không gọi route |
| `PATCH /api/owner/bookings/{id}/cancel` | Owner đúng sân, reason bắt buộc, time/refund guard |
| `PATCH /api/owner/bookings/{id}/mark-paid` | Chỉ offline/CASH, Owner đúng sân, reason/reference/correlation, idempotency |
| `POST /api/owner/refunds/{id}/acknowledge-cash` | Owner đúng sân, đúng refund CASH, amount backend, audit và idempotency |

Online create/customer cancel/list/detail và offline create/complete tái sử dụng API hiện có. Retry payment/refund phải có identity và contract cụ thể trong BD-02/04, không suy luận từ refresh trang. HTTP 400 cho payload sai, 401/403 cho auth, 404 cho object không được thấy, 409 cho conflict/time/policy; error code cụ thể phải có OpenAPI và UI mapping. Shape trên là đề xuất triển khai thuộc phạm vi đã được yêu cầu, không phải lời khẳng định các endpoint đã có.

## 5. Task con và thứ tự thực hiện

Mọi task phải áp dụng vòng đời ở mục 6. Không có task nào dưới đây đã được code trong lần lập tài liệu này.

| Task | Dependency | Trạng thái ban đầu | Sản phẩm và điều kiện hoàn thành |
|---|---|---|---|
| BD-00 — Audit và kế hoạch | Không | DONE (DOCS ONLY) | Đối chiếu docs/code, DEC-012, ma trận demo và deferred ledger, liên kết các tài liệu gốc; kiểm tra nhất quán docs |
| BD-01 — Policy và mở tạo đơn | BD-00 | READY | Policy model/version/API Owner, UI cấu hình cơ bản, seed policy explicit, snapshot native bắt buộc và migration additive; missing/invalid/foreign policy bị từ chối; create/replay/race/rollback PostgreSQL PASS |
| BD-02 — Hạ tầng mock và contract | BD-01 | BLOCKED_DEPENDENCY | Profile/flag/DB isolation, capability, provenance, OpenAPI, persisted attempt/event, auth, mock observation và retry contract; production-negative tests + fresh/upgrade PASS |
| BD-03 — Checkout và xác nhận mock | BD-02 | BLOCKED_DEPENDENCY | Customer success/failure/unknown/retry, central guard, atomic paid-to-confirmed, duplicate/reload/race; UI mô phỏng; integration + component tests PASS |
| BD-04 — Refund intent và mock executor | BD-03 | BLOCKED_DEPENDENCY | Reserve/cap/refund worker/idempotency, success/failure/unknown/retry, query state; CASH acknowledgement tách biệt. Restart/rollback/concurrent over-refund tests PASS |
| BD-05 — Hủy booking và giải phóng chỗ | BD-04 | BLOCKED_DEPENDENCY | Pending cancel + customer/Owner confirmed cancel, preview entitlement từ snapshot, time/ownership guard, release/refund-intent atomically; zero/partial/full/cash cases và rollback PASS |
| BD-06 — Expiry và callback muộn | BD-05 | BLOCKED_DEPENDENCY | Worker expiry 10 phút bounded/retry/metrics, release atomic; late success/refund, late failed, equality boundary, callback-vs-expiry/cancel và slot đã được người khác đặt PASS |
| BD-07 — Offline và completion | BD-06 | BLOCKED_DEPENDENCY | Owner mark-paid idempotent, API/UI action đúng source/time, tái dùng S2-07, manual/system races; cash paid/unpaid/cancel/refund/complete matrix PASS |
| BD-08 — Đồng bộ trải nghiệm xuyên suốt | BD-07 | BLOCKED_DEPENDENCY | Bỏ action legacy không dùng được ở flow mới; allowedActions/capability backend; pending/confirmed/cancelled/expired/completed và payment/refund rõ; lịch trống refresh sau commit, error policy/occupancy/time cụ thể; component/router suite và build PASS |
| BD-09 — Gate toàn bộ kiểm thử | BD-08 | BLOCKED_DEPENDENCY | Toàn bộ mục 8 PASS trên cùng revision; backend thật + PostgreSQL + browser; sửa đến khi xanh, không che bằng skip/retry; regression VNPay PASS |
| BD-10 — Đóng gói và diễn tập báo cáo | BD-09 | BLOCKED_DEPENDENCY | Runbook thực thi, seed, accounts, demo start/stop, evidence và tổng kết deferred; khởi động lại rồi diễn tập đầy đủ trên build đã test, không sửa DB thủ công; status DEMO_READY |

Điểm chạm chính: `booking/application` và domain guard; `occupancy/application`; `payment/application/domain`; policy module mới theo cấu trúc repo; `config/security`; migrations; `frontend/src/features/bookings`, `payments`, `owner`; `frontend/src/routes`; OpenAPI; Playwright và CI. Chỉ chỉnh các phần liên quan, không reset thay đổi S2-07 chưa commit đang tồn tại.

BD-01 có thể hoàn thiện phần shared policy trước provider thật theo DEC-012. BD-04 cung cấp abstraction/intent và mock ACK cho demo; không dùng dependency S2-05 thật để chặn BD-05/06. Phần S2-05A/S2-04 shared chỉ được cập nhật trạng thái theo evidence thực tế, không đóng toàn task gốc bằng tên task demo tương ứng.

## 6. Vòng đời và quy tắc tiếp tục công việc

`BLOCKED_DEPENDENCY → READY → IN_PROGRESS → VERIFYING → DONE`; lỗi xác minh: `VERIFYING → FIXING → VERIFYING`; thiếu prerequisite/môi trường: `BLOCKED` với lý do và cách gỡ, sau đó quay lại trạng thái trước.

Trước mỗi task: đọc plan, log và diff hiện có; chọn task READY đầu tiên; ghi baseline/revision, phạm vi và AC. Không làm lại task DONE nếu không có bằng chứng regression. Không sinh approval mới cho những thay đổi demo đã nằm trong phạm vi người dùng yêu cầu.

Trong task: triển khai đầy đủ backend/migration/API/UI cần thiết cho AC; viết test nghiệp vụ có giá trị; chạy targeted tests trước. Mọi failure phải ghi expected/actual, nguyên nhân product/test/environment và sửa đúng nguyên nhân. Không đổi expected behavior để hợp thức hóa bug; không bỏ invariant occupancy hoặc phân quyền cho demo.

Khi targeted PASS: review diff, chạy regression cần thiết, cập nhật log và trạng thái. Chỉ đánh dấu DONE khi đủ AC/test/evidence. Tiếp tục task READY kế tiếp cho đến BD-10. Thông báo tiến độ không phải kết thúc task; không dừng ở “đã code” khi chưa kiểm thử.

Nếu thiếu Docker/Java/browser/dependency, giữ BLOCKED thay vì PASS. Tiếp tục phần không phụ thuộc nếu có; ghi lệnh phục hồi và bước cần người dùng làm khi thật sự không thể xử lý trong môi trường được cấp. Không tự đánh dấu đã được phê duyệt bằng việc chờ hết thời gian.

Duy trì [execution log](booking-demo-execution-log.md) đã khởi tạo ở BD-00; bắt đầu ghi implementation/test evidence từ BD-01. Nội dung tối thiểu cho mỗi lượt:

```text
Task / state / ngày giờ:
Revision hoặc dirty diff đang kiểm thử:
AC đã đạt / còn thiếu:
Files / migration / API đổi:
Lệnh + working directory + exit code + số pass/fail/skip:
Evidence report/trace/log:
Failure -> nguyên nhân -> fix -> kết quả chạy lại:
Deferred phát sinh / ảnh hưởng task gốc:
Task tiếp theo / blocker và bước gỡ:
```

## 7. Definition of Done tổng thể

- Tạo booking online thật từ trình duyệt, không còn policy gate chặn khi sân có policy hợp lệ; sân thiếu policy vẫn từ chối rõ ràng.
- Demo được toàn bộ tình huống mục 3; hai customer không cùng giữ một slot; cancel/expire cho phép người khác đặt lại khi slot vẫn còn đủ điều kiện thời gian.
- Các nghiệp vụ booking/occupancy dùng chung invariant trong cả mock và VNPay path; dữ liệu mock phân biệt được bằng DB/API/UI/audit.
- Role/object/source/time guards và production mock isolation đã có test âm tính. Không có credentials/endpoint thật cần thiết để chạy demo.
- Toàn bộ gate mục 8 xanh trên cùng revision/build; không skipped/disabled/only trong phạm vi demo, không thay API thật bằng route mock browser. Suite cũ có failure phải sửa hoặc xác định là blocker, không ghi DEMO_READY.
- Runbook khởi động lại lặp được, có dữ liệu mẫu và kịch bản diễn tập; kết quả thực tế được ghi trong execution log. Toàn bộ việc hoãn lại có owner task và điều kiện tiếp tục.

## 8. Ma trận kiểm thử bắt buộc

Đã chạy các ID dưới đây trên mã BD-09. Xem [nhật ký](booking-demo-execution-log.md) và [phạm vi nâng cấp V39 trên DB thử nghiệm riêng](evidence/bd-09/dt30.md). Mỗi ID phải map tới tên test/file và evidence trong execution log trước BD-09 DONE.

| ID | Tầng | Tình huống/expected |
|---|---|---|
| DT-01 | PostgreSQL/API | Policy version, validation tier/0h/monotonic/foreign Owner, missing policy, immutable snapshot sau update |
| DT-02 | PostgreSQL/API | Online create price/time/status server-authoritative, invalid field/slot/date, complete native snapshot |
| DT-03 | PostgreSQL/concurrency | Same key replay cùng booking; đổi payload cùng key conflict; customer khác không replay chéo |
| DT-04 | PostgreSQL/concurrency | Cùng slot/range: đúng một winner; adjacent range thành công; owner block/closure/protective legacy chặn đúng |
| DT-05 | PostgreSQL | Inject failure tại create/reserve/history/notification: toàn transaction rollback |
| DT-06 | Profile/API/DB | Mock tắt mặc định; route không đăng ký ngoài demo; flags xung đột startup fail; seed từ chối DB không có demo marker |
| DT-07 | API | Customer khác/Owner khác/không login không kích hoạt mock outcome hoặc sửa policy; không tự gửi amount/status |
| DT-08 | PostgreSQL | Mock success atomically paid+confirmed, đúng amount/relation/source; duplicate/concurrent observations chỉ một effect |
| DT-09 | PostgreSQL/UI | Failure rồi retry hợp lệ; timeout không thành success/failure giả; reload/restart đọc persisted state |
| DT-10 | PostgreSQL/concurrency | Pending cancel release đúng một lần; duplicate cancel; cancel-vs-payment rollback/race |
| DT-11 | Unit/PostgreSQL/API | Customer cancel confirmed: đúng cutoff, 0/partial/full refund, HALF_UP, chặn tại startAt và foreign customer |
| DT-12 | PostgreSQL/API | Owner cancel: đúng sân, trước start, 100% nếu paid, không refund unpaid; CASH ACK đúng Owner |
| DT-13 | PostgreSQL/concurrency | Tổng refund/reservation không vượt paid; duplicate intent/retry không double refund; zero không tạo intent |
| DT-14 | PostgreSQL | Refund success/failure/timeout; giữ obligation; worker restart xử lý tiếp intent; không biến failed/unknown thành refunded |
| DT-15 | PostgreSQL | Cancel + history + release + refund intent rollback cùng nhau khi inject failure |
| DT-16 | Clock/PostgreSQL | Expiry trước/đúng/sau expiresAt, batch limit/backoff/restart/idempotency; paid không bị expire |
| DT-17 | PostgreSQL/concurrency | Payment-vs-expiry, cancel-vs-expiry; callback đúng expiresAt dù worker chưa chạy vẫn đi late path |
| DT-18 | PostgreSQL | Late paid sau cancel/expire: booking không hồi sinh, slot đã được người khác đặt giữ nguyên, refund toàn phần một lần |
| DT-19 | PostgreSQL | Late failed/unknown; duplicate/out-of-order; không downgrade PAID; replay charge đã áp dụng sau partial cancel không tạo full refund; charge thứ hai vào review; terminal replay mock không đổi VNPay contract |
| DT-20 | PostgreSQL/API | Offline create, customer CASH bị từ chối, mark-paid đúng Owner/source, replay và mark-paid-vs-cancel |
| DT-21 | Clock/PostgreSQL | Completion trước/đúng/sau endAt, zone khác host, paid/unpaid/review; manual/system race; release/event chỉ một lần |
| DT-22 | PostgreSQL | Completion không tự settle/payout/thu tiền, không sửa financial evidence; S2-07 rollback/retry regression |
| DT-23 | UI/component | Capabilities, mock label, allowedActions theo role/source/time; bỏ confirm/reject legacy ở flow mới |
| DT-24 | UI/component | Error policy/occupancy/time, re-fetch availability, countdown từ expiresAt backend chỉ để hiển thị; reload không mất trạng thái |
| DT-25 | Real-stack E2E | Login customer → chọn sân → create → mock success → confirmed → completion → history |
| DT-26 | Real-stack E2E | Create → không trả → expiry → slot lại trống → customer khác đặt; kiểm tra DB/API |
| DT-27 | Real-stack E2E | Pending cancel và paid cancel → refund → slot trống; Owner cancel và late-payment không lấy lại slot |
| DT-28 | Real-stack E2E | Owner policy/config → offline create → mark-paid → manual complete; unpaid cũng auto-complete được |
| DT-29 | Real-stack E2E | Hai browser contexts tranh slot; authorization âm tính; refresh/back không tạo booking/payment kép |
| DT-30 | Migration/regression | Fresh DB và upgrade từ V39 với VNPay evidence/S2-07 history preserved; enum/check FK/index/snapshot guards |
| DT-31 | Backend regression | Full suite hiện có, VNPay signature/merchant/amount/evidence và S2-03/S2-07 vẫn PASS |
| DT-32 | Build/frontend | Full Vitest + TypeScript/Vite build + toàn bộ Playwright suite xanh; startup timeout/obsolete assertion được sửa |

Gate thực thi tại BD-09 (các lệnh mới dưới đây phải được BD-09 tạo script/config trước khi tuyên bố PASS):

| Working directory | Lệnh/kiểm tra | Yêu cầu |
|---|---|---|
| `backend/` | `mvn.cmd clean test` | Java 21, Docker/Testcontainers PostgreSQL thật; full suite, không H2/skip |
| `backend/` | `mvn.cmd -DskipTests package` | Chỉ packaging sau full test xanh trên cùng code; không dùng skipTests làm bằng chứng test |
| `frontend/` | `npm.cmd test -- --maxWorkers=4` | Toàn bộ Vitest, không timing failure bị bỏ qua |
| `frontend/` | `npm.cmd run build` | TypeScript + production assets PASS |
| `frontend/` | `npm.cmd run test:e2e` | Toàn bộ suite hiện có sau sửa assertion/startup |
| `frontend/` | `npm.cmd run test:e2e:demo` | Backend demo + PostgreSQL riêng + frontend thật, Chromium, không intercept booking/payment/auth API |
| Repo root | `git diff --check` | Không whitespace/conflict marker; review không ghi đè dirty changes có trước |
| Backend profile tests | Default/local/staging/production + mock flag matrix | Routes/beans/provenance isolation và startup fail như mục 4 |

Targeted tests chạy trong từng task; full gate chạy sau integration, lặp lại khi có sửa lỗi làm ảnh hưởng kết quả. Ba kịch bản race quan trọng (same-slot, payment-vs-expiry, cancel-vs-payment) chạy bounded repeat tối thiểu 10 lượt với barrier, tất cả phải đúng invariant; không tăng retry Playwright để che failure. E2E demo lần xác minh cuối dùng retries=0, lưu trace/screenshot/log khi lỗi.

## 9. Bàn giao báo cáo và tiếp tục sau đó

BD-10 tạo `docs/booking-demo-runbook.md` với phiên bản tool, env example không secret, lệnh dựng DB/migrate/seed/start/stop, tài khoản demo, reset an toàn, cùng các bước diễn tập DT-25..29. Dùng injected demo Clock để tiến tới hết hạn/kết thúc thay vì chờ thật hoặc đổi giờ máy. Khởi động lại phải giữ state đã commit; muốn bắt đầu demo mới dùng DB demo mới hoặc reset explicit có kiểm tra marker.

Chỉ sau khi runbook chạy thành công mới ghi **DEMO_READY — payment/refund MOCK** trong CURRENT_STATE. Không dùng “production-ready”, “VNPay đã thành công” hoặc “đã hoàn tiền thật”. Sau báo cáo, làm theo [deferred ledger](booking-demo-deferred-work.md), trước hết đóng hợp đồng merchant và adapter thật trên cùng booking core đã được kiểm thử.
