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

GET    /api/stadiums
GET    /api/stadiums/{id}
```

- API owner yêu cầu role `OWNER`; quyền sở hữu vẫn được kiểm tra bằng `owner_id` lấy từ access token.
- Owner có thể gửi duyệt/rút yêu cầu/ngừng sân nhưng không thể tự chuyển trạng thái sang `ACTIVE` hoặc `REJECTED`; hai trạng thái này dành cho quy trình ADMIN ở workflow 13.
- API public không yêu cầu đăng nhập và chỉ trả địa điểm có trạng thái `ACTIVE`.
- `DELETE` là thao tác ngừng hoạt động (`INACTIVE`), không xóa cứng bản ghi.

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

- [x] Có foreign key và index `owner_id`.
- [x] Có index city/district/status.
- [x] OWNER tạo và sửa được sân của mình.
- [x] Không sửa được sân owner khác.
- [x] CUSTOMER không gọi được owner API.
- [x] Validate tọa độ và phone.
- [x] Public API chỉ trả ACTIVE.
- [x] Không mất lịch sử khi ngừng sân.
- [x] Có test ownership.

## Kết quả triển khai

- Migration: `V5__create_stadiums.sql` có foreign key, check constraint và các index cần thiết.
- Backend: entity, repository, service, owner/public controller và DTO validation đã hoàn thành.
- Ownership: client không có trường `ownerId` quyết định; mọi thao tác owner đều giới hạn theo user trong JWT.
- Test: `StadiumIntegrationTests` bao phủ CRUD, phân quyền, ownership, validation, public visibility, migration và soft delete.
