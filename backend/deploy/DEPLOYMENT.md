# Staging, production và rollback

## Nguyên tắc phát hành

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
- Dùng secret riêng cho database và JWT. Nạp thông số và khóa theo cấu hình VNPay được cấp
  cho đúng môi trường. [Cấu hình VNPay](../../docs/vnpay-integration.md)
- Đặt `CORS_ALLOWED_ORIGINS` thành danh sách origin HTTPS chính xác; `*` bị ứng dụng từ chối.
- Đặt `CHAT_WS_ALLOWED_ORIGINS` theo đúng origin của frontend (scheme `https`, không phải
  `wss`) và `VITE_CHAT_WS_URL=wss://<api-domain>/ws`.
- Giữ `FILE_STORAGE_DIRECTORY=/app/storage` trong container. `compose.yaml` mount named volume
  `football-booking-stored-files` tại đường dẫn này.
- Kiểm tra toàn bộ `CHAT_*`, giới hạn upload và activity rate-limit bằng
  `docker compose ... config` trước khi deploy.

Caddy trong `compose.prod.yaml` tự cấp/gia hạn TLS và reverse proxy tới backend nội bộ.
Directive `reverse_proxy` của Caddy chuyển WebSocket upgrade cho `/ws` và giữ stream hai chiều;
không tự thêm `Upgrade`/`Connection` header thủ công.

Chat hiện dùng simple broker, presence và typing in-memory. Chỉ chạy **một replica backend**.
Không scale ngang trước khi chuyển sang broker relay/shared presence và kiểm thử lại
user-destination isolation.

### Giới hạn tài nguyên WebSocket

Các biến sau được chuyển vào backend qua `compose.yaml`:

| Biến | Mặc định | Phạm vi |
| --- | --- | --- |
| `CHAT_WS_MAX_SESSIONS` | 2000 | Kết nối đang được theo dõi trên một backend, kể cả chưa xác thực |
| `CHAT_WS_MAX_SESSIONS_PER_USER` | 5 | Kết nối đã xác thực đồng thời của một tài khoản trên backend |
| `CHAT_WS_MAX_FRAMES` / `CHAT_WS_FRAME_WINDOW` | 120 / 10s | Khung STOMP đầu vào, kể cả heartbeat, trên từng kết nối; DISCONNECT được cho qua để dọn phiên |
| `CHAT_WS_AUTHENTICATION_TIMEOUT` | 10s | Thời hạn xác thực STOMP tính từ khi WebSocket được mở |
| `CHAT_WS_MAX_SUBSCRIPTIONS` | 4 | Tổng số lần đăng ký subscription trong vòng đời một kết nối |

Frontend thường dùng hai subscription: sự kiện và lỗi chat. Đăng ký quá giới hạn,
trùng ID subscription, vượt tốc độ hoặc hết chỗ kết nối sẽ bị đóng với mã 1013;
kết nối chưa xác thực đúng hạn bị đóng với mã 1008. Đóng vì giới hạn tài nguyên
không yêu cầu frontend refresh token. Có thể cần điều chỉnh giới hạn kết nối mỗi
tài khoản nếu quy trình thực tế cần nhiều hơn năm tab/thiết bị cùng lúc.

UNSUBSCRIBE không hoàn lại ngân sách đăng ký. Điều này ngăn chuỗi đăng ký/hủy
chạy đan xen trong broker vượt giới hạn; client cần kết nối mới nếu đã dùng hết
ngân sách. Frontend hiện tại đăng ký hai hàng đợi một lần cho mỗi kết nối.

Giới hạn tốc độ chạy theo cửa sổ cố định trên từng kết nối; có thể có burst ở ranh
giới hai cửa sổ. Kết nối lại tạo bộ đếm mới. Đây không phải quota phân tán hoặc bảo
vệ DDoS hoàn chỉnh: vẫn cần giới hạn handshake/kết nối ở proxy/hạ tầng, nhất là với
nguồn mở nhiều kết nối chưa xác thực. Không tăng các giới hạn để bỏ qua sự cố tải;
đánh giá tải trên staging trước khi thay đổi. Giới hạn subscription được kiểm tra
trước truy vấn xác thực database; khung vượt quota không đi tới controller.

## Deploy staging

### Kiểm tra lịch sử trước khi tích hợp VNPay và bảo mật

Trên database đã có Flyway, đối chiếu tên script đã áp dụng bằng truy vấn chỉ đọc:

```sql
SELECT version, script, success
FROM flyway_schema_history
WHERE version IN ('37', '38', '39', '40', '41')
ORDER BY installed_rank;
```

Database mới, database tới V36, và database đã áp dụng
`V37__create_vnpay_attempt_and_event_foundation.sql` hoặc
`V38__atomic_online_payment_completion.sql` dùng thứ tự nâng cấp chuẩn.
V39 bổ sung trạng thái xóa file, V40 bổ sung phiên bản xác thực và V41 gắn mã đặt lại
mật khẩu với phiên bản tài khoản. Sau V41, người dùng có mã đang chờ cần xin mã mới.

Nếu lịch sử ghi `V37__track_physical_file_deletion.sql`,
`V38__version_account_authentication.sql` hoặc
`V39__bind_password_reset_codes_to_auth_version.sql`, database thuộc nhánh bảo mật cũ.
Giữ nguyên bảng lịch sử và sao lưu database đó trước khi chuẩn bị lộ trình chuyển đổi
trên bản sao. Bản tích hợp sẽ dừng ở bước kiểm tra Flyway trên lịch sử này.

Dừng backend cũ trước khi chạy migration và thử luồng xin mã mới trên staging.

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

Hai dịch vụ backup ghi ra file tạm riêng trên cùng volume với quyền chỉ chủ sở hữu đọc/ghi. Khi lệnh tạo backup thành công, script dùng hard link để công bố archive. Nếu tên archive đã tồn tại (hai lượt chạy cùng giây), lượt sau báo lỗi và có thể chạy lại ở giây khác. Volume backup cần hỗ trợ hard link. Nếu container bị kill đột ngột, file có hậu tố `.partial.*` có thể còn lại; chỉ dọn sau khi xác nhận tác vụ tương ứng đã dừng.

Liệt kê backup database trong volume và chọn chính xác file cần khôi phục:

```bash
docker compose --env-file .env.prod -f compose.yaml -f compose.backup.yaml --profile backup run --rm \
  --entrypoint /bin/sh db-backup -ec 'ls -lh /backups'
docker compose --env-file .env.prod -f compose.yaml -f compose.backup.yaml --profile backup run --rm \
  --entrypoint /bin/sh db-backup -ec \
  'archive=/backups/football_booking_20260728T000000Z.dump
   test -f "$archive"
   createdb -T template0 football_booking_restore_check
   pg_restore --single-transaction --no-owner -d football_booking_restore_check "$archive"'
```

Thay tên archive ví dụ bằng file đã chọn. Lệnh tạo database mới cho lần kiểm tra và dừng nếu tên này đã tồn tại. Kiểm tra dữ liệu phục hồi trước khi chuyển kết nối ứng dụng.

Liệt kê archive stored-file:

```bash
docker compose --env-file .env.prod -f compose.yaml -f compose.backup.yaml --profile backup run --rm \
  --entrypoint /bin/sh file-backup -ec 'ls -lh /backups/stored_files_*.tar.gz'
```

Khôi phục binary vào volume bền vững bằng basename đã kiểm tra:

```bash
RESTORE_ARCHIVE=stored_files_20260728T000000Z.tar.gz \
docker compose --env-file .env.prod -f compose.yaml -f compose.backup.yaml \
  --profile restore run --rm file-restore
```

`file-restore` dùng image `python:3.13-alpine` và script `restore_stored_files.py`.
Luôn dừng backend trước khi restore. Script kiểm tra gzip đến cuối file, chỉ chấp nhận
file thường với tên UUID do storage tạo (không nhận đường dẫn, symlink, hardlink hoặc tên trùng),
và giải nén hoàn chỉnh vào `/data/.restore-active/staged` trước khi thay đổi dữ liệu hiện tại.
File được gán chủ sở hữu theo thư mục storage và quyền `0600`, không dùng uid/gid từ archive.
Lỗi kiểm tra/giải nén giữ nguyên dữ liệu cũ. Lỗi đổi file sẽ thử hoàn tác; nếu hoàn tác
thất bại hoặc container bị dừng đột ngột, giữ nguyên workspace để phục hồi thủ công.

Chỉ một tác vụ restore có thể tạo thư mục `.restore-active` trên cùng volume. Nếu thấy thư mục này, kiểm tra tác vụ đang chạy và dữ liệu phục hồi trước khi dọn. Dữ liệu cũ được giữ trong `/data/.restore-active/previous` sau khi thành công; cần đủ dung
lượng cho cả dữ liệu hiện tại và bản restore. Script từ chối lần restore tiếp theo khi
còn workspace `.restore-*`. Sau khi kiểm tra ứng dụng và quyền tải file, sao lưu workspace
ra nơi an toàn rồi mới dọn thủ công. File backup bỏ qua workspace này để không sao chép
bản rollback vào archive phục vụ ứng dụng. Khi phục hồi thủ công, đối chiếu cả `previous`,
`staged` và thư mục gốc; không xóa workspace nếu quá trình restore chưa hoàn tất.

Khôi phục database và stored-file từ cùng mốc backup, thử trên staging trước production.
Kiểm tra gzip chỉ phát hiện hỏng dữ liệu, không xác minh nguồn gốc backup; archive phải
đến từ kho backup tin cậy và có kiểm soát truy cập.

### Upload và thu hồi file

- `FILE_UPLOAD_RATE_LIMIT_MAX_REQUESTS=60`, `FILE_UPLOAD_RATE_LIMIT_WINDOW=1h` áp dụng
  chung cho mỗi người dùng trên mọi đường upload. Quota riêng của bài viết/chat vẫn áp dụng.
  Đây là bộ đếm trong bộ nhớ mỗi backend, không phải quota dung lượng hoặc quota toàn cụm.
- Migration `V39` thêm `physical_deleted_at`. File `DELETED` chưa có mốc này được thử xóa
  lại tối đa 100 file/lượt, mặc định mỗi 60 giây (`STORED_FILE_DELETION_RETRY_DELAY_MS`).
  Bản ghi `DELETED` cũ cũng được kiểm tra; file vật lý đã mất được coi là hoàn thành.
- File upload được thu hồi khi transaction rollback. Nếu storage tiếp tục lỗi lúc thu hồi,
  log `Rollback upload cleanup failed storageKey=...` cần được xử lý bởi vận hành: bản ghi
  DB của upload đã rollback không còn để job định kỳ tìm thấy. Mất tiến trình đột ngột
  cũng cần đối soát storage với DB; callback không bảo đảm chạy khi process bị kill.

### Header từ reverse proxy

Backend dùng `server.forward-headers-strategy=framework`, vì vậy chỉ nhận lưu lượng production qua Caddy hoặc proxy đã được kiểm soát. Caddyfile loại bỏ `Forwarded`, `X-Forwarded-Prefix` và `X-Forwarded-Port` do client gửi; Caddy tự tạo `X-Forwarded-For`, `X-Forwarded-Proto` và `X-Forwarded-Host`. Không mở cổng backend trực tiếp ra Internet. Nếu bổ sung CDN hoặc một tầng proxy khác, phải cấu hình danh sách proxy tin cậy và kiểm tra lại IP client, HTTPS và giới hạn request.

CI chạy `deploy/test_proxy_headers.py` với Caddy thật và upstream echo trên loopback, kiểm tra cả request bình thường lẫn request mang header giả mạo. Có thể chạy local bằng `CADDY_BIN=/path/to/caddy python3 -B -m unittest discover -s deploy -p 'test_proxy_headers.py'`.
