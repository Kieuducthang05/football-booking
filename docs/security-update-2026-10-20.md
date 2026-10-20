# Báo cáo bảo mật ngày 20/10/2026

## 1. Cách ly bản nháp cộng đồng giữa các phiên đăng nhập

### Nguyên nhân và bằng chứng

- `PostComposer` lưu nội dung chưa gửi vào `sessionStorage` bằng khóa chung `community:post-draft`.
- Khi đăng xuất hoặc đổi danh tính, `AuthProvider` xóa token, cache và remount giao diện, nhưng trước sửa không xóa khóa này. Component được mở lại có thể đọc nội dung của tài khoản trước trong cùng tab.
- Test hồi quy dùng `AuthProvider` và `PostComposer` thật với API xác thực giả lập. Trước sửa: 12 test, 11 đạt và 1 thất bại; sau logout mong đợi khóa bản nháp là `null`, thực tế còn `"private draft from A"`.
- Đính chính phạm vi báo cáo 08/10: test bản nháp trước đó chỉ kiểm tra state trong bộ nhớ; chưa chứng minh đã xóa bản nháp trong sessionStorage.

### Sửa đổi

- Khi xóa phiên xác thực, xóa thêm đúng khóa bản nháp cộng đồng; không dùng `sessionStorage.clear()` và không tác động dữ liệu không liên quan.
- Dùng chung hằng số khóa giữa nơi lưu bản nháp và nơi xóa phiên, tránh sai lệch tên khi bảo trì.
- Giữ nguyên cơ chế xóa phiên ngay khi logout đang chờ phản hồi, remount giao diện và chặn kết quả bất đồng bộ của phiên cũ.
- Không thay đổi backend, database, refresh-token rotation hoặc chính sách xóa tài khoản.

### Tác động và phạm vi kiểm thử

- Bản nháp chưa gửi bị xóa khi logout, đổi tài khoản thành công hoặc phiên bị xóa do xác thực thất bại. Bài đã đăng trên server không bị ảnh hưởng.
- Refresh token bình thường trong cùng phiên giữ nguyên bản nháp.
- Thêm kiểm tra logout A rồi login B, đổi trực tiếp bằng mật khẩu/Google, bảo toàn dữ liệu storage không liên quan và bảo toàn bản nháp khi refresh.
- Đây là test component trong môi trường Vitest, không phải kiểm thử E2E với trình duyệt/backend thật. Không tuyên bố giải quyết XSS hoặc truy cập trực tiếp storage bởi người kiểm soát máy.

## 2. Các mục chưa sửa trong đợt này

- Response đánh giá công khai còn dùng kiểu chứa bookingId/customerId: cần tách hợp đồng response công khai và kiểm tra frontend trước thay đổi.
- Xác nhận lại danh tính khi xóa tài khoản: cần thiết kế riêng cho tài khoản mật khẩu và Google; không tự thêm yêu cầu mật khẩu khiến tài khoản Google mất khả năng sử dụng.
- Kiểm thử đồng thời cleanup/gắn evidence trên PostgreSQL vẫn chưa được thực hiện trong đợt này.

## 3. Kết quả kiểm chứng

- Lượt cuối: TypeScript `tsc -b --pretty false` đạt, sau đó Vitest chạy hai nhóm `AuthProvider.test.tsx` và `CommunityForum.test.tsx`: 26/26 đạt, exit code 0, không ngắt tiến trình.
- Trước đó TypeScript phát hiện hàm đăng nhập Google tùy chọn trong kiểu context; đã sửa cách gọi trong test, không thay đổi API production.
- `git diff --check` đạt. Chưa chạy toàn bộ frontend suite, kiểm thử trình duyệt thật hoặc backend suite vì bản sửa chỉ tác động lưu trữ phiên frontend.
- Không push hoặc triển khai trong đợt này.
