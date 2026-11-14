# Báo cáo bảo mật 15/11/2026: giới hạn bộ nhớ bộ đếm đăng nhập

**Phạm vi:** bộ đếm của POST /api/auth/login trên một backend.

- Trước sửa, bước kiểm tra số IP đang theo dõi và bước thêm/cập nhật IP vào map là hai thao tác riêng. Khi gần đầy, nhiều luồng có thể đồng thời nhận chỗ còn lại. Đây là phát hiện từ mã nguồn, không phải sự cố đã quan sát trên production.
- Sau sửa, mỗi cửa sổ giữ tối đa 10.000 khóa IP và một bộ đếm số nguyên dùng chung cho IP mới khi đầy. Chọn nhóm và cập nhật số lần dùng chung một khóa đồng bộ; xác thực mật khẩu và ghi response nằm ngoài khóa.
- Request đầu tiên của cửa sổ mới xóa các bộ đếm cũ và bắt đầu phân bổ lại chỗ. IP đã được theo dõi vẫn có hạn mức riêng khi bảng đầy. API, cấu hình hạn mức và cách xử lý context path không đổi.
- Kiểm thử: bộ đếm nhỏ kiểm tra tách quota, rollover và Retry-After; tám client đồng thời với hai chỗ và một lượt overflow chỉ được nhận tổng cộng ba lượt. Đây không phải kiểm thử hiệu năng.
- Chưa kiểm thử tải trên staging; cần đo độ trễ khi nhiều luồng cùng tranh khóa hoặc khi xóa bảng đủ 10.000 mục. Bộ đếm vẫn riêng từng backend, mất khi restart. Không thay đổi bộ đếm auth khác, proxy hay database.
- Maven offline: 20/20 test đạt (2 bộ đếm mới, 1 login filter, 2 auth filter, 15 context path), không lỗi hoặc bỏ qua. Chưa chạy toàn bộ suite.
