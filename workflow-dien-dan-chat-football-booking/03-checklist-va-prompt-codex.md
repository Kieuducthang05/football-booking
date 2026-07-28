# Checklist triển khai và prompt Codex – Diễn đàn + Chat

## 1. Nguyên tắc chạy workflow

Không yêu cầu AI thực hiện toàn bộ hai chức năng trong một lần. Nên chia thành từng phase nhỏ để:

- Dễ review diff.
- Dễ chạy test.
- Dễ rollback.
- Giảm việc AI tự tạo API không khớp frontend.
- Tránh thay đổi nhiều migration cùng lúc.

Sau mỗi phase:

```text
1. Xem git diff.
2. Kiểm tra migration mới.
3. Chạy test backend liên quan.
4. Chạy frontend build/test nếu có sửa frontend.
5. Sửa lỗi trước khi chuyển phase.
6. Commit riêng.
```

---

## 2. Kiểm tra trước khi bắt đầu

- [ ] Tạo branch mới từ nhánh ổn định.
- [ ] `git status` sạch.
- [ ] Xác định migration cao nhất hiện tại.
- [ ] Xác định workflow đăng ký chủ sân mở rộng đã merge hay chưa.
- [ ] Database local chạy được.
- [ ] Backend test hiện tại không lỗi.
- [ ] Frontend build hiện tại không lỗi.
- [ ] Không đưa `node_modules`, `dist`, `target` vào commit.
- [ ] Có backup database local nếu chứa dữ liệu cần giữ.

Lệnh tham khảo trên PowerShell:

```powershell
cd C:\project\football-booking
git checkout -b feature/community-and-chat
git status

cd backend
mvn test

cd ..\frontend
npm ci
npm run build
npm test
```

---

## 3. Phase 0 – Hạ tầng file và safety dùng chung

### Mục tiêu

Tạo nền tảng không phụ thuộc riêng vào diễn đàn hoặc chat.

### Công việc

- [ ] Tạo `stored_files` migration.
- [ ] Tạo module `file`.
- [ ] Tạo upload/delete/content API.
- [ ] Tạo local storage implementation.
- [ ] Tạo cleanup temporary file.
- [ ] Tạo `CursorPageResponse`.
- [ ] Tạo `user_blocks`.
- [ ] Tạo `content_reports`.
- [ ] Tạo Admin report API cơ bản.
- [ ] Tạo test ownership và file authorization.

### Prompt Codex

```text
Đọc repository và các file workflow trong thư mục workflow-dien-dan-chat-football-booking.
Chỉ thực hiện Phase 0: shared file + cursor pagination + safety foundations.
Không tạo forum hoặc chat API trong phase này.
Tạo migration sau version cao nhất hiện tại, không sửa migration cũ.
File upload phải có TEMPORARY/ATTACHED/DELETED, purpose, uploader, storage key UUID, content type, size và expiry.
Tạo FileStorageService và LocalFileStorageService; business service không phụ thuộc đường dẫn local.
Tạo user_blocks và content_reports dùng chung.
Bổ sung integration tests cho upload ownership, delete temporary file, unauthorized file access và duplicate pending report.
Sau khi sửa, chạy backend tests và báo cáo file đã thay đổi, test đã chạy, vấn đề còn lại.
```

### Điều kiện qua phase

- [ ] Upload file hợp lệ thành công.
- [ ] User không truy cập file của user khác khi chưa attach vào đối tượng được phép.
- [ ] File tạm có thể xóa.
- [ ] Cleanup có test hoặc service rõ ràng.
- [ ] Cursor response được test encode/decode.
- [ ] Report và block có unique constraint phù hợp.

---

## 4. Phase 1 – Backend diễn đàn: database và post/feed

### Công việc

- [ ] Migration community post/media/reaction/comment.
- [ ] Entity và repository.
- [ ] Feed cursor query.
- [ ] Create/update/delete post.
- [ ] Post detail.
- [ ] Attach media transaction.
- [ ] Ownership/security tests.

### Prompt Codex

```text
Chỉ thực hiện Phase 1 backend diễn đàn theo 01-workflow-dien-dan.md.
Tạo migration community sau migration mới nhất.
Tạo module community theo api/application/domain/infrastructure hiện có.
Triển khai post create/update/delete, post detail và feed cursor mới nhất trước.
Bài phải có body hoặc media; tối đa 5000 ký tự và 10 media.
Chỉ attach stored file purpose POST_MEDIA, TEMPORARY và thuộc current user.
Delete là soft delete.
Feed không trả HIDDEN/DELETED và phải ổn định khi có bản ghi cùng created_at.
Không làm reaction/comment/share/frontend trong phase này.
Viết integration tests cho validation, ownership, media ownership, soft delete và cursor.
```

---

## 5. Phase 2 – Backend diễn đàn: reaction, comment, share, notification

### Công việc

- [ ] PUT/DELETE reaction idempotent.
- [ ] Comment và reply một cấp.
- [ ] Edit/delete comment.
- [ ] Share nội bộ.
- [ ] Counter transaction.
- [ ] Domain events và notification.
- [ ] Report target validation.

### Prompt Codex

```text
Chỉ thực hiện Phase 2 backend diễn đàn.
Dựa trên module community đã có, thêm reaction, comment/reply một cấp, share và notification events.
Reaction PUT phải idempotent; đổi reaction không tăng total; DELETE lặp không làm count âm.
Comment parent phải cùng post và không được là reply.
Share của share phải tham chiếu bài gốc.
Counter phải cập nhật trong transaction và an toàn khi request retry/concurrent.
Không notify khi actor chính là recipient.
Bổ sung integration tests cho mọi invariant và concurrency quan trọng.
Không sửa frontend trong phase này.
```

---

## 6. Phase 3 – Frontend diễn đàn

### Công việc

- [ ] Community routes.
- [ ] Feed infinite loading.
- [ ] Composer + upload progress.
- [ ] Post card + gallery.
- [ ] Reaction optimistic update.
- [ ] Comment/reply.
- [ ] Share modal.
- [ ] Report modal.
- [ ] Notification routing.

### Prompt Codex

```text
Chỉ thực hiện frontend diễn đàn theo API backend thực tế, không tự bịa endpoint.
Đọc DTO/controller backend trước khi tạo types và API client.
Tạo feature community với pages/components/hooks/api/types/schemas.
Thêm /community và /community/posts/:postId cho mọi role đã đăng nhập.
Composer hỗ trợ text + tối đa 10 ảnh, upload từng file và giữ draft khi post lỗi.
Reaction dùng optimistic update có snapshot và rollback, xử lý đúng đổi loại reaction.
Feed dùng cursor/infinite query, có loading/error/empty và không trùng post.
Không dùng dangerouslySetInnerHTML.
Viết component tests cho composer, reaction rollback, comment ownership và share/report modal.
Chạy npm run build và npm test.
```

---

## 7. Phase 4 – Admin moderation diễn đàn

### Công việc

- [ ] Danh sách report.
- [ ] Chi tiết target.
- [ ] Hide/restore post/comment.
- [ ] Resolve/reject report.
- [ ] Audit log.
- [ ] Notification tác giả.

### Prompt Codex

```text
Chỉ thực hiện moderation cho community.
Mọi endpoint dưới /api/admin phải yêu cầu ADMIN và ghi admin_audit_logs.
Admin dùng hide/restore, không dùng API delete của tác giả.
Frontend thêm trang /admin/content-reports và trạng thái loading/error/empty.
Không cho hiển thị dữ liệu chat ngoài context report.
Bổ sung test quyền ADMIN, audit bất biến và report resolution.
```

---

## 8. Phase 5 – Backend chat REST

### Công việc

- [ ] Migration conversation/member/message/attachment.
- [ ] Unique direct key.
- [ ] User search public summary.
- [ ] Create/find direct conversation.
- [ ] Conversation list cursor.
- [ ] Message history cursor.
- [ ] Send message idempotent.
- [ ] Mark read.
- [ ] Edit/delete.
- [ ] Block integration.

### Prompt Codex

```text
Chỉ thực hiện REST và persistence chat theo 02-workflow-chat-thoi-gian-thuc.md.
Chưa thêm WebSocket hoặc frontend.
Tạo direct conversation duy nhất bằng direct_key chuẩn hóa minId:maxId và unique constraint.
Mọi query conversation/message phải ràng buộc current user là member.
Gửi message dùng clientMessageId UUID và unique(sender_id, client_message_id) để retry không tạo trùng.
Lưu message, update last message và unread count trong một transaction.
File attachment phải thuộc sender, purpose CHAT_ATTACHMENT và TEMPORARY.
Mark read không được lùi last_read_message_id.
Tích hợp user block để chặn gửi hai chiều.
Viết integration tests, kể cả hai request tạo conversation đồng thời và retry send.
```

---

## 9. Phase 6 – WebSocket chat

### Công việc

- [ ] WebSocket dependency.
- [ ] STOMP endpoint.
- [ ] JWT CONNECT interceptor.
- [ ] Destination authorization.
- [ ] User queue events.
- [ ] Event after transaction commit.
- [ ] Typing.
- [ ] Presence multi-tab.
- [ ] Reconnect contract.

### Prompt Codex

```text
Chỉ thực hiện backend WebSocket/STOMP chat.
REST và database vẫn là nguồn dữ liệu chuẩn.
Xác thực access JWT từ STOMP CONNECT Authorization header bằng ChannelInterceptor và set authenticated Principal.
Không truyền token trong query string.
Chỉ cho subscribe các /user/queue/chat-events và /user/queue/chat-errors cần thiết.
Không dùng public topic theo conversation.
Typing/presence phải kiểm tra membership và block.
Message created/updated/deleted/read events chỉ gửi sau khi transaction commit.
Presence phải hỗ trợ nhiều tab: user offline khi session cuối disconnect.
Viết test token invalid, destination unauthorized, typing conversation không thuộc user và user event isolation.
```

---

## 10. Phase 7 – Frontend chat

### Công việc

- [ ] ChatProvider một connection.
- [ ] STOMP client lifecycle.
- [ ] Messages routes.
- [ ] Conversation list.
- [ ] Message history.
- [ ] Optimistic send/retry.
- [ ] WebSocket event router.
- [ ] Unread/read receipt.
- [ ] Typing/presence.
- [ ] Attachment upload.
- [ ] Mobile layout.

### Prompt Codex

```text
Chỉ thực hiện frontend chat theo API và WebSocket contract backend đang có.
Đặt ChatProvider trong vùng authenticated bao quanh customer/owner/admin layouts và đảm bảo chỉ có một connection.
Logout phải disconnect và clear chat cache.
Thêm /messages và /messages/:conversationId cho mọi role active.
Gửi message qua REST với clientMessageId và optimistic state SENDING/SENT/FAILED.
Dedupe response và WebSocket event theo serverId hoặc senderId+clientMessageId.
Reconnect phải resubscribe và refetch conversations/conversation đang mở.
Infinite history phải giữ scroll khi prepend.
Typing throttle, tự hết hạn, không lưu lâu trong React Query.
Viết tests cho connection lifecycle, retry không trùng, unread, reconnect và unauthorized conversation.
Chạy npm run build và npm test.
```

---

## 11. Phase 8 – Tích hợp từ sân và cộng đồng

### Công việc

- [ ] Stadium detail trả owner public ID hợp lệ.
- [ ] Nút Chat với chủ sân.
- [ ] Nút Nhắn tin từ author menu community.
- [ ] Deep link conversation.
- [ ] Notification chat route.

### Prompt Codex

```text
Chỉ thực hiện tích hợp entry points cho chat.
Ở stadium detail thêm nút Chat với chủ sân, dùng owner public userId từ API an toàn; không expose email/phone.
Ở community post author menu thêm Nhắn tin khi author không phải current user và không bị block.
Cả hai phải gọi create/find direct conversation rồi điều hướng /messages/{id}.
Không tạo conversation mới nếu đã có.
Bổ sung tests cho self-chat, blocked user và route navigation.
```

---

## 12. Phase 9 – Hardening và production

### Công việc

- [ ] Rate limit.
- [ ] File MIME/magic byte validation.
- [ ] Cleanup tệp tạm.
- [ ] WebSocket reverse proxy.
- [ ] WSS.
- [ ] Metrics.
- [ ] Log redaction.
- [ ] Load test.
- [ ] Backup/retention.

### Prompt Codex

```text
Review toàn bộ community và chat theo hai workflow.
Chỉ thực hiện hardening, test và tài liệu; không thêm tính năng mới.
Kiểm tra authorization, XSS, file access, SSRF, rate limit, idempotency, counters, reconnect, multi-tab presence và audit.
Thêm cấu hình qua ConfigurationProperties/env thay vì hard-code.
Cập nhật compose/proxy docs cho WebSocket Upgrade và WSS.
Không log token hoặc message body.
Chạy toàn bộ backend tests, frontend tests/build và ghi lại kết quả.
```

---

## 13. Checklist review diff sau mỗi phase

### Database

- [ ] Không sửa migration cũ.
- [ ] Có FK, unique, check constraint và index.
- [ ] Delete behavior rõ ràng.
- [ ] Timestamp dùng `TIMESTAMPTZ`.
- [ ] Counter không âm.
- [ ] Migration chạy trên database sạch.

### Backend

- [ ] Controller mỏng, logic ở service.
- [ ] Transaction boundary rõ.
- [ ] Current user lấy từ `CurrentUserProvider`.
- [ ] Không tin `userId/senderId` do client tự truyền.
- [ ] Ownership kiểm tra trong query/service.
- [ ] Error code nhất quán.
- [ ] Không trả dữ liệu riêng tư.
- [ ] Event chỉ publish đúng thời điểm.

### Frontend

- [ ] Types khớp API thực tế.
- [ ] Loading/error/empty đầy đủ.
- [ ] Mutation có disable/retry phù hợp.
- [ ] Optimistic update có rollback.
- [ ] Không render HTML không tin cậy.
- [ ] Cache update không gây trùng.
- [ ] Route guard đúng role.
- [ ] Mobile và accessibility cơ bản.

### Security

- [ ] User khác không đọc/sửa/xóa được.
- [ ] File private không public.
- [ ] JWT WebSocket hợp lệ.
- [ ] Không token query string.
- [ ] Không public topic rò chat.
- [ ] Rate limit có cấu hình.
- [ ] Report/moderation có audit.

---

## 14. Lệnh kiểm tra cuối cùng

Backend:

```powershell
cd backend
mvn clean test
mvn spring-boot:run
```

Frontend:

```powershell
cd frontend
npm ci
npm run build
npm test
npm run dev
```

Kiểm tra thủ công với ít nhất bốn tài khoản:

```text
Customer A
Customer B
Owner
Admin
```

Scenario bắt buộc:

```text
A đăng bài
B reaction/comment/share
A nhận notification
B chat với Owner từ stadium detail
Owner nhận message realtime
Owner đọc message
B thấy Đã xem
A chặn B
B không nhắn A được
B report bài/comment/message
Admin xử lý report và audit log được tạo
```

---

## 15. Điều kiện merge

- [ ] Không còn TODO quan trọng trong phạm vi workflow.
- [ ] Không có test bị disable để làm build xanh.
- [ ] Migration đã review.
- [ ] OpenAPI/API map được cập nhật.
- [ ] Toàn bộ test đạt.
- [ ] Không commit secret, upload thật hoặc file build.
- [ ] Diff được chia commit dễ review.
- [ ] Có hướng dẫn biến môi trường và reverse proxy WebSocket.
- [ ] Có rollback plan cho deployment.
