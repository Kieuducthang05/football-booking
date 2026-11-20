# Kiểm tra và bảo trì ngày 20/11/2026

## Minh chứng xác minh sân

- Trang chi tiết quản trị hiển thị tiêu đề của minh chứng HTTPS dưới dạng liên kết. Trước đây, khi đã có tiêu đề, trang chỉ hiện văn bản và quản trị viên không mở được tài liệu từ đó.
- Dùng chung quy tắc kiểm tra URL cho form và các màn hình đọc hồ sơ. Minh chứng dùng HTTPS tuyệt đối, không kèm thông tin đăng nhập trong URL. Liên kết bản đồ dùng các tên miền Google Maps mà backend đã chấp nhận. Dữ liệu cũ dùng HTTP hoặc sai định dạng không tạo liên kết bấm được.
- Hai màn hình quản trị dùng cùng nút tải file, có trạng thái đang tải, thông báo lỗi và hỗ trợ thử lại. Yêu cầu chưa hoàn tất được hủy khi rời màn hình. Tệp được tải xuống qua thuộc tính `download` của trình duyệt.

## Form hồ sơ cá nhân

Form chỉ hiện sau khi có hồ sơ và dùng ngay họ tên, số điện thoại từ API khi khởi tạo. Trước đây, dữ liệu cũ có thể được điền sau khi người dùng bắt đầu sửa. Một lượt Vitest ghi nhận yêu cầu cập nhật gửi tên cũ nối với tên mới. Kiểm tra hồi quy xác nhận giá trị ban đầu và dữ liệu gửi sau khi sửa.

## Kiểm thử

- Vitest đạt 140/140 test trong 38 file. Lượt xác minh dùng 3 worker và timeout 30 giây cho mỗi test để phù hợp với máy Windows. TypeScript và Vite build thành công. Test giao diện kiểm tra liên kết có tiêu đề, hồ sơ HTTP cũ, lỗi tải file và thử lại.
- Nhóm backend chạy tại máy có 286 test đạt, một test liên kết tượng trưng bị bỏ qua do Windows thiếu quyền tạo liên kết. Nhóm này không gồm test cần PostgreSQL hoặc Docker. Test WebSocket dùng hạn xác thực 3 giây trong fixture và vẫn xác minh mã đóng 1008. Test dùng đồng hồ giả kiểm tra mốc 10 giây mặc định.
- Cả 10 test khôi phục file và bộ test shell tạo archive đều đạt. Kiểm tra vòng đời backup PostgreSQL trong container còn chờ môi trường có Docker.

## Tích hợp với main

Commit `ca32fb5` trên `main` chứa thay đổi VNPay. Kiểm tra ghép nhánh phát hiện chín file xung đột, chủ yếu ở mã thanh toán, cấu hình và test. Flyway cũng có hai cặp migration trùng số.

| Số | Nhánh bảo mật | main |
| --- | --- | --- |
| V37 | Theo dõi trạng thái xóa file vật lý | Tạo bảng lần thử thanh toán và sự kiện VNPay |
| V38 | Thêm phiên bản xác thực tài khoản | Hoàn tất thanh toán nguyên tử |

Việc tích hợp cần đối chiếu lịch sử Flyway của các cơ sở dữ liệu đang dùng để chọn thứ tự nâng cấp. Kết quả kiểm thử trong đợt này áp dụng cho nhánh bảo mật hiện tại.
