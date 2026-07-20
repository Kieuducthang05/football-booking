# Workflow 01 – Đăng ký, đăng nhập và xác thực

## Mục tiêu

Cho phép người dùng tạo tài khoản, đăng nhập an toàn và truy cập API theo vai trò.

## Vai trò

`CUSTOMER`, `OWNER`, `OWNER_STAFF`, `ADMIN`.

## API

```http
POST /api/auth/register
POST /api/auth/login
POST /api/auth/refresh-token
POST /api/auth/logout
GET  /api/auth/me
```

## Workflow đăng ký

```text
Nhận request
→ validate
→ chuẩn hóa email/phone
→ kiểm tra trùng
→ BCrypt password
→ tạo CUSTOMER ACTIVE
→ lưu
→ trả UserResponse
```

## Workflow đăng nhập

```text
Tìm user theo email
→ kiểm tra ACTIVE
→ so sánh password
→ tạo access token/refresh token
→ trả token và user
```

## Quy tắc

- Email không phân biệt hoa thường.
- Không lưu hoặc trả mật khẩu gốc/hash.
- Password tối thiểu 8 ký tự.
- BLOCKED không đăng nhập được.
- Không cho client tự chọn ADMIN/OWNER khi đăng ký.

## Checklist

- [ ] Bảng `users` được tạo bằng Flyway.
- [ ] Email và phone có unique constraint.
- [ ] `register` validate đầy đủ.
- [ ] Password được BCrypt.
- [ ] `login` trả token hợp lệ.
- [ ] Token chứa user id và role.
- [ ] `GET /api/auth/me` trả đúng user.
- [ ] API private từ chối request thiếu token.
- [ ] Token hết hạn bị từ chối.
- [ ] CUSTOMER không gọi được API OWNER/ADMIN.
- [ ] Không log password/token đầy đủ.
- [ ] Có test đăng ký trùng và đăng nhập sai.
