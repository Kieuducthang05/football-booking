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

- [ ] OWNER chỉ xem booking sân mình.
- [ ] Có filter stadium/field/date/status và phân trang.
- [ ] Chỉ xác nhận `PENDING_CONFIRMATION`.
- [ ] Không xác nhận booking CANCELLED.
- [ ] Reject bắt buộc lý do.
- [ ] Complete chỉ từ CONFIRMED.
- [ ] Mọi thay đổi có status history.
- [ ] Reject giải phóng lịch.
- [ ] Có xử lý refund nếu đã thanh toán.
- [ ] Có test ownership và transition.
