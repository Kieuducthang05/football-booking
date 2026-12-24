# Việc tiếp tục sau báo cáo đặt sân

[DEC-012](../DECISION_LOG.md#dec-012-hoàn-thiện-booking-trước-dùng-thanh-toán-mock-cho-báo-cáo) giới hạn demo. [DEC-013](../DECISION_LOG.md#dec-013) chốt yêu cầu production ngày 23/12/2026. Xem [truy vết Q1–Q11](production-srs.md#truy-vết).

## Nguyên tắc ghi nhận

Bảng đầu liệt kê phần dùng lại từ BD-01 đến BD-10 và phần còn phải nghiệm thu. Bằng chứng MOCK chỉ có giá trị trong demo cô lập.

| ID | Công việc hoãn | Task gốc / owner nghiệp vụ | Phần làm trong demo | Điều kiện tiếp tục và bằng chứng cần có |
|---|---|---|---|---|
| DF-01 | Merchant-approved VNPay Sandbox | S2-02A / payment | Mock provider độc lập, giữ adapter VNPay và regression | Q1 kiểm thử tiếp nhận IPN và kết quả cuối trên Sandbox merchant, gồm cả trường hợp lặp, từ chối và chưa rõ. Giữ bằng chứng đã che dữ liệu. Không dùng mock để đóng. |
| DF-02 | Tích hợp booking core với thanh toán VNPay thực tế | S2-03, S2-03A / payment + booking | Guard và atomic confirmation cho MOCK, regression S2-03 có sẵn | Q3 một Payment, nhiều lần thử có mã riêng, tối đa một lần mở. Chỉ thử lại sau thất bại rõ ràng và còn hạn. Giữ bằng chứng local S2-03, thêm xác minh toàn luồng. |
| DF-03 | Provider-confirmed refund thật, retry/reconciliation | S2-05 / refund | Intent/reservation/cap, mock acknowledgement/worker, cash ACK riêng | Q4 đối soát trước khi gửi lại. Giữ cả phần thất bại và cần xem xét còn nghĩa vụ. Kiểm tra trần dưới khóa, hoàn một phần và thử lại qua cổng. |
| DF-04 | Production cutover policy/hủy/hết hạn | S2-05A, S2-04, S2-04A / booking | Policy version/snapshot, atomic cancel/release và expiry thật trên dữ liệu demo | Q2 chủ sân cấu hình nhận đơn trước giờ đá, hệ thống giữ 10 phút cố định. Q5 dùng chính sách lúc đặt, xem trước và xác nhận lại nếu tiền thay đổi. Kiểm tra dữ liệu cũ và việc trả lịch nguyên tử. |
| DF-05 | Late VNPay callback và financial recovery | S2-06 / payment + refund | Race, no-reclaim, mock late success/refund/failure | Q3–4 kiểm thử giao dịch mới đến muộn, bản gửi lại sau hoàn một phần và khoản thu khác mã. Không chiếm lại lịch, không hoàn trùng. Xác minh phản hồi IPN với merchant. |
| DF-06 | Hoàn tất chứng cứ offline production | S2-08 / owner + booking | Mark-paid, manual completion và cash acknowledgement trong demo | Q6 đúng chủ sân ghi nhận thu và hoàn tại quầy. Kiểm tra nguồn, UI, kiểm soát lặp, nhật ký và tách CASH khỏi chi trả. |
| DF-07 | Settlement và 24h eligibility | S2-09 / owner finance | Completion giữ nguyên tiền, không tính payout | Giữ 24 giờ theo DEC-003. Kiểm tra điều kiện và thu hồi quyền chi trước khi gửi. Q8 tổng hợp tự động hằng tuần, phân biệt thời điểm đủ điều kiện với thời điểm chi. |
| DF-08 | Adjustment ledger và payout claim/dispatch | S2-10..12 / owner finance | Không thực hiện | Q7 B chỉ giữ phần tranh chấp. Q8 tự quyết toán hằng tuần, chuyển khoản thủ công có duyệt chéo và đối soát từng khoản. Kiểm tra T13–14, T21–22 qua nhiều kỳ, kể cả sự cố giữa chừng. |
| DF-09 | Admin recovery và timeline đối soát | S3-01 / admin + payment | Chỉ demo controls allowlist; không có arbitrary override | Q9 giới hạn thao tác, xem trước, kiểm tra quyền, lý do, lịch sử và người duyệt khác đối với can thiệp tiền thủ công. Không cho gán trạng thái tùy ý. |
| DF-10 | Production/Pilot P0 release gate | S3-02 / QA + backend | DT-01..32, PostgreSQL + E2E demo thật | Q10 nghiệm thu T01–22 trên bản ứng viên, gồm S2-09..12, migration, CI, phục hồi và Sandbox. Mở từng giai đoạn từ 1 đến 3 sân, tối đa 50 tài khoản mời sau khi được duyệt. |
| DF-11 | Vận hành môi trường thật | R-017/018/019/022, deployment runbook / ops | Runbook demo, DB riêng, không outbound thật | Q11 diễn tập RPO DB 15 phút và RTO dịch vụ 2 giờ, sao lưu ngoài máy chủ, đối soát, kiểm tra bí mật, tài khoản quản trị, TLS, giám sát, migration và cơ chế dừng. Giữ một bản sao ứng dụng khi chat còn dùng bộ nhớ tiến trình. |
| DF-12 | Full-stack E2E qua provider thật | R-023, S3-02 / QA | Playwright backend thật nhưng payment/refund MOCK, đã sửa suite cũ | Merchant Sandbox E2E, đúng domain/Return/IPN, latency/network failures, report/trace redact. Không thay thế bằng browser intercept hoặc synthetic signed fixture |

Các cải tiến không cần cho vòng đời đặt sân như scale ngang, thêm gateway khác, mở rộng community/chat, arbitrary-range booking không thuộc BD-01..10. Giữ backlog gốc; không tự thêm dependency khiến demo phải chờ các phần đó.

## Đối chiếu BD-10 ngày 16/12/2026

Mã ứng dụng `7846ea93a5af16bb38c338e6827f2347ab32768b`. Đối chiếu [tên test và kết quả](evidence/bd-10/regression.txt), [diễn tập](evidence/bd-10/README.md) và [runbook](booking-demo-runbook.md) trước khi tiếp tục. Tại mốc BD-10, cả 12 phần bổ sung đều DEFERRED.

| Việc | Có thể dùng lại | Còn thiếu |
|---|---|---|
| DF-01, DF-02, DF-12 | OnlinePaymentEffectIntegrationTests và hành trình trình duyệt DT-25 | Merchant, Return/IPN và E2E qua provider thật |
| DF-03, DF-05 | DemoRefundHttpTests, ExpiryHttpTests, DT-26/27 | Đối soát giao dịch muộn và xác nhận hoàn của provider |
| DF-04 | CancellationHttpTests và snapshot. V39UpgradeTests chỉ so sánh fixture tổng hợp trên hai DB riêng | Đánh giá dữ liệu đích, cutover và kiểm thử với tiền thật theo AC gốc |
| DF-06 | OfflineHttpTests và DT-28 | Đối chiếu AC, chứng cứ giao tiền và vận hành ngoài demo |
| DF-07, DF-08 | BookingAutoCompletionIntegrationTests xác định ranh giới completion | Chưa thực hiện settlement, adjustment, điều kiện giữ tiền hay payout |
| DF-09 | DT-27 dùng quyền Admin trong demo để ACK | Công cụ recovery và timeline kiểm toán thực tế |
| DF-10, DF-11 | Ma trận demo và khởi động lại JAR với DB riêng | Release gate, backup/restore, secrets, giám sát và quy trình vận hành thật |

## Thứ tự thực hiện

Mỗi DF là một phiên riêng theo thứ tự dưới đây. Cột đầu vào nêu phụ thuộc chính, giữ các điều kiện chi tiết trong [backlog](../IMPLEMENTATION_BACKLOG.md). Mỗi hàng phải đạt cả yêu cầu nghiệp vụ ở bảng trên và kiểm tra tương ứng trong [SRS](production-srs.md#nghiệm-thu). Các ca liên task được kiểm tra theo phần việc, sau đó chạy tích hợp ở task sau và nghiệm thu lại tại DF-10. Không đòi kết quả của task sau để bắt đầu task trước.

| Phiên | Đầu vào và mục tiêu | Điều kiện nghiệm thu và bằng chứng | Khi bị chặn hoặc phải quay lui |
|---|---|---|---|
| DF-01 | BD-10 và S2-02A cục bộ. Xác minh hợp đồng và đường đi VNPay | T01–T03 phần cấu hình, tiếp nhận, kết quả tích hợp và phân loại. Lưu phiên bản hợp đồng, lần thử, IPN, Return, số lần ghi và kết quả DB đã che theo [runbook](vnpay-sandbox-closure-runbook.md) | Thiếu merchant, URL được đăng ký hoặc chứng cứ cổng thì chặn đóng. Dừng tạo checkout mới, giữ IPN và dữ liệu chờ đối soát |
| DF-02 | Sau DF-01, nối S2-03 với S2-03A | T02–T05, T10, T20 phần thanh toán. Ghi lịch sử từng lần và kết quả khi bấm đồng thời, thử lại, sai tiền và qua hạn. Chốt cách phân xử IPN bị nghẽn | Chưa rõ mã giao dịch hoặc mốc phân xử thì chặn thử lại. Dừng tạo lần mới, giữ sự kiện, không đảo khoản đã thu |
| DF-03 | S2-02A đã đóng, sau DF-02. Thực thi S2-05 | T07–T08 phần hoàn. Đối chiếu số tiền dưới khóa, nhật ký gửi, tra cứu và xác nhận cuối trong Sandbox, thử dừng sau gửi | Thiếu quyền tra cứu/hoàn hoặc chưa biết kết quả thì ngừng gửi liên quan. Giữ nguyên nghĩa vụ và phần tiền đã giữ |
| DF-04 | Sau S2-05, kiểm tra S2-05A → S2-04A → S2-04 trên nền BD | T04–T07, T15, T20. Lưu kết quả UI/API, đồng hồ biên, khóa đa kết nối, lỗi giữa giao dịch và hồ sơ nâng cấp | Chưa chốt biên đúng 10 phút, thiếu nguồn hoặc lịch sử DB lệch thì chặn chuyển đổi. Tắt đường ghi mới, bảo vệ lịch cũ, giữ nghĩa vụ đã ghi |
| DF-05 | Sau DF-03/04. Xử lý thu muộn S2-06 | T05, T08–T10. Đối chiếu định danh, thứ tự commit, lịch của khách kế tiếp và số nghĩa vụ sau phát lại | Thiếu quy tắc phản hồi merchant hoặc mâu thuẫn thu thì giữ chứng cứ, cô lập xử lý tự động, không chiếm lại lịch hay trả lần hai |
| DF-06 | S1-08, S2-02, S2-07 và luồng hủy dùng chung. Kiểm chứng S2-08 | T11 và T06 cho tại quầy. Lưu kiểm thử phân quyền API/UI, thu đồng thời, hoàn tất chưa thu, xác nhận giao tiền và báo cáo riêng | Sai chủ hoặc lệch báo cáo thì chặn ghi tiền mặt, kiểm kê biên nhận. Không đảo giao dịch bằng sửa trạng thái |
| DF-07 | Sau DF-03/04 và hồi quy S2-07, đối chiếu CASH ở DF-06. Lập sổ S2-09 | T12. Lưu mốc hoàn tất thực, giờ kết thúc gốc, điều kiện chặn/gỡ và thu hồi trước chi trên PostgreSQL | Thiếu mốc hoặc chưa khớp tiền thì khóa khoản liên quan, dừng cấp quyền chi và dựng lại từ sổ |
| DF-08 | Sau DF-03/07. S2-10 → S2-11 → S2-12 | T12–T14, T21–T22. Lưu bảng nhiều kỳ, phân bổ FIFO, kiểm tra đồng thời, phê duyệt chéo, diễn tập đối soát từng lệnh và lô thành công một phần | Thiếu lịch chốt, quy trình ngân hàng hoặc người duyệt độc lập thì chặn chi. Hủy và tính lại lệnh chưa gửi. Từ PROCESSING giữ tham chiếu, đối soát, không phát lại |
| DF-09 | Sau DF-05/08, đủ luồng lỗi và sổ tiền cho S3-01 | T16. Lưu ma trận quyền, kiểm tra tự duyệt, xem trước cũ, lặp lệnh, lịch sử bất biến đến lúc đóng vụ việc | Chưa chốt danh mục hoặc thiếu audit thì thu hồi quyền ghi tương ứng, giữ đọc và vụ việc đang mở |
| DF-11 | Sau DF-09. Chuẩn bị vận hành bản ứng viên, kiểm tra S3-02 phần hạ tầng | T01, T15, T18–T19. Lưu kiểm tra TLS, cấu hình, báo động, nhân sự trực, diễn tập ngắt/mở lại, khôi phục DB và tệp, đo RPO/RTO | Sai cấu hình, thiếu trực, lỗi phục hồi hoặc lệch tiền thì dừng mở mới. Chỉ quay về bản tương thích schema, đối soát trước mở lại |
| DF-12 | Sau DF-01 và DF-11, dùng cùng bản ứng viên. Kiểm tra E2E cho S3-02 | T02–T03, T17. Playwright từ giao diện qua backend, Sandbox và DB. Lưu trace đã che, phân biệt sự kiện merchant và lỗi mạng mô phỏng | Thiếu tên miền, bằng chứng cổng hoặc sai bản dựng thì giữ bản ứng viên ngoài phát hành. Cô lập dữ liệu thử, bảo toàn sự kiện |
| DF-10 | Sau DF-01 đến DF-09, DF-11 và DF-12. Kết luận S3-02 | T01–T22, P0, DT và CI xanh trên đúng SHA. Lưu ma trận, mã bản dựng, checksum migration, báo cáo lỗi, khôi phục, đối soát và quyết định có chữ ký | Thiếu bằng chứng, P0 mở hoặc thay bản dựng thì chặn phát hành, chạy lại trên bản mới. Duy trì môi trường cô lập, không tự mở Pilot |

## Quy tắc bàn giao

Mỗi phiên xác minh SHA đầu vào, thực hiện đúng phạm vi, kiểm thử qua giao diện hoặc API sử dụng thực tế, chạy hồi quy, ghi [nhật ký](production-execution-log.md), kiểm tra diff và tạo đúng một commit task. Đẩy thường lên main khi vẫn an toàn. So khớp HEAD với ref từ xa và kiểm tra CI của lần push đó trước khi kết luận DONE. Không ghi đè công việc khác, sửa migration đã áp dụng hay xóa lịch sử tiền. Khi có sự cố vẫn tiếp nhận IPN và đối soát theo [YC-10](production-srs.md#yc-10).

**Trạng thái** — Đã mở riêng [DF-01](production-execution-log.md#df-01). Compose đạt 12/12 với biến giả, đã kiểm tra Return, IPN và DB cục bộ. **BLOCKED** ở bước merchant Sandbox. Cần hợp đồng, cấu hình bảo mật, HTTPS đã đăng ký, quyền kết nối và bằng chứng từ cổng theo [runbook](vnpay-sandbox-closure-runbook.md). Cả 12 việc chưa nghiệm thu production. DF-02 đến DF-12 DEFERRED. S2-03 và S2-07 giữ phạm vi CLOSED cục bộ.
