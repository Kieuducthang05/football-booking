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

- [ ] Có hai bảng và migration.
- [ ] OWNER chỉ cấu hình sân của mình.
- [ ] Chặn open >= close.
- [ ] Chặn giá âm.
- [ ] Chặn rule giá chồng chéo.
- [ ] Ngày đóng cửa không cho booking.
- [ ] Booking lưu unitPrice/totalPrice.
- [ ] Thay đổi giá không sửa booking cũ.
- [ ] Có test ngày đóng và khung giá chồng chéo.
