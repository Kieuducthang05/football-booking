# BD-07 — Thu tiền mặt và hoàn tất booking offline

[Ma trận và lệnh kiểm chứng](evidence/bd-07/README.md) · [S2-07](system-auto-completion.md) · [Hủy](demo-cancellation.md) · [Hoàn tiền](demo-refunds.md)

## Hợp đồng Owner

Chỉ OWNER của sân. POST /api/owner/bookings dùng fixed slot và CUSTOMER có tài khoản. Server xác minh quyền, định giá và snapshot policy, giữ chỗ OFFLINE_BOOKING, tạo CONFIRMED và một payment CASH/UNPAID. POST /api/bookings của khách từ chối các trường method, paymentMethod và source. POST /api/payments với CASH vẫn trả 403 CASH_PAYMENT_OWNER_ONLY.

GET /api/owner/bookings/{id} trả ownerActions cho chi tiết có đủ thông tin. Với CASH có paymentStatus, cancel, markPaid, complete. Online MOCK đã paid có thể hủy trước startAt, luôn tắt hai lệnh offline. Trang Owner kiểm tra source và dùng quyết định server, cập nhật lại sau thao tác, khi tải lại và mỗi 15 giây với CONFIRMED. Cờ có thể cũ giữa hai lần đọc. Mỗi lệnh luôn xét lại quyền và điều kiện trong transaction. Hủy vẫn cần capability, preview và kiểm tra lại theo BD-05.

| Lệnh | Điều kiện khi ghi lần đầu | Kết quả |
|---|---|---|
| PATCH /api/owner/bookings/{id}/mark-paid | OFFLINE_BOOKING, CONFIRMED, CASH/UNPAID, trước endAt, claim active hợp lệ | PaymentResponse, PAID, ghi biên nhận và phát PaymentStatusChangedEvent một lần |
| PATCH /api/owner/payments/{paymentId}/paid | Cùng guard, tương thích lệnh cũ không body | Key payment:{paymentId}, lý do Owner confirmed cash collection, tham chiếu PAYMENT-{paymentId} |
| PATCH /api/owner/bookings/{id}/complete | Offline CASH, CONFIRMED tại hoặc sau endAt | COMPLETED, thời gian thực của transition, lịch sử và release một lần, kể cả khi chưa trả tiền hoặc cần review |

Quy ước demo cho lệnh thu mới là trước endAt, gồm trước và trong ca. Thu trước giờ bắt đầu cho phép xử lý hủy đã trả tiền. Hết ca không dùng độ trễ worker làm khoảng gia hạn. Thu muộn sau hoàn tất và sửa sai biên nhận nằm ngoài phạm vi. Guard S2-07 cho hồ sơ legacy không đổi.

Body mark-paid gồm commandKey (8–80 ký tự chữ và số ASCII, gạch dưới hoặc gạch ngang), reason (1–500), reference (1–100). Ví dụ `{"commandKey":"receipt_01","reason":"Thu tại sân","reference":"PT-001"}`. Server lấy actor từ phiên, số tiền nguyên VND từ payment khớp gross snapshot, giờ từ Clock. Không nhận amount/status. Dữ liệu sai trả 400, thiếu đăng nhập 401, sai role 403, khác sân 404. Sai nguồn trả 409 PAYMENT_METHOD_NOT_CASH, quá hạn hoặc không đủ điều kiện trả BOOKING_NOT_PAYABLE, trùng biên nhận khác nội dung trả CASH_COLLECTION_CONFLICT. Thiếu bằng chứng occupancy trả lỗi guard S2-07.

## Transaction và replay

- Discovery chỉ đọc scalar. Dùng BookingCompletionBoundary.lock lấy day guard theo thứ tự chuẩn, khóa và đọc lại booking thuộc sân. Khóa payment theo id, yêu cầu đúng một dòng CASH, provider null. Với lệnh mới kiểm tra generation và khóa occupancy, lấy Clock lại sau khi chờ. Chấp nhận sai số làm tròn lúc tạo tối đa 500 ns như BD-05. Sau kiểm tra hạn, cắt paidAt tới microsecond để replay giữ cùng thời điểm.
- Ghi Payment, V47 cash_collections và notification đồng bộ trong một transaction. Một biên nhận bất biến cho mỗi booking và payment, commandKey dùng để tương quan trong phạm vi booking. Không tạo provider transaction. Không backfill giao dịch cũ. Replay cùng actor, key, reason và reference đã trim, khớp chứng cứ trả payment hiện tại gồm các refund nếu có. Không sửa lịch sử dù booking đã hủy hoặc hoàn tất.
- Nếu hủy trước thì đơn chưa thu không có intent và không thể thu tiếp. Nếu thu trước thì Owner hủy hợp lệ tạo đủ intent, còn preview cũ bị từ chối khi số tiền đã đổi. Chỉ lệnh acknowledge-cash riêng của BD-04 xác nhận giao tiền. Thanh toán gốc vẫn PAID.
- Hoàn tất thủ công dùng cùng transaction REQUIRED với transition và dựng BookingResponse kể cả các tier policy lazy. Worker duy nhất là BookingAutoCompletionJob. BookingTransitionPolicy kiểm tra Clock và quyền sau khóa. Bên thua khi replay phải khớp lịch sử claim đã release. Completion không cập nhật payment, receipt, refund hoặc tạo quyền payout. Hệ thống chưa có persistence settlement. DF-06 và S2-08 production vẫn cần đối chiếu riêng.
