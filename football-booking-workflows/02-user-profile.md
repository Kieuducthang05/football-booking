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

- [ ] Xem được hồ sơ hiện tại.
- [ ] Chỉ sửa được trường cho phép.
- [ ] Phone trùng bị từ chối.
- [ ] Không thể đổi role/status qua request.
- [ ] Đổi mật khẩu bắt buộc mật khẩu cũ.
- [ ] Password mới được mã hóa.
- [ ] Response không chứa dữ liệu nhạy cảm.
- [ ] Có chính sách soft-delete tài khoản.
- [ ] Không xóa cứng user đã có booking.
- [ ] Có test quyền sở hữu dữ liệu.
