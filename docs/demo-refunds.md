# BD-04 — Hoàn tiền trong demo

Chỉ profile `demo` với `app.payment.mock.enabled=true`, trên DB, role và marker riêng đã được BD-02 kiểm tra. `GET /api/capabilities` trả `mockRefunds` và `cashRefundAcknowledgement`. Cờ mô tả tính năng của môi trường. Mỗi lệnh vẫn cần đúng vai trò và đúng đối tượng. Không gửi giao dịch ra ngoài.

## Số tiền và thứ tự khóa

`DemoRefundStore.reserve(bookingId, paymentId, target, correlation)` là hàm nội bộ MANDATORY. Bên gọi truyền **tổng quyền lợi đã tính** theo đơn vị VND nguyên và mã quyết định ổn định trong transaction nghiệp vụ. Không có HTTP tạo intent hoặc nhập số tiền. [BD-05](demo-cancellation.md) nối lệnh hủy với reserve và tính quyền lợi từ snapshot. Các test độc lập của BD-04 vẫn truyền quyền lợi giả định. Callback muộn nằm ngoài phạm vi.

1. Với nghiệp vụ đụng occupancy, bên gọi phải khóa day guard trước booking, đọc lại trạng thái, thời gian và snapshot dưới khóa, rồi reserve trước khi khóa occupancy và ghi bằng chứng chuyển trạng thái. Chính BD-04 không khóa hay thay đổi occupancy, không phát event hủy. Bên gọi phải flush thay đổi payment trước khi gọi JDBC.
2. Ở PostgreSQL READ COMMITTED, khóa booking FOR UPDATE, sau đó payment FOR UPDATE. Kiểm tra cùng booking, PAID, paid_at, amount dương nguyên bằng gross VND NATIVE. MOCK cần ONLINE_BOOKING, provider MOCK và transaction khớp completion V44. CASH cần OFFLINE_BOOKING và không có provider hay transaction ID. VNPay và các nguồn khác bị từ chối.
3. Sau khóa payment, truy vấn mới cộng tất cả refunds của payment, kể cả lịch sử, REFUND_FAILED và NEEDS_REVIEW. Mức đích ngoài [0, paid] bị từ chối. Phần tăng bằng max(0, target − tổng). Bằng 0 không ghi intent hay job. Cùng payment và correlation của intent đã tạo trả lại id cũ, đổi target bị chặn. Mọi writer ứng dụng phải cùng khóa payment. V45 chặn insert vượt paid trên payment đã tham gia demo.
4. Ghi refund REFUND_PENDING, intent bất biến, và job dispatch nếu MOCK trong cùng transaction. Commit hoặc rollback cùng bên gọi. Không gọi worker trong transaction này. CASH không có job.
5. Observation, worker và CASH tra quan hệ bất biến để lấy id, khóa booking → payment → refund rồi mới xử lý queue và evidence. CASH giữ thêm khóa SHARE trên field và stadium khi xác minh chủ sân ở bước booking. Luôn kiểm tra lại nguồn và quyền trước replay. Tất cả lệnh chỉ đọc occupancy_source_type từ booking.
6. Worker chạy ngoài transaction nghiệp vụ (NEVER), quét tối đa 20 job đến hạn theo due_at và refund_id, mỗi job một transaction riêng, timeout 5 giây và lock_timeout 1 giây. Sau khóa, DELETE có điều kiện trùng refund và event cùng hạn xử lý. Xóa job và ghi dispatch hoặc application + cập nhật refund cùng commit. Crash trước commit giữ job cho lần quét sau. Worker khác không thể tiêu thụ job mới bằng kết quả quét cũ.
7. Lỗi kỹ thuật rollback job, sau đó ghi riêng số lỗi với điều kiện cùng thế hệ. Thử lại sau 5, 10, 20, 40 giây. Sau 5 lỗi dừng tự động, giữ job, cần điều tra thủ công. Admin thấy jobFailures trong GET. Không tự tạo ACK, tạo refund khác hoặc giải phóng số tiền. Mặc định quét mỗi 5 giây (`app.payment.mock.refund-delay-ms`).

## Thao tác và bằng chứng

| Entry | Hành vi |
|---|---|
| GET /api/payments/{id} hoặc GET /api/payments?bookingId=… | CUSTOMER của đơn đọc refunds[], payment gốc vẫn PAID |
| GET /api/owner/bookings/{bookingId}/payments | OWNER của sân đọc cùng trạng thái. Khách và Owner không nhận reference riêng của biên nhận CASH |
| GET /api/demo/refunds/{id} | ADMIN đọc intent MOCK, dispatched, observations theo thứ tự, trạng thái và số lỗi job nếu còn |
| POST /api/demo/jobs/refund/run | ADMIN chạy một batch như scheduler. Dispatch lưu yêu cầu mô phỏng một lần rồi chờ Admin, không giữ transaction khi chờ |
| POST /api/demo/refunds/{id}/observations | ADMIN gửi `{"commandKey":"scenario_01","outcome":"TIMEOUT"}` sau dispatch. Receipt có eventId, amount và currency. Commit evidence và job cùng nhau. HTTP 200 ở đây chỉ xác nhận đã nhận evidence |
| POST /api/owner/refunds/{id}/acknowledge-cash | OWNER của sân xác nhận đã giao đủ khoản CASH bằng `{"commandKey":"cash_demo_01","reference":"receipt-123"}`. Ghi actor, reference, event, application và REFUNDED cùng transaction. Không gán provider hay mã ngân hàng |

Sau khi worker áp dụng, FAILURE → REFUND_FAILED, TIMEOUT → NEEDS_REVIEW, ACK_SUCCESS → REFUNDED. Chỉ hai loại ACK thành công mới ghi acknowledged_at và evidence_reference. Để thử lại sau FAILURE hoặc đối chiếu TIMEOUT, gửi commandKey mới và retryOf bằng eventId cuối đã áp dụng. Vẫn dùng cùng intent_key và dispatch. Không phát lệnh chuyển tiền mới. Cùng refund, actor, key và payload replay đúng receipt ban đầu kể cả sau restart. Không nhận nhánh retry song song, ghi đè outcome cũ hoặc hạ trạng thái đã hoàn.

400 cho payload sai hoặc trường lạ, 401 thiếu xác thực, 403 sai role, 404 đối tượng không thuộc quyền xem. 409 REFUND_AWAITING_DISPATCH cần chờ worker, REFUND_RETRY_INVALID cần đọc lại event và trạng thái, REFUND_KEY_CONFLICT khi đổi nội dung, REFUND_FINAL khi đã hoàn, REFUND_METHOD_INVALID hoặc REFUND_PAID_SOURCE_INVALID khi sai nguồn. OpenAPI chỉ có các route mới khi cả profile và cờ bật.

Màn hình khách hiển thị riêng từng khoản MOCK và cho đọc lại nếu còn nghĩa vụ. Các lệnh Admin và Owner được kiểm qua API. BD-05 thêm nút hủy cho khách và chủ sân trên trang chi tiết. V45 chỉ thêm cấu trúc và bảo vệ evidence, không tự đưa refund lịch sử vào hàng đợi hoặc thay đổi Flyway history.
