# Bảo trì bảo mật ngày 16/11/2026

## Giới hạn thời gian chờ SMTP

Luồng đặt lại mật khẩu gọi JavaMailSender đồng bộ. Cấu hình trước đó chưa đặt giới hạn kết nối, đọc hoặc ghi SMTP, có thể giữ luồng xử lý khi máy chủ mail không phản hồi.

Đặt mặc định 5000 ms cho từng thao tác. Các biến MAIL_SMTP_CONNECTION_TIMEOUT_MS, MAIL_SMTP_READ_TIMEOUT_MS và MAIL_SMTP_WRITE_TIMEOUT_MS được truyền qua Compose và có trong hai file môi trường mẫu. Mức này là lựa chọn vận hành ban đầu, có thể điều chỉnh theo độ trễ máy chủ mail. Đây là giới hạn cho từng thao tác, tổng thời gian gửi có thể dài hơn.

Maven chạy đạt 11/11 test, không bỏ qua. Test mới mở TCP loopback và giữ im lặng sau khi nhận kết nối SMTP, xác nhận bên gửi trả lỗi trong thời gian kiểm tra. Mười test còn lại kiểm tra dịch vụ đặt lại mật khẩu và mã xác nhận. Đã đối chiếu ba biến giữa cấu hình ứng dụng, Compose và file mẫu. Chưa kiểm tra timeout ghi dưới tải hoặc kết nối nhà cung cấp SMTP thật.

Tham khảo tài liệu Spring Boot về giới hạn SMTP và các giá trị mặc định vô hạn.
https://docs.spring.io/spring-boot/reference/io/email.html
