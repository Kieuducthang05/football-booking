# Rà soát điều kiện vận hành Football Booking

**Chưa mở thu tiền hoặc Pilot.** Chủ dự án chốt DEC-013 ngày 23/12/2026. [SRS](production-srs.md) quy định hành vi và 22 ca nghiệm thu. [Nhật ký production](production-execution-log.md) ghi kiểm tra trên mã nguồn main. [Các bước DF](booking-demo-deferred-work.md#thứ-tự-thực-hiện) còn phải thực hiện.

## Đối chiếu nguồn

Bản rà soát 1.1 dựa trên nhánh báo cáo `aef3407`. Bảng dưới dùng quyết định từ tài liệu chưa commit trên nhánh đó và đối chiếu với main `1ec9679710035bfa93202417c8ce9913b7b68632`. Đánh giá sơ bộ A/B/C và số test của nhánh báo cáo chỉ có giá trị lịch sử.

| Tài liệu nguồn | Cách áp dụng trên main |
|---|---|
| production-readiness-review.md | Chuyển Q1–Q11 và T01–T22 sang [đặc tả](production-srs.md#truy-vết). Tách đề xuất kỹ thuật khỏi điều kiện đã duyệt |
| [DECISION_LOG](../DECISION_LOG.md#dec-013) | Ghi ngoại lệ demo DEC-012 và cập nhật DEC-001 đến DEC-009 theo DEC-013. Không mở lại kết quả S2-03/S2-07 cục bộ |
| [IMPLEMENTATION_BACKLOG](../IMPLEMENTATION_BACKLOG.md#bổ-sung-theo-dec-013) | Bổ sung S2-03A, S2-04A và điều kiện nghiệm thu. Thay quy mô Stage 4 cũ bằng Q10. Giữ V42 của main |
| [CURRENT_STATE](../CURRENT_STATE.md) | Giữ DEMO_READY và số đo BD-10. Tách phần audit cũ khỏi kết luận trên mã hiện tại |
| [RISK_REGISTER](../RISK_REGISTER.md) | Q4 giải quyết định nghĩa số tiền giữ. Kiểm soát đồng thời, đối soát, an toàn chi và khôi phục còn phải chứng minh |
| [Sổ DF](booking-demo-deferred-work.md) | Giữ đối chiếu BD-10 và bằng chứng đã có. Chạy nghiệp vụ tiền trước công cụ Admin, vận hành và E2E trước nghiệm thu cuối |
| [Runbook Sandbox](vnpay-sandbox-closure-runbook.md) | Sửa cách đọc PENDING_S2_03. [Tiếp nhận](../backend/src/main/java/com/footballbooking/payment/application/VnPayEventService.java) lưu bền vững trước [hiệu ứng nghiệp vụ](../backend/src/main/java/com/footballbooking/payment/application/OnlinePaymentEffectService.java). Kiểm tra trạng thái cuối, không buộc bắt trạng thái trung gian |
| [Lưu trữ tiền](payment-refund-persistence.md) | V35 giới hạn từng dòng, V38 ghi xác nhận nguyên tử. Cần kiểm tra tổng gồm hoàn lỗi và đang xem xét còn nghĩa vụ. ACK demo không đóng S2-05 |
| [Ca cố định](fixed-slot-booking.md) | [Online](../backend/src/main/java/com/footballbooking/booking/application/BookingService.java) và [tại quầy](../backend/src/main/java/com/footballbooking/booking/application/OwnerOfflineBookingService.java) đều gọi requireValidSnapshot. Không làm lại BD-01. S2-04A tách ngưỡng đặt trước khỏi hạn 10 phút V27 |

## Khoảng trống cần kiểm chứng

- **Migration.** [Runtime main](../backend/src/main/resources/db/migration) có 45 migration từ V1 đến V47, trừ V39 và V41. V40 lưu chính sách, V42 hỗ trợ hoàn tất, V43–V47 bổ sung luồng demo và tiền mặt. V39/V41 của nhánh báo cáo chỉ có vai trò fixture kiểm thử trên main. Không chép lại, sửa checksum, bật out-of-order, reset dữ liệu hay sửa migration đã áp dụng. T15 kiểm kê lịch sử Flyway từng đích so với manifest main, kiểm tra DB mới và nâng cấp bản sao. Khoảng trống đúng manifest tự nó không phải lỗi. Đích mang lịch sử phân nhánh hoặc thiếu phiên bản bắt buộc phải dừng để có phương án riêng. V31 chỉ kích hoạt khi đủ bằng chứng `s1_03_ready = true`.
- **Cấu hình.** Mốc trước DF-01 là 0/12 biến VNPay. [Compose nền](../backend/compose.yaml) đã khai báo chuyển vào backend và [lớp prod](../backend/compose.prod.yaml) yêu cầu đủ 12 biến của [ứng dụng](../backend/src/main/resources/application.yaml). Đã bỏ hai biến cũ và thêm [kiểm tra CI](../.github/workflows/ci.yml) với dữ liệu giả ngoài backup/restore. Xem [biên nhận cục bộ](production-execution-log.md#df-01). Còn thiếu hợp đồng, cấu hình merchant và xác minh trên staging. DF-11 kiểm tra cấu hình sau nạp, TLS, tài khoản quản trị và ngăn lộ dữ liệu.
- **Tiền và lịch.** [BD-10](evidence/bd-10/README.md) chứng minh đường demo tách biệt. [PaymentService](../backend/src/main/java/com/footballbooking/payment/application/PaymentService.java) có đường tạo Payment khi không có bản ghi hoạt động. Kiểm tra riêng khả năng thử lại trên cùng Payment, trễ hạn khi chưa quét, A và B mâu thuẫn, phát lại sau hoàn một phần và giao dịch mới sau khi ca đã có người khác đặt. Giữ cách trả lời IPN hiện hành cho tới khi merchant xác nhận hợp đồng. [API tiền mặt](../backend/src/main/java/com/footballbooking/payment/api/OwnerPaymentController.java) đã có markCashPaid. Đối chiếu quyền, nguồn, giao nhận và báo cáo tại DF-06.
- **Vận hành.** Giữ một bản sao ứng dụng khi chat còn dùng bộ nhớ tiến trình. Cổng thứ hai, Kubernetes và mở rộng cộng đồng nằm ngoài đường nghiệm thu Pilot. [Hướng dẫn triển khai](../backend/deploy/DEPLOYMENT.md) và kịch bản sao lưu chưa chứng minh khả năng khôi phục theo thời điểm.

## Việc cần chốt

| Khi nào | Người phụ trách theo vai trò | Đầu vào còn thiếu |
|---|---|---|
| DF-01, DF-03, DF-05 | Người quản lý merchant và nhóm thanh toán | Hợp đồng, URL, phản hồi khi trùng/chậm, tra cứu, quyền và giới hạn hoàn từng phần/nhiều lần, tham chiếu, kết quả cuối. Chưa có bằng chứng Sandbox được cấp cho đợt này |
| DF-02, DF-04 | Chủ dự án, chủ sân và nhóm đặt sân | Giờ phân xử IPN bị nghẽn, ngưỡng từng sân, quy tắc khi chưa cấu hình, biên còn đúng 10 phút trước giờ đá. Hạn đơn đã tạo vẫn cố định |
| DF-08 | Chủ dự án và tài chính | Ngày giờ chốt tuần theo giờ Việt Nam, thứ tự khóa thống nhất trước S2-11, thủ tục ngân hàng, người lập và người duyệt khác nhau |
| DF-09 | Chủ dự án và vận hành | Danh mục lệnh được phép, giới hạn thẩm quyền, phân công duyệt và bằng chứng đóng vụ việc |
| DF-11, DF-12, DF-10 | QA, vận hành và chủ dự án | Khu vực, sân, tài khoản mời, lịch trực và thay thế, quyền dừng/mở lại, kênh sự cố, ngưỡng tải, cảnh báo và phản hồi hỗ trợ. Ghi hồ sơ nhạy cảm ở nơi có kiểm soát truy cập |

Tần suất quét, cỡ lô, số vòng thử đồng thời, thời gian chờ đối soát và chỉ tiêu p95 trong đề xuất ban đầu cần đo và phê duyệt riêng. Không lấy các giá trị thử nghiệm làm mặc định nghiệp vụ.
