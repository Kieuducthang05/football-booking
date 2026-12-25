# Football Booking API

Backend Spring Boot cho hệ thống đặt sân bóng đá, tổ chức theo modular monolith.

## Yêu cầu

- JDK 21 trở lên khi chạy trực tiếp bằng Maven.
- Docker Desktop và Docker Compose khi chạy bằng container.

### Kiểm tra tính toàn vẹn Maven Wrapper

Wrapper ghim Maven 3.9.16 và `distributionSha256Sum` trong
`.mvn/wrapper/maven-wrapper.properties`. Bootstrap mới trên Windows/POSIX kiểm tra
ZIP trước khi giải nén; cache Maven đã tồn tại không được kiểm tra lại bởi cơ chế này.
Không bỏ checksum để xử lý lỗi tải xuống.

SHA-256 được tính từ đúng ZIP `apache-maven-3.9.16-bin.zip` sau khi đối chiếu
[SHA-512 do Maven Central công bố](https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.16/apache-maven-3.9.16-bin.zip.sha512).
Khi nâng Maven, cập nhật URL và checksum cùng nhau từ distribution đã xác minh.
Cơ chế property được mô tả trong [tài liệu Maven Wrapper](https://maven.apache.org/wrapper/).

## Chạy toàn bộ stack local bằng Docker

Sao chép file môi trường và điền các giá trị secret đang để trống bằng giá trị local riêng:

```powershell
Copy-Item .env.example .env
docker compose up --build -d
docker compose ps
Invoke-RestMethod http://localhost:8080/actuator/health/readiness
```

Backend chỉ bind vào `127.0.0.1:8080`, PostgreSQL bind vào `127.0.0.1:5433`.
Không commit `.env`; repository chỉ chứa các file `.example` không có secret thật.

Xem log hoặc dừng stack:

```powershell
docker compose logs -f backend
docker compose down
```

Không dùng `docker compose down --volumes` trên môi trường có dữ liệu cần giữ.

## Chạy backend trực tiếp bằng Maven

Khởi động riêng PostgreSQL:

```powershell
docker compose up -d postgres
$env:DB_PASSWORD = "same-random-password-as-in-.env"
$env:ADMIN_BOOTSTRAP_ENABLED = "true"
$env:ADMIN_EMAIL = "initial-admin@example.com"
$env:ADMIN_PASSWORD = "replace-with-a-private-password-of-at-least-14-characters"
$env:JWT_SECRET = "replace-with-at-least-32-random-characters"
$env:CORS_ALLOWED_ORIGINS = "http://localhost:3000,http://localhost:5173"
.\mvnw.cmd clean test
.\mvnw.cmd spring-boot:run
```

Mặc định `ADMIN_BOOTSTRAP_ENABLED=false`, vì vậy backend không tự tạo tài khoản quản trị. Chỉ đặt
biến này thành `true` trong lần khởi động dùng để tạo quản trị viên đầu tiên, đồng thời cung cấp
`ADMIN_EMAIL` và mật khẩu riêng có ít nhất 14 ký tự qua `ADMIN_PASSWORD`. Backend không tạo trùng
và không đặt lại mật khẩu khi tài khoản đã tồn tại.

Sau khi tài khoản đầu tiên được tạo, dừng backend, đặt `ADMIN_BOOTSTRAP_ENABLED=false`, xóa
`ADMIN_EMAIL` và `ADMIN_PASSWORD` khỏi môi trường rồi khởi động lại. Không commit các giá trị này.

Khi chạy backend, nạp đầy đủ biến `VNPAY_*` cho môi trường tương ứng từ kênh quản lý
secret. Hai file môi trường mẫu liệt kê các biến được Compose truyền vào container.
[Thông số VNPay bắt buộc](../docs/vnpay-integration.md)

Profile mặc định là `local`. Integration test sử dụng profile `test` và PostgreSQL thật qua
Testcontainers. Production bắt buộc dùng profile `prod`; cấu hình database, JWT, payment và CORS
phải truyền bằng biến môi trường. Cấu hình tài khoản admin chỉ được cung cấp trong lần bootstrap
được bật có chủ đích.

## Cấu hình quên mật khẩu và đăng nhập Google

Chức năng quên mật khẩu gửi mã OTP 6 số qua SMTP. Với Gmail, dùng địa chỉ Gmail ở
`MAIL_USERNAME` và **App Password** ở `MAIL_PASSWORD` (không dùng mật khẩu đăng nhập Gmail).
`MAIL_FROM` thường đặt bằng `MAIL_USERNAME`. Mặc định mã hết hạn sau 10 phút, chỉ được thử sai
5 lần và cần chờ 1 phút trước khi yêu cầu gửi lại.

Dữ liệu xác thực hết hạn được dọn theo lịch mỗi giờ. Mặc định refresh token đã hết hạn được giữ
thêm 7 ngày để hỗ trợ điều tra sự cố, còn mã đặt lại mật khẩu được giữ thêm 1 ngày. Có thể điều
chỉnh bằng `AUTH_DATA_CLEANUP_DELAY_MS`, `AUTH_REFRESH_TOKEN_RETENTION` và
`AUTH_PASSWORD_RESET_CODE_RETENTION`.

```powershell
$env:MAIL_HOST = "smtp.gmail.com"
$env:MAIL_PORT = "587"
$env:MAIL_USERNAME = "your-account@gmail.com"
$env:MAIL_PASSWORD = "your-16-character-app-password"
$env:MAIL_FROM = "your-account@gmail.com"
```

Đăng nhập Google dùng Google Identity Services. Tạo OAuth 2.0 Client ID loại **Web application**
trong Google Cloud Console, thêm origin của frontend (ví dụ `http://localhost:5173`) vào
**Authorized JavaScript origins**, rồi đặt cùng một Client ID ở cả hai phía:

```powershell
# Backend
$env:GOOGLE_CLIENT_ID = "your-client-id.apps.googleusercontent.com"

# Frontend, lưu trong frontend/.env.local
VITE_GOOGLE_CLIENT_ID=your-client-id.apps.googleusercontent.com
```

Khởi động lại backend và frontend sau khi đổi biến môi trường. Không cần và không được đưa Google
Client Secret vào frontend; backend xác minh chữ ký, issuer, audience, thời hạn và trạng thái
`email_verified` của Google ID token.

## Health, request ID và logging

- Liveness: `GET /actuator/health/liveness`.
- Readiness: `GET /actuator/health/readiness`.
- Endpoint tương thích cũ: `GET /api/health`.
- Mọi response có `X-Request-ID`. Request ID hợp lệ do client gửi sẽ được giữ lại và xuất hiện
  trong log; giá trị không hợp lệ được thay bằng UUID an toàn.

## Backup database

Tạo backup dạng PostgreSQL custom format vào volume riêng:

```powershell
docker compose -f compose.yaml -f compose.backup.yaml --profile backup run --rm db-backup
```

Volume dữ liệu và volume backup là hai volume độc lập. Cần định kỳ sao chép backup sang kho
off-host đã mã hóa. Hướng dẫn restore, staging, HTTPS và rollback nằm trong
[`deploy/DEPLOYMENT.md`](deploy/DEPLOYMENT.md).

## Schema

Hibernate chỉ kiểm tra schema với `ddl-auto: validate`. Mọi thay đổi schema phải là migration
Flyway mới trong `src/main/resources/db/migration`; không sửa migration đã phát hành.


### Google account linking

A returning Google identity is matched by its stable `sub`, not by its current email. Automatic linking to an existing local account requires a verified Google-hosted email: Gmail (`@gmail.com`) or Google Workspace (`email_verified` plus a non-blank `hd` claim). A verified third-party email without `hd` cannot automatically take over an existing email/password account; that user must use the existing account's login method. New Google account registration and previously linked identities keep their existing behavior.

This follows [Google's server-side verification guidance](https://developers.google.com/identity/gsi/web/guides/verify-google-id-token): `email_verified` alone may reflect historical ownership of a third-party mailbox.
