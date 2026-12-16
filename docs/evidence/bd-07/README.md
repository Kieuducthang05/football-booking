# BD-07 — Kiểm chứng Owner offline

Worktree e2c1, detached tại `926f33e3531815ee92f51f44a42f499d72ece948`. [Manifest](tested-source.json) ghi SHA-256 nội dung đã kiểm thử và Git blob cho 21 file backend, frontend và test thay đổi. Mọi file nguồn khác theo parent. [Thiết kế](../../demo-offline.md) · [Nhật ký](../../booking-demo-execution-log.md)

## Ma trận

DemoHttpFixture chạy PostgreSQL 17 Testcontainers riêng có marker, Spring Boot cổng ngẫu nhiên, đăng nhập HTTP lấy JWT, tài khoản, sân, ca và policy giả. Chỉ fixture tạo dữ liệu ban đầu và lỗi thử nghiệm. Các lệnh nghiệp vụ gọi API thật hoặc worker Spring. Clock inject trong test.

| ID | Bằng chứng |
|---|---|
| DT-20 | OfflineHttpTests.roleObjectSourceAndServerAmount kiểm tra tạo offline đúng sân, sai Owner, Customer chọn CASH khi đặt hoặc tạo payment, 401/403/404, trường thừa, sai nguồn online đã trả, cờ trên chi tiết và OpenAPI. OwnerOfflineBookingIntegrationTests bao phủ tranh chỗ và rollback khi tạo |
| DT-20 | receiptRollbackReplayAndSeparateCashRefund dùng trigger sau INSERT biên nhận, xác minh rollback rồi retry, 150000 VND, actor, reference, lý do, key, paidAt, bất biến, payload khác, Owner khác, replay sau hủy và sau ACK. Một thông báo PAYMENT_PAID mỗi người nhận. CancellationHttpTests và DemoRefundHttpTests giữ đường cũ và ACK riêng |
| DT-20 | tenConcurrentDuplicateCollectionsVersusCancellation dùng 10 barrier ba luồng. Hai PATCH thu cùng key đều 200 hoặc đều 409, hủy 200. Mỗi booking chỉ có một lần release và số biên nhận, payment paid, refund toàn phần đều khớp. Không đòi hỏi thứ tự thắng cụ thể |
| DT-20/21 | collectionDuringPlayAndLegacyRouteShareTheDeadline kiểm tra thu trước endAt 1 ns, giờ trả về và replay, cả hai API từ chối ngay tại endAt khi worker chưa chạy |
| DT-21/22 | endBoundaryAndManualWorkerRacePreserveEvidence kiểm tra ngày HCM khác UTC, trước 1 ns, đúng hạn và sau 37 giây, HTTP Owner tranh với BookingAutoCompletionJob, replay và chạy lại. So JSON payment và receipt trước/sau, giữ UNPAID, không sinh refund, mỗi booking có một history, một thông báo COMPLETED, thời điểm và correlation release đúng |
| DT-21/22 | [22 test S2-07](../../system-auto-completion.md) gồm concurrentManualAndSystemCompletionShareGuardAndAtomicRelease, unpaidReviewAndUnresolvedRefundEvidenceCannotBlockOrBeChangedByCompletion, onlinePaymentReviewRemainsUnresolvedAfterCompletion. Hồi quy history, release, publication, metadata, lock timeout, retry, backoff và multi-instance. Không có mô hình settlement/payout để xác nhận xử lý tiền thật |
| V47 | MockMigrationTests chạy fresh và nâng từng bước qua V46, kiểm tra giữ nguyên payment, refund, evidence VNPay, MOCK và metadata S2-07, không tự thêm biên nhận. Giữ kiểm tra từ chối history cũ sai thứ tự |
| Owner UI | OwnerBookingManagement.test.tsx xác minh không bật complete chỉ dựa trên CONFIRMED, chặn online kể cả cờ sai, yêu cầu nội dung biên nhận và chống submit trùng. [OfflineBrowserIT](chromium.txt) chạy Chromium ở America/Los_Angeles, login, chọn sân và ca 06:00, tạo offline, thu tiền, tải lại, Clock test tới endAt, hoàn tất và tải lại. Kiểm tra DB có receipt, lịch sử Owner và release. Không intercept hoặc retry trình duyệt |

## Lệnh từ repo root

- Cài bằng `npm.cmd --prefix frontend ci --offline --no-audit --no-fund`. [Frontend](frontend.txt) dùng `npm.cmd --prefix frontend run build`, sau đó `npm.cmd --prefix frontend test -- --maxWorkers=4` với VITE_API_BASE_URL=http://localhost:8080 chỉ cho Vitest. Lượt chọn lọc thêm OwnerBookingManagement trước --maxWorkers. Build đầu và Vitest MockCheckout chạy trước khi sửa mã.
- Java 21, Docker Desktop 28.0.4, JAVA_TOOL_OPTIONS=-Dfile.encoding=UTF-8. [Targeted](targeted.txt) dùng `mvn.cmd -f backend/pom.xml '-Dtest=<danh sách>' test`. Tên các lớp theo từng lượt trong log. Lượt cuối là OfflineHttpTests,OfflineBrowserIT,CancellationBrowserIT,DemoRefundBrowserIT,MockCheckoutBrowserIT,ExpiryBrowserIT. So khớp route mark-paid, schema MarkCashPaidRequest và OwnerActions với /v3/api-docs. Năm browser IT chạy riêng, không cộng vào tổng backend.
- `mvn.cmd -f backend/pom.xml clean verify` · [Tổng kết](result.json) · [Từng test](suites.json) · [Trích Maven](backend.txt).
- [Preflight](push-preflight.json) đối chiếu GitHub và Git. Trên [CI parent](https://github.com/Kieuducthang05/football-booking/actions/runs/49676878966) bước Test backend and migrations exit 126 với ./mvnw nằm ở mode 100644. StadiumCard.test.tsx dòng 24 nhận localhost:3000 thay cho localhost:8080. Không thay wrapper, workflow hoặc StadiumCard. Kết quả local dùng biến môi trường nêu trên. Receipt sau push nằm ngoài commit ở remote-verification.json.
- Chỉ kiểm thử demo và các hồi quy nêu trên. Không chạy toàn bộ Playwright, không gọi provider, gửi email ra ngoài, dùng DB shared, thu tiền thật hoặc deploy. Không đóng S2-08 production hay đánh dấu DEMO_READY.
