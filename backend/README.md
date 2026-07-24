# Football Booking API

Backend Spring Boot cho hệ thống đặt sân bóng đá, tổ chức theo modular monolith.

## Yêu cầu

- JDK 21 trở lên khi chạy trực tiếp bằng Maven.
- Docker Desktop và Docker Compose khi chạy bằng container.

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
$env:ADMIN_EMAIL = "admin@thang.com"
$env:ADMIN_PASSWORD = "replace-with-a-private-initial-admin-password"
$env:JWT_SECRET = "replace-with-at-least-32-random-characters"
$env:PAYMENT_CALLBACK_SECRET = "replace-with-a-different-32-byte-random-secret"
$env:PAYMENT_CHECKOUT_BASE_URL = "https://payment-gateway.example/checkout"
$env:CORS_ALLOWED_ORIGINS = "http://localhost:3000,http://localhost:5173"
.\mvnw.cmd clean test
.\mvnw.cmd spring-boot:run
```

Ở profile `local`, nếu không cấu hình hai biến môi trường trên, backend sẽ khởi tạo một lần tài khoản
`admin@thang.com` với mật khẩu ban đầu `02072005`. Hãy thay mật khẩu mặc định bằng
`ADMIN_PASSWORD` ở môi trường dùng chung hoặc production. Backend không tạo trùng và không đặt lại
mật khẩu khi tài khoản đã tồn tại.

Profile mặc định là `local`. Integration test sử dụng profile `test` và PostgreSQL thật qua
Testcontainers. Production bắt buộc dùng profile `prod`; cấu hình tài khoản admin, database, JWT,
payment và CORS đều phải truyền bằng biến môi trường.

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
