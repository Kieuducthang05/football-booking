# Trình diễn vòng đời đặt sân cho Thắng

**Dùng trên máy cá nhân, thanh toán và hoàn tiền MOCK.** Một khách đặt ca 06:00–07:00, trả mô phỏng 150.000 đồng, hủy và nhận xác nhận hoàn mô phỏng 75.000 đồng. Cuối phần trình bày, mở lại đúng ngày, sân và ca để thấy chỗ trống. Phần CASH dùng hai đơn khác.

## Chuẩn bị trước buổi báo cáo

Dùng checkout sạch của **commit bàn giao BD-10** gồm cả [seed](../scripts/demo/seed-report.sql) và [trình diễn](../frontend/report-demo.mjs). [Dấu vết build](evidence/bd-10/build.txt) ghi blob và SHA-256 thực chạy. Mã ứng dụng tại `7846ea93a5af16bb38c338e6827f2347ab32768b` (cha trực tiếp) giữ nguyên. Checkout riêng SHA cha sẽ thiếu hai tệp trên. Xác nhận bằng `git rev-parse HEAD HEAD^` và `git ls-tree HEAD backend frontend scripts .github`. Git tree xác định mã, JAR đóng gói lại có thể khác timestamp.

Máy diễn tập dùng Windows 11, PowerShell 7.7, Temurin 21.0.12.1, Maven Wrapper 3.9.16, Maven trên PATH 3.9.11 cho npm, Docker Engine 28.0.4, Compose 2.34.0-desktop.1, PostgreSQL 17.11 (`postgres:17-alpine`), Node 22.14.0, npm 10.9.2, Playwright 1.62.0 và Chromium 151.0.7922.34. Cần Docker Linux local, cổng 5544, 18080, 5173 và 4173 trống. Dừng nếu có dịch vụ khác chiếm cổng. Không dừng hộ tiến trình khác.

Mở PowerShell mới tại root. Không nạp .env, thông tin merchant, mail, cấu hình DB hoặc proxy của môi trường khác. Không đặt VITE_API_BASE_URL. Trước buổi báo cáo hãy chuẩn bị cache Maven, image Docker và Chromium. Nếu chưa có cache npm, thay dòng cài offline bằng `npm.cmd ci --no-fund --no-audit`, sau đó chạy `npx.cmd playwright install chromium` trong frontend nếu thiếu browser. Tại máy diễn tập đã có cache.

```powershell
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
Push-Location backend
try {
    .\mvnw.cmd -B clean test
    # Chỉ đóng gói sau khi full test đã xanh trên cùng mã
    .\mvnw.cmd -B -DskipTests package
} finally { Pop-Location }
Push-Location frontend
try {
    npm.cmd ci --offline --no-fund --no-audit
    npm.cmd test -- --maxWorkers=4
    npm.cmd run build
    npm.cmd run test:e2e
} finally { Pop-Location }
```

Dừng nếu bất kỳ lệnh nào lỗi hoặc có test bị bỏ qua. Giữ nguyên JAR và dist. Không chạy clean trong lúc trình diễn. Các bước sau chạy liên tiếp trong cùng cửa sổ PowerShell tại root.

## Dựng DB mới, chạy ứng dụng và seed

Ví dụ env dưới đây chỉ có tài khoản tổng hợp công khai và hai giá trị ngẫu nhiên sinh tại máy. Không chụp biến môi trường, Docker inspect, token hay request headers. Mỗi lần chạy khối này tạo tên project và volume mới. Compose chỉ mở PostgreSQL ở 127.0.0.1:5544. Initdb chạy [bootstrap marker](../scripts/demo/bootstrap-marker.sql) trên DB trống. JAR kiểm tra marker, baseline 0, Flyway migrate đến V47 rồi bootstrap Admin. Seed chỉ tạo người dùng, sân, policy và lịch. Không chạy seed policy 24 giờ của ví dụ BD-01.

```powershell
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
if (Get-ChildItem Env: | Where-Object Name -Match '^(SPRING_|VNPAY_|VITE_|JAVA_TOOL_OPTIONS|JDK_JAVA_OPTIONS|APP_)') {
    throw 'Use a clean PowerShell session'
}
if ((Test-Path -Path .env,backend/.env,frontend/.env,frontend/.env.local,frontend/.env.production,frontend/.env.production.local) -contains $true) {
    throw 'Use a clean checkout'
}
$env:CORS_ALLOWED_ORIGINS = 'http://localhost:5173'
$project = 'bd10-' + [guid]::NewGuid().ToString('N')
$compose = @('compose','-p',$project,'-f','backend/compose.demo.yaml')
$env:DEMO_DB_PASSWORD = [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
$env:JWT_SECRET = [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
$env:ADMIN_EMAIL = 'demo4@example.com'
$env:ADMIN_PASSWORD = 'Demo-password-123!'
$env:APP_PAYMENT_MOCK_ENABLED = 'true'
$jar = 'backend/target/football-booking-api-0.0.1-SNAPSHOT.jar'
function Start-ReportApi {
    $log = "backend/target/$project-$([guid]::NewGuid()).log"
    $script:api = Start-Process java -ArgumentList @('-jar',$jar,'--spring.profiles.active=demo',
        '--server.address=127.0.0.1','--server.port=18080','--app.payment.mock.refund-delay-ms=3600000') `
        -PassThru -WindowStyle Hidden -RedirectStandardOutput $log -RedirectStandardError "$log.err"
    "PID $($api.Id) / $log"
    for ($i=0; $i -lt 120; $i++) {
        if ($api.HasExited) { throw "API stopped, see $log" }
        if (Select-String -Quiet -Path $log -Pattern 'Default admin account (already exists|created successfully)') {
            $c = Invoke-RestMethod http://127.0.0.1:18080/api/capabilities
            if ($c.paymentMode -ne 'MOCK' -or !$c.mockCheckout -or !$c.mockRefunds) { throw 'Wrong mode' }
            $c | Select-Object paymentMode,mockCheckout,mockRefunds | ConvertTo-Json -Compress
            return
        }
        Start-Sleep 1
    }
    throw "Startup timed out, see $log"
}
function Invoke-ReportSql {
    $input | docker @compose exec -T postgres-demo psql -X -v ON_ERROR_STOP=1 -U football_booking_demo -d football_booking_demo_local
}
function Stop-ReportApi {
    if ($api -and !$api.HasExited) { $api.Kill(); $api.WaitForExit() }
}
$project
docker @compose up -d --wait postgres-demo
Start-ReportApi
Get-Content -Raw scripts/demo/seed-report.sql | Invoke-ReportSql
"SELECT current_database(),current_user,environment,version() FROM booking_demo_environment;
 SELECT count(*),max(version::int) FROM flyway_schema_history WHERE type='SQL' AND success;
 SELECT id,email,role FROM users ORDER BY id;
 SELECT count(*) FROM bookings;" | Invoke-ReportSql
```

Kiểm tra có `MOCK`, hai cờ true, đúng DB `football_booking_demo_local`, role `football_booking_demo`, marker DEMO, 45 SQL migration, 4 user và **0 booking**. Không tự tạo marker trên DB cũ. Nếu khởi động dở dang, xem log theo PID trong target, dừng theo hướng dẫn cuối bài, dựng project mới.

| Đăng nhập tại /login | Vai trò | Điểm mở |
|---|---|---|
| demo1@example.com | Chủ sân | /owner/stadiums/1, /owner/bookings |
| demo2@example.com | Khách đặt | /fields, /booking?stadiumId=1&date=YYYY-MM-DD, /bookings/1 |
| demo3@example.com | Khách thứ hai | /fields, cùng ngày và sân |
| demo4@example.com | Admin chạy worker và ACK | POST /api/auth/login qua trình diễn |

Mật khẩu chung của fixture là `Demo-password-123!`, chỉ dùng cho máy demo cô lập. Số trong email không thay cho ID DB. Với JAR, Admin được tạo đầu tiên. Với Testcontainers, ID 1–4 trùng hậu tố email. Trình diễn tự mở Vite preview từ dist tại http://localhost:5173 và proxy /api tới 127.0.0.1:18080. Để xem tay sau buổi chạy, từ frontend dùng `node report-demo.mjs serve` rồi Ctrl+C trước khi chạy lệnh khác. Không mở hai preview cùng lúc.

## Câu chuyện 90 giây

Lệnh dưới chạy Chromium không cửa sổ và lưu ảnh trong thư mục `backend/target/report-…` in ra ở đầu lượt. Khi chiếu trực tiếp thêm `--headed` sau `story`. Dùng **một DB mới cho mỗi lần story**, chạy đúng một lần. Bắt đầu nói khi policy hiện lên. Đọc mã do server cấp, không nhập mã của lần diễn tập.

```powershell
Push-Location frontend
try { node report-demo.mjs story } finally { Pop-Location }
```

| Thời gian | Lời dẫn và điểm kiểm tra trên màn hình |
|---|---|
| 0–15 giây | “Chủ sân đã lưu chính sách v1. Hủy trước ít nhất 60 phút được hoàn 50%. Đây là ca trống ngày D+5 của sân Demo, Field.” Đối chiếu 06:00–07:00 theo Asia/Ho_Chi_Minh. |
| 15–40 giây | “Khách xác nhận đặt sân. Mã đơn này giữ ca trong 10 phút chờ thanh toán.” Mở chi tiết, chọn SUCCESS, bấm **Thanh toán mô phỏng**. Đợi **Đã xác nhận** và MOCK PAID 150.000 đồng. |
| 40–70 giây | “Vẫn đơn đó, khách xem trước mức hoàn rồi hủy. Hệ thống trả chỗ và ghi nghĩa vụ hoàn.” Đợi REFUND_PENDING. Admin chạy worker, gửi ACK_SUCCESS cho refund ID vừa đọc rồi chạy worker lần nữa. Chỉ khi có REFUNDED mới nói **Đã hoàn mô phỏng 75.000 đồng**. |
| 70–90 giây | “Khoản thu gốc vẫn được ghi nhận. Khoản hoàn là một dòng riêng.” Đọc lại mã rồi quay về đúng sân, ngày và ca trên. Chỉ ra **1 sân còn trống**. Dừng trước khi tạo đơn khác. |

Luồng ACK dùng POST `/api/demo/jobs/refund/run`, `/api/demo/refunds/{id}/observations`, rồi job lần hai. Lịch tự chạy refund được giãn một giờ để minh họa từng bước trong buổi ngắn. Không gửi số tiền hoặc trạng thái đích. Kịch bản không đặt CASH cho khách online.

## Xác minh sau khi dừng cả JVM và PostgreSQL

Giữ cửa sổ và biến của lần khởi động. Khối sau lấy mã từ DB, dừng đúng process do Start-ReportApi tạo, dừng PostgreSQL và mở lại trên cùng volume. Không seed lại. Chromium mới đăng nhập lại, GET /api/bookings/1, kiểm tra mã, snapshot v1, khoản thu, khoản hoàn và ca trống.

```powershell
$query = @'
SELECT b.id,b.booking_code,b.booking_date,b.field_id,b.slot_template_id,b.cancellation_policy_version,
       b.status,p.method,p.status AS payment,p.amount,r.status AS refund,r.amount AS returned,
       o.released_at IS NOT NULL AS released
FROM bookings b JOIN field_slot_occupancies o ON b.occupancy_id=o.id
JOIN payments p ON p.booking_id=b.id JOIN refunds r ON r.payment_id=p.id;
SELECT (SELECT count(*) FROM bookings) AS bookings,
       (SELECT count(*) FROM mock_applied_charges) AS charges,
       (SELECT count(*) FROM refunds) AS refunds,
       (SELECT count(*) FROM field_slot_occupancies WHERE released_at IS NULL) AS held,
       (SELECT count(*) FROM payment_provider_events) AS provider_events;
'@
$query | Invoke-ReportSql
$code = (docker @compose exec -T postgres-demo psql -XAt -U football_booking_demo -d football_booking_demo_local -c 'SELECT booking_code FROM bookings WHERE id=1').Trim()
Stop-ReportApi
docker @compose stop postgres-demo
docker @compose up -d --wait postgres-demo
Start-ReportApi
Push-Location frontend
try { node report-demo.mjs read $code } finally { Pop-Location }
$query | Invoke-ReportSql
```

Hai bảng trước/sau phải khớp mã, ngày, sân 1, template 1, CANCELLED, MOCK PAID 150000, REFUNDED 75000 và released=true. Số booking, charge, refund lần lượt 1, 1, 1. Held và sự kiện provider thật đều 0. Nếu lệch, lưu lại số liệu, dừng buổi diễn tập, không dùng SQL sửa trạng thái.

## Dừng và làm lại

```powershell
Stop-ReportApi
docker @compose stop postgres-demo
```

Lệnh dừng giữ volume. Trong cùng shell, mở lại bằng `docker @compose up -d --wait postgres-demo`, `Start-ReportApi`, sau đó chạy phần read và truy vấn. Để reset, sau khi dừng hãy mở PowerShell mới và chạy lại từ khối dựng DB, giữ nguyên project cũ. Không dùng down -v, truncate, DB mặc định hay đổi giờ máy. Nếu đóng shell mất biến, chọn project mới sau khi đã dừng tiến trình của lần cũ.

## Diễn tập DT-25 đến DT-29

Sau khi đã dừng preview và stack trình diễn, mở **PowerShell mới** tại root, không mang env ở trên sang. Chạy trên cùng checkout đã build.

```powershell
Push-Location frontend
try { npm.cmd run test:e2e:demo } finally { Pop-Location }
```

Lệnh build lại dist, gọi Maven chạy [DemoGateIT](../backend/src/test/java/com/footballbooking/demo/DemoGateIT.java) cùng [journey.spec.mjs](../frontend/demo-e2e/journey.spec.mjs). Cùng mã ứng dụng, lần này Spring Boot chạy từ classpath test trên cổng ngẫu nhiên, với PostgreSQL riêng do Testcontainers quản lý. Mỗi case khởi tạo lại fixture trong DB test cách ly. Không trỏ suite vào volume báo cáo. Tín hiệu file expire, manual, complete chỉ thay Clock inject trong JVM test đến expiresAt hoặc endAt lấy từ PostgreSQL. Không có nút tua giờ trong JAR.

| Case | Trình tự và kết quả phải thấy |
|---|---|
| DT-25 | Khách 2 đăng nhập, tìm Demo, chọn ca 06:00, tạo, trả MOCK, xác nhận. Tới endAt chạy worker, mở lịch đặt và chi tiết. COMPLETED, đã trả, nhả chỗ. |
| DT-26 | Khách 2 không trả. Đúng expiresAt chạy expiry, reload và GET thấy EXPIRED. Khách 3 đặt lại ca đó, giữ chỗ duy nhất, không có payment. |
| DT-27 | Cùng ca, lần lượt hủy pending, khách hủy đơn đã trả, chủ sân hủy có lý do, TIMEOUT rồi hủy. Khách 3 đặt trước khi callback muộn tới. Ba ACK cho 75.000, 150.000 và 150.000, đơn cũ không lấy lại chỗ. |
| DT-28 | Chủ sân đổi tỷ lệ thứ hai thành 80%, lưu v2. Tạo offline cho khách ID 2 lúc 06:00 và 07:00. Thu CASH ca đầu, nhập biên nhận và lý do, hoàn tất tay tại endAt. Worker hoàn tất ca sau, vẫn UNPAID. |
| DT-29 | Hai context khách cùng submit, nhận 201 và 409. Checkout ẩn danh 401, sai chủ 404. Người thắng trả rồi reload, back, mở lại. Một đơn, một attempt và một charge. |

Yêu cầu 5/5, retries=0, đối chiếu các dòng PostgreSQL. Chỉ dùng log đã lọc. Nếu lỗi, giữ trace cục bộ ở target/DT-*/artifacts, không phát tán cookie, token hay payload.

## Khi không chạy được trực tiếp

Nếu Docker, cổng hoặc browser gặp lỗi, nói rõ đây là **ảnh của lần diễn tập đã ghi**. Với booking `BK-XrbkEbGMAqAGtfh6MQ9F` ngày 21/12/2026, mở theo thứ tự [chính sách](evidence/bd-10/policy.png), [ca trống ban đầu](evidence/bd-10/available.png), [đã xác nhận](evidence/bd-10/confirmed.png), [xem trước mức hoàn](evidence/bd-10/quote.png), [đã hoàn mô phỏng](evidence/bd-10/refunded.png) và [ca đã trống lại](evidence/bd-10/released.png). Khi chiếu cửa sổ nhỏ, cuộn đến phần thanh toán ở cuối trang. Ảnh toàn trang có thể hiện thanh điều hướng ở giữa lúc trang đã cuộn.

Dùng [log restart](evidence/bd-10/restart.txt) để đối chiếu persistence và [log Chromium, PostgreSQL](evidence/bd-10/chromium.txt) cho các case khác. Không có bản quay video trong bộ bằng chứng. Nếu bước ACK lỗi, giữ nguyên trạng thái đang chờ để kiểm tra. Không chuyển sang provider khác, không sửa booking trong DB.

## Giới hạn của báo cáo

- Chỉ demo local. Thanh toán và hoàn tiền MOCK. CASH chỉ ghi nhận trên dữ liệu tổng hợp. COMPLETED không xác nhận đã thu, quyết toán hay chi trả.
- [DT-30](evidence/bd-09/dt30.md) so sánh song song hai loại nguồn tổng hợp V39 và V39 → V40 với đích riêng. Không nâng tại chỗ, không đưa fixture vào JAR hay sử dụng công cụ test cho DB thật.
- [DF-01..12](booking-demo-deferred-work.md) vẫn hoãn. Tiếp tục từ hợp đồng merchant và adapter thật, sau đó đối soát, refund, cutover, nghiệp vụ offline, quản trị, tài chính, vận hành và E2E provider thật trước Pilot. Chưa xác minh VNPay Sandbox được merchant phê duyệt, tiền thật hoặc môi trường production.
