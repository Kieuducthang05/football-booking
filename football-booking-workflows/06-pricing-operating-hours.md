# Workflow 06 – Giờ hoạt động và bảng giá

## Bảng

`stadium_operating_hours`: stadium, day_of_week, open_time, close_time, is_closed.

`field_prices`: field, day_of_week, start_time, end_time, price_per_hour, effective_from/to, status.

## API

```http
PUT  /api/owner/stadiums/{id}/operating-hours
GET  /api/stadiums/{id}/operating-hours
POST /api/owner/fields/{id}/prices
GET  /api/owner/fields/{id}/prices
PUT  /api/owner/field-prices/{priceId}
DELETE /api/owner/field-prices/{priceId}
```

## Workflow

```text
Kiểm tra ownership
→ validate giờ/giá
→ kiểm tra khoảng giá chồng chéo
→ lưu transaction
```

## Quy tắc

- `start_time < end_time`.
- `price_per_hour >= 0`.
- Không có các rule giá chồng chéo trong cùng phạm vi.
- Booking phải nằm trong giờ hoạt động.
- Booking lưu giá snapshot; đổi giá không ảnh hưởng booking cũ.

## Checklist

- [x] Có hai bảng và migration.
- [x] OWNER chỉ cấu hình sân của mình.
- [x] Chặn open >= close.
- [x] Chặn giá âm.
- [x] Chặn rule giá chồng chéo.
- [x] Ngày đóng cửa không cho booking.
- [x] Booking lưu unitPrice/totalPrice.
- [x] Thay đổi giá không sửa booking cũ.
- [x] Có test ngày đóng và khung giá chồng chéo.

## Kết quả triển khai

- Migration: `V7__create_pricing_and_operating_hours.sql` tạo hai bảng, foreign key, unique lịch theo ngày, check constraint cho giờ/giá/ngày hiệu lực và các index truy vấn.
- Giờ hoạt động: `PUT` thay thế nguyên lịch 7 ngày trong một transaction; ngày mở cửa bắt buộc có `openTime < closeTime`, ngày đóng cửa không được gửi giờ.
- Bảng giá: hỗ trợ CRUD theo field, trạng thái `ACTIVE`/`INACTIVE`, khoảng ngày hiệu lực đóng và giá theo giờ; rule `ACTIVE` chỉ được chạm biên, không được giao nhau đồng thời ở cả khung giờ và ngày hiệu lực.
- Phân quyền: toàn bộ API ghi/đọc bảng giá của owner lấy danh tính từ access token; tài nguyên của owner khác trả `404`, `OWNER_STAFF` không được dùng API chỉ dành cho `OWNER`.
- Booking contract: `BookingPricingService` chỉ tạo snapshot khi field/stadium đang hoạt động, booking nằm trong giờ mở cửa và có đúng rule giá bao phủ; snapshot chứa `unitPrice` và `totalPrice` bất biến để workflow 09 lưu trực tiếp vào booking.
- Thời gian: bật JDBC Java Time trực tiếp để `LocalTime` không bị dịch theo timezone khi lưu PostgreSQL `TIME`.
- Test: `PricingIntegrationTests` có 7 integration test trên PostgreSQL thật, bao phủ migration, API, ownership/role, giờ không hợp lệ, giá âm, overlap/chạm biên, ngày đóng cửa, phép tính giá và tính bất biến của snapshot sau khi đổi giá.
