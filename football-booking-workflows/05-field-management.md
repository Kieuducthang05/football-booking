# Workflow 05 – Quản lý sân con

## Bảng `fields`

`id`, `stadium_id`, `name`, `field_type`, `surface_type`, `capacity`, `description`, `status`, timestamps.

Field type: `FIVE_A_SIDE`, `SEVEN_A_SIDE`, `ELEVEN_A_SIDE`.

Trạng thái: `ACTIVE`, `INACTIVE`. Sân con mới mặc định là `ACTIVE`.

## API

```http
POST   /api/owner/stadiums/{stadiumId}/fields
GET    /api/owner/stadiums/{stadiumId}/fields
PUT    /api/owner/fields/{id}
PATCH  /api/owner/fields/{id}/status
DELETE /api/owner/fields/{id}
```

- Các API yêu cầu role `OWNER`.
- `DELETE` là thao tác ngừng hoạt động (`INACTIVE`), không xóa cứng bản ghi.
- Tên sân con là duy nhất trong từng stadium, không phân biệt hoa/thường sau khi chuẩn hóa khoảng trắng.

## Workflow

```text
OWNER chọn stadium
→ kiểm tra ownership
→ validate field
→ kiểm tra tên không trùng trong stadium
→ lưu
```

## Checklist

- [x] Có foreign key `stadium_id`.
- [x] Unique `(stadium_id, name)`.
- [x] OWNER chỉ tạo field trong stadium của mình.
- [x] Field type được validate.
- [x] Capacity > 0 nếu có.
- [x] Field INACTIVE không nhận booking mới.
- [x] Không xóa cứng field đã có booking.
- [x] Có test tên trùng và ownership.

## Kết quả triển khai

- Migration: `V6__create_fields.sql` tạo foreign key, unique constraint, unique index không phân biệt hoa/thường, check constraint và index cần thiết.
- Backend: entity, enum, repository, service, controller và DTO validation cho toàn bộ API đã hoàn thành.
- Ownership: mọi thao tác đều lấy owner từ access token; field/stadium của owner khác trả về `404` để không lộ tài nguyên.
- Trạng thái: truy vấn dành cho booking chỉ lấy field `ACTIVE`; `DELETE` luôn soft-delete thành `INACTIVE`, nên không làm mất lịch sử booking.
- Test: `FieldIntegrationTests` bao phủ CRUD, role, ownership, tên trùng, validation, migration và soft-delete.
