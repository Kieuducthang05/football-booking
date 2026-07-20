# Workflow 08 – Kiểm tra khung giờ trống

## API

```http
GET /api/fields/{fieldId}/availability?date=YYYY-MM-DD
```

## Workflow

```text
Kiểm tra field/stadium ACTIVE
→ lấy operating hours
→ lấy pricing rules
→ lấy booking đang chiếm lịch
→ sinh slots
→ loại slot xung đột
→ tính giá
→ trả kết quả
```

## Trạng thái chiếm lịch

`PENDING_PAYMENT`, `PENDING_CONFIRMATION`, `CONFIRMED`.

Không chiếm lịch: `CANCELLED`, `REJECTED`, `EXPIRED`.

## Công thức xung đột

```text
existing.start < requested.end
AND existing.end > requested.start
```

API availability chỉ để hiển thị; lúc tạo booking phải kiểm tra lại trong transaction.

## Checklist

- [x] Validate ngày.
- [x] INACTIVE không có slot.
- [x] Ngày đóng cửa trả rỗng.
- [x] Slot nằm trong giờ hoạt động.
- [x] Loại đúng slot trùng.
- [x] Tính đúng giá slot.
- [x] CANCELLED không chiếm lịch.
- [x] CONFIRMED chiếm lịch.
- [x] Test overlap một phần, bao phủ và chỉ chạm biên.
- [x] Booking creation kiểm tra lại availability.

## Kết quả triển khai

- API public `GET /api/fields/{fieldId}/availability?date=YYYY-MM-DD` trả danh sách DTO gồm `startTime`, `endTime`, `unitPrice` và `totalPrice`; ngày thiếu, sai định dạng hoặc đã qua trả `400`, field không tồn tại trả `404`.
- Slot được sinh theo bước 60 phút trong phần giao giữa giờ mở cửa và rule giá `ACTIVE` đang hiệu lực; slot cuối của một rule có thể ngắn hơn 60 phút và được tính giá theo số phút thực tế. Phần không có rule giá không được trả về vì chưa thể đặt.
- Field hoặc stadium không `ACTIVE`, ngày đóng cửa hoặc chưa cấu hình giờ hoạt động đều trả danh sách rỗng.
- Migration `V8__create_bookings.sql` tạo nguồn dữ liệu booking, ràng buộc trạng thái/thời gian/giá và index phục vụ truy vấn `(field_id, booking_date)`; read-repository chỉ lấy ba trạng thái chiếm lịch và dùng đúng điều kiện overlap biên nghiêm ngặt.
- `PENDING_PAYMENT`, `PENDING_CONFIRMATION`, `CONFIRMED` loại slot giao nhau; `CANCELLED`, `REJECTED`, `EXPIRED`, `COMPLETED` không chiếm lịch.
- `FieldAvailabilityIntegrationTests` và `BookingConflictServiceTests` bao phủ migration, validation, trạng thái active/inactive, ngày đóng cửa, giới hạn giờ hoạt động, giá slot đủ/không đủ giờ, mọi nhóm trạng thái và overlap một phần/bao phủ/chạm biên.
- `POST /api/bookings` tái kiểm tra availability trong transaction: khóa pessimistic dòng field, kiểm tra lại field/stadium, giờ hoạt động và giá, rồi dùng `BookingConflictService` kiểm tra overlap lần cuối ngay trước khi lưu. Conflict trả `409 BOOKING_CONFLICT`; test race condition xác nhận hai request đồng thời cùng slot chỉ tạo một booking.
