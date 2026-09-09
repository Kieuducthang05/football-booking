# Production Scale Plan — Football Booking (Kiến Trúc & Lộ Trình Triển Khai Thực Chiến)

## 1. Mục tiêu và Giả định Tải (Traffic & Sizing Model)

Mục tiêu dài hạn là phục vụ hệ thống đạt ngưỡng **1.000.000 người dùng hoạt động đồng thời (1M CCU)** trong khung giờ cao điểm (17h00 – 21h00 các ngày trong tuần và cuối tuần).

Để kế hoạch có tính khả thi kỹ thuật và tài chính cao nhất, con số 1.000.000 CCU được bóc tách thành **Traffic Model chuẩn hóa theo hành vi người dùng thể thao**:

### 1.1. Phân rã hành vi người dùng (Concurrency Breakdown)
```text
Tổng 1.000.000 Active Users tại giờ cao điểm:
├── 80% (800.000 users) : Đọc dữ liệu (Xem sân, tìm kiếm GPS, xem lịch rảnh, xem feed cộng đồng)
├── 15% (150.000 users) : Mở WebSocket (Nhận thông báo realtime, giữ kết nối chat, idle/presence)
└──  5% ( 50.000 users) : Ghi dữ liệu (Đặt sân, thanh toán, viết bài/bình luận, gửi tin nhắn)
```

### 1.2. Chỉ tiêu kỹ thuật chi tiết (Throughput & Bandwidth Targets)
- **Peak Read Throughput:** ~25.000 – 35.000 RPS.
  - *Mục tiêu giảm tải:* Cloudflare CDN/WAF hấp thụ 50% (static assets, public stadium details). Redis Availability Cache hấp thụ 40%. PostgreSQL chỉ phải chịu ~10% (~2.500 – 3.500 Read RPS qua Read Replicas).
- **Peak Write Throughput:** ~800 – 1.500 Writes/sec (Bao gồm booking, payment transitions, chat message persist, audit logs).
- **WebSocket Gateway:** Duy trì đồng thời **100.000 – 150.000 TCP/STOMP Connections** (không phải 1 triệu socket cùng lúc).
- **Peak Booking Concurrency:** ~200 – 500 yêu cầu đặt sân/giây trên toàn hệ thống.
  - *Hot Slot Contention:* Tối đa 50 – 100 requests/giây tranh chấp cùng một sân/khung giờ vàng (giải quyết bằng Redis Pre-lock Throttling trước khi chạm DB).
- **Peak Upload Bandwidth:** 200 – 400 Mbps (Chuyển trực tiếp lên Object Storage qua Client Direct Signed Upload).

### 1.3. Chỉ tiêu cam kết dịch vụ (SLO / SLA)
- **API Availability:** $\ge 99.95\%$ (cho phép downtime $\le 21.9$ phút/tháng).
- **Booking & Payment Endpoints:** p95 $\le 150\text{ ms}$, p99 $\le 400\text{ ms}$, Error Rate $< 0.05\%$.
- **Read Endpoints (Field/Search):** p95 $\le 50\text{ ms}$, p99 $\le 150\text{ ms}$.
- **WebSocket Message Latency:** p95 $\le 80\text{ ms}$ (từ người gửi tới người nhận).
- **Disaster Recovery:** RTO $\le 15\text{ phút}$, RPO $\le 1\text{ phút}$ (nhờ PostgreSQL Streaming Replication + PITR WAL archiving).

---

## 2. Nguyên tắc Kiến trúc Cốt lõi

1. **PostgreSQL là Single Source of Truth (SSOT):** Cho user, booking, payment, notification, chat history và audit logs.
2. **Redis phục vụ State ngắn hạn & Cache:** Tuyệt đối không dùng Redis thay thế database nghiệp vụ. Không dùng Redis Lock làm cơ chế pháp lý duy nhất để xác nhận đặt sân.
3. **Stateless Backend Tier:** Mọi node API/Worker có thể bị kill hoặc scale out tức thì. Không phụ thuộc RAM tiến trình (in-memory maps) hoặc disk cục bộ. Tận dụng **Java 21 Virtual Threads** để tối ưu tài nguyên.
4. **Bảo vệ Transactional Invariant của Booking:** Luôn xác nhận tính khả dụng và khoá dữ liệu bằng `fieldRepository.findByIdForUpdate(fieldId)` kết hợp Unique Index chống trùng lịch trên PostgreSQL Primary.
5. **Dập tắt nghẽn trước DB (Fail-fast / Pre-lock Throttling):** Dùng Redis atomic locks ngắn hạn (3 giây) để dập tắt 90% contention khi hàng trăm user tranh một slot hot, không để dồn transaction vào PostgreSQL Connection Pool.
6. **Durable Events & At-least-once Delivery:** Mọi side-effect quan trọng (email, notification, audit, cache eviction) phải đi qua **Transactional Outbox** lưu cùng transaction với nghiệp vụ chính.
7. **Zero-downtime Rolling Deploy:** Tuân thủ quy tắc **Expand $\rightarrow$ Migrate $\rightarrow$ Contract**.

---

## 3. Kiến trúc Mục tiêu (Target Architecture)

```text
                           [ End Users (Web Browser / Mobile App) ]
                                              │
                                              ▼
                    [ Cloudflare / AWS CloudFront (CDN + WAF + DDoS Guard) ]
                                              │
                                              ▼
                        [ L7 Application Load Balancer / Ingress ]
                         │                        │               │
        ┌────────────────┘                        │               └────────────────┐
        ▼                                         ▼                                ▼
[ Read API Workload ]                   [ Write API Workload ]            [ Realtime Gateway ]
(Scale theo RPS/CPU)                    (Scale theo Transaction)          (Scale theo WS Count)
(Spring Boot 4 + Virtual Threads)       (Spring Boot 4 + Virtual Threads) (STOMP Broker Relay / Centrifugo)
        │                                         │                                │
        ├──────────────────┬──────────────────────┴───────────────┬────────────────┤
        │                  │                                      │                │
        ▼                  ▼                                      ▼                ▼
[ PgBouncer Pooler ] [ Redis Security Cluster ]         [ Redis Cache Cluster ] [ Message Broker ]
(Transaction Mode)   (NoEviction, TLS, ACL)             (AllKeys-LRU, TLS, ACL) (RabbitMQ / Streams)
        │                  │                                      │                │
        ▼                  │                                      │                ▼
[ PostgreSQL Primary ]     │                                      │         [ Worker Workload ]
  ├── WAL Archiving (S3)   │                                      │         (Outbox poller, Email,
  └── Read Replicas (x2) ──┘                                      │          Push Notification,
        ▲                                                         │          Reconciliation)
        └─────────────────────────────────────────────────────────┘
```

---

## 4. Bảng Chốt Quyết Định Công Nghệ (Definitive Technology Stack)

| Thành phần | Lựa chọn chốt cứng | Rationale & Cấu hình |
| :--- | :--- | :--- |
| **Java Runtime** | **Java 21 + Spring Boot 4.x** | Bật `spring.threads.virtual.enabled=true`. Xử lý I/O blocking (JDBC/Redis) nhẹ nhàng với platform threads tối thiểu. |
| **Connection Pooler** | **PgBouncer** | Cấu hình `pool_mode = transaction`, `max_client_conn = 5000`, `default_pool_size = 50`. Backend HikariCP set `maximum-pool-size = 15`. |
| **Object Storage** | **S3-compatible (AWS S3 / MinIO / Cloudflare R2)** | Upload trực tiếp bằng Presigned URL; backend chỉ validate metadata và lưu checksum. |
| **Redis Security** | **Redis HA / Cluster (noeviction)** | Chứa: Token Blacklist, Auth Version, OTP, Sliding-Window Rate Limit, Chat Session Presence. |
| **Redis Cache** | **Redis Cluster (volatile-lru)** | Chứa: Availability slot status, Stadium details, Forum feeds. |
| **Rate Limiter** | **Redis Sliding-Window Log (Lua Atomic)** | Đếm timestamp chính xác trong rolling window (1 phút, 1 giờ), tự dọn dẹp key cũ. |
| **Event Broker** | **RabbitMQ (hoặc Redis Streams)** | RabbitMQ làm STOMP relay backplane cho WebSocket + xử lý Outbox events nhẹ nhàng. |
| **Realtime Gateway** | **Spring STOMP Relay $\rightarrow$ RabbitMQ** | Giai đoạn 1-2 dùng Spring STOMP Relay plugin sang RabbitMQ. Giai đoạn 3 chuyển WebSocket sang Centrifugo nếu vượt 100k kết nối. |

---

## 5. Chi tiết Thiết kế Kỹ thuật theo Từng Phase

### Phase 1: Nền tảng Dữ liệu & Phi trạng thái (Data Foundation & Stateless Storage)
*Hiện trạng: File đang lưu local tại `/app/storage` ([LocalFileStorageService.java](file:///c:/project/football-booking/backend/src/main/java/com/footballbooking/storage/LocalFileStorageService.java)), Postgres chạy đơn node không pooler.*

1. **Chuyển đổi Storage:**
   - Tạo `S3FileStorageService` thay thế `LocalFileStorageService`.
   - Client upload: `POST /api/files/presigned-upload-url` $\rightarrow$ Backend cấp Signed URL có TTL 5 phút $\rightarrow$ Client đẩy thẳng lên S3 $\rightarrow$ Client gửi metadata về backend xác nhận.
   - Serve file công khai (ảnh sân, avatar) qua CDN domain (`https://cdn.footballbooking.com/...`).
2. **PostgreSQL HA & PgBouncer:**
   - Triển khai 1 Primary + 1 Standby Sync (hoặc Managed AWS RDS Multi-AZ / Cloud SQL).
   - Thiết lập PgBouncer phía trước Postgres:
     - Chế độ `pool_mode = transaction`.
     - Trong ứng dụng: Cấu hình Hibernate không dùng prepared statement cache của PgBouncer hoặc set connection pooling tương thích (`server_reset_query = DISCARD ALL`).
3. **Chuẩn hóa Reverse Proxy Headers:**
   - Bật `server.forward-headers-strategy=native` trong Spring Boot.
   - Chỉ định `server.tomcat.remote-ip-header=X-Forwarded-For` và cấu hình dải CIDR của Ingress/Load Balancer trong `trusted-proxies`. Khắc phục triệt để lỗi giả mạo IP tại [LoginRateLimitFilter.java](file:///c:/project/football-booking/backend/src/main/java/com/footballbooking/config/security/LoginRateLimitFilter.java).

---

### Phase 2: Redis Security, Auth Versioning & OTP An toàn
*Hiện trạng: JWT stateless không thể revoke ([TokenService.java](file:///c:/project/football-booking/backend/src/main/java/com/footballbooking/auth/application/TokenService.java)); OTP lưu DB Postgres.*

1. **Migration `V26__add_auth_version.sql`:**
   ```sql
   ALTER TABLE users ADD COLUMN auth_version INT NOT NULL DEFAULT 1;
   CREATE INDEX idx_users_id_auth_version ON users(id, auth_version);
   ```
2. **JWT Claims & Distributed Revocation:**
   - Token claims bổ sung: `auth_version: 1`, `jti: <UUID>`.
   - **Xác thực Request (Fast-path):**
     1. Kiểm tra JWT signature & expiry cục bộ (0ms network).
     2. Đọc `auth_version` của user từ Redis Cache (`auth:version:{userId}`, TTL 1h, load từ DB nếu miss). Nếu `token.auth_version < cached.auth_version` $\rightarrow$ Reject 401.
     3. Đọc Redis Blacklist `auth:revoked:jti:{jti}` (chỉ tồn tại khi user Logout đơn lẻ). Nếu key tồn tại $\rightarrow$ Reject 401.
   - **Logout:** Ghi `jti` vào Redis với TTL = thời gian sống còn lại của Access Token.
   - **Đổi mật khẩu / Logout All:** `UPDATE users SET auth_version = auth_version + 1 WHERE id = :userId` và xoá key cache `auth:version:{userId}`. Mọi token cũ trên toàn bộ thiết bị lập tức bị từ chối.
   - **Chính sách Fail-closed:** Nếu Redis Security sập kết nối, auth validator từ chối request và trả HTTP 503 để đảm bảo an toàn tuyệt đối.
3. **OTP Bảo mật cao:**
   - Key Redis: `auth:otp:{hmac_sha256(email, pepper)}`.
   - Value: `{"hash": "<argon2id/bcrypt>", "attempts": 0, "expiresAt": ...}`.
   - Request & Verify thực thi bằng Lua script atomic (ngăn race condition thử brute-force song song).

---

### Phase 3: Distributed Rate Limiting (Sliding-Window Lua)
*Hiện trạng: [LoginRateLimitFilter.java](file:///c:/project/football-booking/backend/src/main/java/com/footballbooking/config/security/LoginRateLimitFilter.java) và [ActivityRateLimitService.java](file:///c:/project/football-booking/backend/src/main/java/com/footballbooking/common/ratelimit/ActivityRateLimitService.java) dùng ConcurrentHashMap.*

1. **Thuật toán Sliding-Window Log bằng Redis Sorted Set (ZSET):**
   - Không dùng Fixed-Window để tránh request bùng nổ ở ranh giới phút.
   - Script Lua thực thi atomic:
     ```lua
     local key = KEYS[1]
     local now = tonumber(ARGV[1])
     local window = tonumber(ARGV[2])
     local limit = tonumber(ARGV[3])
     local clearBefore = now - window

     redis.call('ZREMRANGEBYSCORE', key, 0, clearBefore)
     local currentRequests = redis.call('ZCARD', key)
     if currentRequests < limit then
         redis.call('ZADD', key, now, now)
         redis.call('EXPIRE', key, math.ceil(window / 1000))
         return 1
     else
         return 0
     end
     ```
2. **Cấu hình Policy:**
   - **Login Endpoint:** Giới hạn kép:
     - Theo Client IP thực tế: `ratelimit:ip:{ip}` (Tối đa 30 req/phút).
     - Theo Tài khoản (HMAC Email): `ratelimit:account:{hmacEmail}` (Tối đa 5 req/phút). Chống tấn công phân tán (Distributed Brute-force).
   - **Activity Actions (Post, Comment, Chat):** `ratelimit:user:{userId}:{action}` theo đúng policy trong [ActivityRateLimitAction.java](file:///c:/project/football-booking/backend/src/main/java/com/footballbooking/common/ratelimit/ActivityRateLimitAction.java).

---

### Phase 4: Availability Caching & Chống Nghẽn Tranh Chấp Sân Hot
*Hiện trạng: [FieldAvailabilityService.java](file:///c:/project/football-booking/backend/src/main/java/com/footballbooking/booking/application/FieldAvailabilityService.java) query trực tiếp Postgres.*

1. **Field Availability Cache-Aside:**
   - Key: `cache:availability:field:{fieldId}:date:{yyyy-MM-dd}`.
   - Payload: Bitmask hoặc JSON danh sách slot đã đặt / đang rảnh. TTL = 300 giây.
   - **Cache Invalidation (Event-driven):** Dùng Spring `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` lắng nghe các sự kiện:
     - `BookingCreatedEvent`, `BookingStatusChangedEvent`.
     - `OperatingHoursUpdatedEvent`, `SlotOverrideUpdatedEvent`.
     $\rightarrow$ Gửi lệnh `DEL cache:availability:field:{fieldId}:*` lên Redis Cache Cluster.
2. **Cơ chế Chống Nghẽn Tranh Chấp Sân Hot (Pre-lock Throttling):**
   - *Ngăn chặn thảm hoạ Connection Pool Exhaustion khi 100 người cùng bấm đặt 1 slot:*
   ```text
   Client Request -> Backend
     │
     ├── 1. Lấy Redis Atomic Lock: "lock:slot:{fieldId}:{date}:{slotTemplateId}" (TTL = 3s)
     │      ├── Thất bại: Trả về HTTP 409 ngay lập tức ("Khung giờ này đang có giao dịch xử lý, vui lòng thử lại sau 3s")
     │      └── Thành công: Đi tiếp bước 2
     │
     ├── 2. Mở Transaction PostgreSQL
     │      ├── SELECT * FROM fields WHERE id = :id FOR UPDATE;
     │      ├── Kiểm tra Conflict Overlap trong DB
     │      ├── INSERT INTO bookings ...
     │      └── COMMIT Transaction
     │
     └── 3. Giải phóng Redis Lock
   ```
   - Cơ chế này chặn 95% request dư thừa không cho chạm vào DB, bảo toàn connection pool cho các chức năng khác.

---

### Phase 5: Transactional Outbox & Background Workers
*Hiện trạng: [NotificationService.java](file:///c:/project/football-booking/backend/src/main/java/com/footballbooking/notification/application/NotificationService.java) và [PaymentService.java](file:///c:/project/football-booking/backend/src/main/java/com/footballbooking/payment/application/PaymentService.java) chạy đồng bộ trong request thread.*

1. **Migration `V27__create_outbox_events.sql`:**
   ```sql
   CREATE TABLE outbox_events (
       id UUID PRIMARY KEY,
       aggregate_type VARCHAR(64) NOT NULL,
       aggregate_id VARCHAR(64) NOT NULL,
       event_type VARCHAR(128) NOT NULL,
       payload JSONB NOT NULL,
       created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
       processed_at TIMESTAMP WITH TIME ZONE,
       retry_count INT NOT NULL DEFAULT 0,
       error_message TEXT
   );
   CREATE INDEX idx_outbox_pending ON outbox_events (created_at) WHERE processed_at IS NULL;
   ```
2. **Quy trình Dispatcher an toàn & hiệu năng cao:**
   - Tại các Service nghiệp vụ: Khi tạo đơn đặt sân hoặc thanh toán, ghi bản ghi domain và ghi `outbox_events` trong **cùng một transaction**.
   - **Worker Dispatcher:** Dùng tiến trình worker chạy scheduled với query batching:
     ```sql
     SELECT id, payload FROM outbox_events 
     WHERE processed_at IS NULL AND retry_count < 5 
     ORDER BY created_at ASC 
     LIMIT 100 
     FOR UPDATE SKIP LOCKED;
     ```
   - Publish event vào RabbitMQ / Redis Streams. Khi thành công, đánh dấu `processed_at = NOW()`.
   - Side-effects (Gửi mail hoá đơn, gửi Push Notification, cập nhật chỉ số sân) được Worker tiêu thụ độc lập. API response trả về cho user trong < 100ms.

---

### Phase 6: Realtime Scale (WebSocket Backplane & Presence)
*Hiện trạng: WebSocket dùng SimpleBroker in-memory, Presence dùng ConcurrentHashMap ([ChatPresenceService.java](file:///c:/project/football-booking/backend/src/main/java/com/footballbooking/chat/application/ChatPresenceService.java)).*

1. **Phân tán Presence bằng Redis Sorted Set (ZSET):**
   ```text
   Key: chat:presence:user:{userId}  -> ZSET (Member: {sessionId}, Score: {timestamp_expiry})
   Key: chat:presence:active:{sessionId} -> STRING ({conversationId}, TTL: 60s)
   ```
   - Client gửi Heartbeat định kỳ 20s. Lua script gọi `ZADD` cập nhật expiry và loại bỏ các session đã timeout (`ZREMRANGEBYSCORE`).
   - Kiểm tra user online: `ZCARD chat:presence:user:{userId} > 0`.
2. **WebSocket External STOMP Relay:**
   - Trong [ChatWebSocketConfig.java](file:///c:/project/football-booking/backend/src/main/java/com/footballbooking/chat/websocket/ChatWebSocketConfig.java), thay `enableSimpleBroker` bằng:
     ```java
     registry.enableStompBrokerRelay("/queue", "/topic")
             .setRelayHost(properties.rabbitHost())
             .setRelayPort(properties.rabbitPort())
             .setClientLogin(...)
             .setSystemLogin(...);
     ```
   - Khi có nhiều pod backend, RabbitMQ đóng vai trò Message Backplane: Pod A gửi tin nhắn tới `/user/{userId}/queue/messages`, RabbitMQ sẽ định tuyến chính xác tới Pod B nơi user đang kết nối WebSocket.

---

### Phase 7: Kubernetes Deployment & Autoscaling
Tách source code monolith thành các Deployment Workload độc lập trong Kubernetes:

1. **`api-read` Deployment:** Phục vụ `/api/fields/**`, `/api/stadiums/**`, `/api/community/**`. Autoscaling dựa trên HTTP Request Per Second (RPS) và Target Response Time.
2. **`api-write` Deployment:** Phục vụ `/api/bookings/**`, `/api/payments/**`, `/api/auth/**`. Giới hạn replica để bảo vệ PostgreSQL primary; scale dựa trên CPU/Memory.
3. **`realtime-gateway` Deployment:** Phục vụ `/ws/**`. Cấu hình resource giới hạn RAM/File descriptors cao (65.536 FDs). Bật cơ chế **Graceful Shutdown & WebSocket Drain** (30s) khi deploy phiên bản mới để tránh Reconnect Storm.
4. **`async-worker` Deployment:** Phục vụ Outbox dispatcher, email sender, notification consumer. Autoscaling dựa trên Queue Lag (độ trễ hàng đợi).

---

## 6. Lộ Trình Triển Khai Thực Chiến (3-Stage Execution Roadmap)

Để đảm bảo tính khả thi thực tế tối đa, dự án không triển khai dàn trải mà chia làm **3 giai đoạn rõ rệt** với tiêu chí nghiệm thu bằng công cụ kiểm thử **k6**:

```mermaid
timeline
    title Lộ trình 3 Giai đoạn Triển khai Thực chiến
    Giai đoạn 1 (Tuần 1 - 2) : Loại bỏ Local State : S3 Storage & CDN : PgBouncer Connection Pool : Auth Versioning V26 : Fix Proxy Header
    Giai đoạn 2 (Tuần 3 - 4) : Caching & Asynchronous : Redis Sliding-Window Rate Limiter : Field Availability Cache-Aside : Pre-lock Hot Field Throttling : Transactional Outbox Worker
    Giai đoạn 3 (Tuần 5 - 6) : Realtime & Production Scale : RabbitMQ STOMP Relay : ZSET Redis Presence : K8s Multi-workload HPA : k6 Load & Chaos Testing
```

### Stage 1: Triệt tiêu Local State & Củng cố An toàn Dữ liệu (Tuần 1 - Tuần 2)
- **Mục tiêu tải:** Đảm bảo hệ thống chạy mượt mà 2 node backend song song không lỗi trạng thái.
- **Hạng mục thực hiện:**
  1. Thay `LocalFileStorageService` bằng S3 SDK (hỗ trợ Presigned Upload).
  2. Bật PgBouncer trước Postgres; thiết lập thông số HikariCP.
  3. Chạy migration `V26__add_auth_version.sql` và kích hoạt JWT revocation kiểm tra qua Redis.
  4. Fix `server.forward-headers-strategy` để nhận diện IP người dùng chính xác.
- **Nghiệm thu:**
  - Chạy 2 pod backend đằng sau Nginx. User upload avatar thành công trên S3.
  - User đổi mật khẩu tại node A $\rightarrow$ request tiếp theo gửi tới node B bị chặn 401 ngay lập tức.

### Stage 2: Caching, Chống Nghẽn & Xử lý Bất đồng bộ (Tuần 3 - Tuần 4)
- **Mục tiêu tải:** Chịu tải **10.000 – 20.000 RPS** đọc và **500 RPS** đặt sân.
- **Hạng mục thực hiện:**
  1. Viết `FieldAvailabilityCacheService` (Cache-Aside + Invalidation qua Application Event).
  2. Áp dụng Redis Lua Sliding-Window Rate Limiting cho Login và User Actions.
  3. Cài đặt Pre-lock Throttling cho booking slot.
  4. Tạo bảng `outbox_events` và Background Worker xử lý email/thông báo.
- **Nghiệm thu:**
  - Dùng **k6** bắn 500 requests đồng thời vào cùng 1 slot sân: Chỉ đúng 1 booking được tạo, các request khác nhận mã 409 nhanh chóng trong < 50ms mà DB connection pool không bị nghẽn.
  - Sau khi đặt sân, email được gửi ngầm qua Outbox Worker; latency endpoint booking duy trì p95 < 120ms.

### Stage 3: Phân tán Realtime & Chứng nhận Tải Cao (Tuần 5 - Tuần 6)
- **Mục tiêu tải:** Chứng nhận khả năng chịu tải **100.000+ WebSocket Connections** và tự động co giãn.
- **Hạng mục thực hiện:**
  1. Cấu hình RabbitMQ STOMP Relay cho `ChatWebSocketConfig`.
  2. Chuyển đổi Presence sang Redis ZSET.
  3. Thiết lập Helm chart / Kubernetes manifests cho 4 workload tách biệt (`read`, `write`, `realtime`, `worker`).
  4. Thiết lập kịch bản Chaos Test (kill pod ngẫu nhiên, ngắt mạng Redis standby).
- **Nghiệm thu:**
  - Chạy script mô phỏng 50.000 WebSocket clients kết nối rải đều trên các pod: chat giữa 2 user ở 2 pod khác nhau có độ trễ < 50ms.
  - Kill một pod realtime: Session tự động failover và reconnect không làm gián đoạn hệ thống.

---

## 7. Kịch Bản Kiểm Thử Tải Mẫu với k6 (Load & Chaos Testing Suite)

File kịch bản k6 mẫu để nghiệm thu tại Stage 2 (`tests/load/booking-conflict.js`):

```javascript
import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  scenarios: {
    hot_slot_contention: {
      executor: 'per-vu-iterations',
      vus: 100, // 100 người dùng đồng thời
      iterations: 1,
      maxDuration: '10s',
    },
  },
};

export default function () {
  const payload = JSON.stringify({
    fieldId: 1,
    bookingDate: '2026-10-15',
    slotTemplateId: 5,
  });

  const params = {
    headers: {
      'Content-Type': 'application/json',
      'Authorization': `Bearer ${__ENV.TEST_TOKEN}`,
    },
  };

  const res = http.post('http://localhost:8080/api/bookings', payload, params);
  
  check(res, {
    'Status is 201 or 409 (No 500 allowed)': (r) => r.status === 201 || r.status === 409,
    'Latency under 250ms': (r) => r.timings.duration < 250,
  });
}
```

---

## 8. Go-Live Production Readiness Checklist

- [ ] **Data Safety:** PostgreSQL HA đã kích hoạt streaming replication và test kịch bản tự động failover trong 30 giây.
- [ ] **Connection Pooling:** PgBouncer hoạt động ở transaction mode; test connection pool không bị leak dưới tải 10.000 RPS.
- [ ] **Stateless Storage:** 100% upload (avatar, sân, hóa đơn, chat files) chạy qua S3-compatible storage; thư mục `/app/storage` đã bị loại bỏ khỏi container image.
- [ ] **Security & Auth:** JWT Auth Versioning và JTI Blacklist hoạt động cross-node; cơ chế fail-closed được xác thực khi ngắt kết nối Redis Security.
- [ ] **Rate Limiting:** IP spoofing test hoàn tất (header giả mạo `X-Forwarded-For` bị chặn từ mạng ngoài).
- [ ] **Hot Spot Protection:** Cơ chế Redis Pre-lock đã kích hoạt; DB không xuất hiện deadlock hoặc lock wait timeout khi có flash crowd.
- [ ] **Outbox & Messaging:** Bảng outbox không bị ứ đọng; Worker có dead-letter queue (DLQ) và alert khi retry thất bại quá 5 lần.
- [ ] **WebSocket Multi-node:** Broadcast tin nhắn hoạt động chính xác qua RabbitMQ relay giữa các pod khác nhau.
- [ ] **Observability:** Prometheus + Grafana dashboard đã hiển thị đầy đủ p95/p99 latency, DB active connections, Redis cache hit/miss ratio, và JVM Virtual Thread metrics.
- [ ] **Rollback Plan:** Mọi migration database đều có rollback script và tuân thủ nguyên tắc backward-compatibility.
