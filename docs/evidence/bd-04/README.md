# BD-04 — Bằng chứng kiểm thử hoàn tiền

Worktree 0e99 riêng, detached tại `f6137b273c7043d609ff8793a417b76fa994f764`. [Manifest](tested-source.json) liệt kê toàn bộ file backend và frontend thay đổi, gồm SHA-256 bytes trong worktree và Git blob chuẩn hóa. Các nguồn khác kế thừa từ parent. [Thiết kế và API](../../demo-refunds.md) · [Nhật ký](../../booking-demo-execution-log.md).

## Phạm vi bằng chứng

| Hạng mục | Cách xác minh |
|---|---|
| DT-13 | DemoRefundHttpTests.zeroWrongSourceAndOuterRollbackReserveNothing dùng booking tạo qua API, checkout thành công. Kiểm tra 0, vượt paid, sai booking, thiếu transaction, rollback cả job, nguồn VNPay, CASH online và MOCK không có completion |
| DT-13 đồng thời | concurrentTargetsSameKeyAndCompetingWorkersCannotMultiplyMoney dùng barrier, 6 caller cùng correlation, 10 lượt × 5 target có tổng tích lũy tới 150000 VND, 4 HTTP observations trùng, 4 worker. Chỉ một application, từ chối thêm dù chỉ 1 VND |
| DT-14 | failureTimeoutAndExplicitRetryKeepTheSameObligation kiểm tra một intent, ba evidence nối nhau, command key conflict, replay sau ACK, bảo toàn PAID, không phát sinh VNPay, giữ capacity ở mọi trạng thái và chỉ reserve phần còn thiếu sau khi nâng target |
| Giới hạn worker | boundedBatchAndTechnicalRetryExhaustionDoNotLoseCapacity tạo 21 intent, batch 20, chèn lỗi kỹ thuật tại dispatch cuối, xác minh backoff bằng injected Clock, dừng sau 5 lỗi và giữ nghĩa vụ |
| Rollback và restart | failedEffectRollsBackThenNewApplicationResumesCommittedEvidence gây lỗi PostgreSQL tại UPDATE refund. Transaction effect rollback cả application, job còn và ACK không bị mất. Spring instance, pool, port, JWT secret và login mới trên cùng DB xử lý cả evidence cũ và intent chưa dispatch. Không mô phỏng mất điện hay khởi động lại PostgreSQL |
| Phân quyền | adminGuardAndOwnedQueries kiểm tra OpenAPI, capabilities, strict payload, 400/401/403/404/409, danh sách Owner và payment khách. DefaultMockIsolationTests, DemoIsolationTests bao phủ ngoài demo, flag tắt, profile trộn, cấu hình DB và role |
| DT-12 phần CASH | onlyOwnerOfOfflinePaidStadiumCanAcknowledgeOnce tạo offline bằng API, từ chối UNPAID, dùng API thu tiền có sẵn, chặn sai chủ sân, sai role, MOCK và amount do client gửi. Ba request ACK đồng thời trả cùng receipt. Một audit, số tiền backend, không lộ reference riêng qua payment query |
| Migration | MockMigrationTests dùng PostgreSQL 17 riêng. Fresh V45 và V40 → V42 → V43 → V44 → V45, V42 → V43 → V44 → V45 có dữ liệu. So sánh snapshot, giữ refund VNPay cũ, không enqueue lịch sử, validate và restart no-op. Không sửa V42/V43/V44 hoặc nới validation |
| Giao diện | MockCheckout.test.tsx kiểm tra nhiều khoản và refresh. DemoRefundBrowserIT tạo đơn và checkout qua HTTP, gọi reserve bằng transaction trong test rồi dùng Chromium đăng nhập khách và mở trang chi tiết. Admin đăng nhập API riêng, dispatch, FAILURE, TIMEOUT, ACK_SUCCESS. Sau mỗi bước kiểm tra refresh và reload. Không intercept, không retry browser. MockCheckoutBrowserIT chạy hồi quy luồng BD-03 |

HTTP sử dụng TCP loopback, Spring random port, JWT, user và dữ liệu giả. Không gọi provider, gửi tiền, deploy, dùng DB shared hoặc production. Tạo entitlement là bước nội bộ của test vì lệnh hủy không thuộc BD-04. Chưa kiểm thử hủy → reserve, expiry, late payment, mark-paid mới, toàn bộ Playwright hoặc demo toàn vòng đời. Không dùng kết quả này để đóng S2-05 hay tuyên bố CI xanh.

## Lệnh tại repo root

- Java 21, Maven, Docker Desktop và Testcontainers PostgreSQL 17, JAVA_TOOL_OPTIONS=-Dfile.encoding=UTF-8. Lệnh targeted là `mvn.cmd -f backend/pom.xml '-Dtest=<suite>' test`. Dòng isolation dùng MockMigrationTests,DemoIsolationTests,DefaultMockIsolationTests. Dòng http dùng DemoRefundHttpTests trước khi thêm ca batch. Dòng targeted cuối dùng DemoRefundHttpTests,DemoRefundBrowserIT,MockCheckoutBrowserIT với frontend/dist đã build.
- `npm.cmd --prefix frontend ci --offline --no-audit --no-fund`, `npm.cmd --prefix frontend test -- --maxWorkers=4 MockCheckout`, `npm.cmd --prefix frontend test -- --maxWorkers=4`, `npm.cmd --prefix frontend run build`. Chỉ Vitest có VITE_API_BASE_URL=http://localhost:8080.
- `mvn.cmd -f backend/pom.xml clean verify` chạy độc lập sau targeted. Hai browser IT chạy riêng trước clean, không cộng vào số test Surefire full. [Trích log backend và browser](backend.txt) · [Frontend](frontend.txt) · [Tổng kết](result.json) · [Danh sách suite và test](suites.json). Nhật ký nêu lỗi môi trường và kết quả chạy lại, không lưu cấu hình nhạy cảm.
- `git -c core.safecrlf=false diff --check` và kiểm tra diff staged, đối chiếu SHA của nguồn và Git blob. [Remote preflight](push-preflight.json) đối chiếu workflow tại đúng parent. Receipt sau push chỉ lưu untracked tại `docs/evidence/bd-04/remote-verification.json`.
