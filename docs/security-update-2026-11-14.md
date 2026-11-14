# Báo cáo bảo mật ngày 14/11/2026

## Giảm dữ liệu trả về từ danh sách đánh giá công khai

### Bằng chứng và lý do

- GET `/api/stadiums/{id}/reviews` trước sửa dùng chung `ReviewResponse` với API tạo/sửa, trả cả bookingId và customerId cho người đọc công khai.
- Frontend `StadiumReviewList` chỉ dùng ID đánh giá, tên, số sao, ngày và nội dung; không cần hai ID nội bộ này.
- Loại bỏ liên kết định danh không cần thiết giúp giảm khả năng thu thập và liên kết dữ liệu. Không coi việc biết ID là bằng chứng vượt quyền đọc booking.

### Thay đổi

- Thêm `PublicReviewResponse` dạng allowlist, bỏ bookingId/customerId, dùng riêng cho danh sách công khai.
- Giữ response tạo/sửa và kiểm tra quyền sở hữu hiện có. Không thay đổi database, chính sách hiển thị tên hay nội dung người dùng đã đăng.
- Frontend dùng `PublicReview` cho trang danh sách; kiểu `Review` dành cho thao tác riêng vẫn giữ nguyên.
- Thêm test service/controller và JSON serialization, test response riêng, test component frontend với dữ liệu không có ID nội bộ; bổ sung assertion vào test tích hợp PostgreSQL.

### Tác động và giới hạn

- Client bên ngoài đang phụ thuộc hai trường bị loại bỏ cần cập nhật; frontend trong repository không sử dụng chúng ở danh sách công khai.
- Tên khách hàng vẫn công khai như trước, đây không phải ẩn danh hoàn toàn. Dữ liệu đã thu thập hoặc cache trước triển khai không được thu hồi bởi bản sửa.
- Test unit sử dụng repository giả lập và gọi controller trực tiếp, không chứng minh phân quyền HTTP/JWT hoặc hành vi database. Test frontend dùng hook dữ liệu giả lập.
- Chưa chạy PostgreSQL, migration hoặc triển khai; chưa sửa cơ chế xác nhận lại danh tính khi xóa tài khoản.

### Kết quả kiểm chứng

- Backend: `PublicReviewResponseTests` 2/2 đạt, 0 failure/error/skipped; Maven BUILD SUCCESS. Biên dịch 484 file chính và 80 file test. Assertion mới trong test PostgreSQL chỉ được biên dịch, chưa chạy.
- Frontend: `StadiumReviewList.test.tsx` 1/1 đạt, exit code 0; TypeScript `tsc -b --pretty false` đạt sau khi thêm test.
- `git diff --check` đạt. Không chạy toàn bộ suite, không push hoặc triển khai.

## Đợt mở rộng: xóa tài khoản, giới hạn thử và phân quyền

### 1. Xác thực lại trước xóa tài khoản

- Trước sửa, access token hợp lệ đủ để gọi DELETE `/api/users/me`. Bản sửa yêu cầu JSON có đúng một bằng chứng: `currentPassword` hoặc `googleCredential`.
- Mật khẩu được đối chiếu với hash của user hiện tại. Google credential qua verifier hiện có, sau đó đối chiếu provider subject với identity đã liên kết và ID user hiện tại; không liên kết tài khoản mới theo email.
- Chỉ sau khi xác nhận thành công mới xóa mềm, thu hồi refresh token và gỡ avatar. Sai bằng chứng không được tác động tới các dữ liệu này.
- Request giới hạn chiều dài, redaction trong toString, không đưa credential vào URL. Google token không thay thế access token: request vẫn cần Bearer token của tài khoản hiện tại.
- Đây là thay đổi hợp đồng API: client gọi DELETE không body nhận 400. Ví dụ body: `{"currentPassword":"<mật khẩu hiện tại>"}` hoặc `{"googleCredential":"<Google ID token>"}`; không gửi đồng thời hai trường. Frontend hiện chưa có luồng gọi API xóa tài khoản nên không bổ sung nút xóa mới trong đợt này.
- Google proof vẫn là ID token hợp lệ còn hạn theo verifier hiện có, chưa có nonce/challenge dùng một lần hoặc yêu cầu auth_time gần đây. Không gọi đây là MFA hay chống replay hoàn toàn. Nếu cả access token và bằng chứng bổ sung bị lộ thì vẫn có rủi ro.

### 2. Giới hạn thử thao tác bảo mật tài khoản

- Thêm action ACCOUNT_SECURITY cho xóa tài khoản và đổi mật khẩu, kiểm tra trước đối chiếu password/Google credential. Mặc định 5 lần/15 phút cho mỗi user/backend; tính cả lần thành công. Hai thao tác dùng chung hạn mức.
- Có thể cấu hình `ACCOUNT_SECURITY_RATE_LIMIT_MAX_REQUESTS` và `ACCOUNT_SECURITY_RATE_LIMIT_WINDOW`; tuân theo cờ bật/tắt activity-rate-limit hiện có.
- Bộ đếm in-memory, fixed-window: restart sẽ mất bộ đếm, nhiều instance chưa dùng chung, sát ranh giới hai cửa sổ có thể có burst. Không coi là chống brute force phân tán hoàn chỉnh.
- Kiểm tra mật khẩu hiện tại không quá 72 UTF-8 bytes trước khi xác minh ở luồng đổi/xóa, thống nhất giới hạn bcrypt đang dùng; không thay đổi hash hay mật khẩu đã lưu.

### 3. Quyền thông báo

- Bổ sung test list, unread/count, markRead, markAllRead đều truyền đúng user ID; ID không thuộc user bị từ chối và không ghi dữ liệu. Giới hạn page/size bị kiểm tra trước truy vấn.
- Chưa xác nhận lỗi mới ở các nhánh đã đọc; không sửa production chỉ để tạo thay đổi.

### 4. Lịch hoạt động chủ sân và dữ liệu công khai

- Bổ sung test người không sở hữu sân không đọc hoặc thay lịch, và sân không ACTIVE/không tồn tại không trả lịch công khai. Chặn trước truy cập repository lịch.
- Rà mã availability: chỉ trả slot/thời gian/giá/trạng thái, kiểm tra sân/field ACTIVE; không thấy thông tin khách đặt sân trong response vừa đọc. Chưa kiểm thử tải hoặc race trên PostgreSQL.

### Giới hạn kiểm chứng và triển khai

- Unit test dùng mock verifier Google/repository; chưa gọi Google thật, chưa chạy database hoặc kiểm thử HTTP có JWT thật. Test controller standalone không thay thế security filter chain.
- Test PostgreSQL luồng xóa được cập nhật: thiếu body 400, sai mật khẩu 403, user vẫn active rồi xóa bằng mật khẩu đúng; mới biên dịch, chưa chạy.
- Không migration, không xóa tài khoản thật, không push hoặc triển khai. Cần staging xác nhận Google, rollback, hạn mức và luồng xóa thật trước production.

### Kết quả đợt mở rộng

- Lượt cuối sau khi tiếp tục công việc: **47/47 test đạt, 0 failure/error/skipped, Maven BUILD SUCCESS, exit code 0**.
- Gồm: xác thực lại 10, controller xóa tài khoản 3, profile service 4, rate limit 4, thông báo 5, lịch hoạt động 3, thu hồi xác thực 9, reset mật khẩu 7, response đánh giá 2.
- Test controller dùng GlobalExceptionHandler thật để kiểm tra từ chối credential quá dài và không trả lại credential đó trong response lỗi; service vẫn là mock, không thay thế test toàn hệ thống.
- 84 file test Java đã biên dịch. Không cộng các lượt 17/44/47 trước đó vào tổng cuối vì chúng trùng test.
- `git diff --check` đạt. Chưa chạy toàn bộ suite, PostgreSQL hoặc Google thật.

## Đợt tiếp: rate limit không khớp khi ứng dụng có context path

### Bằng chứng trước sửa

- LoginRateLimitFilter và AuthRateLimitFilter so sánh URI đầy đủ với đường dẫn `/api/auth/...`. Servlet URI chứa cả context path, nên triển khai dưới `/booking` khiến filter bỏ qua `/booking/api/auth/...`.
- Test tái hiện trước sửa: 15 trường hợp, 7 failure và 8 đạt. Cả 7 endpoint login, register, google, forgot-password, reset-password, refresh-token, logout đều cho request thứ hai vượt hạn mức đi vào filter chain với context `/booking`.
- Rủi ro phụ thuộc triển khai có context path; chưa xác nhận production đang dùng cấu hình này. Không tuyên bố đã khai thác môi trường thật.

### Bản sửa và tác động

- Dùng helper lấy URI bên trong ứng dụng bằng cách bỏ đúng context path do servlet cung cấp.
- Áp dụng thống nhất cho kiểm tra endpoint, chọn cấu hình hạn mức và khóa bộ đếm auth; giữ nguyên giới hạn IP, thời gian, mã lỗi và Retry-After.
- Không decode URL, không bỏ các segment tùy ý, không đọc trực tiếp header proxy. Các đường dẫn không thuộc nhóm auth và phương thức không phải POST vẫn không bị filter này xử lý.
- Không thay đổi API, migration, frontend hoặc mặc định context path. Triển khai ở đường dẫn gốc giữ hành vi cũ; triển khai dưới prefix bắt đầu áp dụng hạn mức đúng.

### Phạm vi kiểm chứng

- Test sử dụng mock servlet request, filter thật và error writer giả lập; kiểm tra request bị dừng trước chain, gọi ghi lỗi 429 và Retry-After 30 giây tại mốc thời gian cố định.
- Chưa chạy embedded server với context path thật, reverse proxy, load test hay hệ thống nhiều instance. Cần kiểm tra trên staging; các giới hạn bộ đếm in-memory và tin cậy proxy vẫn giữ nguyên.
- Kết quả Maven ngày 14/11: trước sửa, 7/15 trường hợp trong nhóm context path thất bại; sau sửa, cả 15 trường hợp đạt. Lượt kiểm thử mở rộng đạt 44/44 (đã bao gồm 15 trường hợp này), không lỗi hoặc bỏ qua. Không phải kết quả của toàn bộ backend suite.
