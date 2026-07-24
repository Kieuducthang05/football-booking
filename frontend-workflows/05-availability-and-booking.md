# 05 – Xem lịch trống và tạo booking

## Mục tiêu

Hoàn thành luồng quan trọng nhất của khách hàng.

## Luồng

```text
Chi tiết sân
→ chọn field
→ chọn ngày
→ xem slot trống
→ chọn thời gian
→ xem giá
→ xác nhận
→ tạo booking
→ xem kết quả
```

## Trang/component

```text
FieldSelector
DatePicker
AvailabilityGrid
BookingSummary
CreateBookingPage
BookingSuccessPage
```

## Workflow

### Availability

```text
nhận fieldId và date
→ gọi availability API
→ hiển thị slot
→ disable slot không khả dụng
→ hiển thị giá
```

### Booking

```text
kiểm tra đã đăng nhập
→ tạo request đúng DTO
→ gửi POST booking
→ disable nút khi đang gửi
→ xử lý success
→ xử lý 409 conflict
→ invalidate availability query
```

## Trường hợp phải xử lý

```text
chưa đăng nhập
không có slot
ngày quá khứ
sân đóng cửa
field inactive
khung giờ vừa bị người khác đặt
giá thay đổi
server error
```

## Checklist

- [x] Chọn field được.
- [x] Chọn ngày được.
- [x] Không chọn ngày quá khứ.
- [x] Availability lấy từ backend.
- [x] Slot unavailable bị disable.
- [x] Giá hiển thị đúng backend.
- [x] Tổng tiền không tự quyết định phía frontend.
- [x] Tạo booking đúng DTO.
- [x] Nút submit chống gửi lặp.
- [x] HTTP 409 hiển thị thông báo rõ.
- [x] Sau conflict, availability được tải lại.
- [x] Success page hiển thị booking code.
- [x] Người chưa đăng nhập được chuyển login.
- [x] Sau login có thể quay lại luồng booking.
- [x] Có test booking success và conflict.

Kết quả xác minh ngày 2026-07-24: field/date/slot được đồng bộ trên URL, ngày quá khứ bị chặn, availability và giá lấy từ backend. Booking gửi đúng `CreateBookingRequest`, dùng giá backend, khóa submit chống gửi lặp; lỗi 409 xóa slot và invalidate lịch trống. Luồng login giữ nguyên URL booking và success page hiển thị booking code. Test booking success, conflict và quay lại sau login đều pass.

## Prompt tiết kiệm token

```text
Thực hiện file 05-availability-and-booking.md.
Chỉ làm availability và create booking theo API thật.
Không tự tính business rule mà backend đã xử lý.
Bắt buộc xử lý HTTP 409 và chống submit lặp.
Không sửa module owner/admin.
Chạy build và test liên quan trước khi kết thúc.
```
