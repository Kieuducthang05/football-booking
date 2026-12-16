# Việc tiếp tục sau báo cáo đặt sân

Ngày lập: 2026-12-15. Phạm vi hiện tại được chốt trong [kế hoạch demo](booking-demo-implementation-plan.md) và DEC-012. Tất cả trạng thái dưới đây là tình trạng tại lúc lập kế hoạch, không phải kết quả triển khai demo.

## Nguyên tắc ghi nhận

Mock chỉ thay giao tiếp với cổng thanh toán/hoàn tiền trong môi trường demo. Các phần shared như policy, snapshot, guard, expiry, cancellation, occupancy và completion cần triển khai thật ngay trong BD-01..10. Sau mỗi task, cập nhật cột phần đã dùng lại bằng test/file/revision cụ thể; không đánh dấu task production CLOSED chỉ vì demo đã PASS.

| ID | Công việc hoãn | Task gốc / owner nghiệp vụ | Phần làm trong demo | Điều kiện tiếp tục và bằng chứng cần có |
|---|---|---|---|---|
| DF-01 | Merchant-approved VNPay Sandbox | S2-02A / payment | Mock provider độc lập, giữ adapter VNPay và regression | Cấu hình merchant hợp lệ; checkout/Return/IPN thật, identity/amount/signature, duplicate/failure/unknown PASS; lưu evidence đã redact, không dùng mock để đóng |
| DF-02 | Tích hợp booking core với thanh toán VNPay thực tế | S2-03 / payment + booking | Guard và atomic confirmation cho MOCK, regression S2-03 có sẵn | Sau DF-01, kiểm tra wiring thật qua policy/create mới và full stack; giữ local S2-03 CLOSED như hiện có, thêm release evidence chứ không gọi nó là chưa triển khai |
| DF-03 | Provider-confirmed refund thật, retry/reconciliation | S2-05 / refund | Intent/reservation/cap, mock acknowledgement/worker, cash ACK riêng | VNPay refund/query contract, timeout rồi reconcile trước retry, duplicate/concurrent over-refund, credentials/amount/transaction matching trên provider thật |
| DF-04 | Production cutover policy/hủy/hết hạn | S2-05A + S2-04 / booking | Policy version/snapshot, atomic cancel/release và expiry thật trên dữ liệu demo | Review phần shared đã hoàn thành, backfill/legacy target assessment; đủ mandatory snapshot/checks và hủy/expiry với payment/refund thật. Không ngầm bật production trong task demo |
| DF-05 | Late VNPay callback và financial recovery | S2-06 / payment + refund | Race, no-reclaim, mock late success/refund/failure | Callback thật sau cancel/expiry, slot đã đặt lại, refund lỗi/unknown/retry; terminal replay VNPay hiện có cần quyết định rõ nếu thay contract; đối soát và review resolution có audit |
| DF-06 | Hoàn tất chứng cứ offline production | S2-08 / owner + booking | Mark-paid, manual completion và cash acknowledgement trong demo | Đối chiếu AC gốc với code/test/API/UI/audit thực tế; giữ quy tắc customer không chọn CASH. Chỉ đóng phần thiếu sau khi có evidence, không xây lại phần shared |
| DF-07 | Settlement và 24h eligibility | S2-09 / owner finance | Completion giữ nguyên tiền, không tính payout | Ledger/hold anchor actual completedAt, independent blockers, revoke eligibility, PostgreSQL hold/blocker/dispatch race tests. COMPLETED không đủ để chi trả |
| DF-08 | Adjustment ledger và payout claim/dispatch | S2-10..12 / owner finance | Không thực hiện | Sau DF-03/07, immutable allocation/FIFO/Owner locks, unknown outcome/reconcile, post-payout refund, bank operating procedure và tests đầy đủ |
| DF-09 | Admin recovery và timeline đối soát | S3-01 / admin + payment | Chỉ demo controls allowlist; không có arbitrary override | Preview/reason/correlation/immutable audit, guarded commands, timeline booking/payment/refund/provider, recheck/reconcile và object auth. Demo clock/job controls không thay recovery tool |
| DF-10 | Production/Pilot P0 release gate | S3-02 / QA + backend | DT-01..32, PostgreSQL + E2E demo thật | Toàn bộ AC gốc và payment/refund provider thật, races/recovery/migrations CI PASS trên revision phát hành; không dùng DEMO_READY làm Pilot approval |
| DF-11 | Vận hành môi trường thật | R-017/018/019/022, deployment runbook / ops | Runbook demo, DB riêng, không outbound thật | Backup/restore drill RPO/RTO, secrets/bootstrap admin, TLS, monitoring booking/payment/refund/expiry/reconcile, migration target readiness. Chat giữ một replica tới khi có thiết kế scale mới |
| DF-12 | Full-stack E2E qua provider thật | R-023, S3-02 / QA | Playwright backend thật nhưng payment/refund MOCK; sửa suite cũ | Merchant Sandbox E2E, đúng domain/Return/IPN, latency/network failures, report/trace redact. Không thay thế bằng browser intercept hoặc synthetic signed fixture |

Các cải tiến không cần cho vòng đời đặt sân như scale ngang, thêm gateway khác, mở rộng community/chat, arbitrary-range booking không thuộc BD-01..10. Giữ backlog gốc; không tự thêm dependency khiến demo phải chờ các phần đó.

## Đối chiếu BD-10 ngày 16/12/2026

Mã ứng dụng `7846ea93a5af16bb38c338e6827f2347ab32768b`. Đối chiếu [tên test và kết quả](evidence/bd-10/regression.txt), [diễn tập](evidence/bd-10/README.md) và [runbook](booking-demo-runbook.md) trước khi tiếp tục. Cả 12 phần bổ sung vẫn DEFERRED.

| Việc | Có thể dùng lại | Còn thiếu |
|---|---|---|
| DF-01, DF-02, DF-12 | OnlinePaymentEffectIntegrationTests và hành trình trình duyệt DT-25 | Merchant, Return/IPN và E2E qua provider thật |
| DF-03, DF-05 | DemoRefundHttpTests, ExpiryHttpTests, DT-26/27 | Đối soát giao dịch muộn và xác nhận hoàn của provider |
| DF-04 | CancellationHttpTests và snapshot. V39UpgradeTests chỉ so sánh fixture tổng hợp trên hai DB riêng | Đánh giá dữ liệu đích, cutover và kiểm thử với tiền thật theo AC gốc |
| DF-06 | OfflineHttpTests và DT-28 | Đối chiếu AC, chứng cứ giao tiền và vận hành ngoài demo |
| DF-07, DF-08 | BookingAutoCompletionIntegrationTests xác định ranh giới completion | Chưa thực hiện settlement, adjustment, điều kiện giữ tiền hay payout |
| DF-09 | DT-27 dùng quyền Admin trong demo để ACK | Công cụ recovery và timeline kiểm toán thực tế |
| DF-10, DF-11 | Ma trận demo và khởi động lại JAR với DB riêng | Release gate, backup/restore, secrets, giám sát và quy trình vận hành thật |

## Thứ tự nối lại sau báo cáo

1. Chốt revision DEMO_READY và evidence; kiểm kê shared code đã được dùng lại, migration và các task gốc còn PARTIAL/BLOCKED.
2. DF-01/02: merchant Sandbox + chạy happy/failure/duplicate/unknown payment thật trên booking core đã có policy.
3. DF-03/04/05: refund/reconcile thật, cancellation/expiry cutover và late callback/recovery. Không reset dữ liệu thật hoặc chuyển mock payment thành VNPay bằng update enum.
4. DF-06 và DF-09: đóng AC offline còn thiếu và admin recovery. Review lại contract terminal replay trước mọi thay đổi acknowledgment VNPay.
5. DF-07/08: settlement/adjustment/payout theo dependency gốc.
6. DF-10/11/12: release gate, restore/ops, real-provider E2E trước Pilot hoặc tiền thật.

Khi đổi sang payment thật: mock flag tắt và không có mock route/bean trong môi trường thật; giữ DB demo riêng; kiểm tra enum/constraints/backward compatibility và giữ evidence gốc. Không migrate `MOCK -> VNPAY`, không coi dữ liệu demo là khoản phải thu/chi trả thật. Nếu cần một môi trường trình diễn dùng VNPay Sandbox, tạo DB Sandbox mới với provenance đúng.

## Mẫu cập nhật mỗi việc hoãn

```text
DF-ID / task gốc:
Trạng thái: DEFERRED | READY | IN_PROGRESS | BLOCKED | DONE
Shared implementation dùng lại (file/test/revision):
Phần còn thiếu so với AC gốc:
Dependency / quyền truy cập cần có:
Lệnh kiểm thử + expected/actual + report:
Điều kiện được đóng / ngày đóng:
```

Hiện DF-01..12 đều **DEFERRED** đối với phần bổ sung sau báo cáo. Trạng thái CLOSED/local-scope lịch sử của S2-03/S2-07 được giữ nguyên; các hàng trên không mở lại hay tuyên bố đóng task gốc.
