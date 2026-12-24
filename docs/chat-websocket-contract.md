# Hợp đồng WebSocket/STOMP cho chat

Tài liệu này mô tả contract realtime đang được backend và frontend sử dụng. REST API và
PostgreSQL luôn là nguồn dữ liệu chuẩn; WebSocket chỉ đẩy sự kiện để giao diện đồng bộ sớm hơn.

## Kết nối và xác thực

- Endpoint: `/ws`; local dùng `ws://localhost:8080/ws`, production dùng
  `wss://<api-domain>/ws`.
- Client dùng STOMP 1.1/1.2 trên WebSocket thuần, không dùng SockJS.
- Token chỉ được gửi trong native header của frame `CONNECT`:

```text
Authorization: Bearer <access-token>
```

- Không truyền token trong URL hoặc query string.
- Backend giải mã JWT tại `CONNECT`, đối chiếu role trong token với database và chỉ chấp nhận
  tài khoản còn `ACTIVE`.
- Header HTTP `Origin` phải thuộc `CHAT_WS_ALLOWED_ORIGINS`.
- Heartbeat mặc định hai chiều là 10 giây. Frontend reconnect theo exponential backoff từ
  1 đến 30 giây.

## Destination được phép

| Hướng | Destination | Payload |
|---|---|---|
| Subscribe | `/user/queue/chat-events` | `ChatWebSocketEvent` |
| Subscribe | `/user/queue/chat-errors` | `ChatSocketErrorResponse` |
| Send | `/app/chat.typing` | `{"conversationId": 42, "typing": true}` |
| Send | `/app/chat.presence` | `{"activeConversationId": 42}` hoặc `null` |

Allowlist là so khớp chính xác. Client không được subscribe public topic, wildcard queue hoặc
user queue của tài khoản khác. `typing` và `presence` đều kiểm tra membership; `typing` còn bị
từ chối nếu một trong hai người đã chặn người kia.

File binary không đi qua WebSocket. Client upload bằng `POST /api/files`, rồi gửi ID file trong
REST message API.

Quan hệ chặn áp dụng cho cả gửi mới và chỉnh sửa nội dung tin nhắn đang tồn tại:
REST trả `403 USER_INTERACTION_BLOCKED` nếu một trong hai người đã chặn người kia.
Chủ tin nhắn vẫn có thể thu hồi nội dung của mình trong thời hạn hiện có; thao tác này
không đưa nội dung mới tới người nhận. Giao diện ẩn chỉnh sửa khi bị chặn, nhưng backend
vẫn là nơi kiểm tra quyền quyết định.

## Event envelope

```json
{
  "eventId": "f9d67632-c5bc-4a1c-894f-bf5122a8d9ad",
  "type": "MESSAGE_CREATED",
  "occurredAt": "2026-07-28T14:00:00Z",
  "conversationId": 42,
  "payload": {}
}
```

`eventId` là UUID để client loại sự kiện lặp trong một phiên. `conversationId` có thể là
`null` với event presence.

| Type | Người nhận | Payload |
|---|---|---|
| `MESSAGE_CREATED` | Hai thành viên | `MessageResponse` |
| `MESSAGE_UPDATED` | Hai thành viên | `MessageResponse` |
| `MESSAGE_DELETED` | Hai thành viên | `MessageResponse`, status `DELETED_FOR_EVERYONE` |
| `CONVERSATION_UPDATED` | Hai thành viên | `ConversationResponse` được dựng riêng cho từng người |
| `READ_UPDATED` | Hai thành viên | `ReadStateResponse` |
| `TYPING_STARTED` | Thành viên còn lại | `ChatTypingPayload` |
| `TYPING_STOPPED` | Thành viên còn lại | `ChatTypingPayload` |
| `PRESENCE_CHANGED` | Các peer chưa bị block | `{"userId": 7, "online": true}` |
| `USER_BLOCKED` | Hai thành viên | `ChatBlockPayload`; `blocked=false` biểu thị unblock |

`MessageResponse.type` dùng đúng enum backend:

```text
TEXT | IMAGE | FILE | MIXED | SYSTEM
```

Các event message/read/conversation chỉ được publish sau khi transaction database commit.
Payload conversation được cá nhân hóa nên unread, mute, archive và hướng block không bị dùng
chung giữa hai tài khoản.

## Error queue

Lỗi nghiệp vụ từ send destination trả về:

```json
{
  "code": "USER_INTERACTION_BLOCKED",
  "message": "Interaction is unavailable because one user has blocked the other"
}
```

Lỗi không dự kiến được rút gọn thành `CHAT_EVENT_REJECTED`; backend không gửi stack trace,
token hoặc nội dung riêng tư cho client.

## Phục hồi sau mất mạng

Khi kết nối lại, frontend phải:

1. Subscribe lại hai user queue.
2. Refetch danh sách conversation, unread tổng và conversation đang mở.
3. Lấy message history bằng cursor để bù các event bị lỡ.
4. Dedupe message theo server `id`, hoặc theo cặp `senderId + clientMessageId` với optimistic
   message.
5. Chỉ reset unread sau khi REST mark-read thành công.

Gửi message luôn dùng REST với `clientMessageId` UUID. Vì database có unique
`(sender_id, client_message_id)`, retry sau timeout hoặc reconnect không tạo bản ghi lặp.

## Giới hạn và vận hành

Các biến chính:

| Biến | Mặc định |
|---|---:|
| `CHAT_WS_HEARTBEAT_SEND` | `10s` |
| `CHAT_WS_HEARTBEAT_RECEIVE` | `10s` |
| `CHAT_WS_MESSAGE_SIZE_LIMIT` | `16384` byte |
| `CHAT_WS_SEND_BUFFER_SIZE_LIMIT` | `524288` byte |
| `CHAT_WS_SEND_TIME_LIMIT` | `10s` |
| `CHAT_TYPING_EXPIRY` | `5s` |

Broker STOMP simple, presence và typing state hiện nằm trong memory. Vì vậy một deployment chỉ
được chạy một backend instance. Muốn scale ngang phải thay bằng broker relay/shared presence và
kiểm thử lại user-destination routing trước khi tăng replica.

