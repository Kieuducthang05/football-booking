# Football Booking API

Backend Spring Boot cho hệ thống đặt sân bóng đá, được tổ chức theo modular monolith.

## Yêu cầu

- JDK 21 trở lên (Maven biên dịch target Java 21)
- Docker Desktop và Docker Compose

## Chạy local

Khởi động PostgreSQL:

```powershell
docker compose up -d
```

Chạy test và ứng dụng:

```powershell
.\mvnw.cmd clean test
$env:JWT_SECRET = "replace-with-at-least-32-random-characters"
$env:PAYMENT_CALLBACK_SECRET = "replace-with-a-different-32-byte-random-secret"
.\mvnw.cmd spring-boot:run
```

Kiểm tra health endpoint:

```powershell
Invoke-RestMethod http://localhost:8080/api/health
```

Database mặc định là `football_booking`, dùng tài khoản development
`football_booking_app` và được mở ở cổng host `5433` (PostgreSQL trong container
vẫn dùng `5432`). Có thể sao chép `.env.example` thành `.env` để đổi cấu hình
Docker Compose. Ứng dụng nhận các biến `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` và
`JWT_SECRET`, `PAYMENT_CALLBACK_SECRET` và `PAYMENT_CHECKOUT_BASE_URL`. Hai secret
phải có ít nhất 32 byte ngẫu nhiên và nên khác nhau. Không commit file `.env`.

Khi chạy production, bật profile `prod` và bắt buộc truyền đủ cấu hình database
cùng JWT secret:

```powershell
$env:SPRING_PROFILES_ACTIVE = "prod"
$env:DB_URL = "jdbc:postgresql://db-host:5432/football_booking"
$env:DB_USERNAME = "football_booking_app"
$env:DB_PASSWORD = "<secret>"
$env:JWT_SECRET = "<at-least-32-random-characters>"
$env:PAYMENT_CALLBACK_SECRET = "<different-at-least-32-random-characters>"
$env:PAYMENT_CHECKOUT_BASE_URL = "https://payment-gateway.example/checkout"
.\mvnw.cmd spring-boot:run
```

Hibernate chỉ kiểm tra schema với `ddl-auto: validate`; mọi thay đổi schema phải
được tạo bằng Flyway trong `src/main/resources/db/migration`.
