# Frontend API map

> Kế hoạch demo 2026-12-15: [BD-01..08](booking-demo-implementation-plan.md) dự kiến bổ sung policy, capability, demo observations/clock/jobs và Owner cancel/mark-paid/cash-refund acknowledgement. Đây chưa phải API đã tồn tại. Mỗi task phải cập nhật OpenAPI và bảng dưới đây khi code được triển khai. BD-08 đồng bộ allowedActions/source/time và error codes; không dùng frontend interception để chứng minh E2E.

Nguồn chuẩn: `frontend/openapi.json`, controller/DTO, `SecurityConfig` và service backend tại ngày 2026-09-21. Snapshot hiện có 109 path, 137 operation và 124 schema.

## Quy ước

- `Public`: không cần JWT. `Protected`: gửi `Authorization: Bearer <accessToken>`.
- `AUTH`: `INVALID_TOKEN` hoặc `TOKEN_EXPIRED` (401), `ACCESS_DENIED` (403).
- `REQ`: `VALIDATION_ERROR`, `MALFORMED_REQUEST` hoặc `INVALID_REQUEST_PARAMETER` (400), `METHOD_NOT_ALLOWED` (405), `UNSUPPORTED_MEDIA_TYPE` (415), `INTERNAL_ERROR` (500), tùy loại request.
- `NF`: `RESOURCE_NOT_FOUND` (404).
- DTO dạng `PageResponse<T>` có `content`, `page`, `size`, `totalElements`, `totalPages`, `first`, `last`. `page` bắt đầu từ `0`; mặc định `page=0`, `size=20`.
- Các status thành công dưới đây là status runtime đã được khai báo trong controller và xuất vào OpenAPI.

## Endpoint

| Module | Method | Endpoint | Quyền | Role | Request DTO / params | Response DTO | Success | Error code |
|---|---|---|---|---|---|---|---:|---|
| auth | POST | `/api/auth/register` | Public | - | `RegisterRequest` | `UserResponse` | 201 | REQ; `EMAIL_ALREADY_EXISTS`, `PHONE_ALREADY_EXISTS`, `ACCOUNT_ALREADY_EXISTS` (409) |
| auth | POST | `/api/auth/login` | Public | - | `LoginRequest` | `AuthResponse` | 200 | REQ; `INVALID_CREDENTIALS` (401); `LOGIN_RATE_LIMITED` (429) |
| auth | POST | `/api/auth/google` | Public | - | `GoogleLoginRequest` | `AuthResponse` | 200 | REQ; `GOOGLE_CREDENTIAL_INVALID` (401), `GOOGLE_LOGIN_NOT_CONFIGURED` (503) |
| auth | POST | `/api/auth/forgot-password` | Public | - | `ForgotPasswordRequest` | `MessageResponse` | 202 | REQ; luôn trả thông báo chung để tránh dò email; `EMAIL_DELIVERY_UNAVAILABLE` (503) |
| auth | POST | `/api/auth/reset-password` | Public | - | `ResetPasswordRequest` | - | 204 | REQ; `PASSWORD_RESET_CODE_INVALID` (400) |
| auth | POST | `/api/auth/refresh-token` | Public | - | `RefreshTokenRequest` | `AuthResponse` | 200 | REQ; `REFRESH_TOKEN_INVALID` (401) |
| auth | POST | `/api/auth/logout` | Public | - | `RefreshTokenRequest` | - | 204 | REQ; `REFRESH_TOKEN_INVALID` (401) |
| auth | GET | `/api/auth/me` | Protected | mọi role đã đăng nhập | - | `UserResponse` | 200 | AUTH |
| users | GET | `/api/users/me` | Protected | mọi role đã đăng nhập | - | `ProfileResponse` | 200 | AUTH |
| users | PATCH | `/api/users/me` | Protected | mọi role đã đăng nhập | `UpdateProfileRequest` | `ProfileResponse` | 200 | AUTH; REQ; `PHONE_ALREADY_EXISTS` (409) |
| users | PATCH | `/api/users/me/password` | Protected | mọi role đã đăng nhập | `ChangePasswordRequest` | - | 204 | AUTH; REQ; `CURRENT_PASSWORD_INVALID` (400) |
| users | DELETE | `/api/users/me` | Protected | mọi role đã đăng nhập | - | - | 204 | AUTH |
| stadiums | GET | `/api/stadiums` | Protected | mọi role đã đăng nhập | query `keyword,city,district,fieldType,minPrice,maxPrice,date,page,size,sort` | `PageResponse<PublicStadiumSummaryResponse>` | 200 | AUTH; REQ |
| stadiums | GET | `/api/stadiums/{id}` | Public | - | path `id` | `PublicStadiumDetailResponse` | 200 | REQ; NF |
| fields | GET | `/api/stadiums/{id}/fields` | Public | - | path `id` | `List<PublicFieldResponse>` | 200 | REQ; NF |
| owner | GET | `/api/stadiums/{id}/operating-hours` | Public | - | path `id` | `List<OperatingHoursResponse>` | 200 | REQ; NF |
| reviews | GET | `/api/stadiums/{id}/reviews` | Public | - | path `id`; query `page,size` | `PageResponse<ReviewResponse>` | 200 | REQ; NF |
| availability | GET | `/api/fields/{fieldId}/availability` | Public | - | path `fieldId`; query `date` bắt buộc | `List<AvailabilitySlotResponse>` | 200 | REQ; NF; `INVALID_AVAILABILITY_DATE` (400) |
| bookings | POST | `/api/bookings` | Protected | `CUSTOMER` | Header UUID `Idempotency-Key` bắt buộc; `CreateBookingRequest` (`fieldId`, `bookingDate`, `slotTemplateId`, liên hệ) | `BookingResponse` | 201 create / 200 replay | AUTH; REQ; NF; `IDEMPOTENCY_KEY_REQUIRED`, `INVALID_IDEMPOTENCY_KEY`, `INVALID_BOOKING_DATE` (400); `IDEMPOTENCY_KEY_REUSE_CONFLICT`, `CANCELLATION_POLICY_REQUIRED`, `FIELD_NOT_AVAILABLE`, `SLOT_OCCUPANCY_CONFLICT`, `SLOT_ALREADY_BOOKED`, `SLOT_BLOCKED`, `SLOT_MAINTENANCE`, `SLOT_CLOSED`, `SLOT_NOT_AVAILABLE`, `SLOT_PLAN_NOT_ACTIVE` (409) |
| bookings | GET | `/api/bookings/me` | Protected | `CUSTOMER` | - | `List<BookingResponse>` | 200 | AUTH |
| bookings | GET | `/api/bookings/{id}` | Protected | `CUSTOMER` | path `id` | `BookingResponse` | 200 | AUTH; REQ; NF |
| bookings | PATCH | `/api/bookings/{id}/cancel` | Protected | `CUSTOMER` | path `id` | `BookingResponse` | 200 | AUTH; REQ; NF; `BOOKING_CANNOT_BE_CANCELLED` (409) |
| owner | POST | `/api/owner-requests` | Protected | mọi role; nghiệp vụ chỉ nhận `CUSTOMER` | `CreateOwnerRequestRequest` | `OwnerRequestResponse` | 201 | AUTH; REQ; `OWNER_REQUEST_NOT_ALLOWED`, `OWNER_REQUEST_PENDING_EXISTS` (409) |
| owner | GET | `/api/owner-requests/me` | Protected | mọi role đã đăng nhập | - | `OwnerRequestResponse` | 200 | AUTH; NF |
| owner | PATCH | `/api/owner-requests/me/cancel` | Protected | mọi role đã đăng nhập | - | `OwnerRequestResponse` | 200 | AUTH; NF; `OWNER_REQUEST_NOT_PENDING` (409) |
| owner | GET | `/api/owner/stadiums` | Protected | `OWNER` | - | `List<StadiumResponse>` | 200 | AUTH |
| owner | POST | `/api/owner/stadiums` | Protected | `OWNER` | `CreateStadiumRequest` | `StadiumResponse` | 201 | AUTH; REQ |
| owner | GET | `/api/owner/stadiums/{id}` | Protected | `OWNER` | path `id` | `StadiumResponse` | 200 | AUTH; REQ; NF |
| owner | PUT | `/api/owner/stadiums/{id}` | Protected | `OWNER` | `UpsertStadiumRequest` | `StadiumResponse` | 200 | AUTH; REQ; NF |
| owner | PATCH | `/api/owner/stadiums/{id}/status` | Protected | `OWNER` | `ChangeStadiumStatusRequest` | `StadiumResponse` | 200 | AUTH; REQ; NF; `STADIUM_STATUS_TRANSITION_NOT_ALLOWED` (409) |
| owner | DELETE | `/api/owner/stadiums/{id}` | Protected | `OWNER` | path `id` | - | 204 | AUTH; REQ; NF |
| owner | PUT | `/api/owner/stadiums/{id}/operating-hours` | Protected | `OWNER` | `UpdateOperatingHoursRequest` | `List<OperatingHoursResponse>` | 200 | AUTH; REQ; NF; `INVALID_OPERATING_HOURS` (400) |
| owner | GET | `/api/owner/stadiums/{stadiumId}/fields` | Protected | `OWNER` | path `stadiumId` | `List<FieldResponse>` | 200 | AUTH; REQ; NF |
| owner | POST | `/api/owner/stadiums/{stadiumId}/fields` | Protected | `OWNER` | `UpsertFieldRequest` | `FieldResponse` | 201 | AUTH; REQ; NF; `FIELD_NAME_ALREADY_EXISTS` (409) |
| owner | PUT | `/api/owner/fields/{id}` | Protected | `OWNER` | `UpsertFieldRequest` | `FieldResponse` | 200 | AUTH; REQ; NF; `FIELD_NAME_ALREADY_EXISTS` (409) |
| owner | PATCH | `/api/owner/fields/{id}/status` | Protected | `OWNER` | `ChangeFieldStatusRequest` | `FieldResponse` | 200 | AUTH; REQ; NF |
| owner | DELETE | `/api/owner/fields/{id}` | Protected | `OWNER` | path `id` | - | 204 | AUTH; REQ; NF |
| owner | POST | `/api/owner/fields/{fieldId}/slot-plans/preview` | Protected | `OWNER` | `GenerateSlotPreviewRequest` | `SlotPlanPreviewResponse` | 200 | AUTH; REQ; NF |
| owner | GET/POST | `/api/owner/fields/{fieldId}/slot-plans` | Protected | `OWNER` | tạo bằng `CreateFieldSlotPlanRequest` | danh sách/detail plan | 200/201 | AUTH; REQ; NF |
| owner | GET/PUT/DELETE | `/api/owner/fields/{fieldId}/slot-plans/{planId}` | Protected | `OWNER` | cập nhật bằng `UpdateFieldSlotPlanRequest` | `FieldSlotPlanDetailResponse` | 200/204 | AUTH; REQ; NF |
| owner | POST | `/api/owner/fields/{fieldId}/slot-plans/{planId}/publish` | Protected | `OWNER` | - | `FieldSlotPlanDetailResponse` | 200 | AUTH; REQ; NF; conflict/giờ hoạt động (409) |
| owner | PATCH | `/api/owner/fields/{fieldId}/slot-plans/{planId}/status` | Protected | `OWNER` | `ChangeSlotPlanStatusRequest` | `FieldSlotPlanDetailResponse` | 200 | AUTH; REQ; NF |
| owner | POST | `/api/owner/fields/{fieldId}/slot-plans/{planId}/copy` | Protected | `OWNER` | `CopySlotPlanRequest` | `FieldSlotPlanDetailResponse` | 201 | AUTH; REQ; NF |
| owner | POST | `/api/owner/fields/{fieldId}/slot-plans/{planId}/versions` | Protected | `OWNER` | `CreateSlotPlanVersionRequest` | `FieldSlotPlanDetailResponse` | 201 | AUTH; REQ; NF |
| owner | PATCH | `/api/owner/fields/{fieldId}/slot-plans/{planId}/slots/prices` | Protected | `OWNER` | `BulkUpdateSlotPriceRequest` | `FieldSlotPlanDetailResponse` | 200 | AUTH; REQ; NF |
| owner | PATCH | `/api/owner/fields/{fieldId}/slot-plans/{planId}/slots/{slotId}` | Protected | `OWNER` | `UpdateSlotTemplateRequest` | `FieldSlotTemplateResponse` | 200 | AUTH; REQ; NF |
| owner | GET/POST | `/api/owner/fields/{fieldId}/slot-overrides` | Protected | `OWNER` | query khoảng ngày / `UpsertFieldSlotOverrideRequest` | danh sách/detail override | 200/201 | AUTH; REQ; NF |
| owner | PUT/DELETE | `/api/owner/fields/{fieldId}/slot-overrides/{overrideId}` | Protected | `OWNER` | cập nhật bằng `UpsertFieldSlotOverrideRequest` | `FieldSlotOverrideResponse` / - | 200/204 | AUTH; REQ; NF |
| owner | POST | `/api/owner/bookings` | Protected | `OWNER` | `CreateOwnerOfflineBookingRequest` (`customerId`, `fieldId`, `bookingDate`, `slotTemplateId`, liên hệ, ghi chú); giá/giờ/source/status do server quyết định | `BookingResponse` | 201 | AUTH; REQ; NF; `INVALID_BOOKING_DATE` (400); `FIELD_NOT_AVAILABLE` và xung đột slot/occupancy (409) |
| owner | GET | `/api/owner/bookings` | Protected | `OWNER` | query `stadiumId,fieldId,date,status,page,size` | `PageResponse<BookingResponse>` | 200 | AUTH; REQ |
| owner | GET | `/api/owner/bookings/{id}` | Protected | `OWNER` | path `id` | `BookingResponse` | 200 | AUTH; REQ; NF |
| owner | PATCH | `/api/owner/bookings/{id}/confirm` | Protected | `OWNER` | path `id` | `BookingResponse` | 200 | AUTH; REQ; NF; `BOOKING_STATUS_TRANSITION_NOT_ALLOWED` (409) |
| owner | PATCH | `/api/owner/bookings/{id}/reject` | Protected | `OWNER` | `RejectBookingRequest` | `BookingResponse` | 200 | AUTH; REQ; NF; `BOOKING_STATUS_TRANSITION_NOT_ALLOWED` (409) |
| owner | PATCH | `/api/owner/bookings/{id}/complete` | Protected | `OWNER` | path `id` | `BookingResponse` | 200 | AUTH; REQ; NF; `BOOKING_STATUS_TRANSITION_NOT_ALLOWED` (409) |
| payments | POST | `/api/payments` | Protected | `CUSTOMER` | `CreatePaymentRequest`; method chỉ `BANK_TRANSFER`, `VNPAY`, `MOMO` | `PaymentResponse` | 201 | AUTH; REQ; NF; `CASH_PAYMENT_OWNER_ONLY` (403); `BOOKING_ALREADY_PAID`, `PAYMENT_ALREADY_IN_PROGRESS`, `BOOKING_NOT_PAYABLE` (409) |
| payments | GET | `/api/payments?bookingId={id}` | Protected | `CUSTOMER` | query `bookingId` bắt buộc | `List<PaymentResponse>` | 200 | AUTH; REQ; NF |
| payments | GET | `/api/payments/{id}` | Protected | `CUSTOMER` | path `id` | `PaymentResponse` | 200 | AUTH; REQ; NF |
| payments | POST | `/api/payments/callbacks/{provider}` | Public | cổng thanh toán | path `provider`; header `X-Payment-Signature`; `PaymentCallbackRequest` | `PaymentResponse` | 200 | REQ; NF; `UNSUPPORTED_PAYMENT_PROVIDER` (400); `INVALID_PAYMENT_SIGNATURE` (401); `PAYMENT_PROVIDER_MISMATCH`, `PAYMENT_AMOUNT_MISMATCH`, `PROVIDER_TRANSACTION_ALREADY_USED`, `PAYMENT_CALLBACK_CONFLICT`, `PAYMENT_ALREADY_FINALIZED` (409) |
| owner | GET | `/api/owner/bookings/{bookingId}/payments` | Protected | `OWNER` | path `bookingId` | `List<PaymentResponse>` | 200 | AUTH; REQ; NF |
| owner | PATCH | `/api/owner/payments/{paymentId}/paid` | Protected | `OWNER` | path `paymentId` | `PaymentResponse` | 200 | AUTH; REQ; NF; `PAYMENT_METHOD_NOT_CASH`, `PAYMENT_ALREADY_FINALIZED`, `BOOKING_NOT_PAYABLE` (409) |
| reviews | POST | `/api/bookings/{id}/review` | Protected | `CUSTOMER` | path `id`; `CreateReviewRequest` | `ReviewResponse` | 201 | AUTH; REQ; NF; `BOOKING_NOT_COMPLETED`, `REVIEW_ALREADY_EXISTS` (409) |
| reviews | PUT | `/api/reviews/{id}` | Protected | `CUSTOMER` | path `id`; `UpdateReviewRequest` | `ReviewResponse` | 200 | AUTH; REQ; NF |
| reviews | DELETE | `/api/reviews/{id}` | Protected | `CUSTOMER` | path `id` | - | 204 | AUTH; REQ; NF |
| notifications | GET | `/api/notifications` | Protected | mọi role đã đăng nhập | query `unread,page,size` | `PageResponse<NotificationResponse>` | 200 | AUTH; REQ |
| notifications | GET | `/api/notifications/unread-count` | Protected | mọi role đã đăng nhập | - | `UnreadCountResponse` | 200 | AUTH |
| notifications | PATCH | `/api/notifications/{id}/read` | Protected | mọi role đã đăng nhập | path `id` | `NotificationResponse` | 200 | AUTH; REQ; NF |
| notifications | PATCH | `/api/notifications/read-all` | Protected | mọi role đã đăng nhập | - | `MarkAllReadResponse` | 200 | AUTH |
| admin | GET | `/api/admin/users` | Protected | `ADMIN` | query `keyword,role,status,page,size` | `PageResponse<AdminUserResponse>` | 200 | AUTH; REQ |
| admin | PATCH | `/api/admin/users/{id}/status` | Protected | `ADMIN` | path `id`; `ChangeUserStatusRequest` | `AdminUserResponse` | 200 | AUTH; REQ; NF; `ADMIN_SELF_BLOCK_NOT_ALLOWED`, `USER_STATUS_CHANGE_NOT_ALLOWED` (409) |
| admin | GET | `/api/admin/stadiums` | Protected | `ADMIN` | query `keyword,city,ownerId,status,page,size` | `PageResponse<StadiumResponse>` | 200 | AUTH; REQ |
| admin | PATCH | `/api/admin/stadiums/{id}/approve` | Protected | `ADMIN` | path `id` | `StadiumResponse` | 200 | AUTH; REQ; NF; `STADIUM_MODERATION_NOT_ALLOWED` (409) |
| admin | PATCH | `/api/admin/stadiums/{id}/reject` | Protected | `ADMIN` | path `id`; `RejectStadiumRequest` | `StadiumResponse` | 200 | AUTH; REQ; NF; `STADIUM_MODERATION_NOT_ALLOWED` (409) |
| admin | GET | `/api/admin/bookings` | Protected | `ADMIN` | query `customerId,stadiumId,fieldId,date,status,page,size` | `PageResponse<AdminBookingResponse>` | 200 | AUTH; REQ |
| admin | GET | `/api/admin/owner-requests` | Protected | `ADMIN` | query `status` | `List<OwnerRequestResponse>` | 200 | AUTH; REQ |
| admin | PATCH | `/api/admin/owner-requests/{id}/approve` | Protected | `ADMIN` | path `id` | `OwnerRequestResponse` | 200 | AUTH; REQ; NF; `OWNER_REQUEST_NOT_PENDING` (409) |
| admin | PATCH | `/api/admin/owner-requests/{id}/reject` | Protected | `ADMIN` | path `id`; `RejectOwnerRequestRequest` | `OwnerRequestResponse` | 200 | AUTH; REQ; NF; `OWNER_REQUEST_NOT_PENDING` (409) |
| health | GET | `/api/health` | Public | - | - | `HealthResponse` | 200 | `INTERNAL_ERROR` (500) |

## File, safety và community

Các endpoint dưới đây đều là `Protected`; chỉ nhóm `/api/admin/**` yêu cầu role `ADMIN`.
Feed, comment, reply và danh sách chat dùng `CursorPageResponse<T>` gồm `content`,
`nextCursor`, `hasNext`. Cursor là opaque string; frontend không tự phân tích hoặc tự tạo.

| Module | Method | Endpoint | Role | Request DTO / params | Response DTO | Success |
|---|---|---|---|---|---|---:|
| safety | PUT | `/api/users/{userId}/block` | mọi role active | path `userId` | `BlockedUserResponse` | 200 |
| safety | DELETE | `/api/users/{userId}/block` | mọi role active | path `userId` | - | 204 |
| safety | GET | `/api/users/me/blocks` | mọi role active | query `page,size` | `PageResponse<BlockedUserResponse>` | 200 |
| files | POST | `/api/files` | mọi role active | multipart `file`; query `purpose=POST_MEDIA\|CHAT_ATTACHMENT` | `StoredFileResponse` | 201 |
| files | GET | `/api/files/{id}` | user có quyền | path `id` | `StoredFileResponse` | 200 |
| files | GET | `/api/files/{id}/content` | user có quyền | path `id` | binary; inline ảnh, attachment với file khác | 200 |
| files | DELETE | `/api/files/{id}` | uploader, file còn temporary | path `id` | - | 204 |
| safety | POST | `/api/content-reports` | mọi role active | `CreateContentReportRequest` | `ContentReportResponse` | 201 |
| community | GET | `/api/community/posts` | mọi role active | query `cursor,size` | `CursorPageResponse<PostResponse>` | 200 |
| community | POST | `/api/community/posts` | mọi role active | `CreatePostRequest` | `PostResponse` | 201 |
| community | GET | `/api/community/posts/{postId}` | mọi role active | path `postId` | `PostResponse` | 200 |
| community | PATCH | `/api/community/posts/{postId}` | tác giả | `UpdatePostRequest` | `PostResponse` | 200 |
| community | DELETE | `/api/community/posts/{postId}` | tác giả | path `postId` | - | 204 |
| community | GET | `/api/community/users/{userId}/posts` | mọi role active | query `cursor,size` | `CursorPageResponse<PostResponse>` | 200 |
| community | POST | `/api/community/posts/{postId}/shares` | mọi role active | `CreateShareRequest` | `PostResponse` | 201 |
| community | PUT | `/api/community/posts/{postId}/reaction` | mọi role active | `SetReactionRequest` | `ReactionResponse` | 200 |
| community | DELETE | `/api/community/posts/{postId}/reaction` | mọi role active | path `postId` | `ReactionResponse` | 200 |
| community | GET | `/api/community/posts/{postId}/comments` | mọi role active | query `cursor,size` | `CursorPageResponse<CommentResponse>` | 200 |
| community | POST | `/api/community/posts/{postId}/comments` | mọi role active | `CreateCommentRequest` | `CommentResponse` | 201 |
| community | GET | `/api/community/comments/{commentId}/replies` | mọi role active | query `cursor,size` | `CursorPageResponse<CommentResponse>` | 200 |
| community | POST | `/api/community/comments/{commentId}/replies` | mọi role active | `CreateCommentRequest` | `CommentResponse` | 201 |
| community | PATCH | `/api/community/comments/{commentId}` | tác giả | `UpdateCommentRequest` | `CommentResponse` | 200 |
| community | DELETE | `/api/community/comments/{commentId}` | tác giả | path `commentId` | - | 204 |
| admin safety | GET | `/api/admin/content-reports` | `ADMIN` | query `status,page,size` | `PageResponse<ContentReportResponse>` | 200 |
| admin safety | GET | `/api/admin/content-reports/{id}` | `ADMIN` | path `id` | `ContentReportResponse` | 200 |
| admin safety | GET | `/api/admin/content-reports/{id}/message-context` | `ADMIN` | query `auditReason` 10–500 ký tự | `AdminChatReportContextResponse` | 200 |
| admin safety | PATCH | `/api/admin/content-reports/{id}/resolve` | `ADMIN` | `ResolveContentReportRequest` | `ContentReportResponse` | 200 |
| admin community | PATCH | `/api/admin/community/posts/{id}/hide` | `ADMIN` | `ModerateCommunityContentRequest` | `CommunityModerationResponse` | 200 |
| admin community | PATCH | `/api/admin/community/posts/{id}/restore` | `ADMIN` | `ModerateCommunityContentRequest` | `CommunityModerationResponse` | 200 |
| admin community | PATCH | `/api/admin/community/comments/{id}/hide` | `ADMIN` | `ModerateCommunityContentRequest` | `CommunityModerationResponse` | 200 |
| admin community | PATCH | `/api/admin/community/comments/{id}/restore` | `ADMIN` | `ModerateCommunityContentRequest` | `CommunityModerationResponse` | 200 |
| admin community | POST | `/api/admin/community/counters/rebuild` | `ADMIN` | - | `CounterRebuildResponse` | 200 |

File private trả `RESOURCE_NOT_FOUND` cho người không có quyền để không làm lộ việc ID có tồn
tại. Upload sai magic byte/extension/size bị từ chối. Report trùng đang pending trả conflict;
moderation và mọi lần xem context chat đều ghi `admin_audit_logs`.

## Chat REST

| Method | Endpoint | Request DTO / params | Response DTO | Success |
|---|---|---|---|---:|
| GET | `/api/chat/users` | query `query,page,size` | `PageResponse<ChatUserSearchResponse>` | 200 |
| POST | `/api/chat/conversations/direct` | `CreateDirectConversationRequest` | `ConversationResponse` | 200 |
| GET | `/api/chat/conversations` | query `cursor,size` | `CursorPageResponse<ConversationResponse>` | 200 |
| GET | `/api/chat/conversations/{conversationId}` | path `conversationId` | `ConversationResponse` | 200 |
| PATCH | `/api/chat/conversations/{conversationId}/read` | `MarkConversationReadRequest`, body có thể rỗng | `ReadStateResponse` | 200 |
| PATCH | `/api/chat/conversations/{conversationId}/mute` | `ConversationPreferenceRequest` | `ConversationResponse` | 200 |
| PATCH | `/api/chat/conversations/{conversationId}/archive` | `ConversationPreferenceRequest` | `ConversationResponse` | 200 |
| GET | `/api/chat/unread-count` | - | `ChatUnreadCountResponse` | 200 |
| GET | `/api/chat/conversations/{conversationId}/messages` | query `before,size` | `CursorPageResponse<MessageResponse>` | 200 |
| POST | `/api/chat/conversations/{conversationId}/messages` | `SendMessageRequest` | `MessageResponse` | 201 |
| PATCH | `/api/chat/messages/{messageId}` | `UpdateMessageRequest` | `MessageResponse` | 200 |
| DELETE | `/api/chat/messages/{messageId}` | path `messageId` | `MessageResponse` | 200 |

Mọi conversation/message query kiểm tra current user là member và dùng not-found khi không có
quyền. `clientMessageId` là UUID bắt buộc, idempotent theo sender. `MessageResponse.type` là
`TEXT`, `IMAGE`, `FILE`, `MIXED` hoặc `SYSTEM`. Contract realtime nằm tại
[`chat-websocket-contract.md`](chat-websocket-contract.md).

## Date, time và enum

- `LocalDate`: chuỗi ISO-8601 `YYYY-MM-DD`, OpenAPI format `date`.
- `LocalTime`: chuỗi ISO-8601 local time; backend đọc/ghi các giá trị như `HH:mm:ss` (có thể có phần giây thập phân).
- `Instant`: chuỗi UTC ISO-8601, OpenAPI format `date-time`, ví dụ `2026-07-22T16:48:42.079Z`.
- `UserRole`: `CUSTOMER`, `OWNER`, `OWNER_STAFF`, `ADMIN`.
- `UserStatus`: `ACTIVE`, `BLOCKED`, `DELETED`.
- `StadiumStatus`: `DRAFT`, `PENDING_APPROVAL`, `ACTIVE`, `INACTIVE`, `REJECTED`.
- `FieldType`: `FIVE_A_SIDE`, `SEVEN_A_SIDE`, `ELEVEN_A_SIDE`; `FieldStatus`: `ACTIVE`, `INACTIVE`.
- `BookingStatus`: `PENDING_PAYMENT`, `PENDING_CONFIRMATION`, `CONFIRMED`, `COMPLETED`, `CANCELLED`, `REJECTED`, `EXPIRED`.
- `PaymentMethod` ở response/domain: `CASH`, `BANK_TRANSFER`, `VNPAY`, `MOMO`; request tạo payment của Customer chỉ nhận `BANK_TRANSFER`, `VNPAY`, `MOMO`. `PaymentStatus`: `UNPAID`, `PENDING`, `PAID`, `FAILED`, `NEEDS_REVIEW`.
- `OccupancySourceType`: `ONLINE_BOOKING`, `OFFLINE_BOOKING`, `OWNER_BLOCK`, `MAINTENANCE`, `FULL_DAY_CLOSURE`, `QUARANTINE`; booking cũ chưa có occupancy có thể trả `source=null`.
- `OwnerRequestStatus`: `PENDING`, `APPROVED`, `REJECTED`, `CANCELLED`; `ReviewStatus`: `PUBLISHED`, `HIDDEN`, `DELETED`.
- `DayOfWeek`: `MONDAY` đến `SUNDAY`.

## Token và lỗi

`AuthResponse` trả `accessToken`, `refreshToken`, `tokenType` và `expiresIn`. Access token đi trong Bearer header; refresh token chỉ đi trong body `RefreshTokenRequest` của refresh/logout.

Mọi lỗi backend dùng cấu trúc:

```json
{
  "timestamp": "2026-07-22T16:48:42.079Z",
  "status": 400,
  "error": "Bad Request",
  "code": "VALIDATION_ERROR",
  "message": "Request validation failed",
  "path": "/api/example",
  "requestId": "optional-request-id",
  "validationErrors": {
    "fieldName": "validation message"
  }
}
```

Frontend có thể gửi `X-Request-ID`; backend trả lại header này và trường `requestId` để truy vết.
