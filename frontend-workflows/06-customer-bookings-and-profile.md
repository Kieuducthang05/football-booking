# 06 – Booking cá nhân và hồ sơ người dùng

## Mục tiêu

Cho CUSTOMER quản lý booking và thông tin cá nhân.

## Trang

```text
MyBookingsPage
BookingDetailPage
ProfilePage
ChangePasswordPage
```

## Chức năng booking

```text
danh sách booking
lọc status
pagination
chi tiết
hủy booking
xem trạng thái
xem payment
đánh giá khi completed
```

## Chức năng hồ sơ

```text
xem profile
cập nhật full name
cập nhật phone
avatar nếu backend có
đổi mật khẩu
```

## Workflow hủy booking

```text
mở chi tiết
→ kiểm tra status
→ confirm
→ gọi cancel API
→ invalidate booking list/detail
→ hiển thị kết quả
```

## Checklist

- [ ] Danh sách booking của đúng user.
- [ ] Có filter status.
- [ ] Có pagination.
- [ ] Chi tiết booking hoạt động.
- [ ] Không hiển thị action không hợp lệ.
- [ ] Cancel có confirm.
- [ ] Cancel cập nhật giao diện.
- [ ] Booking COMPLETED không hủy được.
- [ ] Profile lấy đúng user.
- [ ] Update profile đúng DTO.
- [ ] Phone trùng hiển thị lỗi.
- [ ] Đổi password không lưu password.
- [ ] Query cache được cập nhật.
- [ ] Có loading/error/empty.

## Prompt tiết kiệm token

```text
Thực hiện file 06-customer-bookings-and-profile.md.
Chỉ làm customer booking list/detail/cancel và profile.
Dùng status backend để quyết định nút hiển thị.
Không tự thêm endpoint.
Tái sử dụng form, modal, pagination và status badge hiện có.
```
