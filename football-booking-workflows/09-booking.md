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

- [ ] Có index `(field_id, booking_date)`.
- [ ] Booking code unique.
- [ ] Không đặt ngày quá khứ.
- [ ] Không đặt ngoài giờ hoạt động.
- [ ] Không đặt field INACTIVE.
- [ ] Client không quyết định totalPrice.
- [ ] Giá được snapshot.
- [ ] Conflict trả HTTP 409.
- [ ] Hai request đồng thời không tạo hai booking trùng.
- [ ] Customer chỉ xem/hủy booking của mình.
- [ ] COMPLETED không thể hủy.
- [ ] Có test transaction và race condition.
