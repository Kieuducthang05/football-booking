# Nhật ký triển khai production Football Booking

## Tiền đề SRS ngày 24/12/2026

**Phạm vi** — Đồng bộ [DEC-013](../DECISION_LOG.md#dec-013) ngày 23/12 và [SRS](production-srs.md) trên BD-10. Chỉ tài liệu. Không mở DF, triển khai môi trường hay thay đổi dữ liệu thật. [Rà soát](production-readiness-review.md) giải thích khác biệt giữa hai nguồn. [Nhật ký BD](booking-demo-execution-log.md) giữ nguyên.

**Đầu vào** — Worktree biệt lập, HEAD trùng `git ls-remote origin refs/heads/main` tại `1ec9679710035bfa93202417c8ce9913b7b68632`. [CI push của bản nền](https://github.com/Kieuducthang05/football-booking/actions/runs/49816487383) thành công. Chỉ đọc chín tài liệu ở checkout `aef3407`. Không nhập lịch sử, migration hoặc kết quả test từ nhánh báo cáo.

### Biên nhận kiểm thử tại máy

Ngày 24/12/2026 giờ Việt Nam. Java 21.0.12.1, Maven 3.9.11, Docker Engine 28.0.4, PostgreSQL 17 Alpine trong Testcontainers, Node 22.14.0, npm 10.9.2. Các lệnh chạy trên mã bản nền, không thay backend, frontend, script hay CI.

| Thư mục và lệnh | Kết quả quan sát | Phạm vi |
|---|---|---|
| backend · `mvn.cmd -o -B clean package` | BUILD SUCCESS, 07:07, kết thúc 02:16:18. 70 bộ Surefire, 456/456, 0 lỗi, 0 bỏ qua | Hồi quy backend, migration và đóng gói JAR |
| backend · `jar tf target/football-booking-api-0.0.1-SNAPSHOT.jar` | 45 migration, không có V39/V41 trong runtime | SHA-256 JAR `8885a97380d3c123022541a3cef85d44859b7f0e1512605715838f42106017d3` |
| frontend · `npm.cmd ci --prefer-offline --no-audit --no-fund` rồi `npm.cmd test -- --maxWorkers=4` | 35 tệp Vitest, 132/132 đạt, 51,53 giây | Cài từ lockfile và kiểm tra giao diện |
| frontend · `npm.cmd run build` | TypeScript và Vite đạt, 455 module | Bản dựng cục bộ |
| frontend · `npm.cmd run test:e2e` | 2/2 đạt, 22,3 giây | Chromium, luồng khách và chủ sân với API mô phỏng |
| frontend · `npm.cmd run test:e2e:demo` | DemoGateIT 5/5, 0 lỗi, 0 bỏ qua, kết thúc 02:18:39 | Chromium, Spring và DB tạm, provider MOCK. DT-25 hoàn tất, DT-26 hết hạn/đặt lại, DT-27 hủy/hoàn/thu muộn, DT-28 tại quầy, DT-29 hai phiên và quyền |
| Gốc · `docker compose --env-file NUL -f backend/compose.yaml -f backend/compose.prod.yaml config --format json` | Dựng được cấu hình giả. Trong môi trường backend có **0/12** tên VNPay mà application.yaml tham chiếu | Đối chiếu tên khóa sau khi đặt đủ 12 biến giả trong tiến trình. Chưa đạt T01. Không khởi động stack prod |

**Kiểm tra tài liệu** — Kiểm tra đường dẫn và tiêu đề đích từ [CURRENT_STATE](../CURRENT_STATE.md) qua SRS, quyết định, ca nghiệm thu và kế hoạch. Đối chiếu 11 hàng Q với 11 mã YC, 12 DF và 22 ca T duy nhất, so từng ca với bản 1.1. Đạt 98 liên kết nội bộ, gồm 46 tham chiếu tiêu đề. Bốn URL ngoài chỉ kiểm tra cú pháp. Kiểm tra thứ tự, định dạng bảng, phạm vi Markdown và `git diff --cached --check` trước commit.

**Giới hạn** — T01–T22 chưa nghiệm thu production. Không truy cập merchant, không gọi provider, không thử chuyển khoản, chưa đánh giá DB đích, chạy staging hoặc diễn tập phục hồi. DF-01 cần merchant Sandbox, hợp đồng và URL được duyệt. Không thay bằng fixture. Các bước tiếp theo theo [thứ tự DF](booking-demo-deferred-work.md#thứ-tự-thực-hiện).

**Đối chiếu sau push** — Biên nhận trong commit chỉ mô tả kiểm tra trước push. Lấy SHA tạo tài liệu này bằng `git log -1 --diff-filter=A --format=%H -- docs/production-execution-log.md`. Xác minh ref main tại thời điểm đẩy và CI push theo chính SHA đó trong biên nhận ngoài commit của phiên. Không dùng kết quả CI của bản nền để kết luận cho commit mới.

## Bằng chứng

Mỗi phiên ghi mã DF, phụ thuộc, phạm vi, SHA nền, mã bản dựng, môi trường, lệnh và thời gian. Mỗi ca ghi mã T, đầu vào đã che, nguồn merchant hoặc nội bộ, kỳ vọng, thực tế, kết luận, báo cáo, người kiểm tra, phần còn thiếu và cách quay lui. Giữ bằng chứng theo từng giao dịch, không đưa bí mật, dữ liệu khách hoặc thông tin ngân hàng vào Git.

Chuyển READY → IN_PROGRESS → VERIFYING, quay lại FIXING khi lỗi. Ghi BLOCKED kèm điều kiện tháo chặn nếu chưa thể nghiệm thu. Chỉ kết luận DONE sau một commit đúng phạm vi, push thường, xác minh remote SHA và CI thành công trên cùng SHA. Chuyển sang task kế tiếp ở phiên riêng.

## DF-01

**BLOCKED · 24/12/2026 · DEC-013 Q1 · S2-02A.** Codex thực hiện và kiểm tra nội bộ trên Windows, giờ Việt Nam (UTC+7), từ BD-10 và bản SRS `25a27eb6e5d52ef93081e6fa8e95ccf2d909b78d`. Worktree cô lập `C:\Users\ADMIN\.codex\worktrees\6ee0\football-booking`, HEAD tách nhánh. Đối chiếu `git log -2` và `git ls-remote origin refs/heads/main` lúc bắt đầu trùng bản nền. [CI 51417874418](https://github.com/Kieuducthang05/football-booking/actions/runs/51417874418) thuộc bản nền.

Chủ dự án yêu cầu đưa phần cấu hình, kiểm thử và tài liệu đã xác minh cục bộ lên `main` trong một commit. Xác minh SHA và CI push riêng cho commit này. DF-01 vẫn chờ nghiệm thu merchant Sandbox.

### Bằng chứng nội bộ đã che

Dữ liệu thử tổng hợp, PostgreSQL 17 Alpine trong Testcontainers. Không tạo tài khoản, mở tunnel, liên hệ VNPay hay dùng DB thật. Không ghi định danh giao dịch giả thành biên nhận merchant. [Hợp đồng hiện hành](vnpay-integration.md) và [quy trình tiếp tục](vnpay-sandbox-closure-runbook.md).

| Ca và đầu vào | Kỳ vọng | Quan sát cục bộ | Còn thiếu để nghiệm thu |
|---|---|---|---|
| T01 · 12 biến giả trên Compose nền + prod | Chỉ backend nhận đúng giá trị, profile prod, thiếu từng biến phải lỗi | Từ 0/12 lên 12/12. 12/12 ca thiếu bị chặn. Preflight đạt 1 ca đủ, từ chối 12 ca thiếu và 28 ca sai. Hai biến thanh toán cũ không còn nơi tiêu thụ trong runtime | Môi trường staging được cấp cấu hình, xác nhận định tuyến và TLS đã đăng ký |
| T01 · binding và route | Ràng buộc phiên bản, VND, thời hạn, địa chỉ Sandbox, đúng callback. Không có MOCK | Bỏ từng biến trong cấu hình Spring trực tiếp, 12/12 bị chặn. Preflight và adapter từ chối địa chỉ IP, localhost và tên máy đơn. Spring `prod` trên Testcontainers nạp VNPAY, có hai tuyến GET, không có tuyến demo/mock/callback cũ. `/api/capabilities` tắt MOCK. DemoIsolation 4/4 chặn cờ, profile và DB sai | Không suy ra merchant đã cấp quyền từ profile Spring |
| T02 · chính sách v1, 150.000 VND, đã ký bằng fixture | Return không ghi nhận thanh toán. IPN hợp lệ đúng hạn xác nhận một lần | MockMvc PUT chính sách, POST `/api/bookings` và `/api/payments`, GET Return trước IPN giữ PENDING / PENDING_PAYMENT, 0 event. IPN 00, Return sau IPN, IPN lặp 02. GET chi tiết đọc PAID / CONFIRMED. Một Payment, một attempt, một event APPLIED, hai lượt nhận, một dòng xác nhận, một completion và cùng lượt giữ | Thiếu giao dịch trình duyệt qua merchant, Return và IPN từ cổng |
| T03 · mã từ chối giả, một mã lệch, hai mã lạ | ACK tiếp nhận không tự đánh dấu thất bại cuối hoặc thanh toán thành công | 4 event VERIFIED / NON_SUCCESS / NOT_APPLICABLE. Duy nhất một attempt, không thay đổi lịch và không có completion | Cần bảng mã từ chối dứt khoát, hủy, chờ và quy tắc tra cứu từ merchant |
| T03 · sai cấu trúc, sai chữ ký, sai tiền, sai tiền tệ, sai merchant, TxnRef lạ | Giữ chứng cứ, không xác nhận | Số tiền không phân tích được dù có chữ ký → UNKNOWN / REJECTED, ACK 99. Ma trận còn lại lần lượt 97, 04, 99, 99, 01. Gọi POST payment lần hai khi đang chờ trên fixture legacy trả 409. Không hạ PAID | Xác minh hợp đồng ACK, replay và tình huống mất kết quả với merchant |

### Lệnh và kết quả

Java 21.0.12.1, Maven 3.9.11, Docker Engine 28.0.4, Compose v2.34.0, Node 22.14.0, npm 10.9.2. Chỉ ghi số tổng hợp từ báo cáo Surefire, Vitest, Playwright và kết quả đã lọc. Số ca chọn lọc có trong bộ đầy đủ, không cộng dồn.

| Thư mục và lệnh | Biên nhận |
|---|---|
| Gốc · `pwsh -NoProfile -File tools/Test-VnPaySandboxConfiguration.ps1` | PASS. Dùng `docker compose --env-file NUL -f backend/compose.yaml -f backend/compose.prod.yaml config --format json` trong bộ nhớ với dữ liệu giả và `config --quiet` cho ca thiếu. Không chạy stack. Chạy thêm `powershell -NoProfile -File tools/Test-VnPaySandboxReadiness.ps1` bằng fixture đủ và đích ngoài Sandbox, exit 0 và 1 |
| Gốc · `docker compose --env-file NUL --profile backup -f backend/compose.yaml -f backend/compose.backup.yaml config --quiet`, đổi profile thành `restore`, rồi `docker compose --env-file NUL -f backend/compose.demo.yaml config --quiet` | 3/3 cấu hình hợp lệ |
| backend · `mvn.cmd -o -B "-Dtest=OnlinePaymentEffectIntegrationTests,VnPay*Tests,DemoIsolationTests,OpenApiContractIntegrationTests" test` | 46/46 đạt, 0 lỗi, 0 bỏ qua, 1 phút 04 giây, kết thúc 13:34:12. Cấu hình 4, profile 1, gateway 5, sự kiện 9, hiệu ứng 22, cách ly demo 4, OpenAPI 1 |
| backend · `mvn.cmd -o -B clean package` | BUILD SUCCESS, 72 bộ Surefire, 463/463, 0 lỗi, 0 bỏ qua. 6 phút 32 giây, kết thúc 13:40:46 |
| backend · `jar tf target/football-booking-api-0.0.1-SNAPSHOT.jar`, `Get-FileHash` | 45 migration runtime, không có V39/V41. JAR SHA-256 `6EEB534CDA6E4D121D7F5E860D76138C23A1513431B97B597892FBBF730FB0E8` |
| frontend · `npm.cmd ci --prefer-offline --no-fund --no-audit`, `npm.cmd test -- --maxWorkers=4`, `npm.cmd run build` | Cài từ lockfile, 35 tệp Vitest, 132/132 trong 30,59 giây. TypeScript và Vite đạt, 455 module |
| frontend · `npm.cmd run test:e2e`, `npm.cmd run test:e2e:demo` | Chromium 2/2 với API mô phỏng trong 18,7 giây. DemoGateIT DT-25–29 trên Spring và PostgreSQL tạm 5/5, 0 lỗi, 0 bỏ qua, 82 giây, kết thúc 13:21:11. Provider MOCK |

Sau lượt 462/462, rà soát T01 phát hiện khởi động trực tiếp có thể nhận địa chỉ callback mà preflight từ chối. Đã siết kiểm tra tên miền tại adapter, thêm ca thiếu từng biến và chạy lại Maven. Kiểm tra cú pháp không chứng minh đăng ký merchant, DNS, TLS hay khả năng giao IPN. Frontend và demo Chromium giữ biên nhận trước lần siết adapter ngoài demo.

Lượt đầu 461/461 đạt với booking dựng trực tiếp. Khi chuyển sang API đặt sân, 1/44 ca chọn lọc lỗi do kỳ vọng lịch sử rỗng. API đã ghi dòng tạo đơn hợp lệ. Sửa test để giữ dòng đầu, kiểm tra không thêm dòng khi Return và chỉ thêm một xác nhận sau IPN. Giữ nguyên guard và kiểm tra lớp tiếp nhận tách biệt. Chỉ thay URL giả khởi động trong `V39UpgradeTests`, không thay migration hoặc fixture SQL lịch sử.

### Điều kiện tiếp tục cùng phiên

1. Chủ dự án và người quản lý merchant cung cấp tài khoản Sandbox biệt lập, xác nhận hợp đồng và cấp 12 biến qua kênh bí mật. Xác nhận quy tắc chữ ký, tiền tệ khi thiếu trường, mã thành công, từ chối, hủy, chưa rõ, IPN trùng/chậm và quyền tra cứu. Không gửi giá trị vào chat hoặc Git.
2. Chủ dự án chuẩn bị DNS, TLS, Return và IPN HTTPS đã đăng ký, staging riêng, DB thử, tài khoản thử và cấp quyền rõ ràng cho kết nối Sandbox. Chạy lại preflight cùng môi trường. Dừng checkout mới nếu chưa đạt, giữ tiếp nhận IPN và bằng chứng chờ đối soát.
3. Theo runbook, kiểm chứng qua giao diện, backend và DB. Ghi UTC, mã tham chiếu phê duyệt, phiên bản, mã lần thử đã che, bằng chứng IPN/Return, kết quả cuối và replay. Đối chiếu kết quả merchant với bảng trên. Thiếu bằng chứng thì tiếp tục BLOCKED.
4. Không triển khai DF-02/03/05. DF-02 còn thiếu phân xử quá hạn chưa quét, lịch sử thử lại trên một Payment và khóa chống mở trùng. DF-03 còn thiếu xác minh tra cứu và hoàn. DF-05 còn thiếu quy tắc IPN muộn, replay sau hoàn và khoản thu khác mã. Khi có lệch, giữ sự kiện, không tự tạo giao dịch đối ứng hoặc chiếm lại lịch.
5. Trước khi đóng, đối chiếu lại main, chạy lại hồi quy và kiểm tra dữ liệu đã che. Chỉ kết luận DONE khi đủ bằng chứng merchant và CI thành công trên đúng SHA được nghiệm thu. Không triển khai production hoặc Pilot.
