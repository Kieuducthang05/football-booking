# Workflow 02 – Hồ sơ người dùng

## API

```http
GET   /api/users/me
PATCH /api/users/me
PATCH /api/users/me/password
DELETE /api/users/me
```

## Workflow cập nhật

```text
Xác thực
→ lấy user hiện tại
→ validate dữ liệu
→ kiểm tra phone trùng
→ chỉ cập nhật trường cho phép
→ lưu
→ trả DTO
```

## Trường được sửa

`fullName`, `phone`, `avatarUrl`.

Không cho tự sửa `id`, `role`, `status`, `createdAt`.

## Đổi mật khẩu

```text
Kiểm tra mật khẩu cũ
→ validate mật khẩu mới
→ BCrypt
→ cập nhật
→ vô hiệu hóa refresh token cũ nếu áp dụng
```

## Checklist

- [x] Xem được hồ sơ hiện tại.
- [x] Chỉ sửa được trường cho phép.
- [x] Phone trùng bị từ chối.
- [x] Không thể đổi role/status qua request.
- [x] Đổi mật khẩu bắt buộc mật khẩu cũ.
- [x] Password mới được mã hóa.
- [x] Response không chứa dữ liệu nhạy cảm.
- [x] Có chính sách soft-delete tài khoản.
- [x] Không xóa cứng user đã có booking.
- [x] Có test quyền sở hữu dữ liệu.
