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
