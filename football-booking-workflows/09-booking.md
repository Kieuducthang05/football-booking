# Workflow 09 – Đặt sân

## Bảng `bookings`

`id`, `booking_code`, `customer_id`, `field_id`, ngày/giờ, `unit_price`, `total_price`, `status`, thông tin liên hệ, timestamps, `version`.

Trạng thái: `PENDING_PAYMENT`, `PENDING_CONFIRMATION`, `CONFIRMED`, `COMPLETED`, `CANCELLED`, `REJECTED`, `EXPIRED`.

## API

```http
POST  /api/bookings
GET   /api/bookings/me
GET   /api/bookings/{id}
PATCH /api/bookings/{id}/cancel
```

## Workflow tạo booking

```text
Validate ngày/giờ
→ kiểm tra field/stadium ACTIVE
→ kiểm tra giờ hoạt động
→ tìm giá
→ backend tính total
→ transaction
→ kiểm tra xung đột lần cuối
→ tạo booking
→ commit
```

## Chống đặt trùng

Kết hợp transaction với lock hoặc PostgreSQL exclusion constraint. Khi conflict trả HTTP 409. Hai request đồng thời chỉ tối đa một request thành công.

## Checklist

- [x] Có index `(field_id, booking_date)`.
- [x] Booking code unique.
- [x] Không đặt ngày quá khứ.
- [x] Không đặt ngoài giờ hoạt động.
- [x] Không đặt field INACTIVE.
- [x] Client không quyết định totalPrice.
- [x] Giá được snapshot.
- [x] Conflict trả HTTP 409.
- [x] Hai request đồng thời không tạo hai booking trùng.
- [x] Customer chỉ xem/hủy booking của mình.
- [x] COMPLETED không thể hủy.
- [x] Có test transaction và race condition.

## Kết quả triển khai

- Đã triển khai đủ bốn API customer: tạo booking, xem danh sách của mình, xem chi tiết của mình và hủy booking của mình. Nhóm API `/api/bookings/**` yêu cầu tài khoản có role `CUSTOMER`.
- `CreateBookingRequest` chỉ nhận field, ngày/giờ và thông tin liên hệ; không nhận `unitPrice` hoặc `totalPrice`. Backend kiểm tra field/stadium `ACTIVE`, giờ hoạt động và rule giá đang hiệu lực, sau đó tự tính và lưu snapshot `unit_price`/`total_price`. Booking mới có trạng thái `PENDING_CONFIRMATION`.
- Luồng tạo chạy trong transaction và khóa pessimistic dòng field trước khi tính giá, kiểm tra overlap lần cuối rồi `saveAndFlush`. Nếu slot vừa bị chiếm, API trả `409 BOOKING_CONFLICT`; các khoảng chỉ chạm biên vẫn hợp lệ.
- Khóa field serialize các request tạo booking cùng field. Request đến sau chỉ kiểm tra conflict sau khi request trước đã commit, nên hai request đồng thời cho cùng slot chỉ có tối đa một request thành công.
- Booking code dùng giá trị ngẫu nhiên an toàn với prefix `BK-` và vẫn được bảo vệ bởi unique constraint `uk_bookings_booking_code`; migration `V8__create_bookings.sql` đã có index `idx_bookings_field_date` trên `(field_id, booking_date)`.
- Truy vấn đọc/hủy luôn ghép `booking_id` với `customer_id` hiện tại và trả `404` cho booking của customer khác. Chỉ `PENDING_PAYMENT`, `PENDING_CONFIRMATION`, `CONFIRMED` có thể chuyển sang `CANCELLED`; yêu cầu hủy `COMPLETED` trả `409 BOOKING_CANNOT_BE_CANCELLED`.
- `BookingIntegrationTests` chạy trên PostgreSQL thật, bao phủ snapshot giá phía server, ngày/giờ không hợp lệ, field inactive, conflict `409`, slot chạm biên, giải phóng lịch sau hủy, ownership, trạng thái `COMPLETED`, phân quyền và race condition hai request đồng thời.
