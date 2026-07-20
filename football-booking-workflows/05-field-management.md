# Workflow 05 – Quản lý sân con

## Bảng `fields`

`id`, `stadium_id`, `name`, `field_type`, `surface_type`, `capacity`, `description`, `status`, timestamps.

Field type: `FIVE_A_SIDE`, `SEVEN_A_SIDE`, `ELEVEN_A_SIDE`.

## API

```http
POST   /api/owner/stadiums/{stadiumId}/fields
GET    /api/owner/stadiums/{stadiumId}/fields
PUT    /api/owner/fields/{id}
PATCH  /api/owner/fields/{id}/status
DELETE /api/owner/fields/{id}
```

## Workflow

```text
OWNER chọn stadium
→ kiểm tra ownership
→ validate field
→ kiểm tra tên không trùng trong stadium
→ lưu
```

## Checklist

- [ ] Có foreign key `stadium_id`.
- [ ] Unique `(stadium_id, name)`.
- [ ] OWNER chỉ tạo field trong stadium của mình.
- [ ] Field type được validate.
- [ ] Capacity > 0 nếu có.
- [ ] Field INACTIVE không nhận booking mới.
- [ ] Không xóa cứng field đã có booking.
- [ ] Có test tên trùng và ownership.
