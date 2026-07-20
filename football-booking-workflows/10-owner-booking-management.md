# Workflow 10 – Chủ sân quản lý booking

## API

```http
GET   /api/owner/bookings
GET   /api/owner/bookings/{id}
PATCH /api/owner/bookings/{id}/confirm
PATCH /api/owner/bookings/{id}/reject
PATCH /api/owner/bookings/{id}/complete
```

## Workflow thay đổi trạng thái

```text
Tìm booking
→ kiểm tra booking thuộc sân của owner
→ kiểm tra transition hợp lệ
→ cập nhật trạng thái
→ ghi status history
→ gửi notification
```

Bảng `booking_status_history`: booking, old/new status, changed_by, reason, created_at.

## Checklist

- [x] OWNER chỉ xem booking sân mình.
- [x] Có filter stadium/field/date/status và phân trang.
- [x] Chỉ xác nhận `PENDING_CONFIRMATION`.
- [x] Không xác nhận booking CANCELLED.
- [x] Reject bắt buộc lý do.
- [x] Complete chỉ từ CONFIRMED.
- [x] Mọi thay đổi có status history.
- [x] Reject giải phóng lịch.
- [ ] Có xử lý refund nếu đã thanh toán.
- [x] Có test ownership và transition.

## Kết quả triển khai

- Đã triển khai đủ năm API `/api/owner/bookings`: danh sách, chi tiết, xác nhận, từ chối và hoàn tất. Nhóm API này chỉ cho role `OWNER`; mọi truy vấn đọc và ghi đều ghép booking với `stadiums.owner_id` của người đang đăng nhập, nên booking thuộc owner khác trả `404`.
- API danh sách hỗ trợ đồng thời `stadiumId`, `fieldId`, `date`, `status`, `page`, `size`; sắp xếp cố định theo thời điểm tạo mới nhất và giới hạn kích thước trang từ 1 đến 100.
- Luồng đổi trạng thái khóa pessimistic booking trước khi kiểm tra và cập nhật. `confirm` chỉ nhận `PENDING_CONFIRMATION`, `reject` chỉ nhận `PENDING_CONFIRMATION` và bắt buộc lý do, còn `complete` chỉ nhận `CONFIRMED`; transition sai trả `409 BOOKING_STATUS_TRANSITION_NOT_ALLOWED`.
- Migration `V9__create_booking_status_history.sql` tạo bảng lịch sử cùng các foreign key, check constraint và index. Xác nhận, từ chối, hoàn tất và cả thao tác customer hủy booking đều ghi `old_status`, `new_status`, `changed_by`, `reason`, `created_at` trong cùng transaction.
- Mọi thay đổi phát `BookingStatusChangedEvent` để notification workflow xử lý. Khi owner từ chối, hệ thống phát thêm `PaidBookingRefundRequestedEvent`; payment workflow có thể idempotently refund payment `PAID` và bỏ qua khi không có khoản đã thanh toán.
- Reject chuyển booking sang `REJECTED`, là trạng thái không chiếm lịch trong truy vấn availability, nên slot được giải phóng ngay sau transaction.
- `OwnerBookingManagementIntegrationTests` chạy trên PostgreSQL thật, bao phủ ownership, role, filter, phân trang, transition hợp lệ/không hợp lệ, lý do reject, status history, giải phóng lịch và refund event. Toàn bộ test suite hiện chạy thành công.
- Mục refund vẫn để mở vì Workflow 11 chưa có bảng/payment provider và chưa có consumer thực hiện hoàn tiền; Workflow 10 mới hoàn thành phần phát yêu cầu tích hợp, không tự nhận đã hoàn tiền.
