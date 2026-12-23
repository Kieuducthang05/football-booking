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
