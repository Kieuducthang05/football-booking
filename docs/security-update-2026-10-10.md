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

## Rà soát tiếp: callback thanh toán và quyền đọc dữ liệu

### Phạm vi và kết luận

- Đọc luồng tạo/đọc thanh toán của khách hàng, đọc/ghi nhận tiền mặt của chủ sân, callback nhà cung cấp, bộ ký HMAC và URL checkout. Mã nguồn có ràng buộc chủ sở hữu trong truy vấn, kiểm tra chữ ký trước đọc database, giới hạn timestamp, so khớp số tiền/provider và kiểm tra transaction ID.
- Rà thêm truy vấn đánh giá công khai, tìm người dùng chat và chuẩn hóa URL hồ sơ sân. Có giới hạn phân trang; tìm người dùng chat loại tài khoản không hoạt động và quan hệ chặn hai chiều; URL tài liệu yêu cầu HTTPS, host hợp lệ và không có userinfo.
- Chưa xác nhận lỗ hổng mới trong phạm vi vừa đọc. Không thay đổi logic nghiệp vụ thanh toán hoặc tự điều chỉnh chính sách hoàn tiền. Đây không phải kết luận toàn bộ hệ thống đã an toàn.

### Bổ sung kiểm thử

- Test chữ ký trước đó chỉ có trường hợp thay timestamp. Bổ sung thay mã thanh toán, mã giao dịch, số tiền, trạng thái và lý do thất bại: chữ ký ban đầu phải bị từ chối.
- Kiểm tra không dùng lại chữ ký giữa các provider, từ chối chữ ký thiếu/sai định dạng/sai độ dài/sai giá trị.
- Kiểm tra chiều hợp lệ: số tiền tương đương `100000` và `100000.00`, chữ ký hex viết hoa và tiền tố được hỗ trợ vẫn được chấp nhận.
- Dùng bộ xác minh HMAC thật trong test service để xác nhận chữ ký sai bị chặn trước mọi truy vấn repository hoặc phát sự kiện.
- Chỉ bổ sung test và báo cáo; không có bản vá production, migration hoặc thay đổi API ở đợt rà soát tiếp này. Test không gọi cổng thanh toán thật và không kiểm chứng khóa/unique constraint PostgreSQL.

### Kết quả đợt rà soát thanh toán

- Trước bổ sung: 5/5 test đạt. Sau bổ sung: **14/14 test đạt**, 0 failure/error/skipped, BUILD SUCCESS: `PaymentSignatureServiceTests` 9, `PaymentServiceTests` 3, `PaymentCheckoutUrlFactoryTests` 2.
- Không cộng 5 với 14 vì 5 test cũ đã nằm trong lượt cuối. 77 file test Java biên dịch thành công; `git diff --check` đạt.
- Kiểm tra ownership/query và URL nêu trên là đọc mã nguồn, không phải test HTTP/database đã chạy trong đợt này. Những kịch bản đồng thời và tích hợp provider vẫn cần môi trường staging.
