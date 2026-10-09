# Báo cáo bảo mật ngày 09/10/2026

## 1. Logout sau khi refresh token được xoay vòng

### Lỗi xác nhận trong mã nguồn

`AuthService.logout` chỉ gọi `revoke` trên bản ghi token được gửi lên. Khi refresh đã đổi token A thành B, A đã bị thu hồi, nên logout bằng A không làm B mất hiệu lực. Điều này có thể xảy ra khi yêu cầu refresh và logout xử lý gần nhau: frontend đã xóa phiên cục bộ nhưng token thay thế vẫn có thể gia hạn trên máy chủ.

### Phương án sửa và lý do

- Dùng `revokeFamily` để thu hồi toàn bộ refresh token thuộc cùng lần đăng nhập, dựa trên `familyId` lấy từ bản ghi đã tìm bằng hash và khóa cập nhật. Không nhận family ID do client tự khai báo.
- Áp dụng cả khi token được gửi đã bị thay thế, thu hồi hoặc hết hạn nhưng còn được lưu: trạng thái của token cũ không chứng minh token kế tiếp đã mất hiệu lực.
- Không gọi thu hồi toàn bộ tài khoản hoặc tăng `auth_version`: các lần đăng nhập độc lập trên thiết bị khác có family riêng và cần được giữ nguyên.
- Token không tồn tại vẫn là thao tác không làm gì; giữ hợp đồng logout HTTP 204 và khả năng gọi lặp. Không thêm migration, không sửa frontend hay dữ liệu admin/đặt sân.

### Giới hạn cần lưu ý

- Access token đã cấp vẫn còn hiệu lực đến TTL nếu tài khoản chưa có thay đổi bảo mật khác. WebSocket gắn với JWT đó cũng chưa được thu hồi ngay theo từng family. Đợt này sửa việc tiếp tục **gia hạn**, không tuyên bố logout lập tức vô hiệu hóa mọi JWT.
- Nếu logout không tới máy chủ do mất mạng, việc xóa phiên cục bộ không đảm bảo máy chủ đã thu hồi token.
- Nếu bản ghi token cũ đã bị dọn khỏi database, máy chủ không thể suy ra family chỉ từ hash không còn tồn tại.
- Kiểm thử khóa/transaction đồng thời cần PostgreSQL thật; unit test mock không chứng minh được tính đúng đắn của khóa database. Máy hiện không tìm thấy lệnh Docker; chưa triển khai lên production.

### Kiểm chứng

- Trước sửa: chạy `AuthServiceTests` có 9 test, 4 failure đúng tại yêu cầu thu hồi family; không có error. Đây là bước tái hiện lỗi, không phải kết quả cuối.
- Sau sửa: **24 test đạt, 0 failure, 0 error, 0 skipped; BUILD SUCCESS**. Gồm `AuthServiceTests` (9), `AuthenticationRevocationTests` (9), `PasswordResetServiceTests` (4), `AuthDataCleanupServiceTests` (1), `AuthenticationRequestDiagnosticTests` (1).
- 5 trường hợp unit mới: logout bằng token còn hoạt động, đã thay thế, đã thu hồi, đã hết hạn; logout bằng token không tồn tại. Kiểm tra gọi đúng family, không cập nhật tài khoản hoặc tăng phiên bản xác thực.
- Bổ sung 3 test PostgreSQL trong `AuthIntegrationTests`: logout bằng token đầu chuỗi sau hai lần xoay vòng và giữ phiên đăng nhập độc lập; token logout không tồn tại không ảnh hưởng phiên hợp lệ; refresh/logout đồng thời trên cùng token không để lại refresh token chưa thu hồi.
- Trong test chuỗi xoay vòng, kiểm tra token mới nhất trước, không refresh lại token cũ trước đó: replay token cũ tự kích hoạt thu hồi family và có thể che mất lỗi logout.
- 483 file Java chính và 76 file Java test biên dịch thành công. Ba test PostgreSQL mới **chỉ đã biên dịch, chưa chạy**; không cộng vào 24 test đạt. `git diff --check` đạt.
- Không chạy lại toàn bộ backend/frontend suite vì phạm vi sửa ở service logout. Không thay đổi chữ ký API, schema database, TTL JWT hoặc cấu hình WebSocket.
