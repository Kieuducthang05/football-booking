# BD-08 — Trạng thái và thao tác đặt sân

Base detached d701 tại `f561014d812d60e7cf9e6a3207bc6d6d3f0e2bfb`. [Manifest](tested-source.json) ghi SHA-256 file trên đĩa và Git blob sau chuẩn hóa dòng cho 30 file nguồn và test thay đổi. Phần còn lại kế thừa base. [Nhật ký](../../booking-demo-execution-log.md)

## DT-23

GET /api/bookings/{id} và GET /api/owner/bookings/{id} trả serverTime, allowedActions và paymentSummary sau khi kiểm tra chủ thể. Tóm tắt dùng payment mới nhất và các refund của payment đó, chỉ gồm phương thức, trạng thái, số tiền và ID refund. Không cấp quyền từ list hoặc kết quả lệnh. Lệnh kiểm tra lại trong transaction. V47, S2-07 và các endpoint legacy được giữ nguyên.

| Kiểm tra | Bằng chứng |
|---|---|
| Phân vai, nguồn, Clock, OpenAPI | BookingActionsHttpTests.onlineExpiryRestrictsCheckoutWithoutChangingBooking và offlineBoundariesAreDifferentForCashAndCancellation. Chủ sân không được checkout, khách khác nhận 404. Trước startAt có thể hủy, tại startAt chỉ Owner còn thu CASH, tại endAt Owner chỉ còn complete. Khách không nhận ownerActions |
| Customer | MockCheckout.test.tsx kiểm tra thiếu capability, thiếu quyền dù còn giờ, label, failure/retry, TIMEOUT, review và các refund. BookingPaymentPanel.test.tsx giữ VNPay và không cho khách chọn CASH. Quyền MOCK_CHECKOUT chỉ cho biết cửa sổ nghiệp vụ đang mở. UI còn kiểm tra evidence, không tự retry TIMEOUT |
| Owner | OwnerBookingManagement.test.tsx kiểm tra fixed slot không có confirm/reject kể cả PENDING_CONFIRMATION, tổng hợp MOCK và refund, từ chối hành động khi server trả tập rỗng, online không được thu tiền mặt hay hoàn tất. Giữ tương thích phản hồi HOURLY_LEGACY cũ thiếu tập quyền. Backend hiện tại vẫn từ chối confirm/reject |
| Router | CustomerBookings.test.tsx và OwnerBookingManagement.test.tsx mount trang chi tiết qua MemoryRouter. AppRoutes.test.tsx chạy trong cả lượt chọn lọc và đầy đủ |

## DT-24

- CreateBookingPage.test.tsx kiểm tra policy thiếu/sai, xung đột giữ sân, khóa, bảo trì, ngày cũ và số lần đọc lại lịch. OwnerBookingManagement.test.tsx kiểm tra ca bị tranh. CancellationAction.test.tsx kiểm tra preview đổi, đúng startAt, lý do bắt buộc và số tiền bằng 0.
- CustomerBookings.test.tsx quan sát hai query lịch đang hoạt động. Khi GET đổi sang EXPIRED, cả lịch sân và cụm sân đọc lại. Khi tạo, hủy hay hoàn tất, query đang mở đọc lại sau phản hồi và query không hoạt động bị đánh dấu cũ. Chi tiết pending, confirmed và refund chờ được đọc lại mỗi 15 giây khi trang hoạt động.
- MockCheckout.test.tsx dùng thời gian server năm 2020 để kiểm tra lệch đồng hồ. Bộ đếm từ expiresAt trừ serverTime, trừ tiếp thời gian trôi bằng performance.now(). Tại 00:00 không phát lệnh, không tự đổi trạng thái hoặc quyền. BookingActionsHttpTests so sánh chính xác deadline POST và PostgreSQL.
- [Chromium](chromium.txt) chạy với build Vite, JWT, Spring cổng ngẫu nhiên và PostgreSQL 17 Testcontainers có marker riêng. DemoHttpFixture tạo dữ liệu thử ban đầu và tiêm Clock. Không intercept API, sửa DB để tạo kết quả hay retry browser.

### Cùng một booking qua trình duyệt

BookingExperienceBrowserIT chạy [booking-experience.mjs](../../../frontend/booking-experience.mjs) ở America/Los_Angeles. Khách đăng nhập, vào trang đặt cụm sân 1 ngày 21/12/2026, chọn ca 06:00 và Field 1. POST trả booking 3, snapshot policy v1 của fixture, PENDING_PAYMENT. GET lịch sau commit không còn sân trống trong ca. Khách chọn SUCCESS, thấy CONFIRMED và PAID sau reload, xem mức hoàn 50% rồi hủy. GET cùng ID trả CANCELLED, PAID và refund 1 chờ hoàn 75.000 trên 150.000 VND mô phỏng.

Tài khoản ADMIN thử nghiệm gọi API chạy job và ACK_SUCCESS cho chính refund 1. Sau reload, UI khách hiển thị đã hoàn mô phỏng, không còn hủy hay countdown. Back về trang tạo thành công thấy trạng thái đã hủy. Mở lịch, chọn lại đúng ca, đúng sân khả dụng. Chỉ ba lệnh ghi booking từ trình duyệt. Kiểm tra SQL chỉ đọc xác nhận một booking và quan hệ payment, refund, occupancy đã release. Năm browser IT còn lại kiểm tra riêng retry, review, expiry, hủy Owner, thu tiền mặt và hoàn tất.

## Lệnh từ repo root

- Cài npm.cmd --prefix frontend ci --offline --no-audit --no-fund. Chạy npm.cmd --prefix frontend run build không đặt biến URL. Chỉ khi chạy Vitest đặt VITE_API_BASE_URL=http://localhost:8080. [Frontend](frontend.txt) gồm ui1 và ui2 với npm.cmd --prefix frontend test -- Booking MockCheckout CancellationAction AppRoutes --maxWorkers=4, sau đó local với npm.cmd --prefix frontend test -- --maxWorkers=4. Các lượt build và Vitest trong file đều exit 0.
- Java 21, JAVA_TOOL_OPTIONS=-Dfile.encoding=UTF-8. [Targeted](targeted.txt) chạy mvn.cmd -f backend/pom.xml '-Dtest=<lớp phân cách bằng dấu phẩy>' test với các tên lớp trong từng lượt. Initial exit 0, journey exit 1 trước sửa thời gian, actions và browser exit 0. Lượt browser trên build local dùng BookingActionsHttpTests,BookingExperienceBrowserIT,OfflineBrowserIT,CancellationBrowserIT,DemoRefundBrowserIT,MockCheckoutBrowserIT,ExpiryBrowserIT.
- Regression chạy mvn.cmd -f backend/pom.xml clean verify. Browser IT chạy tách biệt. Chỉ kiểm tra local các luồng liên quan BD-08, chưa chạy toàn bộ Playwright. Không gọi provider, không giao dịch thật, không dùng DB chung hoặc deploy. Không đánh dấu DEMO_READY.

## Hồi quy và giới hạn

[Clean verify](backend.txt) exit 0, [kết quả](result.json) và [từng test Surefire](suites.json). Có 451 test, gồm hai test HTTP mới. Sáu browser IT chỉ tính ở lượt browser. [Preflight](push-preflight.json) cho thấy GitHub Actions còn liệt kê backend-ci.yml nhưng cây Git tại parent chỉ có ci.yml, không có webhook, deployment, environment hay status bên ngoài. CI parent có hai lỗi đã biết, wrapper mode 100644 exit 126 và StadiumCard.test.tsx dòng 24 khác base URL. Kết quả local dùng môi trường đã nêu. Biên nhận sau push nằm ngoài commit.
