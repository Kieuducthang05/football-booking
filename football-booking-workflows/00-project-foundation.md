# Workflow 00 – Khởi tạo nền tảng

## Mục tiêu

Tạo backend Spring Boot chạy ổn định, kết nối PostgreSQL, quản lý schema bằng Flyway và có cấu trúc module rõ ràng.

## Cấu trúc đề xuất

```text
src/main/java/com/footballbooking/
├── common/
├── config/
├── auth/
├── user/
├── owner/
├── stadium/
├── field/
├── pricing/
├── booking/
├── payment/
├── review/
└── notification/
```

## Workflow

1. Khởi tạo Maven, Java 21, Spring Boot.
2. Thêm Spring Web, Data JPA, Validation, PostgreSQL Driver, Flyway, DevTools.
3. Tạo database `football_booking` và user riêng cho ứng dụng.
4. Cấu hình `application.yml`; dùng `ddl-auto: validate`.
5. Tạo `db/migration` và migration đầu tiên.
6. Tạo `GET /api/health`.
7. Tạo `GlobalExceptionHandler`, `ErrorResponse`, lỗi not-found và business.
8. Khởi tạo Git và `.gitignore`.

## Checklist

- [x] Java 21 và Maven được cấu hình.
- [x] Ứng dụng khởi động không lỗi.
- [x] Kết nối được PostgreSQL.
- [x] Flyway tạo `flyway_schema_history`.
- [x] Không dùng `ddl-auto: update` cho dự án chính.
- [x] `GET /api/health` trả HTTP 200.
- [x] Response lỗi có cấu trúc thống nhất.
- [x] Không trả stack trace cho client.
- [x] Không commit mật khẩu production.
- [x] Có commit khởi tạo đầu tiên.
