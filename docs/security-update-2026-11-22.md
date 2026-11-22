# Tích hợp VNPay và bảo mật ngày 22/11/2026

Nhánh `thanhduc15/integrate-vnpay-security` kết hợp `main` tại `ca32fb5` với nhánh bảo mật tại `bd4de64`. Công việc thực hiện trong worktree riêng.

## Lịch sử migration

Hai nhánh đã dùng số V37 và V38 cho các thay đổi khác nhau. Bản tích hợp giữ nguyên nội dung migration VNPay V37–V38 để Flyway tiếp tục xác minh checksum của các database đã chạy nhánh `main`. Ba migration bảo mật lần lượt chuyển sang V39 để ghi nhận xóa file vật lý, V40 để theo dõi phiên bản xác thực của tài khoản và V41 để gắn mã đặt lại mật khẩu với phiên bản đó. Nội dung SQL của cả ba migration bảo mật giữ nguyên.

Trên PostgreSQL tạm, test nâng cấp từ V38 xác nhận checksum VNPay giữ nguyên, tài khoản cũ được bổ sung phiên bản xác thực và file đã đánh dấu xóa vẫn đủ điều kiện dọn. V41 vô hiệu hóa mã đặt lại mật khẩu đang chờ được cấp trước nâng cấp. Người dùng gặp trường hợp này cần xin mã mới. [Quy tắc migration Flyway](https://documentation.red-gate.com/flyway/flyway-concepts/migrations/versioned-migrations)

## Thanh toán và cấu hình triển khai

- Chính sách truy cập công khai của thanh toán cho phép GET tại `/api/payments/vnpay/ipn` và `/api/payments/vnpay/return`. IPN đối chiếu chữ ký, merchant, giao dịch và số tiền trước khi xác nhận thanh toán và đặt sân trong cùng giao dịch cơ sở dữ liệu. Khi sự kiện được gửi lại, thay đổi trạng thái chỉ áp dụng một lần. Return cung cấp kết quả đối chiếu để hiển thị. [Luồng xác nhận thanh toán VNPay](atomic-paid-to-confirmed.md)
- Payload và endpoint callback mô phỏng được thay bằng hợp đồng VNPay. Compose truyền đủ 12 biến cấu hình VNPay đến backend. File môi trường mẫu để trống giá trị do merchant cấp. Swagger bật ở profile local và tắt ở production. Bootstrap admin ở production cần bật chủ động và cung cấp thông tin qua biến môi trường. [Hướng dẫn cấu hình](../backend/deploy/DEPLOYMENT.md)
- Tạo lại snapshot OpenAPI từ backend. Bản đồ API phản ánh hai endpoint VNPay, phương thức tạo thanh toán `VNPAY`, xác minh lại khi xóa tài khoản và DTO đánh giá công khai. [Bản đồ API](frontend-api-map.md)

## Kết quả kiểm thử

- Frontend đạt 140 test và build thành công. Docker Compose kiểm tra thành công cấu hình production, backup và restore.
- Backend đạt 42 test khi chạy lại nhóm migration, xác thực, WebSocket và OpenAPI. 11 test hồ sơ người dùng đạt trong lượt riêng. Cấu hình hai lớp test MockMvc tránh dùng chung quota theo IP, trong khi lớp test chuyên biệt tiếp tục kiểm tra quota. Test xuất OpenAPI bật API docs riêng, và test hết hạn JWT của WebSocket xác nhận kết nối thành công trước khi chờ hết hạn.
- Lượt backend đầy đủ trên PostgreSQL 17.9 tạm ghi nhận 502 test. Có 500 test đạt, một test WebSocket hết thời gian chờ bắt tay và một test symlink bị bỏ qua do quyền trên Windows. Sau khi tăng thời gian chờ bắt tay của fixture lên 15 giây, cả sáu test WebSocket đạt trong lượt chạy lại. Tổng hợp hai lượt, 501 test đạt và một test bị bỏ qua. Toàn bộ 35 test VNPay và 10 test migration đều đạt trong lượt đầy đủ.
- Backend được kiểm thử bằng Java 24 với mục tiêu biên dịch Java 21. Bản sao phục vụ kiểm thử dùng PostgreSQL cục bộ thay cho container. Cấu hình Testcontainers trong repo được giữ cho CI.

## Điều kiện nâng cấp

Phép thử riêng xác nhận Flyway dừng trước khi chạy thêm migration trên lịch sử V37–V39 của nhánh bảo mật cũ. Với database thuộc lịch sử này, cần đối chiếu `flyway_schema_history` và thử lộ trình chuyển đổi trên bản sao trước khi triển khai. Kiểm thử sandbox với cấu hình do merchant VNPay cấp và chạy image bằng Docker còn chờ môi trường tương ứng. [Hướng dẫn đối chiếu lịch sử](../backend/deploy/DEPLOYMENT.md#kiểm-tra-lịch-sử-trước-khi-tích-hợp-vnpay-và-bảo-mật)
