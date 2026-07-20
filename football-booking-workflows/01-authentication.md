# Workflow 01 – Đăng ký, đăng nhập và xác thực

## Mục tiêu

Cho phép người dùng tạo tài khoản, đăng nhập an toàn và truy cập API theo vai trò.
Cho phép người dùng tạo tài khoản, đăng nhập an toàn, gia hạn phiên đăng nhập và truy cập API theo đúng vai trò. Sau workflow này, các module khác có thể lấy được người dùng hiện tại từ Spring Security thay vì nhận `userId` từ client.

## Phạm vi MVP

- Đăng ký công khai chỉ tạo tài khoản `CUSTOMER` ở trạng thái `ACTIVE`.
- Xác thực API bằng access token JWT và header `Authorization: Bearer <access-token>`.
- Refresh token là chuỗi ngẫu nhiên, được lưu dưới dạng hash trong database và được xoay vòng sau mỗi lần sử dụng.
- Một người dùng có thể đăng nhập trên nhiều thiết bị; logout chỉ vô hiệu hóa phiên chứa refresh token được gửi lên.
- Chưa bao gồm xác minh email, quên mật khẩu, đăng nhập mạng xã hội và MFA.

> Quy ước MVP: refresh token được gửi trong JSON để dễ kiểm thử REST API. Khi có frontend web production, ưu tiên chuyển refresh token sang cookie `HttpOnly`, `Secure`, `SameSite` và bổ sung biện pháp chống CSRF.

## Vai trò và trạng thái

### `UserRole`

| Vai trò | Cách được cấp | Quyền chính |
|---|---|---|
| `CUSTOMER` | Đăng ký công khai | Tìm và đặt sân, quản lý booking cá nhân |
| `OWNER` | ADMIN duyệt yêu cầu ở workflow 03 | Quản lý địa điểm, sân và booking thuộc sở hữu |
| `OWNER_STAFF` | OWNER/ADMIN cấp trong workflow riêng | Thao tác giới hạn trên sân được phân công |
| `ADMIN` | Tạo bằng quy trình quản trị, không qua API đăng ký | Quản trị hệ thống |

### `UserStatus`

| Trạng thái | Có thể đăng nhập | Ghi chú |
|---|---:|---|
| `ACTIVE` | Có | Trạng thái mặc định sau đăng ký |
| `BLOCKED` | Không | Bị khóa bởi ADMIN |
| `DELETED` | Không | Tài khoản đã soft-delete |

Không nhận `role` hoặc `status` trong request đăng ký. Việc trở thành `OWNER` phải đi qua workflow 03; `ADMIN` không được tạo bằng endpoint công khai.

## Dependency cần bổ sung

Thêm dependency do Spring Boot quản lý phiên bản:

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-security</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-oauth2-resource-server</artifactId>
</dependency>
```

Sử dụng `BCryptPasswordEncoder` cho mật khẩu và `JwtEncoder`/`JwtDecoder` của Spring Security cho access token; không tự cài đặt thuật toán mã hóa hoặc tự parse JWT.

## Mô hình dữ liệu

Tạo migration kế tiếp là `V2__create_authentication_tables.sql` vì `V1__initialize_database.sql` đã thuộc workflow 00. Migration phải tạo bảng cha `users` trước `refresh_tokens`. Không sửa lại file migration đã chạy; nếu schema cần thay đổi, tạo migration mới.

### Bảng `users`

| Cột | Kiểu gợi ý | Ràng buộc |
|---|---|---|
| `id` | `BIGSERIAL` | Primary key |
| `email` | `VARCHAR(254)` | Not null, lưu lowercase, unique |
| `phone` | `VARCHAR(20)` | Nullable, unique khi khác null |
| `password_hash` | `VARCHAR(100)` | Not null, không bao giờ trả ra API |
| `full_name` | `VARCHAR(100)` | Not null |
| `role` | `VARCHAR(20)` | Not null, check theo `UserRole` |
| `status` | `VARCHAR(20)` | Not null, check theo `UserStatus` |
| `created_at` | `TIMESTAMPTZ` | Not null |
| `updated_at` | `TIMESTAMPTZ` | Not null |
| `deleted_at` | `TIMESTAMPTZ` | Nullable, dùng cho soft-delete |
| `version` | `BIGINT` | Not null, optimistic locking |

Database phải bảo vệ tính duy nhất, không chỉ kiểm tra ở service:

```sql
CREATE UNIQUE INDEX uk_users_email_lower ON users (LOWER(email));
CREATE UNIQUE INDEX uk_users_phone ON users (phone) WHERE phone IS NOT NULL;
```

### Bảng `refresh_tokens`

| Cột | Kiểu gợi ý | Ràng buộc |
|---|---|---|
| `id` | `BIGSERIAL` | Primary key |
| `user_id` | `BIGINT` | FK tới `users`, not null |
| `token_hash` | `VARCHAR(64)` | SHA-256 dạng hex, unique, not null |
| `family_id` | `UUID` | Nhóm token của cùng một phiên đăng nhập |
| `expires_at` | `TIMESTAMPTZ` | Not null |
| `revoked_at` | `TIMESTAMPTZ` | Nullable |
| `replaced_by_token_id` | `BIGINT` | Nullable, FK tới token mới |
| `created_at` | `TIMESTAMPTZ` | Not null |
| `created_by_ip` | `VARCHAR(45)` | Nullable |
| `user_agent` | `VARCHAR(255)` | Nullable |

Refresh token phải có ít nhất 256 bit ngẫu nhiên từ `SecureRandom`. Chỉ trả token gốc cho client một lần; database chỉ lưu SHA-256 của token. SHA-256 phù hợp ở đây vì token có entropy cao, không dùng quy tắc này để hash mật khẩu.

Index tối thiểu:

```sql
CREATE INDEX idx_refresh_tokens_user_id ON refresh_tokens (user_id);
CREATE INDEX idx_refresh_tokens_expires_at ON refresh_tokens (expires_at);
```

## Cấu trúc code đề xuất

```text
com.footballbooking/
├── auth/
│   ├── api/                 # AuthController, request/response DTO
│   ├── application/         # AuthService, TokenService
│   ├── domain/              # RefreshToken
│   └── infrastructure/      # RefreshTokenRepository, JWT implementation
├── user/
│   ├── domain/              # User, UserRole, UserStatus
│   └── infrastructure/      # UserRepository
└── config/
    └── security/            # SecurityConfig, handlers, current-user support
```

Entity không được trả trực tiếp từ controller. Mapping sang record/DTO sau khi transaction hoàn tất.

## Hợp đồng API

| Method | Endpoint | Xác thực | Kết quả thành công |
|---|---|---|---|
| `POST` | `/api/auth/register` | Public | `201 Created` + `UserResponse` |
| `POST` | `/api/auth/login` | Public | `200 OK` + `AuthResponse` |
| `POST` | `/api/auth/refresh-token` | Public, tự xác thực refresh token | `200 OK` + cặp token mới |
| `POST` | `/api/auth/logout` | Public, tự xác thực refresh token | `204 No Content` |
| `GET` | `/api/auth/me` | Bearer access token | `200 OK` + `UserResponse` |

`/api/auth/me` trả thông tin định danh của principal hiện tại. Xem và cập nhật hồ sơ đầy đủ dùng `/api/users/me` ở workflow 02.

### Đăng ký

```http
POST /api/auth/register
Content-Type: application/json

{
  "email": "customer@example.com",
  "password": "StrongPass123",
  "fullName": "Nguyen Van A",
  "phone": "+84901234567"
}
```

```json
{
  "id": 1,
  "email": "customer@example.com",
  "fullName": "Nguyen Van A",
  "phone": "+84901234567",
  "role": "CUSTOMER",
  "status": "ACTIVE",
  "createdAt": "2026-07-20T08:00:00Z"
}
```

Không tự động đăng nhập sau khi đăng ký. Client gọi `/login` để tạo phiên rõ ràng và dễ audit.

### Đăng nhập

```http
POST /api/auth/login
Content-Type: application/json

{
  "email": "customer@example.com",
  "password": "StrongPass123"
}
```

```json
{
  "accessToken": "<jwt>",
  "refreshToken": "<opaque-random-token>",
  "tokenType": "Bearer",
  "expiresIn": 900,
  "user": {
    "id": 1,
    "email": "customer@example.com",
    "fullName": "Nguyen Van A",
    "phone": "+84901234567",
    "role": "CUSTOMER",
    "status": "ACTIVE",
    "createdAt": "2026-07-20T08:00:00Z"
  }
}
```

### Gia hạn token

```http
POST /api/auth/refresh-token
Content-Type: application/json

{
  "refreshToken": "<opaque-random-token>"
}
```

Response trả `AuthResponse` với access token và refresh token mới. Refresh token cũ bị revoke trong cùng transaction và không thể dùng lại.

### Đăng xuất

```http
POST /api/auth/logout
Content-Type: application/json

{
  "refreshToken": "<opaque-random-token>"
}
```

Logout có tính idempotent: token hợp lệ, đã revoke hoặc không còn tồn tại đều trả `204`; không tiết lộ trạng thái token cho client.

## Validation và chuẩn hóa

| Trường | Quy tắc |
|---|---|
| `email` | Bắt buộc, trim, lowercase bằng `Locale.ROOT`, đúng định dạng, tối đa 254 ký tự |
| `password` | Bắt buộc, không trim, tối thiểu 8 ký tự và không vượt giới hạn 72 byte của BCrypt |
| `fullName` | Bắt buộc, trim, từ 2 đến 100 ký tự |
| `phone` | Không bắt buộc; bỏ khoảng trắng/dấu gạch và lưu dạng E.164, tối đa 15 chữ số sau dấu `+` |
| `refreshToken` | Bắt buộc ở refresh/logout, giới hạn độ dài trước khi hash |

Nếu chỉ phục vụ thị trường Việt Nam, có thể chuẩn hóa số bắt đầu bằng `0` sang `+84`; số đã có mã quốc gia phải được giữ đúng mã. Kiểm tra trùng ở service để trả lỗi rõ ràng và vẫn bắt lỗi unique constraint để xử lý race condition.

## Workflow nghiệp vụ

### Đăng ký

```text
Nhận RegisterRequest
→ validate DTO
→ chuẩn hóa email/phone
→ kiểm tra email/phone đã tồn tại
→ BCrypt password
→ tạo CUSTOMER + ACTIVE
→ lưu user
→ map UserResponse
→ trả 201
```

Toàn bộ thao tác ghi chạy trong một transaction. Không log request body vì chứa mật khẩu.

### Đăng nhập

```text
Chuẩn hóa email
→ tìm user
→ kiểm tra password bằng PasswordEncoder
→ kiểm tra status ACTIVE
→ tạo access token
→ tạo refresh token và lưu hash
→ trả AuthResponse
```

Email không tồn tại, sai mật khẩu và tài khoản không hoạt động phải trả cùng lỗi `INVALID_CREDENTIALS` để hạn chế dò tài khoản. Có thể ghi nguyên nhân cụ thể vào audit log nội bộ nhưng không ghi password/token.

### Refresh token

```text
Hash token nhận được
→ tìm token trong database
→ khóa bản ghi trong transaction
→ kiểm tra chưa revoke, chưa hết hạn và user ACTIVE
→ revoke token cũ
→ tạo refresh token mới cùng family
→ tạo access token mới
→ commit
→ trả cặp token mới
```

Nếu phát hiện một refresh token đã bị thay thế được sử dụng lại, revoke toàn bộ token cùng `family_id` và trả `REFRESH_TOKEN_INVALID`.

### Xác thực access token

```text
Đọc Bearer token
→ kiểm tra chữ ký, issuer, loại token và thời hạn
→ lấy user id từ sub
→ tải user hiện tại
→ kiểm tra ACTIVE
→ tạo Authentication gồm id và role
→ tiếp tục request
```

Không nhận `userId`, `role` hoặc owner id từ request để quyết định danh tính. Service lấy principal hiện tại thông qua một abstraction như `CurrentUserProvider`.

## Quy ước JWT và phiên đăng nhập

- Access token hết hạn sau 15 phút; refresh token hết hạn sau 30 ngày. Cho phép cấu hình bằng biến môi trường.
- JWT chỉ chứa các claim cần thiết: `sub` (user id), `role`, `type=access`, `iss`, `iat`, `exp`, `jti`.
- Không đưa password, phone, dữ liệu cá nhân hoặc thông tin sân vào JWT.
- Dùng secret ít nhất 256 bit cho HS256, lấy từ biến môi trường; không commit secret thật.
- `JwtDecoder` phải cố định thuật toán được chấp nhận, issuer và clock skew nhỏ; không tin thuật toán do token tự khai báo.
- Refresh token không phải JWT và không dùng làm Bearer token gọi API nghiệp vụ.
- Khi đổi mật khẩu, bị block hoặc soft-delete, revoke toàn bộ refresh token của user. Access token bị từ chối vì mỗi request kiểm tra trạng thái user hiện tại.

Cấu hình gợi ý:

```yaml
app:
  auth:
    jwt-secret: ${JWT_SECRET}
    issuer: ${JWT_ISSUER:football-booking-api}
    access-token-ttl: ${ACCESS_TOKEN_TTL:15m}
    refresh-token-ttl: ${REFRESH_TOKEN_TTL:30d}
```

Production phải cung cấp `JWT_SECRET`; không đặt giá trị secret mặc định trong file cấu hình được commit.

## Cấu hình Spring Security

- `SessionCreationPolicy.STATELESS`; tắt form login và HTTP Basic.
- Cho phép public: `/api/health`, `/api/auth/register`, `/api/auth/login`, `/api/auth/refresh-token`, `/api/auth/logout`.
- Bắt buộc xác thực: `/api/auth/me` và mọi API private.
- `/api/admin/**` yêu cầu `ADMIN`.
- API quản lý sân yêu cầu `OWNER` hoặc `OWNER_STAFF`, sau đó service vẫn phải kiểm tra ownership/phân công.
- API CUSTOMER không được tin role từ payload; dùng authority trong `Authentication`.
- Trả JSON `ErrorResponse` thống nhất cho lỗi `401` và `403`, không trả trang HTML mặc định.
- Vì MVP truyền Bearer/refresh token qua JSON và không dùng cookie xác thực, có thể tắt CSRF cho REST API. Phải đánh giá lại khi chuyển refresh token sang cookie.

## Mã lỗi

| HTTP | `code` | Khi xảy ra |
|---:|---|---|
| `400` | `VALIDATION_ERROR` | DTO không hợp lệ |
| `401` | `INVALID_CREDENTIALS` | Email/password sai hoặc user không hoạt động |
| `401` | `INVALID_TOKEN` | Access token sai chữ ký/sai issuer/sai loại |
| `401` | `TOKEN_EXPIRED` | Access token hết hạn |
| `401` | `REFRESH_TOKEN_INVALID` | Refresh token sai, hết hạn, revoke hoặc bị reuse |
| `403` | `ACCESS_DENIED` | Đã xác thực nhưng không đúng quyền |
| `409` | `EMAIL_ALREADY_EXISTS` | Email đã được dùng |
| `409` | `PHONE_ALREADY_EXISTS` | Phone đã được dùng |

Không trả chi tiết kỹ thuật, stack trace, hash hoặc token trong `message` và `validationErrors`.

## Thứ tự triển khai

1. Thêm dependency Security và OAuth2 Resource Server.
2. Tạo `V2__create_authentication_tables.sql` cho `users`, `refresh_tokens`, constraint và index.
3. Tạo `User`, `RefreshToken`, enum, repository và mapping thời gian UTC.
4. Tạo DTO cùng Bean Validation; viết hàm chuẩn hóa email/phone.
5. Cấu hình `PasswordEncoder`, `JwtEncoder`, `JwtDecoder` và security filter chain.
6. Cài đặt `TokenService`, `AuthService`, refresh rotation và revoke theo family.
7. Cài đặt controller, current-user provider và JSON handler cho `401`/`403`.
8. Viết unit test, repository test và integration test HTTP/security.
9. Chạy migration trên database rỗng, chạy toàn bộ test và kiểm tra log không lộ secret.

## Kịch bản kiểm thử tối thiểu

### Đăng ký

- Đăng ký hợp lệ trả `201`, email được lowercase, role luôn là `CUSTOMER`.
- Email sai định dạng, password ngắn, full name rỗng hoặc phone sai trả `400`.
- Email khác hoa/thường nhưng trùng trả `409`.
- Hai request đồng thời cùng email/phone chỉ tạo tối đa một user.
- Payload chứa `role=ADMIN` không được bind hoặc không làm thay đổi role mặc định.
- Response và log không chứa password/password hash.

### Đăng nhập và JWT

- Đúng thông tin trả token có claim, issuer và thời hạn đúng.
- Email không tồn tại, sai password, `BLOCKED` và `DELETED` đều không đăng nhập được.
- JWT bị sửa chữ ký, sai issuer, hết hạn hoặc `type` khác `access` trả `401`.
- API private thiếu token trả `401`; sai role trả `403`.
- `CUSTOMER` không gọi được API `OWNER`/`ADMIN`.
- `/api/auth/me` trả đúng user của token và không trả field nhạy cảm.

### Refresh và logout

- Refresh hợp lệ trả cặp token mới và token cũ không dùng lại được.
- Hai request refresh đồng thời trên cùng token chỉ một request thành công.
- Token hết hạn/revoke/không tồn tại trả `401`.
- Reuse token cũ làm revoke cả family.
- Logout hợp lệ hoặc lặp lại đều trả `204`.
- Sau logout, access token hiện tại còn hiệu lực đến khi hết hạn; refresh token không thể tạo access token mới.

## Checklist hoàn thành

### Database và domain

- [x] Bảng `users` và `refresh_tokens` được tạo bằng Flyway.
- [x] Email không phân biệt hoa thường và phone có unique constraint ở database.
- [x] Enum role/status có check constraint hoặc cơ chế tương đương.
- [x] Refresh token gốc không được lưu trong database.
- [x] Có index phục vụ tìm token, user và dọn token hết hạn.

### Chức năng

- [x] `register` validate, chuẩn hóa dữ liệu và luôn tạo `CUSTOMER ACTIVE`.
- [x] Password được BCrypt và không xuất hiện trong DTO.
- [x] `login` trả access token và refresh token hợp lệ.
- [x] Refresh token được rotate an toàn trong transaction.
- [x] `logout` revoke đúng phiên và có tính idempotent.
- [x] `GET /api/auth/me` trả đúng người dùng hiện tại.

### Bảo mật

- [x] Token chứa user id, role, issuer, loại token và thời hạn đúng.
- [x] API private từ chối request thiếu token, token sai và token hết hạn.
- [x] `BLOCKED`/`DELETED` không đăng nhập hoặc dùng token được.
- [x] CUSTOMER không gọi được API OWNER/ADMIN.
- [x] Client không thể tự chọn role/status hoặc giả mạo user id.
- [x] Secret lấy từ biến môi trường và không nằm trong Git.
- [x] Không log password, hash hoặc token đầy đủ.
- [x] Lỗi `401` và `403` dùng cấu trúc `ErrorResponse` thống nhất.

### Kiểm thử

- [x] Có test đăng ký trùng email/phone và race condition unique.
- [x] Có test đăng nhập sai và tài khoản bị khóa.
- [x] Có test access token hợp lệ, sai chữ ký và hết hạn.
- [x] Có test phân quyền `CUSTOMER`, `OWNER`, `OWNER_STAFF`, `ADMIN`.
- [x] Có test refresh rotation, reuse detection và logout.
- [x] Chạy toàn bộ test thành công trên PostgreSQL/Testcontainers.
