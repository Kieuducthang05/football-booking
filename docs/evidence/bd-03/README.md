# BD-03 — Bằng chứng checkout

Base `74a30cc0325a8ae6d8ac0a6ba9ad9ceca2e0e3c0`, parent S2-07 `bf9e7e5`. Worktree riêng `b7bd` detached, không nhập file từ checkout khác. [Hợp đồng và thao tác](../../mock-checkout.md). [Manifest nguồn và test](tested-source.json) gồm SHA-256 bytes tại worktree và Git blob chuẩn hóa. Các file còn lại kế thừa từ base. Trích log dưới đây chỉ lấy dòng tổng kết, tên suite, lỗi liên quan và checkpoint trình duyệt, không lưu token hoặc dump cấu hình.

## Ma trận kiểm chứng

| Yêu cầu | Test và kết quả quan sát |
|---|---|
| DT-08 atomicity | MockCheckoutHttpTests tạo booking qua HTTP có Idempotency-Key. confirmed() ghép booking, payment, occupancy, lịch sử và sổ theo eventId, kiểm tra một lần SYSTEM/MOCK_PAYMENT_SUCCESS, amount 150000, transaction theo attempt, không có attempt/event/completion VNPay |
| DT-08 concurrency | tenBarrierRacesSameAndDifferentKeys gồm 10 booking, mỗi lượt hai HTTP client task đồng bộ bằng CyclicBarrier, giới hạn thời gian. 5 lượt trùng key nhận 200/200 cùng body, 5 lượt khác key nhận 200/409. Mỗi booking có một payment, event và xác nhận |
| DT-08 rollback | ledgerFaultRollsBackPaymentHistoryEvidenceAndKeepsClaim gây lỗi PostgreSQL tại INSERT cuối. Booking vẫn pending và giữ chỗ, payment/attempt/event/effect/confirmation không tồn tại, retry cùng command thành công |
| DT-08 authority | principalStrictPayloadAndEqualityBoundary, refusesMismatchedAmountBeforeAnyEvidence, paidMockCannotEnterVerifiedProviderBoundary, DefaultMockIsolationTests, DemoIsolationTests. Kiểm tra 400/401/403/404/409, expiresAt đúng bằng now, số tiền sai, cờ/profile/marker, tách nguồn callback |
| DT-09 | failureRetrySuccessReplayAndReload, unknownRemainsPendingAcrossNewLoginAndReplay, observationOnlySuccessResumesSameEvent. Không sửa bằng chứng FAILURE/TIMEOUT. Key mới cần đúng parent. Retry áp dụng SUCCESS có sẵn không tạo event mới |
| DT-09 lưu bền | freshApplicationReadsPaidAndUnknownWithoutCacheOrResubmission mở ứng dụng Spring thứ hai, HTTP port, connection pool, JWT secret và login mới, cùng PostgreSQL test. Đọc đúng hai event, replay success, vẫn chặn charge mới sau timeout. Không mô phỏng mất điện hoặc restart máy chủ PostgreSQL |
| DT-09 browser | MockCheckoutBrowserIT và frontend/checkout-demo.mjs. Chromium headless trên Vite preview bản dist, proxy loopback thẳng tới Spring random port, không intercept API, không tự retry. Đăng nhập, mở /booking với slot có sẵn, nhập điện thoại, tạo qua UI và đi từ trang thành công tới chi tiết. Ba đơn, ba payment, bốn event, hai completion, ba chỗ còn giữ. Kiểm tra nhấp đúp, reload, FAILURE → retryOf → SUCCESS và TIMEOUT → kiểm tra lại |
| V44 | MockMigrationTests chạy fresh và upgrade từ V40 qua V42 hoặc từ V42 tới V43 có dữ liệu rồi V44. Bảo toàn VNPay, policy, lịch sử, ledger V42 và observation TIMEOUT V43. FK từ chối áp dụng TIMEOUT, validate và migrate lại không đổi. Không sửa Flyway history, không hỗ trợ lịch sử V39/V41 thử nghiệm |
| Regression UI | BookingPaymentPanel.test.tsx và MockCheckout.test.tsx kiểm tra VNPay, capability thiếu/tắt, giữ identity, lỗi mạng, hạn và chỉ đọc lại khi unknown |

## Lệnh và kết quả

Chạy từ root với Java 21, Maven, Docker Desktop và PostgreSQL 17 Testcontainers. Mỗi lần targeted dùng `mvn.cmd -f backend/pom.xml '-Dtest=<suite>' test`. Dữ liệu người dùng, sân, slot và policy đều giả. Fixture payment trực tiếp chỉ dùng cho hạ tầng BD-02 và kiểm thử âm tính. [Tổng kết targeted](targeted.txt) và [các lỗi đã điều tra](failures.txt).

| Run | Suite hoặc lệnh | Exit và số test |
|---|---|---|
| foundation | MockMigrationTests,DefaultMockIsolationTests,MockObservationHttpTests,BookingTransition*Tests | 0 · 73/73 |
| targeted | MockCheckoutHttpTests,MockObservationHttpTests | 1 · 11/12, sai HTTP 403 |
| rerun | MockCheckoutHttpTests,MockObservationHttpTests,BookingTransitionServiceTests,DefaultMockIsolationTests | 0 · 20/20 |
| extra | MockCheckoutHttpTests,DemoIsolationTests | 0 · 12/12 |
| components | frontend/ · npm.cmd test -- src/features/payments --maxWorkers=2 | 0 · 8/8 |
| frontend | frontend/ · npm.cmd ci --offline --no-audit --no-fund, npm.cmd run build | 0 · [TypeScript + Vite](frontend.txt) |
| Vitest | frontend/ · $env:VITE_API_BASE_URL='http://localhost:8080' rồi npm.cmd test -- --maxWorkers=4 | 0 · [114/114, 34 file](frontend.txt) |
| browser | MockCheckoutBrowserIT, sau build, không đặt VITE_API_BASE_URL | 0 · [1/1 real-stack](browser.txt), ngoài tổng Surefire mặc định |

Không chạy toàn bộ Playwright cũ, callback muộn, refund, hủy, expiry, deploy hoặc tài chính thật. Khoản chưa rõ chỉ được đọc/replay, chưa có xử lý kết quả đến muộn. Không tuyên bố DEMO_READY, CI remote xanh hay đóng task production.

## Gate cuối

Tại root, `mvn.cmd -f backend/pom.xml clean verify` exit 0. **417/417 PASS, 64 suites**, 0 failure, 0 error, 0 skipped, JAR PASS. [Tổng kết Maven](clean-verify.txt), [kết quả](result.json), [danh sách từng test](suites.json). Browser chạy riêng, không cộng vào số này. Worker V42 và toàn bộ 41 file migration của base giữ nguyên. [Đối chiếu remote](push-preflight.json) lưu metadata đã lọc, không có token. Tại parent, blob CI khớp file đã đọc, chỉ test, build và kiểm tra compose. Không thấy webhook, deployment, environment hoặc status deploy. Không xác nhận trạng thái bất kỳ tích hợp nào ngoài metadata GitHub cung cấp.
