# 03 – Đăng ký, đăng nhập và phân quyền

## Mục tiêu

Hoàn thành luồng xác thực theo đúng backend hiện tại.

## Chức năng

```text
Đăng ký
Đăng nhập
Lấy user hiện tại
Lưu trạng thái đăng nhập
Đăng xuất
Protected route
Role route
Xử lý token hết hạn
```

## Workflow

### Bước 1: Tạo types

Sinh hoặc viết theo backend:

```text
RegisterRequest
LoginRequest
AuthResponse
UserResponse
UserRole
UserStatus
```

### Bước 2: Tạo API

```text
register()
login()
getCurrentUser()
logout()
refreshToken() nếu backend có
```

### Bước 3: Tạo AuthProvider

Quản lý:

```text
user
accessToken
isAuthenticated
isLoading
login
logout
```

### Bước 4: Tạo form

```text
RegisterPage
LoginPage
```

Dùng:

```text
React Hook Form
Zod
backend validation error
```

### Bước 5: Route bảo vệ

```text
ProtectedRoute
RoleRoute
```

### Bước 6: Test luồng

```text
register
→ login
→ /me
→ mở protected page
→ logout
```

## Quy tắc

- Không lưu password.
- Không đưa JWT secret vào frontend.
- Nếu backend dùng HttpOnly cookie, bật `withCredentials`.
- Frontend ẩn UI theo role nhưng backend vẫn quyết định quyền thật.
- Khi nhận 401 phải xóa trạng thái phiên hoặc refresh đúng contract.

## Checklist

- [x] Register gọi đúng API.
- [x] Login gọi đúng API.
- [x] Validation hiển thị đúng.
- [x] Lỗi email trùng hiển thị đúng.
- [x] Token được gửi ở request protected.
- [x] `/me` trả đúng user.
- [x] Reload trang xử lý đúng phiên đăng nhập.
- [x] Protected route hoạt động.
- [x] Role route hoạt động.
- [x] CUSTOMER không vào owner page.
- [x] OWNER không vào admin page.
- [x] Logout hoạt động.
- [x] Không lưu dữ liệu nhạy cảm.
- [x] Có test tối thiểu cho login form và route guard.

Kết quả xác minh ngày 2026-07-24: auth dùng đúng contract register/login/me/refresh/logout; React Hook Form + Zod hiển thị validation và ánh xạ `EMAIL_ALREADY_EXISTS`. Token được quản lý trong `AuthProvider`, gửi qua interceptor và khôi phục phiên bằng `/api/auth/me`; password không được lưu. `ProtectedRoute`/`RoleRoute` chặn sai role. Các test login, refresh phiên và route guard đều pass trong bộ 27 test.

## Prompt tiết kiệm token

```text
Thực hiện file 03-authentication.md theo openapi.json.
Chỉ sửa module auth, API client interceptor và route guard.
Không thay đổi layout không liên quan.
Dùng đúng DTO và endpoint backend.
Sau khi hoàn thành chạy build và test auth.
Chỉ báo file thay đổi, test và lỗi còn lại.
```
