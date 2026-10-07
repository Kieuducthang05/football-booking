# Báo cáo cập nhật bảo mật — 08/10/2026

Repository: `football-booking-security`.
Nhánh: `security/disable-prod-api-docs`.
Tác giả commit: `Thanhduc15 <mtd150606@gmail.com>`.

## 1. Commit phần công việc tồn đọng

### `7ceaaa3` — quản lý file và khôi phục dữ liệu

- Kiểm tra tiêu đề, tên file và danh mục bằng chứng trước khi ghi file xuống ổ đĩa. Đăng ký dọn file khi giao dịch rollback; dọn phần file đã ghi nếu upload thất bại. Mục đích: hạn chế file mồ côi chiếm dung lượng hoặc chứa dữ liệu không còn được quản lý trong database.
- Áp dụng quota upload chung tại tầng service, bao phủ cả API file và luồng upload bằng chứng chủ sân. Mặc định 60 yêu cầu/giờ/người dùng, vẫn giữ giới hạn riêng cho post và chat. Quota chạy theo từng instance, không phải giới hạn dung lượng tổng hay quota phân tán.
- Thêm migration V37 và tác vụ thử lại việc xóa file vật lý. File đã đánh dấu DELETED nhưng chưa xóa thành công được giữ ở danh sách cần xử lý; một file lỗi không làm ngừng xử lý các file còn lại.
- Thay khôi phục trực tiếp bằng script kiểm tra archive trước khi thay dữ liệu: từ chối đường dẫn vượt thư mục, link, tên trùng, archive hỏng; staging file mới; giữ file cũ và hỗ trợ rollback khi thay thế thất bại. Mục đích: giảm rủi ro ghi đè ngoài phạm vi và mất dữ liệu trong quá trình restore.
- Cập nhật hướng dẫn triển khai và khôi phục. Restore cần dừng backend, đủ dung lượng staging và kiểm tra nguồn backup đáng tin cậy. Kiểm tra tính toàn vẹn gzip không xác thực người tạo backup.

### `bd45a8e` — quyền chặn trong cộng đồng

- Kiểm tra quan hệ chặn cả hai chiều với tác giả bài gốc mỗi lần trả bài chia sẻ. Bài gốc không được phép xem chỉ giữ mã tham chiếu và `available=false`; nội dung, tác giả, media, trạng thái quản trị và thời điểm tạo được che.
- Giữ lời bình của người chia sẻ khi người đó vẫn được phép tương tác với người xem. Không tải metadata media của bài gốc đã bị che.
- Chặn đọc chuỗi trả lời bằng ID bình luận gốc bị chặn; chặn gửi trả lời trước khi lưu bình luận hoặc tạo thông báo. Mục đích: ngăn dùng ID đã biết để tiếp tục tương tác sau khi chặn.
- Sửa giao diện để xử lý dữ liệu bị che, ngăn chia sẻ lại bài gốc không thể xem; làm mới cache cộng đồng sau thao tác chặn/bỏ chặn thành công.

Kiểm thử trước hai commit: 35 test backend đạt, 15 test frontend đạt, 7 test script restore đạt; TypeScript và kiểm tra whitespace đạt.

## 2. Hạng mục mới: thu hồi xác thực và phiên chat

### Vấn đề được xác nhận

Trước sửa đổi, đổi/đặt lại mật khẩu chỉ thu hồi refresh token. Access token còn thời hạn tiếp tục được chấp nhận. WebSocket chỉ kiểm tra JWT lúc CONNECT, nên subscription đã tạo có thể tiếp tục nhận nội dung sau khi quyền tài khoản thay đổi. Token của tài khoản bị khóa còn có khả năng được dùng lại sau khi mở khóa.

### Sửa đổi và lý do

1. Thêm `auth_version` cho tài khoản và refresh token bằng migration V38. JWT mới mang phiên bản này. Tăng phiên bản khi đổi mật khẩu, đổi vai trò, khóa hoặc xóa tài khoản; chỉnh sửa hồ sơ thông thường không làm mất phiên.
2. Kiểm tra phiên bản khi xác thực JWT và khi gia hạn refresh token. Nếu phiên bản cũ, từ chối token; refresh token cũ không thể lấy JWT mới để vượt qua việc thu hồi. Mở khóa hoặc đổi vai trò trở lại không phục hồi phiên cũ.
3. Token trước migration được xem là phiên bản 0, tương ứng dữ liệu migration mặc định. Sau thay đổi bảo mật đầu tiên, chúng bị thu hồi như các token khác. Chữ ký, issuer, loại token và thời hạn vẫn được kiểm tra qua decoder hiện có.
4. Theo dõi JWT của từng kết nối WebSocket. Kiểm tra tài khoản/phiên bản và thời hạn trước các thao tác STOMP và trước mỗi nội dung gửi xuống client. Khi không còn hợp lệ, bỏ nội dung và đóng kết nối. Chỉ kiểm tra lúc SUBSCRIBE sẽ không bảo vệ các subscription đã tạo từ trước, vì vậy kiểm tra outbound là bắt buộc.
5. Đặt lịch đóng kết nối tại thời điểm token hết hạn, kể cả khi client không gửi thêm thao tác. Hủy tác vụ khi kết nối kết thúc để tránh giữ dữ liệu phiên không cần thiết.
6. Frontend dừng reconnect bằng token cũ khi socket bị đóng theo chính sách xác thực, rồi sử dụng chung một yêu cầu refresh với HTTP. Mục đích: duy trì chat khi chỉ hết hạn access token và tránh refresh đồng thời làm kích hoạt phát hiện sử dụng lại refresh token.
7. Sau đổi mật khẩu thành công, giao diện kết thúc phiên và chuyển sang đăng nhập với thông báo sử dụng mật khẩu mới. Điều này phù hợp với việc thu hồi cả access và refresh token.

### Kết quả kiểm thử

- 31 test backend của nhóm xác thực và WebSocket đạt, không có failure/error.
- Có test JWT ký thật: token mang phiên bản mới, JWT ký hợp lệ nhưng thuộc phiên bản cũ bị từ chối.
- Có test refresh token sau đổi mật khẩu, khóa/mở khóa và đổi vai trò; có test không thu hồi phiên vì thay đổi hồ sơ thông thường.
- 3 test WebSocket thật qua Tomcat và STOMP localhost đạt: ngăn subscription cũ nhận nội dung sau đổi mật khẩu; ngăn thao tác inbound sau khóa/mở khóa; đóng phiên idle khi token hết hạn. Storage tài khoản trong nhóm test này được thay bằng repository mock, không phải PostgreSQL.
- Có test từ chối outbound và đóng socket khi storage xác thực gặp lỗi; kiểm tra dọn tác vụ expiry khi đóng kết nối.
- 9 test frontend của nhóm gia hạn, vòng đời chat, phiên đăng nhập và trang hồ sơ đạt. TypeScript đạt.
- Toàn bộ 481 file Java chính và 75 file Java test biên dịch thành công. Bổ sung test PostgreSQL cho access/refresh token sau mở khóa và access token sau đổi mật khẩu.

## 3. Tác động triển khai và giới hạn kiểm chứng

- Người dùng cần đăng nhập lại sau đổi/đặt lại mật khẩu, thay đổi vai trò hoặc khóa/mở khóa tài khoản. Việc tăng phiên bản xác thực tự nó không xóa hồ sơ, đặt sân hoặc lịch sử; thao tác xóa tài khoản vẫn theo luồng hiện có.
- Kết nối idle có quyền đã bị thu hồi có thể còn mở đến lúc hết hạn; mọi nội dung inbound/outbound tiếp theo đều được kiểm tra và từ chối trước khi xử lý/gửi dữ liệu. Đóng socket không thu hồi được nội dung đã gửi hợp lệ trước đó.
- WebSocket đọc trạng thái xác thực từ database mỗi lần kiểm tra. Cần đánh giá tải nếu có nhiều phiên và sự kiện. Khi database xác thực gặp lỗi, hệ thống từ chối và đóng phiên thay vì tiếp tục gửi dữ liệu không thể xác minh.
- Cần cập nhật tất cả backend instance và frontend cùng phiên bản để áp dụng đầy đủ cơ chế này. Không để backend cũ phục vụ song song với backend mới, vì bản cũ chưa kiểm tra phiên bản xác thực.
- Máy kiểm thử chưa có Docker: migration V37/V38, các test PostgreSQL và restore trong container Linux chưa được chạy. Test socket localhost không thay thế test migration/database. Chưa triển khai hoặc chạy migration trên database thật.
- Đăng xuất một phiên hiện vẫn thu hồi refresh token của phiên đó; access token đã cấp còn tới TTL. Thu hồi riêng từng phiên và JWT khi phát hiện refresh-token replay là phạm vi còn cần rà tiếp; không thể thay bằng tăng phiên bản toàn tài khoản mà không thay đổi hành vi đăng xuất trên các thiết bị khác.
- Các commit được tạo cục bộ. Chưa push lên GitHub.
