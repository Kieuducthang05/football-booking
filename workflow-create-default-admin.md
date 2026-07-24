# Workflow: Khởi tạo sẵn tài khoản Admin mặc định

## 1. Mục tiêu

Khi backend Spring Boot khởi động, hệ thống tự động kiểm tra và tạo tài khoản quản trị viên mặc định nếu tài khoản chưa tồn tại.

Thông tin tài khoản:

```text
Email: admin@thang.com
Mật khẩu ban đầu: 02072005
Vai trò: ADMIN
Trạng thái: ACTIVE
```

Yêu cầu quan trọng:

- Chỉ tạo tài khoản khi email chưa tồn tại.
- Không tạo trùng sau mỗi lần backend khởi động.
- Mật khẩu phải được mã hóa bằng BCrypt hoặc `PasswordEncoder`.
- Không lưu mật khẩu dưới dạng plaintext.
- Không ghi mật khẩu vào log.
- Không tự động đặt lại mật khẩu nếu tài khoản admin đã tồn tại.

---

## 2. Luồng hoạt động

```text
Khởi động backend
        │
        ▼
Spring Boot kết nối PostgreSQL
        │
        ▼
Flyway hoàn thành migration
        │
        ▼
AdminAccountInitializer được chạy
        │
        ▼
Kiểm tra email admin@thang.com
        │
        ├── Đã tồn tại
        │       └── Bỏ qua, không tạo lại
        │
        └── Chưa tồn tại
                │
                ▼
        Mã hóa mật khẩu bằng BCrypt
                │
                ▼
        Tạo user có role ADMIN
                │
                ▼
        Gán trạng thái ACTIVE
                │
                ▼
        Lưu vào PostgreSQL
                │
                ▼
        Ghi log tạo thành công
```

---

# 3. Các bước thực hiện

## Bước 1: Kiểm tra cấu trúc tài khoản hiện tại

Kiểm tra trong dự án các thành phần sau:

```text
User entity
UserRepository
Role hoặc UserRole
PasswordEncoder
Spring Security
UserDetailsService
AuthService hoặc LoginService
```

Cần xác định:

- Trường lưu email.
- Trường lưu mật khẩu.
- Cách hệ thống lưu role.
- Cách lưu trạng thái tài khoản.
- Cơ chế đăng nhập hiện tại.
- Role đang sử dụng dạng `ADMIN` hay `ROLE_ADMIN`.
- Các trường bắt buộc trong entity `User`.

---

## Bước 2: Bổ sung vai trò ADMIN

Nếu dự án dùng enum:

```java
public enum Role {
    USER,
    OWNER,
    ADMIN
}
```

Nếu dự án dùng tiền tố `ROLE_`:

```java
public enum Role {
    ROLE_USER,
    ROLE_OWNER,
    ROLE_ADMIN
}
```

Phải tuân theo cách dự án hiện tại đang sử dụng.

Không được dùng lẫn cả:

```text
ADMIN
ROLE_ADMIN
```

nếu chưa có quy tắc ánh xạ rõ ràng.

---

## Bước 3: Kiểm tra UserRepository

Trong `UserRepository`, cần có một trong các phương thức:

```java
Optional<User> findByEmail(String email);
```

hoặc:

```java
boolean existsByEmail(String email);
```

Khuyến nghị đảm bảo email là duy nhất trong database:

```text
UNIQUE(email)
```

Điều này giúp ngăn tài khoản trùng email.

---

## Bước 4: Kiểm tra PasswordEncoder

Đảm bảo dự án có bean:

```java
@Bean
public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
}
```

Không lưu trực tiếp:

```text
02072005
```

Giá trị lưu trong database phải là chuỗi mã hóa BCrypt, ví dụ:

```text
$2a$10$...
```

Người dùng vẫn đăng nhập bằng mật khẩu:

```text
02072005
```

Spring Security sẽ dùng `PasswordEncoder.matches()` để kiểm tra.

---

## Bước 5: Thêm cấu hình tài khoản Admin

Không nên viết email và mật khẩu trực tiếp ở nhiều nơi trong source code.

Thêm vào `application.yml`:

```yaml
app:
  admin:
    email: ${ADMIN_EMAIL:admin@thang.com}
    password: ${ADMIN_PASSWORD:02072005}
```

Hoặc nếu dùng `application.properties`:

```properties
app.admin.email=${ADMIN_EMAIL:admin@thang.com}
app.admin.password=${ADMIN_PASSWORD:02072005}
```

Trong môi trường local, giá trị mặc định là:

```text
admin@thang.com
02072005
```

Khi triển khai production, cần thay bằng biến môi trường.

---

## Bước 6: Tạo AdminAccountInitializer

Tạo file tại vị trí phù hợp, ví dụ:

```text
src/main/java/com/footballbooking/config/AdminAccountInitializer.java
```

Có thể sử dụng:

```java
@Component
public class AdminAccountInitializer implements ApplicationRunner {
}
```

Hoặc:

```java
@Configuration
public class DataInitializer {

    @Bean
    CommandLineRunner initializeAdmin(...) {
        return args -> {
        };
    }
}
```

### Trách nhiệm của initializer

1. Đọc email và mật khẩu từ cấu hình.
2. Chuẩn hóa email về chữ thường.
3. Kiểm tra email đã tồn tại chưa.
4. Nếu đã tồn tại thì bỏ qua.
5. Nếu chưa tồn tại:
   - Tạo `User`.
   - Gán email `admin@thang.com`.
   - Mã hóa mật khẩu `02072005`.
   - Gán role `ADMIN`.
   - Gán trạng thái `ACTIVE`.
   - Đánh dấu email đã xác thực nếu hệ thống có trường này.
   - Gán các trường bắt buộc khác.
   - Lưu vào database.
6. Không ghi mật khẩu vào log.

---

## Bước 7: Xử lý các trường bắt buộc của User

Nếu entity yêu cầu thêm dữ liệu, có thể dùng:

```text
Email: admin@thang.com
Full name: System Administrator
Role: ADMIN
Status: ACTIVE
Email verified: true
Created at: thời điểm hiện tại
Updated at: thời điểm hiện tại
```

Nếu trường số điện thoại là bắt buộc:

- Dùng một giá trị hệ thống hợp lệ.
- Hoặc điều chỉnh thiết kế nếu số điện thoại không cần thiết cho tài khoản admin.
- Không sử dụng số điện thoại cá nhân thật khi không cần thiết.

---

## Bước 8: Đảm bảo initializer có tính idempotent

Hành vi mong muốn:

```text
Lần chạy đầu:
Không tìm thấy admin → tạo mới

Lần chạy thứ hai:
Đã tìm thấy admin → bỏ qua

Các lần chạy tiếp theo:
Đã tìm thấy admin → bỏ qua
```

Không được:

- Tạo admin mới sau mỗi lần backend khởi động.
- Tự động đổi mật khẩu admin sau mỗi lần chạy.
- Tự động đổi role của tài khoản đã tồn tại.
- Ghi mật khẩu ra log.

Log hợp lệ:

```text
Default admin account created successfully
```

hoặc:

```text
Default admin account already exists, skipping initialization
```

Không được log:

```text
Admin password: 02072005
```

---

# 4. Cấu hình Spring Security

## 4.1. Cho phép Admin đăng nhập

Kiểm tra `UserDetailsService` có tải được user theo email:

```text
admin@thang.com
```

Authority phải được ánh xạ đúng thành:

```text
ROLE_ADMIN
```

Nếu entity lưu role là `ADMIN`, có thể ánh xạ:

```java
new SimpleGrantedAuthority("ROLE_" + user.getRole().name())
```

Nếu role đã là `ROLE_ADMIN`, không thêm tiền tố lần nữa.

---

## 4.2. Bảo vệ API quản trị

Các endpoint quản trị phải được bảo vệ bằng quyền ADMIN.

Ví dụ:

```java
.requestMatchers("/api/admin/**").hasRole("ADMIN")
```

Hoặc:

```java
@PreAuthorize("hasRole('ADMIN')")
```

Không chỉ ẩn menu ở frontend.

Backend phải kiểm tra quyền độc lập.

---

# 5. Migration cơ sở dữ liệu

Kiểm tra database đã hỗ trợ role `ADMIN` hay chưa.

## Trường hợp không cần migration

Có thể không cần migration nếu:

- Role được lưu bằng chuỗi.
- Cột hiện tại cho phép lưu giá trị `ADMIN`.
- Không có database constraint giới hạn role.

## Trường hợp cần migration

Cần tạo Flyway migration mới nếu:

- PostgreSQL dùng enum.
- Có bảng `roles`.
- Có check constraint.
- Cần bổ sung cột hoặc thay đổi cấu trúc bảng.

Ví dụ tên migration:

```text
V13__add_admin_role.sql
```

Yêu cầu:

- Không sửa migration cũ đã chạy.
- Không làm mất dữ liệu hiện tại.
- Không lưu mật khẩu thô trong SQL.
- Migration có thể chạy an toàn trên database hiện tại.

---

# 6. Thứ tự triển khai

```text
1. Kiểm tra User entity và cơ chế role
2. Bổ sung ADMIN vào enum hoặc bảng roles
3. Bổ sung repository kiểm tra email
4. Kiểm tra PasswordEncoder
5. Thêm cấu hình app.admin
6. Tạo AdminAccountInitializer
7. Cấu hình quyền ADMIN trong Spring Security
8. Tạo migration nếu cần
9. Clean và chạy lại backend
10. Kiểm tra dữ liệu PostgreSQL
11. Thử đăng nhập tài khoản admin
12. Kiểm tra phân quyền API admin
13. Chạy toàn bộ test
```

---

# 7. Kiểm thử

## Test 1: Tạo admin lần đầu

### Điều kiện

Database chưa có:

```text
admin@thang.com
```

### Thực hiện

```powershell
mvn clean spring-boot:run
```

### Kết quả mong đợi

- Backend khởi động thành công.
- Database có đúng một tài khoản `admin@thang.com`.
- Role là `ADMIN`.
- Trạng thái là `ACTIVE`.
- Mật khẩu đã được mã hóa.
- Có thể đăng nhập bằng `02072005`.

---

## Test 2: Khởi động backend lần thứ hai

### Thực hiện

Dừng backend và chạy lại:

```powershell
mvn spring-boot:run
```

### Kết quả mong đợi

- Không tạo thêm tài khoản admin.
- Chỉ có một bản ghi có email `admin@thang.com`.
- Mật khẩu cũ không bị thay đổi.
- Backend vẫn khởi động bình thường.

---

## Test 3: Đăng nhập sai mật khẩu

Dữ liệu:

```text
Email: admin@thang.com
Password: sai mật khẩu
```

Kết quả mong đợi:

```text
401 Unauthorized
```

---

## Test 4: Đăng nhập đúng

Dữ liệu:

```text
Email: admin@thang.com
Password: 02072005
```

Kết quả mong đợi:

- Đăng nhập thành công.
- Nhận access token hoặc session.
- Backend nhận diện đúng quyền `ROLE_ADMIN`.

---

## Test 5: Kiểm tra phân quyền

Admin truy cập:

```text
GET /api/admin/...
```

Kết quả:

```text
200 OK
```

User thường truy cập cùng endpoint:

```text
GET /api/admin/...
```

Kết quả:

```text
403 Forbidden
```

---

# 8. Checklist hoàn thành

## Database và Entity

- [ ] `User` hỗ trợ role `ADMIN`.
- [ ] Email có ràng buộc duy nhất.
- [ ] Có trạng thái `ACTIVE`.
- [ ] Database hỗ trợ giá trị role ADMIN.
- [ ] Flyway migration chạy thành công nếu cần.
- [ ] Không chỉnh sửa migration cũ đã chạy.

## Khởi tạo tài khoản

- [ ] Có `AdminAccountInitializer`.
- [ ] Kiểm tra email trước khi tạo.
- [ ] Chỉ tạo khi chưa tồn tại.
- [ ] Email được chuẩn hóa về chữ thường.
- [ ] Mật khẩu được mã hóa bằng BCrypt.
- [ ] Không lưu mật khẩu plaintext.
- [ ] Không log mật khẩu.
- [ ] Không reset mật khẩu khi backend khởi động lại.
- [ ] Không tạo tài khoản trùng.

## Authentication và Authorization

- [ ] Admin đăng nhập được.
- [ ] Authority được ánh xạ đúng thành `ROLE_ADMIN`.
- [ ] `/api/admin/**` yêu cầu quyền ADMIN.
- [ ] User thường không truy cập được API admin.
- [ ] Backend trả đúng `401 Unauthorized`.
- [ ] Backend trả đúng `403 Forbidden`.

## Kiểm thử

- [ ] Backend chạy thành công lần đầu.
- [ ] Admin được tạo trong PostgreSQL.
- [ ] Backend chạy lại không tạo trùng.
- [ ] Đăng nhập đúng mật khẩu thành công.
- [ ] Đăng nhập sai mật khẩu thất bại.
- [ ] Mật khẩu trong database đã được mã hóa.
- [ ] Các test hiện tại vẫn chạy thành công.

---

# 9. Tiêu chí nghiệm thu

Nhiệm vụ được coi là hoàn thành khi:

```text
1. Backend khởi động thành công.
2. PostgreSQL có đúng một tài khoản admin@thang.com.
3. Mật khẩu không được lưu dưới dạng 02072005.
4. Admin đăng nhập được bằng mật khẩu 02072005.
5. Admin nhận đúng quyền ADMIN.
6. User thông thường không truy cập được API quản trị.
7. Khởi động lại backend không tạo tài khoản trùng.
8. Không có mật khẩu xuất hiện trong log hoặc response API.
9. Build và test đều thành công.
```

---

# 10. Prompt giao cho Codex

```text
Hãy triển khai chức năng khởi tạo tài khoản admin mặc định cho backend Spring Boot hiện tại.

Thông tin tài khoản:
- Email đăng nhập mặc định: admin@thang.com
- Mật khẩu ban đầu: 02072005
- Vai trò: ADMIN
- Trạng thái tài khoản: ACTIVE

Yêu cầu:
- Chỉ tạo tài khoản nếu email chưa tồn tại.
- Không tạo trùng sau mỗi lần backend khởi động.
- Mật khẩu phải được mã hóa bằng PasswordEncoder/BCrypt.
- Tuyệt đối không lưu mật khẩu dạng plaintext.
- Không ghi mật khẩu vào log hoặc response.
- Không tự động đặt lại mật khẩu nếu tài khoản admin đã tồn tại.
- Đọc email và mật khẩu qua cấu hình app.admin.
- Hỗ trợ biến môi trường ADMIN_EMAIL và ADMIN_PASSWORD.
- Kiểm tra và bổ sung role ADMIN trong mô hình hiện tại nếu cần.
- Nếu database cần thay đổi, tạo Flyway migration mới.
- Không sửa migration cũ đã chạy.
- Đảm bảo UserDetailsService và Spring Security ánh xạ đúng quyền ROLE_ADMIN.
- Bảo vệ các endpoint /api/admin/** bằng quyền ADMIN.
- Giữ nguyên kiến trúc, convention và cách tổ chức package hiện tại của dự án.
- Không thay đổi các chức năng không liên quan.
- Thêm hoặc cập nhật test cho các trường hợp:
  1. Admin được tạo khi chưa tồn tại.
  2. Admin không bị tạo trùng.
  3. Mật khẩu được mã hóa.
  4. Admin đăng nhập thành công.
  5. User thường bị từ chối khi truy cập API admin.
- Chạy clean, build và test sau khi hoàn thành.
- Cuối cùng báo cáo:
  - Danh sách file đã tạo hoặc chỉnh sửa.
  - Migration đã thêm.
  - Cách chạy backend.
  - Cách đăng nhập tài khoản admin.
  - Kết quả build và test.
```

---

# 11. Lệnh kiểm tra sau khi Codex hoàn thành

Khởi động PostgreSQL:

```powershell
docker compose up -d postgres
```

Kiểm tra container:

```powershell
docker compose ps
```

Chạy backend:

```powershell
mvn clean spring-boot:run
```

Hoặc dùng Maven Wrapper:

```powershell
.\mvnw clean spring-boot:run
```

Sau đó thử đăng nhập:

```text
Email: admin@thang.com
Password: 02072005
```
