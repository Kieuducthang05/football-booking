# Workflow 13 – Admin và thông báo

## Admin API

```http
GET   /api/admin/users
PATCH /api/admin/users/{id}/status
GET   /api/admin/stadiums
PATCH /api/admin/stadiums/{id}/approve
PATCH /api/admin/stadiums/{id}/reject
GET   /api/admin/bookings
```

## Admin workflow

```text
ADMIN thực hiện hành động
→ validate quyền và trạng thái
→ cập nhật dữ liệu
→ ghi audit log
→ gửi thông báo nếu cần
```

Bảng `admin_audit_logs`: admin, action, target type/id, old/new value, reason, created_at.

## Notification API

```http
GET   /api/notifications
GET   /api/notifications/unread-count
PATCH /api/notifications/{id}/read
PATCH /api/notifications/read-all
```

Thông báo khi owner request, booking, payment hoặc refund thay đổi.

## Checklist

- [x] Chỉ ADMIN truy cập admin API.
- [x] User/stadium list có filter và phân trang.
- [x] Không cho admin tự khóa chính mình.
- [x] Reject bắt buộc lý do.
- [x] Có audit log bất biến.
- [x] Booking confirmed/rejected tạo notification.
- [x] Payment paid tạo notification.
- [x] User chỉ xem notification của mình.
- [x] Có unread count và mark-read.
- [x] Lỗi gửi email không rollback booking.
