# 12 – Admin frontend

## Mục tiêu

Tạo giao diện quản trị đúng theo API admin hiện có.

## Route

```text
/admin
/admin/users
/admin/owner-requests
/admin/stadiums
/admin/bookings
/admin/audit-logs
```

## Chức năng

```text
user list/filter
block/unblock
owner request approve/reject
stadium approve/reject
booking overview
audit log
```

## Workflow action

```text
ADMIN mở record
→ confirm
→ nhập reason nếu cần
→ gọi API
→ invalidate query
→ hiển thị result
```

## Checklist

- [x] Chỉ ADMIN truy cập.
- [x] User list có pagination/filter.
- [x] Block/unblock có confirm.
- [x] Không cho admin tự block nếu backend cấm.
- [x] Owner request approve/reject hoạt động.
- [x] Reject có reason.
- [x] Stadium approval hoạt động.
- [ ] Audit log chỉ đọc.
- [x] Action chống gửi lặp.
- [x] Không hiển thị secret hoặc password hash.
- [x] Không tự thêm quyền ở frontend.
- [x] Có test role guard và một admin action.

> Audit log chưa được triển khai vì `frontend/openapi.json` không có endpoint
> `/api/admin/audit-logs`. Frontend không tạo route hoặc màn hình giả cho API chưa tồn tại.

## Prompt tiết kiệm token

```text
Thực hiện file 12-admin.md.
Chỉ dùng endpoint admin tồn tại trong OpenAPI.
Không tạo màn hình cho API chưa có.
Tái sử dụng table, pagination, modal và status badge.
Không thay đổi module customer/owner.
```
