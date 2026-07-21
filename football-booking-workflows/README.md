# Football Booking Project – Workflow & Checklist

Bộ tài liệu này dùng để triển khai dự án đặt sân bóng đá với **Spring Boot, PostgreSQL và Flyway** theo kiến trúc **modular monolith**.

## Thứ tự thực hiện

1. `00-project-foundation.md`
2. `01-authentication.md`
3. `02-user-profile.md`
4. `03-owner-registration.md`
5. `04-stadium-management.md`
6. `05-field-management.md`
7. `06-pricing-operating-hours.md`
8. `07-stadium-search-detail.md`
9. `08-field-availability.md`
10. `09-booking.md`
11. `10-owner-booking-management.md`
12. `11-payment.md`
13. `12-review.md`
14. `13-admin-notification.md`
15. `14-security-testing-deployment.md`

## Luồng MVP cần chạy hoàn chỉnh

```text
Đăng ký/đăng nhập
→ chủ sân tạo địa điểm
→ tạo sân con
→ tạo lịch hoạt động và bảng giá
→ khách hàng tìm sân
→ xem giờ trống
→ đặt sân
→ chủ sân xác nhận
→ hoàn thành đơn
```

## Quy tắc sử dụng

Trong mỗi file, thực hiện lần lượt: database migration → entity → repository → service → controller → DTO/validation → phân quyền → test → checklist.

## Checklist tổng thể

- [ ] Spring Boot kết nối PostgreSQL và Flyway chạy ổn định.
- [ ] Đăng ký, đăng nhập và phân quyền hoạt động.
- [ ] OWNER quản lý được địa điểm, sân con, lịch và giá.
- [ ] CUSTOMER tìm được sân và xem được giờ trống.
- [ ] Không thể đặt trùng lịch.
- [x] OWNER quản lý được trạng thái booking.
- [x] Có phương án thanh toán.
- [x] Chỉ booking hoàn thành mới được đánh giá.
- [ ] ADMIN quản lý được dữ liệu quan trọng.
- [ ] Có test, logging, Docker và cấu hình triển khai.
