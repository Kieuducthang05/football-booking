# Staging, production và rollback

## Nguyên tắc phát hành

1. Chỉ phát hành commit đã qua workflow `Backend CI`: unit/integration test, Docker build và
   smoke test với PostgreSQL sạch phải thành công.
2. Image phải được đẩy lên registry bằng tag bất biến, ưu tiên Git SHA. Không triển khai bằng
   `latest`.
3. Triển khai đúng image đó lên staging trước. Chỉ promote sang production sau khi readiness,
   login, phân quyền, booking và payment sandbox đã được smoke test.
4. Backup database trước mỗi lần deploy. Migration Flyway phải tương thích ngược với phiên bản
   app ngay trước đó để rollback image không cần rollback schema.

## Chuẩn bị

- Trỏ DNS `APP_DOMAIN` tới máy chạy Caddy và mở cổng TCP 80/443 cùng UDP 443.
- Tạo `.env.staging` hoặc `.env.prod` từ file example trong kênh quản lý secret; không commit.
- Dùng các secret ngẫu nhiên khác nhau cho database, JWT và payment callback.
- Đặt `CORS_ALLOWED_ORIGINS` thành danh sách origin HTTPS chính xác; `*` bị ứng dụng từ chối.

Caddy trong `compose.prod.yaml` tự cấp/gia hạn TLS và reverse proxy tới backend nội bộ.

## Deploy staging

```bash
docker compose --env-file .env.staging -f compose.yaml -f compose.prod.yaml -f compose.backup.yaml pull
docker compose --env-file .env.staging -f compose.yaml -f compose.backup.yaml --profile backup run --rm db-backup
docker compose --env-file .env.staging -f compose.yaml -f compose.prod.yaml up -d --no-build --wait
curl --fail --silent https://staging-api.example.com/actuator/health/readiness
```

Kiểm tra log Flyway, version image đang chạy và các luồng smoke test trước khi promote:

```bash
docker compose --env-file .env.staging -f compose.yaml -f compose.prod.yaml logs --no-color backend
docker compose --env-file .env.staging -f compose.yaml -f compose.prod.yaml images backend
```

Production dùng cùng lệnh với `.env.prod` và cùng `IMAGE_TAG` đã đạt staging.

## Rollback ứng dụng

1. Giữ nguyên database và volume.
2. Đổi `IMAGE_TAG` trong secret store về Git SHA ổn định trước đó.
3. Pull và recreate riêng backend, sau đó kiểm tra readiness và log:

```bash
docker compose --env-file .env.prod -f compose.yaml -f compose.prod.yaml pull backend
docker compose --env-file .env.prod -f compose.yaml -f compose.prod.yaml up -d --no-build --no-deps backend
curl --fail --silent https://api.example.com/actuator/health/readiness
docker compose --env-file .env.prod -f compose.yaml -f compose.prod.yaml logs --tail 200 backend
```

Nếu migration không tương thích ngược, không tự động `clean` hoặc xóa volume. Bật maintenance,
khôi phục backup đã xác minh vào database mới, kiểm tra dữ liệu, rồi chuyển kết nối có kiểm soát.

## Khôi phục backup

Liệt kê backup trong volume và chọn chính xác file cần khôi phục:

```bash
docker compose --env-file .env.prod -f compose.yaml -f compose.backup.yaml --profile backup run --rm \
  --entrypoint /bin/sh db-backup -ec 'ls -lh /backups'
docker compose --env-file .env.prod -f compose.yaml -f compose.backup.yaml --profile backup run --rm \
  --entrypoint /bin/sh db-backup -ec \
  'pg_restore --clean --if-exists --no-owner --dbname="$PGDATABASE" /backups/<backup-file>.dump'
```

Restore là thao tác phá hủy dữ liệu hiện tại; luôn thử trên staging hoặc database tách biệt và
xác nhận backup trước khi thực hiện trên production.
