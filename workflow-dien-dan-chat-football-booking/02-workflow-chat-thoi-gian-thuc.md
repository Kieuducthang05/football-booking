# Workflow chi tiết – Chat thời gian thực giữa người dùng và chủ sân

## 1. Mục tiêu chức năng

Xây dựng hệ thống chat trực tiếp một-một để:

- Customer có thể chat với Owner từ trang chi tiết sân.
- Customer, Owner, Owner Staff và Admin có thể chat với tài khoản hợp lệ khác khi được phép.
- Tin nhắn được lưu bền vững trong PostgreSQL.
- Người nhận nhận sự kiện gần như tức thời qua WebSocket.
- Có danh sách conversation, lịch sử, chưa đọc, đã đọc, đang nhập và trạng thái online.
- Có thể gửi hình ảnh hoặc tệp.
- Có chặn người dùng và báo cáo tin nhắn.

MVP chỉ triển khai chat trực tiếp một-một. Chat nhóm và gọi thoại/video để phase sau.

---

## 2. Kiến trúc đề xuất

### 2.1. REST + WebSocket hybrid

Dùng REST cho các thao tác cần lưu dữ liệu:

```text
Tạo conversation
Lấy conversation
Lấy lịch sử messages
Gửi message
Sửa/thu hồi message
Đánh dấu đã đọc
Upload attachment
```

Dùng WebSocket/STOMP để đẩy event:

```text
MESSAGE_CREATED
MESSAGE_UPDATED
MESSAGE_DELETED
CONVERSATION_UPDATED
READ_UPDATED
TYPING_STARTED
TYPING_STOPPED
PRESENCE_CHANGED
```

Lợi ích:

- REST dễ retry và idempotent.
- Database là nguồn dữ liệu chuẩn.
- WebSocket chỉ làm kênh realtime.
- Khi reconnect, client gọi REST để bắt kịp dữ liệu bị bỏ lỡ.

### 2.2. Luồng tổng quát

```mermaid
flowchart TD
    A[Người dùng đăng nhập] --> B[ChatProvider kết nối WebSocket]
    B --> C[Subscribe user queue]
    A --> D[Mở danh sách chat]
    D --> E[GET conversations]
    E --> F[Chọn conversation]
    F --> G[GET message history]
    G --> H[PATCH mark read]
    H --> I[Nhập và gửi message]
    I --> J[POST message qua REST]
    J --> K[Backend lưu PostgreSQL]
    K --> L[Backend push event qua WebSocket]
    L --> M[Cả sender và recipient cập nhật UI]
```

---

## 3. Điểm bắt đầu cuộc trò chuyện

### 3.1. Từ trang chi tiết sân

Thêm nút:

```text
Chat với chủ sân
```

Workflow:

```text
Customer mở stadium detail
→ lấy owner public summary từ response hoặc endpoint riêng
→ nhấn Chat với chủ sân
→ POST /api/chat/conversations/direct với otherUserId = ownerId
→ backend trả conversation cũ nếu đã tồn tại, nếu không tạo mới
→ frontend điều hướng /messages/{conversationId}
```

Không cho user chat với chính mình.

### 3.2. Từ bài viết cộng đồng

Menu tác giả bài:

```text
Nhắn tin
```

Áp dụng cùng API direct conversation.

### 3.3. Từ danh sách người dùng tìm kiếm

MVP có thể hỗ trợ endpoint tìm người dùng công khai tối thiểu:

```http
GET /api/chat/users?query={name}&page=0&size=20
```

Response chỉ chứa:

```text
id
fullName
avatarUrl
role
```

Không trả email, phone hoặc dữ liệu riêng tư.

---

## 4. Workflow chi tiết

### 4.1. Tạo hoặc mở conversation trực tiếp

```mermaid
sequenceDiagram
    participant U as User A
    participant FE as React
    participant API as Chat API
    participant DB as PostgreSQL

    U->>FE: Nhấn Nhắn tin với User B
    FE->>API: POST /api/chat/conversations/direct
    API->>API: Kiểm tra A và B ACTIVE, không bị block
    API->>DB: Tìm direct_key min(A,B):max(A,B)
    alt Đã tồn tại
        DB-->>API: Conversation hiện có
    else Chưa tồn tại
        API->>DB: Tạo conversation và 2 members
        DB-->>API: Conversation mới
    end
    API-->>FE: ConversationResponse
    FE-->>U: Mở trang messages/{id}
```

`direct_key` đảm bảo không tạo hai conversation một-một giữa cùng cặp user.

### 4.2. Gửi tin nhắn

```mermaid
sequenceDiagram
    participant S as Sender
    participant FE as React
    participant API as REST API
    participant DB as PostgreSQL
    participant WS as WebSocket
    participant R as Recipient

    S->>FE: Gửi nội dung
    FE->>FE: Tạo clientMessageId UUID và optimistic message
    FE->>API: POST /conversations/{id}/messages
    API->>API: Validate membership, block, rate limit
    API->>DB: Insert message theo clientMessageId
    API->>DB: Update last_message và unread_count
    DB-->>API: Message chính thức
    API->>WS: Push MESSAGE_CREATED cho 2 user
    API-->>FE: MessageResponse
    WS-->>R: MESSAGE_CREATED
    FE->>FE: Thay optimistic message bằng message server
```

Nếu request bị retry với cùng `clientMessageId`, backend phải trả message cũ thay vì tạo bản ghi mới.

### 4.3. Nhận tin nhắn

```text
ChatProvider nhận MESSAGE_CREATED
→ kiểm tra message đã có trong cache chưa
→ nếu chưa có, thêm vào cache conversation tương ứng
→ cập nhật lastMessage ở conversation list
→ nếu conversation đang mở và cửa sổ đang focus, gọi mark read
→ nếu không đang mở, tăng unread count theo dữ liệu server
```

Không tự cộng unread chỉ bằng client logic nếu event đã chứa unread count chuẩn của server.

### 4.4. Đánh dấu đã đọc

```text
User mở conversation hoặc nhìn tới message mới nhất
→ PATCH /api/chat/conversations/{id}/read
→ backend cập nhật last_read_message_id và unread_count = 0
→ push READ_UPDATED cho cả hai thành viên
→ sender thấy trạng thái Đã xem
```

MVP có thể hiển thị `Đã xem` trên tin nhắn cuối cùng do mình gửi.

### 4.5. Đang nhập

```text
User bắt đầu nhập
→ throttle event tối đa một lần mỗi 2 giây
→ WebSocket SEND /app/chat.typing
→ backend kiểm tra membership
→ gửi TYPING_STARTED tới thành viên còn lại
→ client recipient tự hết hiệu lực sau 5 giây nếu không có event mới
→ khi gửi hoặc xóa hết nội dung, gửi TYPING_STOPPED
```

Typing là dữ liệu tạm thời, không lưu database.

### 4.6. Online/offline

- User online khi có ít nhất một WebSocket session đã xác thực.
- Một user có thể mở nhiều tab; chỉ offline khi toàn bộ session đã disconnect.
- Presence lưu in-memory cho một backend instance.
- Khi scale nhiều instance, chuyển presence sang Redis hoặc dịch vụ tương đương.
- Chỉ gửi presence cho user có conversation chung, không broadcast toàn hệ thống.

### 4.7. Gửi attachment

```text
Chọn file
→ POST /api/files?purpose=CHAT_ATTACHMENT
→ nhận fileId
→ POST message với attachmentFileIds
→ backend kiểm tra file thuộc sender, TEMPORARY, đúng purpose
→ attach vào message
→ file chuyển ATTACHED
→ người nhận tải file qua endpoint có authorization conversation membership
```

Không truyền file binary qua STOMP trong MVP.

### 4.8. Chặn người dùng

```text
User A chặn User B
→ tạo user_block A→B
→ B không thể gửi message mới cho A
→ A cũng không gửi được cho B cho đến khi unblock, để quy tắc rõ ràng
→ WebSocket typing/presence giữa hai người bị dừng
→ conversation cũ vẫn có thể xem nhưng composer bị khóa
```

### 4.9. Báo cáo tin nhắn

```text
Menu message
→ Báo cáo
→ chọn lý do
→ POST /api/content-reports targetType=MESSAGE
→ Admin xem message, conversation context tối thiểu và xử lý
```

Admin không được tùy ý đọc toàn bộ chat chỉ vì là Admin. Chỉ tải context liên quan khi có report hợp lệ hoặc quy trình quản trị được ghi audit.

---

## 5. Thiết kế database

Các tên migration giả định forum và safety đã dùng tới `V16`.

### 5.1. Bảng `chat_conversations`

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `id` | BIGSERIAL | Primary key |
| `type` | VARCHAR(20) | MVP: `DIRECT` |
| `direct_key` | VARCHAR(100) | `minUserId:maxUserId`, unique |
| `created_by` | BIGINT | FK users |
| `last_message_id` | BIGINT | Nullable, FK message thêm sau |
| `last_message_at` | TIMESTAMPTZ | Phục vụ sort |
| `created_at` | TIMESTAMPTZ | Not null |
| `updated_at` | TIMESTAMPTZ | Not null |
| `version` | BIGINT | Optimistic lock |

Ràng buộc:

```text
UNIQUE(direct_key)
type = DIRECT trong MVP
direct_key không rỗng
```

Index:

```sql
CREATE INDEX idx_chat_conversations_last_message
    ON chat_conversations (last_message_at DESC NULLS LAST, id DESC);
```

### 5.2. Bảng `chat_conversation_members`

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `conversation_id` | BIGINT | FK conversation |
| `user_id` | BIGINT | FK users |
| `joined_at` | TIMESTAMPTZ | Not null |
| `last_read_message_id` | BIGINT | Nullable |
| `last_read_at` | TIMESTAMPTZ | Nullable |
| `unread_count` | INTEGER | Denormalized |
| `muted_at` | TIMESTAMPTZ | Nullable |
| `archived_at` | TIMESTAMPTZ | Nullable |
| `deleted_at` | TIMESTAMPTZ | Chỉ ẩn bên user |
| `version` | BIGINT | Optimistic lock |

Ràng buộc:

```text
PRIMARY KEY(conversation_id, user_id)
unread_count >= 0
DIRECT conversation phải có đúng hai member – kiểm tra service/trigger nếu cần
```

Index:

```sql
CREATE INDEX idx_chat_members_user
    ON chat_conversation_members (user_id, conversation_id)
    WHERE deleted_at IS NULL;
```

### 5.3. Bảng `chat_messages`

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `id` | BIGSERIAL | Primary key |
| `conversation_id` | BIGINT | FK conversation |
| `sender_id` | BIGINT | FK users |
| `client_message_id` | UUID | Idempotency key |
| `type` | VARCHAR(20) | `TEXT`, `IMAGE`, `FILE`, `MIXED`, `SYSTEM` |
| `content` | VARCHAR(4000) | Nullable nếu có attachment |
| `reply_to_message_id` | BIGINT | MVP+ |
| `status` | VARCHAR(20) | `ACTIVE`, `DELETED_FOR_EVERYONE` |
| `edited_at` | TIMESTAMPTZ | Nullable |
| `created_at` | TIMESTAMPTZ | Not null |
| `deleted_at` | TIMESTAMPTZ | Nullable |
| `version` | BIGINT | Optimistic lock |

Ràng buộc:

```text
UNIQUE(sender_id, client_message_id)
content không quá 4000 ký tự
content không rỗng OR có attachment
sender phải là conversation member – kiểm tra service
```

Index cho lịch sử cursor:

```sql
CREATE INDEX idx_chat_messages_conversation
    ON chat_messages (conversation_id, created_at DESC, id DESC);
```

### 5.4. Bảng `chat_message_attachments`

| Cột | Kiểu |
|---|---|
| `message_id` | BIGINT |
| `file_id` | BIGINT |
| `position` | SMALLINT |

Ràng buộc:

```text
PRIMARY KEY(message_id, file_id)
UNIQUE(message_id, position)
Tối đa 5 attachment/message trong MVP
```

### 5.5. Bảng `user_blocks`

Dùng chung cho community và chat:

```text
blocker_id
blocked_id
created_at
PRIMARY KEY(blocker_id, blocked_id)
CHECK(blocker_id <> blocked_id)
```

Nếu A chặn B, mọi gửi tin mới giữa A và B bị cấm, bất kể hướng.

### 5.6. Có cần bảng read receipt riêng không?

Với direct chat, `last_read_message_id` trên member là đủ cho MVP:

- Ít dữ liệu hơn.
- Biết tất cả message có ID <= last_read đã được đọc.
- Dễ hiển thị read receipt cho người gửi.

Khi làm group chat, có thể vẫn dùng member-level last read hoặc bổ sung delivery table nếu yêu cầu chi tiết hơn.

---

## 6. Backend module

### 6.1. Cấu trúc thư mục

```text
chat/
├── api/
│   ├── ChatConversationController.java
│   ├── ChatMessageController.java
│   ├── ChatUserSearchController.java
│   ├── CreateDirectConversationRequest.java
│   ├── SendMessageRequest.java
│   ├── UpdateMessageRequest.java
│   ├── ConversationResponse.java
│   ├── MessageResponse.java
│   └── ReadStateResponse.java
├── application/
│   ├── ChatConversationService.java
│   ├── ChatMessageService.java
│   ├── ChatReadService.java
│   ├── ChatEventPublisher.java
│   ├── ChatPresenceService.java
│   └── ChatTypingService.java
├── domain/
│   ├── ChatConversation.java
│   ├── ChatConversationMember.java
│   ├── ChatMessage.java
│   ├── ConversationType.java
│   ├── MessageType.java
│   └── MessageStatus.java
├── infrastructure/
│   ├── ChatConversationRepository.java
│   ├── ChatMessageRepository.java
│   ├── ChatQueryRepository.java
│   └── ChatWebSocketEventPublisher.java
└── websocket/
    ├── ChatWebSocketConfig.java
    ├── JwtStompAuthenticationInterceptor.java
    ├── ChatMessageAuthorizationInterceptor.java
    ├── ChatWebSocketController.java
    ├── ChatWebSocketEvent.java
    └── WebSocketSessionEventListener.java
```

---

## 7. REST API

### 7.1. User search

```http
GET /api/chat/users?query={text}&page=0&size=20
```

Quy tắc:

- Query tối thiểu 2 ký tự.
- Không trả current user.
- Chỉ trả user `ACTIVE`.
- Không trả user đã chặn lẫn nhau.
- Chỉ trả public summary.

### 7.2. Conversation

```http
POST /api/chat/conversations/direct
GET  /api/chat/conversations?cursor={cursor}&size=20
GET  /api/chat/conversations/{conversationId}
PATCH /api/chat/conversations/{conversationId}/read
PATCH /api/chat/conversations/{conversationId}/mute
PATCH /api/chat/conversations/{conversationId}/archive
```

Request tạo direct conversation:

```json
{
  "otherUserId": 22,
  "context": {
    "type": "STADIUM",
    "id": 15
  }
}
```

`context` dùng để frontend biết cuộc chat được mở từ sân nào; MVP có thể không lưu hoặc lưu metadata JSONB có kiểm soát. Không dùng context để bỏ qua authorization.

`ConversationResponse`:

```json
{
  "id": 10,
  "type": "DIRECT",
  "otherParticipant": {
    "id": 22,
    "fullName": "Chủ sân Minh Anh",
    "avatarUrl": null,
    "role": "OWNER",
    "online": true
  },
  "lastMessage": {
    "id": 98,
    "preview": "Sân còn trống lúc 19h...",
    "senderId": 22,
    "createdAt": "..."
  },
  "unreadCount": 2,
  "muted": false,
  "updatedAt": "..."
}
```

### 7.3. Message history

```http
GET /api/chat/conversations/{conversationId}/messages?before={cursor}&size=30
```

Lịch sử trả theo thứ tự thời gian phù hợp UI. Có thể query descending để lấy hiệu quả rồi đảo list trước khi response.

### 7.4. Gửi message

```http
POST /api/chat/conversations/{conversationId}/messages
```

Request:

```json
{
  "clientMessageId": "6c9d8a96-f418-4b7a-bd4d-3d6c654ee708",
  "content": "Sân còn trống lúc 19h không ạ?",
  "attachmentFileIds": []
}
```

Validation:

- `clientMessageId` bắt buộc UUID.
- Content trim, tối đa 4000 ký tự.
- Tối đa 5 attachments.
- Phải có content hoặc attachment.
- Sender là member.
- Recipient còn `ACTIVE`.
- Hai bên không block nhau.
- Rate limit chưa vượt.

Transaction:

1. Tìm existing message theo sender + clientMessageId.
2. Nếu có, trả existing response.
3. Lock conversation hoặc member row cần thiết.
4. Insert message.
5. Attach files và chuyển `ATTACHED`.
6. Update conversation last message/time.
7. Tăng unread count người nhận.
8. Commit.
9. Sau commit, push WebSocket event.

Không push event trước khi transaction commit.

### 7.5. Sửa và thu hồi

```http
PATCH  /api/chat/messages/{messageId}
DELETE /api/chat/messages/{messageId}
```

Quy tắc đề xuất:

- Chỉ sender được sửa/thu hồi.
- Chỉ message `ACTIVE`.
- Chỉ sửa text, không thay attachment trong MVP.
- Cho sửa trong 15 phút đầu hoặc bỏ giới hạn nếu muốn đơn giản; quy tắc phải cấu hình rõ.
- Delete là `DELETED_FOR_EVERYONE`, giữ row và thay content hiển thị thành `Tin nhắn đã được thu hồi`.
- Push event update/delete tới cả hai user.

### 7.6. Read state

```http
PATCH /api/chat/conversations/{conversationId}/read
```

Request tùy chọn:

```json
{
  "lastReadMessageId": 105
}
```

Backend không cho đánh dấu message thuộc conversation khác hoặc message tương lai. Có thể mặc định message mới nhất nếu request không truyền ID.

---

## 8. WebSocket/STOMP

### 8.1. Dependency backend

Thêm WebSocket starter phù hợp Spring Boot hiện tại vào `pom.xml`.

Frontend thêm STOMP client. Có thể dùng native WebSocket; SockJS chỉ thêm nếu thực sự cần fallback.

### 8.2. Endpoint và destination

```text
Handshake endpoint: /ws
Application prefix: /app
User destination prefix: /user
Simple broker destination: /queue
```

Client subscribe:

```text
/user/queue/chat-events
/user/queue/chat-errors
```

Client send ephemeral event:

```text
/app/chat.typing
/app/chat.presence
```

Không cho client subscribe trực tiếp vào `/topic/conversations/{id}` trong MVP. User destinations giúp giảm nguy cơ nghe conversation không thuộc về mình.

### 8.3. Xác thực JWT

Vì ứng dụng hiện dùng JWT stateless:

1. Frontend truyền `Authorization: Bearer <access-token>` trong STOMP CONNECT headers.
2. `JwtStompAuthenticationInterceptor` xử lý frame CONNECT.
3. Dùng cùng `JwtDecoder` và logic kiểm tra user database như REST.
4. Gọi `accessor.setUser(authentication)`.
5. Từ chối token hết hạn, sai issuer, sai type hoặc user không ACTIVE.

Không gửi token bằng query parameter URL vì có thể bị ghi vào log.

### 8.4. Authorization message

- CONNECT chỉ cho token hợp lệ.
- SEND `/app/chat.typing` phải authenticated.
- Payload phải chứa conversationId.
- Service kiểm tra current user là member conversation.
- Client không được tự đặt senderId.
- SUBSCRIBE chỉ cho `/user/queue/**` cần thiết.
- Từ chối SUBSCRIBE wildcard hoặc destination không cho phép.

### 8.5. Event envelope

```json
{
  "eventId": "uuid",
  "type": "MESSAGE_CREATED",
  "occurredAt": "2026-07-28T03:00:00Z",
  "conversationId": 10,
  "payload": {}
}
```

`eventId` giúp frontend tránh áp dụng event trùng.

Các type:

```text
MESSAGE_CREATED
MESSAGE_UPDATED
MESSAGE_DELETED
READ_UPDATED
TYPING_STARTED
TYPING_STOPPED
PRESENCE_CHANGED
CONVERSATION_UPDATED
USER_BLOCKED
```

### 8.6. Heartbeat và reconnect

Frontend:

- Bật heartbeat.
- Reconnect với exponential backoff.
- Không tạo nhiều STOMP client khi component rerender.
- Sau reconnect:
  1. Subscribe lại.
  2. Invalidate conversation list.
  3. Refetch conversation đang mở.
  4. Gửi mark read nếu phù hợp.

WebSocket không đảm bảo frontend đã nhận mọi event trong lúc offline; REST sync là bắt buộc.

### 8.7. Scale production

Một instance:

```text
Spring simple broker + in-memory presence
```

Nhiều instance:

```text
External STOMP broker hoặc event broker
Shared presence store
Load balancer hỗ trợ WebSocket
Cơ chế broadcast user destinations giữa node
```

Không scale ngang chat bằng simple broker mà không thiết kế thêm, vì user có thể kết nối ở node khác.

---

## 9. Notification chat

Khi message được tạo:

```text
Nếu recipient online và đang mở conversation
→ chỉ push WebSocket, không tạo notification chưa đọc riêng

Nếu recipient offline hoặc không mở conversation
→ tạo notification CHAT_MESSAGE_RECEIVED
→ push notification count nếu có kênh realtime chung
```

Notification message chỉ chứa preview đã rút gọn, không chứa attachment private hoặc toàn bộ nội dung nhạy cảm.

Không gửi email cho từng tin nhắn.

---

## 10. Frontend module

### 10.1. Cấu trúc đề xuất

```text
frontend/src/features/chat/
├── api/
│   ├── chatConversationApi.ts
│   ├── chatMessageApi.ts
│   └── chatUserApi.ts
├── components/
│   ├── ChatLauncher.tsx
│   ├── ConversationList.tsx
│   ├── ConversationListItem.tsx
│   ├── ChatHeader.tsx
│   ├── MessageList.tsx
│   ├── MessageBubble.tsx
│   ├── MessageComposer.tsx
│   ├── AttachmentPicker.tsx
│   ├── TypingIndicator.tsx
│   ├── ReadReceipt.tsx
│   ├── PresenceBadge.tsx
│   └── ChatErrorBanner.tsx
├── context/
│   ├── ChatProvider.tsx
│   └── chatContext.ts
├── hooks/
│   ├── useChatSocket.ts
│   ├── useConversations.ts
│   ├── useMessages.ts
│   ├── useSendMessage.ts
│   ├── useTyping.ts
│   └── useMarkConversationRead.ts
├── pages/
│   ├── MessagesPage.tsx
│   └── ConversationPage.tsx
├── schemas/
│   └── messageSchemas.ts
├── services/
│   ├── stompClient.ts
│   └── chatEventRouter.ts
└── types/
    └── chat.ts
```

### 10.2. Vị trí `ChatProvider`

`ChatProvider` phải nằm trong vùng authenticated nhưng bao quanh cả layout customer và owner.

Mục tiêu:

- User nhận unread update khi đang ở bất kỳ trang nào.
- Không tạo lại kết nối khi chuyển từ `/fields` sang `/bookings`.
- Logout phải disconnect và xóa cache chat.
- Access token refresh phải reconnect an toàn nếu token đổi.

### 10.3. Route

```tsx
<Route path="/messages" element={<MessagesPage />} />
<Route path="/messages/:conversationId" element={<ConversationPage />} />
```

Cho phép role:

```text
CUSTOMER
OWNER
OWNER_STAFF
ADMIN
```

### 10.4. Desktop UI

```text
┌─────────────────────┬──────────────────────────────────┐
│ Conversation list   │ Chat header                      │
│ Search              ├──────────────────────────────────┤
│ Avatar / last msg   │ Message history                  │
│ Unread badge        │                                  │
│                     ├──────────────────────────────────┤
│                     │ Composer + attachment            │
└─────────────────────┴──────────────────────────────────┘
```

### 10.5. Mobile UI

- `/messages`: danh sách conversation.
- `/messages/:id`: toàn màn hình conversation.
- Có nút quay lại.
- Composer không bị bàn phím che.
- Message list giữ vị trí khi tải lịch sử cũ.

### 10.6. Optimistic message

Khi gửi:

```text
id tạm = clientMessageId
status = SENDING
```

Sau response/event:

```text
thay bằng server ID
status = SENT
```

Nếu lỗi:

```text
status = FAILED
hiển thị nút Thử lại
retry giữ nguyên clientMessageId
```

Dedupe theo:

```text
server message ID
hoặc senderId + clientMessageId
```

### 10.7. Infinite history

- Lần đầu lấy 30 message mới nhất.
- Khi scroll lên đầu, tải trang cũ bằng `beforeCursor`.
- Sau prepend phải giữ nguyên vị trí scroll, không nhảy.
- Khi user đang ở cuối và message mới tới, tự scroll xuống.
- Nếu user đang đọc đoạn cũ, hiển thị nút `Tin nhắn mới` thay vì ép scroll.

### 10.8. Typing

- Không gửi event mỗi keystroke.
- Throttle 2 giây.
- Auto stop sau 5 giây.
- Không hiển thị typing từ chính mình.
- Không lưu React Query cache lâu dài.

### 10.9. Unread badge

Hiển thị:

- Tổng unread trên icon chat toàn app.
- Unread từng conversation.
- Reset theo response server sau mark read.

Không tự reset chỉ vì route được mở; cần gọi API mark read thành công.

---

## 11. React Query và state

Query keys:

```text
['chat', 'conversations']
['chat', 'conversation', conversationId]
['chat', 'messages', conversationId]
['chat', 'users', query]
['chat', 'unread-total']
```

WebSocket event router:

```text
MESSAGE_CREATED
→ patch messages cache
→ patch conversation lastMessage/unread

READ_UPDATED
→ patch member read state

MESSAGE_UPDATED/DELETED
→ replace message in all relevant caches

CONVERSATION_UPDATED
→ reorder conversation list
```

Không để WebSocket component gọi API trực tiếp lung tung. Nên tập trung xử lý event trong một service/hook.

---

## 12. Bảo mật và riêng tư

### 12.1. Quyền conversation

Mọi API nhận `conversationId` phải kiểm tra current user là member.

Không dùng kiểu:

```text
findById(conversationId) rồi trả thẳng
```

Nên query:

```text
findOwnedConversationForUser(conversationId, currentUserId)
```

### 12.2. Attachment

- Chỉ member conversation tải được.
- Link file không phải URL public vĩnh viễn.
- `Content-Disposition` phù hợp.
- Chặn file thực thi nguy hiểm.
- MVP cho phép ảnh và các loại tài liệu an toàn được cấu hình.
- Có thể ép tải xuống đối với file không phải ảnh.

### 12.3. Logging

Không log:

- Nội dung message đầy đủ.
- Token.
- File content.
- Email/phone không cần thiết.

Log nên có:

```text
requestId
eventId
conversationId
messageId
senderId
result/errorCode
```

### 12.4. Rate limit đề xuất

| Hành động | Giới hạn ban đầu |
|---|---:|
| Tạo conversation | 30/giờ/user |
| Gửi message | 60/phút/user |
| Typing event | Server nhận tối đa 1/giây/conversation/user |
| Upload attachment | 30/giờ/user |
| User search | 30/phút/user |
| Report message | 10/ngày/user |

### 12.5. Message content

- Plain text.
- Escape khi render.
- Không tự tải preview URL từ server trong MVP để tránh SSRF.
- Link trong text có thể render thành link an toàn ở frontend với `rel="noopener noreferrer"`.

---

## 13. Test backend

### 13.1. Conversation

- [ ] Tạo direct conversation thành công.
- [ ] Gọi lại với cùng cặp user trả conversation cũ.
- [ ] Hai request đồng thời không tạo hai conversation.
- [ ] Không chat với chính mình.
- [ ] Không chat với user BLOCKED/DELETED.
- [ ] Không chat khi hai bên có block.
- [ ] User ngoài conversation không đọc được.

### 13.2. Message

- [ ] Member gửi text thành công.
- [ ] Non-member bị 403/404 phù hợp.
- [ ] Message rỗng bị từ chối.
- [ ] Quá 4000 ký tự bị từ chối.
- [ ] Retry cùng clientMessageId không tạo trùng.
- [ ] Attachment của user khác bị từ chối.
- [ ] Message update last_message đúng.
- [ ] Unread người nhận tăng đúng một lần.
- [ ] Sender unread không tăng.
- [ ] Message event chỉ push sau commit.

### 13.3. Read state

- [ ] Mark read đặt unread về 0.
- [ ] Không mark message conversation khác.
- [ ] Mark read cũ hơn không làm lùi last_read.
- [ ] READ_UPDATED gửi đúng hai user.

### 13.4. Edit/delete

- [ ] Chỉ sender được sửa/thu hồi.
- [ ] Quá giới hạn thời gian bị từ chối nếu có quy tắc.
- [ ] Delete giữ row và trả placeholder.
- [ ] Event update/delete đúng.

### 13.5. WebSocket

- [ ] CONNECT token hợp lệ thành công.
- [ ] Token hết hạn/sai type bị từ chối.
- [ ] User bị block không connect được.
- [ ] Destination ngoài allowlist bị từ chối.
- [ ] Typing cho conversation không thuộc user bị từ chối.
- [ ] User destination không rò event sang user khác.
- [ ] Disconnect nhiều tab chỉ offline khi tab cuối đóng.

### 13.6. Block/report

- [ ] Block ngăn message mới hai chiều.
- [ ] Unblock cho phép gửi lại.
- [ ] Report message tạo đúng context.
- [ ] Admin access report có audit.

---

## 14. Test frontend

- [ ] ChatProvider chỉ tạo một connection.
- [ ] Logout disconnect WebSocket.
- [ ] Reconnect sau mất mạng.
- [ ] Reconnect refetch message bị bỏ lỡ.
- [ ] Conversation list reorder khi có message mới.
- [ ] Optimistic message đổi sang server message.
- [ ] Retry không tạo message lặp.
- [ ] Unread badge cập nhật đúng khi conversation đang mở/đóng.
- [ ] Mark read chỉ reset sau API thành công.
- [ ] Typing throttle và auto-timeout.
- [ ] Scroll history giữ vị trí khi prepend.
- [ ] User không thuộc conversation được điều hướng sang forbidden/not found.
- [ ] Attachment upload progress và retry hoạt động.
- [ ] Block làm khóa composer.
- [ ] Mobile layout sử dụng được.

---

## 15. Cấu hình và deployment

### 15.1. Backend config đề xuất

```yaml
app:
  chat:
    message-max-length: ${CHAT_MESSAGE_MAX_LENGTH:4000}
    max-attachments: ${CHAT_MAX_ATTACHMENTS:5}
    edit-window: ${CHAT_EDIT_WINDOW:15m}
    typing-expiry: ${CHAT_TYPING_EXPIRY:5s}
    presence-enabled: ${CHAT_PRESENCE_ENABLED:true}
    websocket:
      allowed-origins: ${CHAT_WS_ALLOWED_ORIGINS:${CORS_ALLOWED_ORIGINS}}
      heartbeat-send: ${CHAT_WS_HEARTBEAT_SEND:10s}
      heartbeat-receive: ${CHAT_WS_HEARTBEAT_RECEIVE:10s}
```

Dùng `@ConfigurationProperties`, không đọc env trực tiếp trong service.

### 15.2. Reverse proxy

Proxy production phải hỗ trợ WebSocket upgrade cho `/ws`.

Cần kiểm tra:

- `Upgrade` và `Connection` headers.
- Timeout kết nối dài.
- HTTPS/WSS.
- Origin allowlist.
- Kích thước frame/message.

### 15.3. Health và metrics

Theo dõi tối thiểu:

```text
active WebSocket sessions
connected users
message send success/failure
message persistence latency
WebSocket event delivery errors
reconnect rate
conversation/message API latency
stored file cleanup failures
```

Không đưa message content vào metric label.

---

## 16. Chia phase thực hiện

### Phase C0 – Shared foundation

- [ ] Hoàn thiện stored file module.
- [ ] Hoàn thiện user block/report.
- [ ] Thêm cursor pagination.
- [ ] Bổ sung notification type.

### Phase C1 – Database chat

- [ ] Migration conversation/member/message/attachment.
- [ ] Entity và repository.
- [ ] Unique direct key.
- [ ] Idempotency unique key.
- [ ] Query conversation list và message cursor.

### Phase C2 – REST chat

- [ ] User search.
- [ ] Create/find direct conversation.
- [ ] Conversation list/detail.
- [ ] Send message.
- [ ] Message history.
- [ ] Mark read.
- [ ] Edit/delete.
- [ ] Integration tests.

### Phase C3 – WebSocket

- [ ] Dependency và config.
- [ ] JWT CONNECT interceptor.
- [ ] Message authorization.
- [ ] User event destinations.
- [ ] Typing/presence.
- [ ] Session event handling.
- [ ] WebSocket tests.

### Phase C4 – Frontend core

- [ ] ChatProvider và STOMP service.
- [ ] Conversation list.
- [ ] Conversation page.
- [ ] Send/receive optimistic messages.
- [ ] Unread/read receipt.
- [ ] Reconnect sync.

### Phase C5 – Attachments và safety

- [ ] Attachment picker/upload.
- [ ] File authorization.
- [ ] Block/unblock.
- [ ] Report message.
- [ ] Notification fallback.

### Phase C6 – Hardening

- [ ] Rate limit.
- [ ] Multi-tab presence.
- [ ] Load/reconnect tests.
- [ ] Reverse proxy configuration.
- [ ] Documentation và observability.

---

## 17. Definition of Done

- [ ] Mỗi cặp user chỉ có một direct conversation.
- [ ] User không thể truy cập chat không thuộc về mình.
- [ ] Gửi message retry không tạo trùng.
- [ ] Tin nhắn được lưu trước khi push realtime.
- [ ] Mất WebSocket không làm mất khả năng gửi hoặc đồng bộ.
- [ ] Reconnect lấy lại message bị lỡ.
- [ ] Unread/read state chính xác.
- [ ] Attachment private không bị truy cập bằng ID đoán được.
- [ ] Block ngăn tin nhắn và event typing/presence.
- [ ] JWT WebSocket được xác thực và kiểm tra user ACTIVE.
- [ ] Destination được allowlist.
- [ ] Admin chỉ xem context chat qua quy trình report có audit.
- [ ] Backend tests, frontend tests và build đều đạt.

---

## 18. Prompt thực hiện với Codex

```text
Đọc toàn bộ repository và workflow 02-workflow-chat-thoi-gian-thuc.md trước khi sửa.
Xây chat direct một-một theo kiến trúc REST + PostgreSQL là nguồn chuẩn, WebSocket/STOMP chỉ đẩy event realtime.
Không gửi file binary qua WebSocket.
Dùng clientMessageId để gửi message idempotent.
Mọi API conversation/message phải kiểm tra current user là member.
Xác thực JWT ở STOMP CONNECT bằng ChannelInterceptor; không đặt token trong query URL.
Dùng user destinations thay vì public topic conversation.
Chia thành commit: database/domain, REST API, WebSocket auth/events, frontend provider/list/messages, attachments/safety, tests/deployment.
Sau mỗi phase chạy test liên quan. Không bỏ qua reconnect, multi-tab, unread counter, block, file authorization và event-after-commit.
```
