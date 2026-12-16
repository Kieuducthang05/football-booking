# BD-10 • Bằng chứng diễn tập ngày 16/12/2026, UTC+7

[Runbook](../../booking-demo-runbook.md) dùng JAR đóng gói sau full test. [Build](build.txt) định danh base, hai tệp bổ sung, SHA-256 JAR, 68 tệp dist và ảnh. Dist sau khi chạy lại build trong test:e2e:demo khớp digest trước khi diễn tập. JAR không chứa fixture V39, V41 hoặc trình diễn. [Đối chiếu DT-01..32](../bd-09/README.md) giữ nguyên tên test, [kết quả lần này](regression.txt) gồm 70 suite backend, DT-30, Vitest, build và hai Playwright cũ.

## Một booking trên JAR

[Log đã lọc](restart.txt) ghi DB ban đầu trống, marker, phiên bản, tài khoản tổng hợp và PID 25532 → 13664. Hai lần gọi lại seed trước và sau khi có giao dịch đều trả về mà không ghi thêm. Dừng JVM và PostgreSQL, bật lại cùng project, không chạy seed giữa hai lần đọc. JAR đăng nhập qua browser mới và đọc lại dữ liệu đã commit. Hai ảnh sau restart có SHA-256 trùng ảnh cùng tên trước restart.

| Mốc | Ảnh chụp từ Chromium trong 90,003 giây |
|---|---|
| Mở đầu | [Chính sách v1](policy.png) và [ngày 21/12, ca 06:00–07:00](available.png) |
| Sau checkout | [BK-XrbkEbGMAqAGtfh6MQ9F, đã xác nhận](confirmed.png) |
| Hủy | [Báo trước 50%](quote.png), [sau ACK có khoản hoàn MOCK 75.000](refunded.png) |
| Kết thúc | [Đúng ca đó còn một sân](released.png). PostgreSQL còn 1 booking, 1 charge, 1 refund, 0 lượt giữ, 0 sự kiện VNPay. |

[Lượt trình chiếu có cửa sổ](headed.txt) sau DT-29 dùng project và volume mới, bắt đầu 0 đơn. Cùng JAR, mã BK-q6NoWz5YPxTCQUlPMkwt, 90,008 giây, PID 31960 → 4928. Xác minh lại số tiền, số dòng và chỗ trống sau restart. Đã dừng hai stack riêng và giữ volume.

## Năm kịch bản trên Spring Boot và PostgreSQL test

[Chromium và truy vấn PostgreSQL](chromium.txt) ghi 5/5, không retry hoặc bỏ qua. ID dưới đây thuộc DB Testcontainers riêng, độc lập với mã đơn trên JAR. Test áp dụng Clock qua fixture trong JVM, không đánh chặn HTTP nghiệp vụ.

| DT | Booking ID trong lượt chạy | Đối chiếu |
|---|---|---|
| 25 | 1 | COMPLETED, MOCK PAID, lịch sử do SYSTEM, nhả chỗ |
| 26 | 2 → 3 | EXPIRED tại deadline, khách 3 giữ lại ca, không có payment |
| 27 | 4, 5, 6, 7 → 8 | Pending hủy không hoàn. Khách hủy hoàn 75.000, Owner hủy và callback muộn hoàn 150.000 mỗi đơn. Chỉ 8 giữ sân. |
| 28 | 9, 10 | Cả hai snapshot v2, hoàn thành đúng endAt. 9 thu CASH và hoàn tất tay, 10 do worker và vẫn UNPAID. |
| 29 | 11 | Khách 2 thắng trong lượt này, một charge. Assert 201/409, 401/404, reload và back không lặp POST. |

[Preflight](preflight.json) đối chiếu ref thật với API xác thực. Metadata Actions còn backend-ci.yml, trong cây Git chỉ có ci.yml, chỉ test, build và validate Compose. Không phát hiện tự deploy trong các bề mặt đã kiểm tra. Biên nhận sau push và CI của SHA cuối để ngoài commit ở `docs/evidence/bd-10/remote-verification.json` trong worktree 2e0b.

[DT-30](../bd-09/dt30.md) chỉ xác minh side-by-side trên fixture tổng hợp. Không có bằng chứng nâng tại chỗ. Không kết luận merchant Sandbox, provider thật, chi trả, backup/restore hoặc triển khai. Xem [DF-01..12](../../booking-demo-deferred-work.md).
