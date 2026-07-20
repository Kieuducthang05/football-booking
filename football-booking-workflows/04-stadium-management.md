# Workflow 04 – Quản lý địa điểm sân

## Bảng `stadiums`

`id`, `owner_id`, `name`, `description`, địa chỉ, tọa độ, phone, `status`, timestamps.

Trạng thái: `DRAFT`, `PENDING_APPROVAL`, `ACTIVE`, `INACTIVE`, `REJECTED`.

## API

```http
POST   /api/owner/stadiums
GET    /api/owner/stadiums
GET    /api/owner/stadiums/{id}
PUT    /api/owner/stadiums/{id}
PATCH  /api/owner/stadiums/{id}/status
DELETE /api/owner/stadiums/{id}
```

## Workflow tạo

```text
OWNER đăng nhập
→ validate
→ lấy owner_id từ token
→ tạo DRAFT/PENDING_APPROVAL
→ lưu
```

## Quy tắc

- OWNER chỉ quản lý sân của mình.
- Không nhận ownerId quyết định từ client.
- Chỉ ACTIVE hiển thị công khai.
- Sân đã có booking không xóa cứng; chuyển INACTIVE.

## Checklist

- [ ] Có foreign key và index `owner_id`.
- [ ] Có index city/district/status.
- [ ] OWNER tạo và sửa được sân của mình.
- [ ] Không sửa được sân owner khác.
- [ ] CUSTOMER không gọi được owner API.
- [ ] Validate tọa độ và phone.
- [ ] Public API chỉ trả ACTIVE.
- [ ] Không mất lịch sử khi ngừng sân.
- [ ] Có test ownership.
