# Lộ trình tổng thể – Diễn đàn cộng đồng và Chat thời gian thực

## 1. Mục tiêu

Bổ sung cho dự án Football Booking hai nhóm chức năng xã hội:

1. **Diễn đàn cộng đồng**
   - Đăng bài viết.
   - Đính kèm hình ảnh.
   - Thả cảm xúc.
   - Bình luận và trả lời bình luận.
   - Chia sẻ bài viết trong hệ thống hoặc sao chép liên kết.
   - Báo cáo nội dung và kiểm duyệt bởi Admin.

2. **Chat giữa các tài khoản**
   - Customer, Owner và Owner Staff có thể trò chuyện trực tiếp với nhau.
   - Khách hàng có thể mở cuộc trò chuyện từ trang chi tiết sân.
   - Tin nhắn hiển thị gần như tức thời.
   - Có lịch sử tin nhắn, trạng thái chưa đọc/đã đọc, đang nhập và online.
   - Hỗ trợ hình ảnh hoặc tệp đính kèm.
   - Có chặn người dùng, báo cáo tin nhắn và kiểm duyệt khi cần.

Mục tiêu không phải sao chép toàn bộ Facebook ngay từ đầu. Phiên bản đầu cần ổn định, an toàn và phù hợp với kiến trúc modular monolith hiện tại.

---

## 2. Hiện trạng dự án liên quan

Dự án hiện có:

- Backend Java 21, Spring Boot, Spring Security, JWT, JPA, PostgreSQL và Flyway.
- Frontend React, TypeScript, React Router, React Query, Axios, React Hook Form và Zod.
- Các role: `CUSTOMER`, `OWNER`, `OWNER_STAFF`, `ADMIN`.
- Module thông báo đã tồn tại và có thể mở rộng bằng event.
- Cơ chế phân trang dạng `PageResponse` đã tồn tại.
- Chưa có module upload tệp dùng chung.
- Chưa có WebSocket/STOMP.
- Chưa có khái niệm chặn người dùng hoặc báo cáo nội dung dùng chung.

Hai tính năng mới nên được xây dựng thành các module độc lập:

```text
backend/src/main/java/com/footballbooking/community
backend/src/main/java/com/footballbooking/chat
backend/src/main/java/com/footballbooking/file
backend/src/main/java/com/footballbooking/safety

frontend/src/features/community
frontend/src/features/chat
```

---

## 3. Quyết định kiến trúc quan trọng

### 3.1. Dùng REST làm nguồn dữ liệu chính

REST API chịu trách nhiệm:

- Tạo, sửa, xóa bài viết.
- Thả cảm xúc, bình luận, chia sẻ.
- Tạo hoặc tìm cuộc trò chuyện.
- Gửi, sửa, xóa tin nhắn.
- Lấy lịch sử bài viết và tin nhắn.
- Đánh dấu đã đọc.

PostgreSQL là nguồn dữ liệu chuẩn cuối cùng.

### 3.2. Dùng WebSocket để đẩy sự kiện chat

WebSocket không thay thế database và REST. Nó được dùng để đẩy các sự kiện:

- Tin nhắn mới.
- Tin nhắn đã sửa hoặc bị xóa.
- Cập nhật đã đọc.
- Đang nhập.
- Trạng thái online/offline.
- Cập nhật danh sách cuộc trò chuyện.

Cách kết hợp này dễ phục hồi sau mất mạng: frontend chỉ cần gọi lại REST để đồng bộ lịch sử.

### 3.3. Dùng module tệp chung

Không nên xây ba cơ chế lưu file khác nhau cho:

- Minh chứng đăng ký chủ sân.
- Ảnh bài viết.
- Tệp đính kèm chat.

Nên tạo module `file` hoặc `storage` dùng chung với bảng `stored_files` và `FileStorageService`.

### 3.4. Dùng cursor pagination cho feed và tin nhắn

Feed và lịch sử chat thay đổi liên tục. Phân trang theo số trang dễ bị trùng hoặc bỏ sót bản ghi khi dữ liệu mới xuất hiện.

Nên thêm:

```java
CursorPageResponse<T>
```

Ví dụ response:

```json
{
  "content": [],
  "nextCursor": "...",
  "hasNext": true
}
```

Cursor nên mã hóa ít nhất:

```text
createdAt + id
```

### 3.5. Dùng soft delete

Bài viết, bình luận và tin nhắn không nên bị xóa vật lý ngay lập tức. Cần giữ thông tin tối thiểu để:

- Duy trì quan hệ với bài chia sẻ hoặc bình luận trả lời.
- Điều tra báo cáo vi phạm.
- Tránh lỗi tham chiếu.

---

## 4. Phạm vi MVP

### 4.1. Diễn đàn MVP

Bao gồm:

- Feed theo thời gian mới nhất.
- Bài viết dạng văn bản và tối đa 10 hình ảnh.
- Sửa và xóa bài của chính mình.
- Sáu loại cảm xúc: `LIKE`, `LOVE`, `HAHA`, `WOW`, `SAD`, `ANGRY`.
- Mỗi người dùng chỉ có một cảm xúc trên một bài viết.
- Bình luận và trả lời bình luận một cấp.
- Chia sẻ bài viết trong hệ thống kèm nội dung riêng.
- Sao chép liên kết bài viết.
- Thông báo khi có bình luận, trả lời hoặc chia sẻ.
- Báo cáo bài viết/bình luận.
- Admin ẩn hoặc khôi phục nội dung.

Chưa làm trong MVP:

- Bạn bè, theo dõi, nhóm riêng.
- Story, livestream, marketplace.
- Video lớn và transcoding.
- Thuật toán đề xuất phức tạp.
- Hashtag trending.

### 4.2. Chat MVP

Bao gồm:

- Chat trực tiếp một-một.
- Tạo hoặc mở lại cuộc trò chuyện cũ.
- Gửi tin nhắn văn bản.
- Gửi ảnh hoặc tệp.
- Danh sách cuộc trò chuyện sắp xếp theo tin nhắn cuối.
- Số tin nhắn chưa đọc.
- Trạng thái đã đọc.
- Đang nhập.
- Online/offline cơ bản.
- Sửa hoặc thu hồi tin nhắn của chính mình theo quy tắc.
- Chặn người dùng.
- Báo cáo tin nhắn.

Chưa làm trong MVP:

- Chat nhóm.
- Cuộc gọi thoại/video.
- Mã hóa đầu-cuối.
- Tin nhắn tự hủy.
- Đồng bộ đa thiết bị phức tạp.

---

## 5. Thứ tự triển khai bắt buộc

```mermaid
flowchart TD
    A[Kiểm tra nhánh và migration mới nhất] --> B[Hạ tầng file dùng chung]
    B --> C[Cursor pagination và safety dùng chung]
    C --> D[Database diễn đàn]
    D --> E[Backend diễn đàn]
    E --> F[Frontend diễn đàn]
    F --> G[Kiểm duyệt và test diễn đàn]
    G --> H[Database chat]
    H --> I[REST API chat]
    I --> J[WebSocket và xác thực]
    J --> K[Frontend chat]
    K --> L[Test reconnect, unread, security]
    L --> M[Production hardening]
```

Không nên làm giao diện chat trước khi hoàn thiện:

- Bảng conversation/message.
- API lịch sử.
- Quy tắc thành viên cuộc trò chuyện.
- Xác thực WebSocket.

---

## 6. Migration đề xuất

Dự án hiện tại kết thúc ở `V12`. Nếu workflow đăng ký chủ sân mở rộng dùng `V13`, thứ tự tiếp theo nên là:

```text
V14__create_shared_files.sql
V15__create_community_forum.sql
V16__create_social_safety.sql
V17__create_direct_chat.sql
V18__extend_notifications_for_social_features.sql
```

Nếu `V13` chưa được tạo, phải đổi lại số migration theo file mới nhất trên nhánh. Tuyệt đối không sửa migration đã chạy trên database dùng chung.

---

## 7. Hạ tầng dùng chung

### 7.1. Module file

Cấu trúc backend:

```text
file/
├── api
├── application
├── domain
└── infrastructure
```

Các thành phần:

```text
StoredFile
StoredFilePurpose
StoredFileStatus
FileStorageService
LocalFileStorageService
StoredFileRepository
FileController
FileAccessService
TemporaryFileCleanupJob
```

Các purpose:

```text
OWNER_EVIDENCE
POST_MEDIA
CHAT_ATTACHMENT
AVATAR
```

Yêu cầu:

- Tên lưu thật phải là UUID, không dùng tên do người dùng gửi.
- Kiểm tra MIME thực tế, phần mở rộng và dung lượng.
- Lưu SHA-256 checksum nếu cần chống trùng hoặc điều tra.
- Tệp mới upload ở trạng thái `TEMPORARY`.
- Khi gắn vào bài viết/tin nhắn thì chuyển thành `ATTACHED`.
- Tệp tạm hết hạn phải được dọn tự động.
- Quyền tải file phải được kiểm tra theo purpose và đối tượng sở hữu.

### 7.2. Module safety

Cấu trúc:

```text
safety/
├── api
├── application
├── domain
└── infrastructure
```

Chức năng dùng chung:

- Chặn và bỏ chặn người dùng.
- Báo cáo bài viết, bình luận hoặc tin nhắn.
- Admin xem hàng đợi báo cáo.
- Admin xử lý báo cáo và lưu audit log.

### 7.3. Notification

Bổ sung các loại:

```text
POST_COMMENTED
COMMENT_REPLIED
POST_SHARED
POST_REACTED
CHAT_MESSAGE_RECEIVED
CONTENT_REPORT_RESOLVED
```

Quy tắc:

- Không thông báo khi người dùng tương tác với nội dung của chính mình.
- Không gửi một notification cho mỗi lần đổi cảm xúc liên tục.
- Tin nhắn chat chỉ tạo notification khi người nhận offline hoặc không đang mở đúng conversation.
- Notification chat không nên gửi email mặc định.

---

## 8. Phân quyền tổng quát

| Hành động | CUSTOMER | OWNER | OWNER_STAFF | ADMIN |
|---|---:|---:|---:|---:|
| Xem feed | Có | Có | Có | Có |
| Đăng bài | Có | Có | Có | Có |
| Sửa/xóa bài của mình | Có | Có | Có | Có |
| Tương tác và bình luận | Có | Có | Có | Có |
| Báo cáo nội dung | Có | Có | Có | Có |
| Chat trực tiếp | Có | Có | Có | Có |
| Chặn người dùng | Có | Có | Có | Có |
| Ẩn/khôi phục nội dung | Không | Không | Không | Có |
| Xử lý báo cáo | Không | Không | Không | Có |

Điều kiện chung:

- User phải `ACTIVE`.
- User bị `BLOCKED` hoặc `DELETED` không được tạo nội dung hay kết nối WebSocket.
- Chỉ tác giả được sửa nội dung của mình.
- Admin thực hiện kiểm duyệt phải ghi `admin_audit_logs`.

---

## 9. Route frontend đề xuất

```text
/community
/community/posts/:postId
/messages
/messages/:conversationId
/admin/content-reports
/admin/community
```

Nên đặt `ChatProvider` tại vùng bao quanh toàn bộ route đã đăng nhập để Customer và Owner đều nhận sự kiện chat, kể cả khi đang ở trang booking hoặc quản lý sân.

---

## 10. Definition of Done tổng thể

Hai module chỉ được coi là hoàn thành khi:

- [ ] Flyway chạy được trên database mới và database đã có V12/V13.
- [ ] Backend compile và toàn bộ integration test đạt.
- [ ] Frontend `npm run build` và `npm test` đạt.
- [ ] Không thể sửa/xóa nội dung của user khác.
- [ ] Không thể đọc conversation mà mình không tham gia.
- [ ] WebSocket từ token không hợp lệ bị từ chối.
- [ ] Tệp private không thể tải bằng cách đoán ID.
- [ ] Reaction, share và gửi tin nhắn có tính idempotent.
- [ ] Mất mạng và kết nối lại không làm mất tin nhắn.
- [ ] Unread count không âm và không tăng lặp.
- [ ] Admin moderation có audit log.
- [ ] Nội dung hiển thị được escape, không render HTML tùy ý.
- [ ] Có rate limit cho đăng bài, bình luận và gửi tin nhắn.
- [ ] Có tài liệu API và biến môi trường mới.

---

## 11. Thứ tự commit khuyến nghị

```text
feat(file): add shared stored-file infrastructure
feat(safety): add user blocking and content reports
feat(community): add forum database and domain
feat(community): add post reaction comment and share APIs
feat(frontend): add community feed and composer
feat(frontend): add comments reactions sharing and reporting
feat(admin): add community moderation
feat(chat): add direct conversation and message persistence
feat(chat): add WebSocket authentication and chat events
feat(frontend): add conversations and real-time messaging
feat(chat): add attachments read receipts typing and presence
 test: add social feature integration and security tests
 docs: document community and chat deployment
```

---

## 12. Kết quả mong đợi sau cùng

Người dùng có thể:

```text
Đăng nhập
→ mở Cộng đồng
→ đăng bài kèm ảnh
→ người khác thả cảm xúc, bình luận hoặc chia sẻ
→ nhận thông báo phù hợp
→ nhấn vào người dùng/chủ sân hoặc nút Chat với chủ sân
→ mở conversation
→ gửi tin nhắn gần như tức thời
→ xem trạng thái chưa đọc/đã đọc
→ chặn hoặc báo cáo khi cần
```

Admin có thể:

```text
Xem báo cáo
→ mở nội dung gốc
→ ẩn nội dung hoặc bác báo cáo
→ khóa tài khoản khi cần
→ ghi audit log
```
