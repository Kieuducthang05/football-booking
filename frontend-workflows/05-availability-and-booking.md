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

- [ ] Chọn field được.
- [ ] Chọn ngày được.
- [ ] Không chọn ngày quá khứ.
- [ ] Availability lấy từ backend.
- [ ] Slot unavailable bị disable.
- [ ] Giá hiển thị đúng backend.
- [ ] Tổng tiền không tự quyết định phía frontend.
- [ ] Tạo booking đúng DTO.
- [ ] Nút submit chống gửi lặp.
- [ ] HTTP 409 hiển thị thông báo rõ.
- [ ] Sau conflict, availability được tải lại.
- [ ] Success page hiển thị booking code.
- [ ] Người chưa đăng nhập được chuyển login.
- [ ] Sau login có thể quay lại luồng booking.
- [ ] Có test booking success và conflict.

## Prompt tiết kiệm token

```text
Thực hiện file 05-availability-and-booking.md.
Chỉ làm availability và create booking theo API thật.
Không tự tính business rule mà backend đã xử lý.
Bắt buộc xử lý HTTP 409 và chống submit lặp.
Không sửa module owner/admin.
Chạy build và test liên quan trước khi kết thúc.
```
