# Workflow 14 – Bảo mật, kiểm thử và triển khai

## Bảo mật

- JWT/session đúng chuẩn.
- BCrypt/Argon2 cho password.
- Kiểm tra cả role và ownership.
- DTO validation cho mọi request.
- Không trả entity trực tiếp.
- CORS giới hạn domain production.
- Secret dùng biến môi trường.
- Giới hạn upload và rate-limit login khi cần.

## Kiểm thử

Unit test: AuthService, PricingService, AvailabilityService, BookingService, PaymentService.

Integration test: controller, security, repository, Flyway và PostgreSQL qua Testcontainers.

Test trọng yếu:

```text
Hai người đặt cùng sân cùng giờ
OWNER sửa sân owner khác
CUSTOMER gọi admin API
Giá đổi sau khi booking được tạo
Payment callback gửi lặp
```

## Docker và triển khai

Tạo `Dockerfile`, `docker-compose.yml` cho backend và PostgreSQL. Có profile `local`, `test`, `prod`; health check; backup database; HTTPS qua reverse proxy; staging trước production.

## Checklist

- [ ] Không lưu/log plain password hoặc token đầy đủ.
- [ ] API owner kiểm tra ownership.
- [ ] API admin kiểm tra role.
- [ ] CORS production không dùng `*`.
- [ ] Secret không nằm trong Git.
- [ ] `mvn test` thành công.
- [ ] Có integration test booking conflict.
- [ ] Migration chạy được trên database rỗng.
- [ ] Có request id và logging lỗi.
- [ ] Có Spring Boot Actuator/health check.
- [ ] Docker image build và chạy được.
- [ ] Backend kết nối PostgreSQL trong Docker.
- [ ] Có volume và backup database.
- [ ] Có CI build/test trước deploy.
- [ ] Có staging và rollback plan.
