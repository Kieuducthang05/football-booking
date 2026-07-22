# 00 – Chuẩn hóa API Contract trước khi làm frontend

## Mục tiêu

Xác định chính xác frontend phải gọi endpoint nào và dữ liệu request/response ra sao.

## Đầu vào cần có

Một trong các nguồn:

```text
http://localhost:8080/v3/api-docs
http://localhost:8080/swagger-ui.html
openapi.json
source code controller + DTO của backend
```

## Workflow

### Bước 1: Chạy backend

```powershell
docker compose up -d postgres
.\mvnw.cmd spring-boot:run
```

### Bước 2: Kiểm tra Swagger

Mở:

```text
http://localhost:8080/swagger-ui.html
http://localhost:8080/v3/api-docs
```

### Bước 3: Lưu OpenAPI

Lưu nội dung `/v3/api-docs` thành:

```text
frontend/openapi.json
```

### Bước 4: Tạo bảng API

Tạo `docs/frontend-api-map.md` gồm:

```text
Module
Method
Endpoint
Public hay Protected
Role
Request DTO
Response DTO
HTTP status
Error code
```

### Bước 5: Nhóm endpoint

```text
auth
users
stadiums
fields
availability
bookings
owner
payments
reviews
notifications
admin
```

### Bước 6: Kiểm tra contract

Đặc biệt kiểm tra:

```text
định dạng ngày
định dạng thời gian
pagination
status enum
role enum
error response
JWT header
refresh token
```

## Checklist

- [x] Backend đang chạy.
- [x] Swagger mở được.
- [x] `/v3/api-docs` trả dữ liệu.
- [x] Đã lưu `openapi.json`.
- [x] Có danh sách đầy đủ endpoint.
- [x] Biết endpoint nào cần đăng nhập.
- [x] Biết role của từng endpoint.
- [x] Biết cấu trúc lỗi backend.
- [x] Biết format pagination.
- [x] Biết format date/time.
- [x] Không tự đoán endpoint.

Kết quả ngày 2026-07-22: backend và PostgreSQL healthy; Swagger UI và API docs trả HTTP 200. `frontend/openapi.json` chứa 55 path, 66 operation, 51 schema; toàn bộ 66 operation đã được đối chiếu với `docs/frontend-api-map.md` (không thiếu, không thừa).

## Prompt tiết kiệm token

```text
Đọc openapi.json và tạo docs/frontend-api-map.md.
Chỉ liệt kê API thực sự tồn tại.
Mỗi dòng gồm module, method, endpoint, quyền, request, response, status lỗi.
Không viết code frontend. Không giải thích dài.
```
