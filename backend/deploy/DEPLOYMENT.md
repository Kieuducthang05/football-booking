# Staging, production và rollback

## Nguyên tắc phát hành

**DF-01 BLOCKED theo DEC-013.** Bản hiện tại chỉ chấp nhận đích thanh toán Sandbox. Các bước triển khai bên dưới cần phê duyệt riêng. Không dùng stack, tài khoản, tên miền hoặc dữ liệu production cho Sandbox. Không promote cấu hình Sandbox sang production.

1. Chỉ phát hành commit đã qua workflow `Backend CI`: unit/integration test, Docker build và
   smoke test với PostgreSQL sạch phải thành công.
2. Image phải được đẩy lên registry bằng tag bất biến, ưu tiên Git SHA. Không triển khai bằng
   `latest`.
3. Triển khai đúng image đó lên staging trước. Chỉ promote sang production sau khi readiness,
   login, phân quyền, booking và payment sandbox đã được smoke test.
4. Backup database và volume stored-file trước mỗi lần deploy. Migration Flyway phải tương thích
   ngược với phiên bản app ngay trước đó để rollback image không cần rollback schema.

## Chuẩn bị

- Trỏ DNS `APP_DOMAIN` tới máy chạy Caddy và mở cổng TCP 80/443 cùng UDP 443.
- Tạo `.env.staging` hoặc `.env.prod` từ file example trong kênh quản lý secret; không commit.
- Tách bí mật DB, JWT và khóa ký do merchant cấp. Không dùng tài khoản quản trị mẫu. Nạp [12 biến VNPay](../../docs/vnpay-integration.md) vào cùng môi trường bảo mật cho preflight và Compose. Hai biến callback và checkout cũ đã bỏ. Tệp mẫu chỉ để đối chiếu tên. Không ghi bí mật lên dòng lệnh.
- Theo [runbook Sandbox](../../docs/vnpay-sandbox-closure-runbook.md), yêu cầu profile Spring `prod` duy nhất trên staging biệt lập, tắt MOCK. Đối chiếu cả hai URL đã đăng ký với định tuyến HTTPS của Caddy. Không ghi query, nội dung IPN hay URL checkout trong log.
- Đặt `CORS_ALLOWED_ORIGINS` thành danh sách origin HTTPS chính xác; `*` bị ứng dụng từ chối.
- Đặt `CHAT_WS_ALLOWED_ORIGINS` theo đúng origin của frontend (scheme `https`, không phải
  `wss`) và `VITE_CHAT_WS_URL=wss://<api-domain>/ws`.
- Giữ `FILE_STORAGE_DIRECTORY=/app/storage` trong container. `compose.yaml` mount named volume
  `football-booking-stored-files` tại đường dẫn này.
- Kiểm tra toàn bộ `CHAT_*`, giới hạn upload và activity rate-limit bằng
  `docker compose ... config --quiet` trước khi deploy. Chỉ kiểm tra JSON đã nội suy với dữ liệu giả trong test.

Caddy trong `compose.prod.yaml` tự cấp/gia hạn TLS và reverse proxy tới backend nội bộ.
Directive `reverse_proxy` của Caddy chuyển WebSocket upgrade cho `/ws` và giữ stream hai chiều;
không tự thêm `Upgrade`/`Connection` header thủ công.

Chat hiện dùng simple broker, presence và typing in-memory. Chỉ chạy **một replica backend**.
Không scale ngang trước khi chuyển sang broker relay/shared presence và kiểm thử lại
user-destination isolation.

## Deploy staging

```bash
docker compose --env-file .env.staging -f compose.yaml -f compose.prod.yaml -f compose.backup.yaml pull
docker compose --env-file .env.staging -f compose.yaml -f compose.backup.yaml --profile backup run --rm db-backup
docker compose --env-file .env.staging -f compose.yaml -f compose.backup.yaml --profile backup run --rm file-backup
docker compose --env-file .env.staging -f compose.yaml -f compose.prod.yaml up -d --no-build --wait
curl --fail --silent https://staging-api.example.com/actuator/health/readiness
```

Kiểm tra log Flyway, version image đang chạy và các luồng smoke test trước khi promote:

```bash
docker compose --env-file .env.staging -f compose.yaml -f compose.prod.yaml logs --no-color backend
docker compose --env-file .env.staging -f compose.yaml -f compose.prod.yaml images backend
```

Production dùng cùng lệnh với `.env.prod` và cùng `IMAGE_TAG` đã đạt staging.

## Smoke test community và chat

Thực hiện bằng ít nhất Customer A, Customer B, Owner và Admin:

1. A tạo post kèm ảnh; B reaction, comment và share; A nhận notification.
2. B mở chat với Owner từ stadium detail, gửi text, ảnh và PDF.
3. Owner nhận realtime, mark read; B thấy read receipt. Tắt mạng một client, gửi thêm message,
   bật lại mạng và xác nhận reconnect refetch được message bị lỡ, không tăng unread lặp.
4. Mở hai tab Owner; đóng một tab vẫn online, đóng tab cuối mới offline.
5. A block B; cả hai phía không gửi message/typing được. Unblock rồi gửi lại thành công.
6. B report post/comment/message; Admin nhập audit reason tối thiểu 10 ký tự, chỉ xem tối đa
   5 message trước và 5 message sau, xử lý report và kiểm tra audit log.
7. Dùng token sai hoặc user đã BLOCKED để STOMP `CONNECT`: kết nối phải bị đóng. Subscribe
   destination ngoài allowlist cũng phải bị từ chối.

Trong browser Network, xác nhận `wss://<api-domain>/ws` trả HTTP `101`, giữ kết nối qua ít nhất
hai chu kỳ heartbeat và không có token trong URL. Test frame lớn hơn
`CHAT_WS_MESSAGE_SIZE_LIMIT` phải bị đóng; upload quá giới hạn phải trả 4xx.

Chạy load/reconnect smoke bằng k6 với một tài khoản test và conversation riêng, không dùng dữ
liệu production:

```bash
k6 run \
  -e API_BASE_URL=https://staging-api.example.com \
  -e WS_URL=wss://staging-api.example.com/ws \
  -e ORIGIN=https://staging-web.example.com \
  -e ACCESS_TOKEN=<short-lived-test-token> \
  -e CONVERSATION_ID=<test-conversation-id> \
  -e VUS=10 -e DURATION=60s \
  deploy/chat-load-test.js
```

Mỗi iteration tạo một `clientMessageId`, persist qua REST, chờ đúng user event rồi đóng socket;
iteration kế tiếp tạo kết nối mới để đo cả reconnect. Không ghi token vào file hoặc log CI.

## Metrics và cảnh báo

`GET /actuator/prometheus` yêu cầu Bearer token role `ADMIN`. Nếu Prometheus chạy ngoài host,
chỉ allowlist IP scraper tại firewall/reverse proxy và quản lý token qua secret store. Theo dõi:

```text
football_chat_websocket_sessions_active
football_chat_websocket_users_connected
football_chat_websocket_connection_total
football_chat_websocket_disconnection_total
football_chat_message_send_success_total
football_chat_message_send_failure_total
football_chat_message_persistence_seconds
football_chat_websocket_delivery_failure_total
football_stored_file_cleanup_failure_total
http_server_requests_seconds
```

Alert gợi ý: readiness fail 2 phút; delivery failure tăng; send failure ratio > 5% trong
5 phút; persistence p95 > 500 ms; cleanup failure > 0; hoặc reconnect/disconnect tăng đột biến.
Metric không được gắn token, user ID, conversation ID hay message content vào label.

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

`BACKUP_RETENTION_DAYS` mặc định là 14. Lập lịch chạy cả `db-backup` và `file-backup` hằng ngày,
sau đó sao chép archive ra object storage/off-host có mã hóa; named volume trên cùng host không
phải disaster backup.

Liệt kê backup database trong volume và chọn chính xác file cần khôi phục:

```bash
docker compose --env-file .env.prod -f compose.yaml -f compose.backup.yaml --profile backup run --rm \
  --entrypoint /bin/sh db-backup -ec 'ls -lh /backups'
docker compose --env-file .env.prod -f compose.yaml -f compose.backup.yaml --profile backup run --rm \
  --entrypoint /bin/sh db-backup -ec \
  'pg_restore --clean --if-exists --no-owner --dbname="$PGDATABASE" /backups/<backup-file>.dump'
```

Restore là thao tác phá hủy dữ liệu hiện tại; luôn thử trên staging hoặc database tách biệt và
xác nhận backup trước khi thực hiện trên production.

Liệt kê archive stored-file:

```bash
docker compose --env-file .env.prod -f compose.yaml -f compose.backup.yaml --profile backup run --rm \
  --entrypoint /bin/sh file-backup -ec 'ls -lh /backups/stored_files_*.tar.gz'
```

Khôi phục binary vào volume bền vững bằng basename đã kiểm tra:

```bash
RESTORE_ARCHIVE=stored_files_<UTC-timestamp>.tar.gz \
docker compose --env-file .env.prod -f compose.yaml -f compose.backup.yaml \
  --profile restore run --rm file-restore
```

`file-restore` xóa nội dung hiện tại của đúng volume `/data` trước khi giải nén. Luôn dừng
backend, khôi phục database và stored-file từ cùng mốc backup, kiểm tra checksum/quyền tải file
trên staging, rồi mới thực hiện production.
