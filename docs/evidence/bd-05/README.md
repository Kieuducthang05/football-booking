# BD-05 — Bằng chứng hủy và giải phóng chỗ

Worktree 2446 riêng, detached từ `ff9a40899562d6f51e9f35a8c06bc632844a1721`. [Manifest](tested-source.json) ghi SHA-256 và Git blob chuẩn hóa của 17 tệp backend, frontend và test thay đổi. Mọi tệp nguồn khác kế thừa parent. [API và thứ tự khóa](../../demo-cancellation.md) · [Nhật ký](../../booking-demo-execution-log.md).

## Ma trận kiểm thử

HTTP thật trên cổng Spring ngẫu nhiên, đăng nhập JWT, dữ liệu giả với PostgreSQL 17 Testcontainers và marker riêng. Fixture tạo tài khoản, sân, ca và policy. Thay đổi giá fixture thành 150001 VND trước khi tạo booking để kiểm tra làm tròn. Dùng Clock được inject trong test, giữ nguyên đồng hồ máy. Mọi booking, thanh toán, hủy và ghi nhận giao tiền trong các đường kiểm thử mới đều dùng API thật của ứng dụng demo.

| Phạm vi | Test trong CancellationHttpTests |
|---|---|
| DT-10 | pendingTimeoutPreservesEvidenceAndReleasesOnceEvenAfterRebooking giữ payment pending và TIMEOUT, kiểm tra Clock lùi, chặn Owner, cho khách khác đặt lại ca và lặp hủy cũ. Kiểm tra một history và cùng thời điểm hủy với release |
| DT-10 đồng thời | tenCheckoutRacesWithDuplicateCancelAndRebook dùng barrier ba luồng × 10 ca, hai PATCH và một checkout SUCCESS. Mỗi lượt xác minh hai phản hồi hủy thành công, số paid và intent tương ứng kết quả checkout, khách khác tạo được booking cùng ca, gửi lại checkout không lấy lại ca. Không yêu cầu scheduler tạo phân bố winner cụ thể |
| DT-11 | snapshotCutoffHalfUpZeroFullAndStalePreview chốt policy rồi Owner thay đổi qua PUT. 150001 × 50% → 75001 VND đúng mốc 60 phút. Sau mốc 1 ns, token cũ bị từ chối, preview mới bằng 0. Phiên bản mới cho hoàn 150000. Replay checkout không nâng partial lên full |
| DT-11/12 | startIsExclusiveForBothRolesAndPending kiểm tra đúng startAt và sau đó 1 giây. accessReasonOwnerFullAndAudit kiểm tra khách khác, sai sân, sai role, không đăng nhập, payload thừa, lý do trống, replay và đổi nội dung, OpenAPI. Trước giờ 1 giây khách được 0 còn Owner hoàn 100%. Đối chiếu actor, reason, source và correlation với intent |
| DT-12 CASH | cashUnpaidAndPaidUseDifferentBoundaries tạo offline, hủy UNPAID, chặn thu sau hủy. Dùng PATCH paid hiện có, kiểm tra Owner hoàn toàn phần, khách hoàn theo tier, đóng bằng ACK của Owner qua API. Không enqueue job MOCK. DemoRefundHttpTests kiểm tra thêm sai Owner và ACK trùng |
| DT-15 | rollbackAtEveryWriteThenRetry gắn lần lượt trigger lỗi sau ghi intent, job, history và occupancy. Mỗi lỗi HTTP 500 phải giữ confirmed, claim active và không còn history hủy, refund, intent hoặc job. Gỡ từng trigger trong finally, thử lại thành công. BD-03 kiểm tra rollback phía checkout và BD-04 kiểm tra rollback sau commit phía worker |
| Cô lập | DefaultMockIsolationTests xác minh capability tắt và ba route mới vắng mặt. Không đổi lịch sử Flyway, V45, validation, worker hoặc VNPay |

[Chromium 151](chromium.txt) chạy CancellationBrowserIT với frontend build thật, đăng nhập khách và Owner ở hai context riêng. Ba booking được tạo qua HTTP, hai checkout thành công qua HTTP. Từ màn chi tiết kiểm tra preview, yêu cầu lý do Owner, đúng ba PATCH có header, trạng thái sau reload và khoản MOCK pending. Đối chiếu DB có 3 release, 2 refund và audit. Chạy lại MockCheckoutBrowserIT và DemoRefundBrowserIT. Không intercept API, không retry browser, không kiểm thử toàn bộ Playwright hay toàn vòng đời demo.

## Lệnh từ root

- Java 21, Docker Desktop, `JAVA_TOOL_OPTIONS=-Dfile.encoding=UTF-8`. [Trích Maven](backend.txt) theo thứ tự `mvn.cmd -f backend/pom.xml '-Dtest=<suite>' test`. Lượt base dùng DefaultMockIsolationTests,MockCheckoutHttpTests. Lượt cancel dùng CancellationHttpTests,DefaultMockIsolationTests. Lượt browser dùng CancellationHttpTests,CancellationBrowserIT,MockCheckoutBrowserIT,DemoRefundBrowserIT. Browser chạy riêng ngoài clean verify.
- [Frontend](frontend.txt) dùng `npm.cmd --prefix frontend ci --offline --no-audit --no-fund`, `npm.cmd --prefix frontend test -- --maxWorkers=4`, `npm.cmd --prefix frontend run build`. Chỉ Vitest dùng VITE_API_BASE_URL=http://localhost:8080 như BD-03/04. Build trước browser và build lại sau khi thêm test component. CancellationAction.test.tsx kiểm tra capability, yêu cầu lý do, payload, thay đổi cutoff, zero và startAt.
- `mvn.cmd -f backend/pom.xml clean verify`. [Tổng hợp Surefire](result.json) · [Tên suite và test](suites.json). Kiểm tra Git diff, staged và manifest theo blob. Không gửi email, gọi provider thật, dùng DB shared, thay cấu hình production hoặc deploy.
- [Preflight](push-preflight.json) kiểm tra parent thực tế, workflow, hooks, deployment, environment và status. [CI của parent](https://github.com/Kieuducthang05/football-booking/actions/runs/49649441435) đã lỗi trước BD-05. Backend exit 126 ở bước chạy `./mvnw -B clean test`, Git ghi mode 100644 cho backend/mvnw. Frontend lỗi assertion URL ảnh localhost:8080 của StadiumCard.test.tsx khi chạy npm test. Không sửa CI hoặc dùng kết quả local để kết luận CI xanh. Sau push lưu receipt untracked tại `docs/evidence/bd-05/remote-verification.json`.
