# Workflow chi tiết – Diễn đàn cộng đồng

## 1. Mục tiêu chức năng

Tạo một khu vực cộng đồng cho nền tảng Football Booking, nơi Customer, Owner, Owner Staff và Admin có thể:

- Đăng bài viết dạng văn bản.
- Đăng nhiều hình ảnh.
- Sửa hoặc xóa bài viết của mình.
- Thả cảm xúc.
- Bình luận và trả lời bình luận.
- Chia sẻ lại bài viết trong hệ thống.
- Sao chép liên kết bài viết để chia sẻ ra ngoài.
- Báo cáo nội dung không phù hợp.
- Nhận thông báo khi có tương tác quan trọng.

Admin có thể kiểm duyệt bài viết, bình luận và báo cáo.

---

## 2. Phạm vi và giới hạn

### 2.1. MVP bắt buộc

- Feed toàn nền tảng, sắp xếp mới nhất trước.
- Chỉ tài khoản đã đăng nhập và đang `ACTIVE` được tham gia.
- Bài viết có văn bản hoặc hình ảnh; không cho bài hoàn toàn rỗng.
- Tối đa 10 ảnh mỗi bài.
- Sáu loại cảm xúc.
- Một cảm xúc trên mỗi user/post.
- Bình luận và reply tối đa một cấp.
- Share nội bộ tạo một bài mới tham chiếu bài gốc.
- Report bài viết hoặc bình luận.
- Admin hide/restore nội dung.

### 2.2. Không làm trong vòng đầu

- Friend/follow graph.
- Feed theo thuật toán cá nhân hóa.
- Story, livestream, video processing.
- Group/private community.
- Tag người dùng, hashtag trending.
- Quảng cáo hoặc boost post.

---

## 3. User stories

### 3.1. Người đăng bài

```text
Là một người dùng đã đăng nhập
Tôi muốn đăng nội dung và hình ảnh
Để chia sẻ thông tin, tìm đội, tìm đối thủ hoặc trao đổi về sân bóng.
```

### 3.2. Người tương tác

```text
Là một thành viên cộng đồng
Tôi muốn thả cảm xúc, bình luận và chia sẻ
Để tương tác với bài viết của người khác.
```

### 3.3. Chủ sân

```text
Là một chủ sân
Tôi muốn đăng thông báo về sân hoặc sự kiện
Để tiếp cận người dùng trên nền tảng.
```

### 3.4. Admin

```text
Là Admin
Tôi muốn xem báo cáo và ẩn nội dung vi phạm
Để giữ cộng đồng an toàn.
```

---

## 4. Workflow người dùng

### 4.1. Tạo bài viết

```mermaid
sequenceDiagram
    participant U as Người dùng
    participant FE as React
    participant FILE as File API
    participant API as Community API
    participant DB as PostgreSQL

    U->>FE: Nhập nội dung và chọn ảnh
    FE->>FE: Kiểm tra nội dung, loại file, dung lượng
    loop Mỗi ảnh
        FE->>FILE: POST /api/files?purpose=POST_MEDIA
        FILE->>DB: Tạo stored_file TEMPORARY
        FILE-->>FE: fileId và metadata
    end
    U->>FE: Nhấn Đăng
    FE->>API: POST /api/community/posts
    API->>DB: Validate file ownership và tạo post
    API->>DB: Gắn file vào post, chuyển ATTACHED
    API-->>FE: PostResponse
    FE-->>U: Chèn bài mới lên đầu feed
```

### 4.2. Thả cảm xúc

```text
Người dùng chọn cảm xúc
→ frontend cập nhật optimistic
→ PUT /api/community/posts/{postId}/reaction
→ backend kiểm tra post ACTIVE
→ insert hoặc update reaction bằng unique user_id + post_id
→ cập nhật reaction summary
→ trả dữ liệu chuẩn
→ frontend đồng bộ lại cache
```

Nếu người dùng chọn đúng loại cảm xúc đang có, frontend có thể gọi DELETE để bỏ cảm xúc.

### 4.3. Bình luận

```text
Mở bài viết
→ tải danh sách comment theo cursor
→ nhập comment
→ POST /api/community/posts/{postId}/comments
→ backend tạo comment và tăng comment_count
→ tạo event thông báo cho tác giả bài nếu khác người comment
→ frontend thêm comment vào danh sách
```

### 4.4. Trả lời bình luận

```text
Chọn Trả lời
→ nhập nội dung
→ POST /api/community/comments/{commentId}/replies
→ backend kiểm tra comment cha tồn tại và không phải reply
→ tạo comment có parent_comment_id
→ tăng reply_count của comment cha và comment_count của post
→ thông báo cho tác giả comment cha
```

Chỉ cho phép một cấp reply trong MVP.

### 4.5. Chia sẻ bài viết

```text
Chọn Chia sẻ
→ nhập nội dung riêng tùy chọn
→ POST /api/community/posts/{postId}/shares
→ backend tìm bài gốc còn hiển thị
→ tạo một post mới có shared_post_id
→ tăng share_count bài gốc
→ thông báo cho tác giả bài gốc
→ điều hướng tới bài share hoặc hiển thị trên feed
```

Khi share một bài đã là share, service nên tham chiếu về bài gốc để tránh chuỗi lồng nhiều tầng.

### 4.6. Báo cáo

```text
Menu bài viết/bình luận
→ chọn Báo cáo
→ chọn lý do và mô tả
→ POST /api/content-reports
→ backend chống báo cáo trùng đang PENDING
→ Admin nhận notification hoặc thấy trong moderation queue
```

---

## 5. Thiết kế database

Các tên migration dưới đây giả định migration gần nhất là `V14__create_shared_files.sql`.

### 5.1. Bảng `community_posts`

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `id` | BIGSERIAL | Primary key |
| `author_id` | BIGINT | FK users |
| `body` | TEXT | Nội dung plain text |
| `visibility` | VARCHAR(30) | MVP: `MEMBERS_ONLY` |
| `status` | VARCHAR(30) | `ACTIVE`, `HIDDEN`, `DELETED` |
| `shared_post_id` | BIGINT | FK chính bảng, nullable |
| `reaction_count` | INTEGER | Tổng reaction |
| `comment_count` | INTEGER | Tổng comment và reply |
| `share_count` | INTEGER | Tổng share nội bộ |
| `edited_at` | TIMESTAMPTZ | Nullable |
| `created_at` | TIMESTAMPTZ | Not null |
| `updated_at` | TIMESTAMPTZ | Not null |
| `deleted_at` | TIMESTAMPTZ | Nullable |
| `version` | BIGINT | Optimistic lock |

Ràng buộc:

```text
body không vượt quá 5000 ký tự
count >= 0
shared_post_id != id
status phải thuộc enum hợp lệ
```

Không thể đảm bảo bằng CHECK rằng bài có media vì media nằm ở bảng khác. Service phải kiểm tra:

```text
body không rỗng OR có media OR shared_post_id khác null
```

Index:

```sql
CREATE INDEX idx_community_posts_feed
    ON community_posts (created_at DESC, id DESC)
    WHERE status = 'ACTIVE';

CREATE INDEX idx_community_posts_author
    ON community_posts (author_id, created_at DESC, id DESC);

CREATE INDEX idx_community_posts_shared
    ON community_posts (shared_post_id)
    WHERE shared_post_id IS NOT NULL;
```

### 5.2. Bảng `community_post_media`

| Cột | Kiểu |
|---|---|
| `post_id` | BIGINT |
| `file_id` | BIGINT |
| `position` | SMALLINT |

Ràng buộc:

```text
PRIMARY KEY (post_id, file_id)
UNIQUE (post_id, position)
position từ 0 đến 9
file purpose phải là POST_MEDIA – kiểm tra ở service
```

### 5.3. Bảng `community_post_reactions`

| Cột | Kiểu |
|---|---|
| `post_id` | BIGINT |
| `user_id` | BIGINT |
| `type` | VARCHAR(20) |
| `created_at` | TIMESTAMPTZ |
| `updated_at` | TIMESTAMPTZ |

Ràng buộc:

```text
PRIMARY KEY hoặc UNIQUE (post_id, user_id)
type: LIKE, LOVE, HAHA, WOW, SAD, ANGRY
```

Một lệnh PUT phải có tính idempotent:

- Chưa có reaction: insert.
- Đã có loại khác: update, không tăng tổng count.
- Đã có cùng loại: giữ nguyên.

### 5.4. Bảng `community_comments`

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `id` | BIGSERIAL | Primary key |
| `post_id` | BIGINT | FK post |
| `author_id` | BIGINT | FK users |
| `parent_comment_id` | BIGINT | Nullable, FK chính bảng |
| `body` | VARCHAR(2000) | Plain text |
| `status` | VARCHAR(30) | `ACTIVE`, `HIDDEN`, `DELETED` |
| `reaction_count` | INTEGER | Có thể dùng phase 2 |
| `reply_count` | INTEGER | Số reply trực tiếp |
| `edited_at` | TIMESTAMPTZ | Nullable |
| `created_at` | TIMESTAMPTZ | Not null |
| `updated_at` | TIMESTAMPTZ | Not null |
| `deleted_at` | TIMESTAMPTZ | Nullable |
| `version` | BIGINT | Optimistic lock |

Service phải kiểm tra:

- Parent comment thuộc cùng post.
- Parent comment không có parent khác.
- Parent comment đang `ACTIVE`.

Index:

```sql
CREATE INDEX idx_community_comments_post
    ON community_comments (post_id, created_at ASC, id ASC)
    WHERE status = 'ACTIVE';

CREATE INDEX idx_community_comments_parent
    ON community_comments (parent_comment_id, created_at ASC, id ASC)
    WHERE parent_comment_id IS NOT NULL AND status = 'ACTIVE';
```

### 5.5. Bảng reaction comment – tùy chọn MVP+

```text
community_comment_reactions
comment_id
user_id
type
created_at
updated_at
UNIQUE(comment_id, user_id)
```

Có thể trì hoãn nếu cần rút gọn phạm vi.

### 5.6. Báo cáo nội dung

Dùng bảng chung `content_reports` trong module safety:

| Cột | Ý nghĩa |
|---|---|
| `reporter_id` | Người báo cáo |
| `target_type` | `POST`, `COMMENT`, `MESSAGE`, `USER` |
| `target_id` | ID đối tượng |
| `reason` | `SPAM`, `HARASSMENT`, `SCAM`, `INAPPROPRIATE`, `OTHER` |
| `description` | Mô tả thêm |
| `status` | `PENDING`, `REVIEWING`, `RESOLVED`, `REJECTED` |
| `reviewed_by` | Admin xử lý |
| `resolution` | Kết quả xử lý |
| timestamps | Theo dõi thời gian |

Unique partial index đề xuất:

```text
Một reporter không tạo hai report PENDING cho cùng target.
```

---

## 6. Backend module

### 6.1. Cấu trúc thư mục

```text
community/
├── api/
│   ├── CommunityPostController.java
│   ├── CommunityCommentController.java
│   ├── CreatePostRequest.java
│   ├── UpdatePostRequest.java
│   ├── SetReactionRequest.java
│   ├── CreateCommentRequest.java
│   ├── CreateShareRequest.java
│   ├── PostResponse.java
│   ├── CommentResponse.java
│   └── ReactionSummaryResponse.java
├── application/
│   ├── CommunityFeedService.java
│   ├── CommunityPostService.java
│   ├── CommunityCommentService.java
│   ├── CommunityReactionService.java
│   ├── CommunityShareService.java
│   └── event/
├── domain/
│   ├── CommunityPost.java
│   ├── CommunityComment.java
│   ├── PostReaction.java
│   ├── PostReactionType.java
│   ├── CommunityContentStatus.java
│   └── PostVisibility.java
└── infrastructure/
    ├── CommunityPostRepository.java
    ├── CommunityCommentRepository.java
    ├── PostReactionRepository.java
    └── CommunityFeedQueryRepository.java
```

### 6.2. API feed và bài viết

```http
GET    /api/community/posts?cursor={cursor}&size=20
POST   /api/community/posts
GET    /api/community/posts/{postId}
PATCH  /api/community/posts/{postId}
DELETE /api/community/posts/{postId}
GET    /api/community/users/{userId}/posts?cursor={cursor}&size=20
```

`POST /api/community/posts`:

```json
{
  "body": "Tìm đội giao hữu tối thứ 7...",
  "mediaFileIds": [101, 102]
}
```

Validation:

- `body`: trim, tối đa 5000 ký tự.
- `mediaFileIds`: tối đa 10 ID, không trùng.
- Tối thiểu body hoặc media.
- File phải do current user upload.
- File ở trạng thái `TEMPORARY`.
- File purpose là `POST_MEDIA`.

`PostResponse` nên chứa:

```json
{
  "id": 1,
  "author": {
    "id": 7,
    "fullName": "Nguyễn Văn A",
    "avatarUrl": null,
    "role": "OWNER"
  },
  "body": "...",
  "media": [],
  "status": "ACTIVE",
  "createdAt": "...",
  "editedAt": null,
  "reactionSummary": {
    "total": 12,
    "LIKE": 8,
    "LOVE": 4
  },
  "myReaction": "LIKE",
  "commentCount": 3,
  "shareCount": 2,
  "sharedPost": null,
  "permissions": {
    "canEdit": true,
    "canDelete": true,
    "canReport": false
  }
}
```

Không trả email hoặc số điện thoại của tác giả.

### 6.3. API reaction

```http
PUT    /api/community/posts/{postId}/reaction
DELETE /api/community/posts/{postId}/reaction
```

Request:

```json
{
  "type": "LOVE"
}
```

Response trả:

```json
{
  "myReaction": "LOVE",
  "summary": {
    "total": 13,
    "LIKE": 8,
    "LOVE": 5
  }
}
```

Không dùng endpoint toggle mơ hồ vì retry có thể đảo trạng thái ngoài ý muốn.

### 6.4. API comment

```http
GET    /api/community/posts/{postId}/comments?cursor={cursor}&size=20
POST   /api/community/posts/{postId}/comments
PATCH  /api/community/comments/{commentId}
DELETE /api/community/comments/{commentId}
GET    /api/community/comments/{commentId}/replies?cursor={cursor}&size=20
POST   /api/community/comments/{commentId}/replies
```

Request:

```json
{
  "body": "Đội mình có thể tham gia."
}
```

Quy tắc:

- Tối đa 2000 ký tự.
- Không nhận HTML.
- Chỉ tác giả sửa/xóa.
- Admin không dùng API tác giả để xóa; Admin dùng moderation API để giữ audit.
- Sau xóa mềm, response hiển thị `Bình luận đã bị xóa` nhưng reply vẫn còn nếu cần.

### 6.5. API share

```http
POST /api/community/posts/{postId}/shares
```

Request:

```json
{
  "body": "Mọi người tham khảo sân này nhé"
}
```

Backend phải:

1. Tìm bài gốc.
2. Kiểm tra bài gốc đang có thể xem.
3. Tạo post mới có `sharedPost`.
4. Tăng `share_count` bằng transaction.
5. Không copy media vật lý.

### 6.6. API report và moderation

```http
POST /api/content-reports
GET  /api/admin/content-reports?status=PENDING&page=0&size=20
GET  /api/admin/content-reports/{reportId}
PATCH /api/admin/community/posts/{postId}/hide
PATCH /api/admin/community/posts/{postId}/restore
PATCH /api/admin/community/comments/{commentId}/hide
PATCH /api/admin/community/comments/{commentId}/restore
PATCH /api/admin/content-reports/{reportId}/resolve
```

Mọi hành động Admin phải ghi:

```text
admin_id
action
target_type
target_id
old_value
new_value
reason
created_at
```

---

## 7. Trạng thái và quy tắc nghiệp vụ

### 7.1. Bài viết

```text
ACTIVE → HIDDEN       do Admin
HIDDEN → ACTIVE       do Admin restore
ACTIVE → DELETED      do tác giả
HIDDEN → DELETED      do tác giả, tùy chính sách
```

Không khôi phục bài do tác giả tự xóa trong MVP.

### 7.2. Nội dung chia sẻ

- Nếu bài gốc bị `HIDDEN`: bài share chỉ hiện thông báo không thể xem nội dung gốc.
- Nếu bài gốc bị `DELETED`: không hiển thị body/media gốc.
- Không cho tạo share mới từ bài không `ACTIVE`.

### 7.3. Counter

Các counter được cập nhật trong cùng transaction:

```text
reaction_count
comment_count
share_count
reply_count
```

Cần có job hoặc admin command để rebuild counter từ bảng nguồn khi cần sửa sai dữ liệu.

### 7.4. Concurrency

- Reaction dùng unique constraint để chống trùng.
- Share và comment cần update counter an toàn.
- Có thể dùng câu `UPDATE ... SET comment_count = comment_count + 1` thay vì đọc-sửa-ghi entity.
- Xóa reaction chỉ giảm counter khi row thực sự tồn tại.
- Counter không được nhỏ hơn 0.

---

## 8. Notification và domain event

Event đề xuất:

```text
PostCommentedEvent
CommentRepliedEvent
PostSharedEvent
PostReactedEvent
CommunityContentModeratedEvent
```

Quy tắc notification:

| Sự kiện | Người nhận |
|---|---|
| Comment bài | Tác giả bài |
| Reply comment | Tác giả comment cha |
| Share bài | Tác giả bài gốc |
| Reaction | Có thể thông báo gộp; không bắt buộc MVP |
| Admin hide | Tác giả nội dung |

Không notify nếu actor và recipient là cùng user.

Link notification:

```text
reference_type = COMMUNITY_POST
reference_id = postId
```

Frontend click notification sẽ tới:

```text
/community/posts/{postId}
```

---

## 9. Bảo mật và chống lạm dụng

### 9.1. Authorization

Trong `SecurityConfig`:

```text
/api/community/**          authenticated
/api/content-reports       authenticated
/api/admin/community/**    ADMIN
/api/admin/content-reports/** ADMIN
```

Service vẫn phải kiểm tra ownership. Không chỉ dựa vào route.

### 9.2. XSS

- Lưu plain text.
- React hiển thị bằng text node.
- Không dùng `dangerouslySetInnerHTML`.
- Không chấp nhận HTML rich text trong MVP.

### 9.3. Upload

- Kiểm tra magic bytes/MIME thực tế.
- Chỉ nhận JPEG, PNG, WEBP trong post MVP.
- Tối đa 5 MB mỗi ảnh theo cấu hình hiện tại.
- Tối đa 10 ảnh mỗi post.
- Không dùng tên gốc làm đường dẫn lưu.
- File content endpoint kiểm tra quyền xem post.

### 9.4. Rate limit đề xuất

| Hành động | Giới hạn khởi đầu |
|---|---:|
| Tạo post | 10/giờ/user |
| Sửa post | 30/giờ/user |
| Comment/reply | 60/giờ/user |
| Reaction | 120/phút/user |
| Report | 10/ngày/user |
| Upload ảnh | 50/giờ/user |

Các số này là cấu hình, không hard-code.

### 9.5. User block

Khi A chặn B:

- A không thấy bài mới của B trên feed.
- B không thể mở chat mới với A.
- Có thể vẫn thấy comment cũ ở dạng thu gọn tùy UI.
- Không gửi notification tương tác giữa hai bên.

---

## 10. Frontend module

### 10.1. Cấu trúc đề xuất

```text
frontend/src/features/community/
├── api/
│   ├── communityPostApi.ts
│   ├── communityCommentApi.ts
│   ├── communityReactionApi.ts
│   └── communityReportApi.ts
├── components/
│   ├── PostComposer.tsx
│   ├── PostCard.tsx
│   ├── PostHeader.tsx
│   ├── PostMediaGallery.tsx
│   ├── PostActions.tsx
│   ├── ReactionPicker.tsx
│   ├── ReactionSummary.tsx
│   ├── CommentComposer.tsx
│   ├── CommentItem.tsx
│   ├── CommentThread.tsx
│   ├── SharePostModal.tsx
│   ├── ReportContentModal.tsx
│   └── CommunityFeedSkeleton.tsx
├── hooks/
│   ├── useCommunityFeed.ts
│   ├── useCreatePost.ts
│   ├── usePostReaction.ts
│   ├── usePostComments.ts
│   └── useCommunityRealtimePatch.ts
├── pages/
│   ├── CommunityFeedPage.tsx
│   └── CommunityPostDetailPage.tsx
├── schemas/
│   ├── postSchemas.ts
│   └── commentSchemas.ts
└── types/
    └── community.ts
```

### 10.2. Route

Thêm vào vùng authenticated:

```tsx
<Route path="/community" element={<CommunityFeedPage />} />
<Route path="/community/posts/:postId" element={<CommunityPostDetailPage />} />
```

Cho phép tất cả role đã đăng nhập.

### 10.3. Feed UI

Mỗi `PostCard` gồm:

1. Avatar, tên, role badge và thời gian.
2. Menu sửa/xóa hoặc report.
3. Nội dung bài.
4. Gallery ảnh.
5. Bài gốc nếu là share.
6. Reaction summary.
7. Số bình luận và lượt chia sẻ.
8. Nút Cảm xúc, Bình luận, Chia sẻ.
9. Một số comment gần nhất hoặc link xem chi tiết.

Feed phải có:

- Loading skeleton.
- Error state và retry.
- Empty state.
- Infinite scroll hoặc nút tải thêm.
- Giữ vị trí scroll khi quay lại từ post detail.

### 10.4. Post composer

- Textarea tự mở rộng.
- Preview ảnh trước khi upload.
- Progress từng ảnh.
- Xóa ảnh trước khi đăng.
- Không cho submit khi file đang upload.
- Disable nút Đăng khi body rỗng và không có ảnh.
- Nếu API post thất bại, giữ nguyên draft để thử lại.

Có thể lưu draft ở `sessionStorage`, nhưng không lưu file binary.

### 10.5. Reaction optimistic update

1. Snapshot cache cũ.
2. Cập nhật `myReaction` và summary ngay.
3. Gọi PUT/DELETE.
4. Nếu lỗi, rollback snapshot.
5. Sau thành công, thay bằng response server.

Không dùng phép cộng đơn giản thiếu trường hợp đổi `LIKE` sang `LOVE`.

### 10.6. Comment UI

- Hiển thị comment theo thời gian tăng dần.
- Reply lùi vào một cấp.
- Chỉ tải replies khi người dùng mở.
- Edit inline cho tác giả.
- Confirm trước khi delete.
- Comment bị xóa nhưng có reply hiển thị placeholder.

### 10.7. Share UI

Modal gồm:

- Preview bài gốc.
- Ô nhập nội dung riêng.
- Nút Chia sẻ ngay.
- Nút Sao chép liên kết.
- Có thể dùng Web Share API nếu trình duyệt hỗ trợ, nhưng copy link là fallback bắt buộc.

---

## 11. React Query key đề xuất

```text
['community', 'feed', filters]
['community', 'post', postId]
['community', 'comments', postId]
['community', 'replies', commentId]
['community', 'user-posts', userId]
['admin', 'content-reports', filters]
```

Sau tạo post:

- Chèn vào đầu feed hiện tại.
- Hoặc invalidate feed nếu logic phức tạp.

Sau comment:

- Cập nhật detail post `commentCount`.
- Cập nhật feed card nếu post đang có trong cache.
- Thêm comment vào cache trang đầu phù hợp.

---

## 12. Test backend

### 12.1. Post

- [ ] Tạo bài chỉ có text thành công.
- [ ] Tạo bài chỉ có ảnh thành công.
- [ ] Bài rỗng bị từ chối.
- [ ] Body quá 5000 ký tự bị từ chối.
- [ ] Trên 10 ảnh bị từ chối.
- [ ] Không dùng được file của user khác.
- [ ] File sai purpose bị từ chối.
- [ ] Chỉ tác giả sửa/xóa được.
- [ ] Admin hide/restore có audit log.
- [ ] Feed không trả bài HIDDEN/DELETED.
- [ ] Cursor không gây trùng hoặc thiếu bản ghi.

### 12.2. Reaction

- [ ] Một user chỉ có một reaction/post.
- [ ] PUT cùng reaction không tăng count lặp.
- [ ] Đổi reaction không tăng total.
- [ ] DELETE hai lần không làm count âm.
- [ ] Không reaction bài đã bị ẩn/xóa.

### 12.3. Comment

- [ ] Tạo comment hợp lệ.
- [ ] Reply đúng post.
- [ ] Không reply vào reply cấp hai.
- [ ] Chỉ tác giả sửa/xóa.
- [ ] Comment count và reply count đúng.
- [ ] Notification không gửi cho chính người thao tác.

### 12.4. Share

- [ ] Share tạo một post mới.
- [ ] Share của share trỏ về bài gốc.
- [ ] Không share bài HIDDEN/DELETED.
- [ ] Xóa bài share giảm count đúng nếu chọn duy trì counter theo active share.

### 12.5. Report

- [ ] Không report target không tồn tại.
- [ ] Không tạo report PENDING trùng.
- [ ] Chỉ Admin xử lý report.
- [ ] Resolution được lưu và audit.

---

## 13. Test frontend

- [ ] Composer validate bài rỗng.
- [ ] Preview, xóa và retry upload hoạt động.
- [ ] Feed loading/error/empty đúng.
- [ ] Infinite loading không gọi lặp vô hạn.
- [ ] Reaction optimistic update và rollback đúng.
- [ ] Đổi reaction cập nhật từng nhóm đúng.
- [ ] Comment thêm mới hiển thị ngay.
- [ ] Không hiện edit/delete cho người khác.
- [ ] Share modal gửi đúng request.
- [ ] Report modal bắt buộc lý do.
- [ ] Click notification mở đúng bài.
- [ ] Nội dung dạng script được render như text, không chạy.

---

## 14. Chia nhỏ công việc thực hiện

### Phase F0 – Shared foundation

- [ ] Tạo `stored_files` và module file.
- [ ] Tạo `CursorPageResponse`.
- [ ] Tạo module safety/report.
- [ ] Thêm enum notification.

### Phase F1 – Database và domain

- [ ] Migration community.
- [ ] Entity post/comment/reaction.
- [ ] Repository và query cursor.
- [ ] Domain rule và counter update.

### Phase F2 – Post và feed API

- [ ] Create/update/delete post.
- [ ] Feed và post detail.
- [ ] Media attach transaction.
- [ ] Test ownership và cursor.

### Phase F3 – Interaction API

- [ ] Reaction.
- [ ] Comment/reply.
- [ ] Share.
- [ ] Notification events.

### Phase F4 – Frontend

- [ ] Route và navigation.
- [ ] Feed, composer, card.
- [ ] Reaction.
- [ ] Comment/reply.
- [ ] Share/report.

### Phase F5 – Moderation và hardening

- [ ] Admin moderation page.
- [ ] Rate limit.
- [ ] User block filtering.
- [ ] Security and concurrency tests.
- [ ] API documentation.

---

## 15. Checklist Definition of Done

- [ ] User của mọi role hợp lệ có thể đăng bài.
- [ ] Bài có text hoặc media, không thể rỗng.
- [ ] Tệp không bị truy cập trái phép.
- [ ] Reaction là idempotent.
- [ ] Comment chỉ có một cấp reply.
- [ ] Share không tạo chuỗi lồng vô hạn.
- [ ] Counter chính xác sau create/delete/retry.
- [ ] Feed cursor ổn định.
- [ ] Nội dung đã xóa/ẩn không xuất hiện sai quyền.
- [ ] Báo cáo và moderation có audit.
- [ ] Notification không spam self-action.
- [ ] Backend test, frontend test và build đều đạt.

---

## 16. Prompt thực hiện với Codex

```text
Đọc toàn bộ repository trước khi sửa.
Thực hiện workflow 01-workflow-dien-dan.md theo đúng kiến trúc modular monolith hiện tại.
Không sửa migration cũ; tạo migration mới sau version cao nhất đang có.
Ưu tiên REST + PostgreSQL, cursor pagination và shared file module.
Không render HTML do user nhập.
Chia việc thành các commit nhỏ: shared file, database/domain, post/feed API, reactions/comments/shares, frontend, moderation/tests.
Sau mỗi phase chạy backend test liên quan và frontend build/test.
Không bỏ qua ownership, idempotency, counter concurrency và file authorization.
Cập nhật tài liệu API sau khi hoàn thành.
```
