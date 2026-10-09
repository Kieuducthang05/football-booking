# Báo cáo bảo mật ngày 10/10/2026

## Mã đặt lại mật khẩu cũ còn dùng được sau thay đổi bảo mật

### Nguyên nhân và rủi ro

`PasswordResetCode.canBeUsed` chỉ kiểm tra hạn dùng, số lần thử và trạng thái đã dùng. Nó chưa kiểm tra tài khoản có thay đổi bảo mật kể từ khi cấp mã hay không. Một người có mã cũ còn hạn có thể đặt lại mật khẩu ngay cả sau khi chủ tài khoản vừa đổi mật khẩu; khóa rồi mở khóa hoặc đổi vai trò cũng không làm mã cũ mất hiệu lực.

Trước sửa, 3 test hồi quy đều thất bại vì mã cũ được chấp nhận thay vì ném `PASSWORD_RESET_CODE_INVALID`. Bốn test dịch vụ hiện có vẫn đạt.

### Sửa đổi

- Ghi lại `auth_version` hiện tại vào từng mã khi tạo; yêu cầu phiên bản này trùng với tài khoản khi sử dụng. Tận dụng cơ chế tăng phiên bản đã có, không thay đổi logic đổi mật khẩu/vai trò hay khóa tài khoản.
- Mã không khớp phiên bản bị từ chối bằng lỗi chung hiện có, không đổi mật khẩu, không thu hồi thêm phiên và không tiết lộ lý do bảo mật cụ thể cho client.
- Giữ kiểm tra một lần sử dụng, thời hạn và số lần thử. Mã mới cấp sau thay đổi bảo mật vẫn dùng được; cập nhật tên/ảnh hồ sơ không vô hiệu hóa mã.
- Migration V39 thêm cột bắt buộc, đánh dấu các mã chưa dùng từ phiên bản cũ là đã dùng vì không biết chính xác phiên bản tài khoản tại lúc cấp. Bỏ default sau migration để thao tác tạo mã phải ghi phiên bản rõ ràng.
- Thêm test PostgreSQL lưu mã qua JPA, đổi mật khẩu rồi thử mã cũ qua HTTP; thêm dọn dữ liệu mã reset trước khi dọn tài khoản trong nhóm test tích hợp.

### Ảnh hưởng triển khai và giới hạn

- Người đang chờ mã được cấp trước nâng cấp cần xin mã mới. Không xóa tài khoản, lịch sử đặt sân hoặc đổi mật khẩu hàng loạt.
- Cần chạy V39 cùng phiên bản backend mới; dừng backend cũ trong quá trình nâng cấp, không để hai phiên bản cùng phục vụ. Bản cũ không ghi cột bắt buộc mới và chưa có kiểm tra phiên bản.
- Kiểm tra migration, luồng xin mã/reset thật và rollback trên staging trước production. Máy hiện không tìm thấy Docker; chưa chạy PostgreSQL, migration V39 hoặc test tích hợp mới. Không tuyên bố đã kiểm chứng giao dịch đồng thời trên database.
- Không giải quyết rủi ro hộp thư vẫn bị chiếm quyền: người kiểm soát hộp thư có thể xin mã mới. Không thay đổi cơ chế logout/JWT ở đợt trước.

### Kết quả kiểm chứng

- Trước sửa: 7 test dịch vụ, 3 failure tái hiện lỗi chấp nhận mã cũ, 0 error.
- Sau sửa: **29 test đạt, 0 failure, 0 error, 0 skipped; BUILD SUCCESS**. Gồm `PasswordResetServiceTests` (7), `PasswordResetCodeTests` (3), `AuthServiceTests` (9), `AuthenticationRevocationTests` (9), `AuthDataCleanupServiceTests` (1).
- Biên dịch thành công 483 file Java chính và 77 file test. Test PostgreSQL mới chỉ được biên dịch, chưa chạy; không tính vào 29 test đạt. Chưa chạy toàn bộ backend suite hoặc test tải.
- `git diff --check` đạt. Hướng dẫn triển khai đã bổ sung cảnh báo V39. Không push GitHub hoặc triển khai ứng dụng trong đợt này.
