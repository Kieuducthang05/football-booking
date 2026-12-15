# S2-07 • Kiểm chứng V42 ngày 2026-12-15

**Đã kiểm chứng trên PostgreSQL cô lập** cho cài mới và nâng từ V40 sạch có dữ liệu. **Dừng ở DB có V39**. Chưa xuất bản, chưa chuyển đổi DB. [Kết quả và danh sách tệp](verification.json) · [Đặc tả và ma trận test](../../system-auto-completion.md).

## Nguồn và phạm vi

- Worktree riêng `16ae/football-booking` ban đầu sạch, HEAD detached, main và ref origin/main cục bộ cùng `71307f7febdac72f55abe65de0244b670e0225a2`. Chỉ dùng lịch sử repo và fixture. Không truy vấn DB triển khai hoặc xác nhận remote trực tuyến.
- `git ls-tree -r --name-only origin/main -- backend/src/main/resources/db/migration` có V1–38 và V40. `git log origin/main -- backend/src/main/resources/db/migration/V39*` không có kết quả. V40 ở commit trên có Git blob `bdebfc628a09221a3aa4c920f11266cb0a183e49`. Dòng chú thích của V40 và test BD-01 nhắc đến V39 chưa commit. Chúng không chứng minh DB nào đã chạy V39.
- Đọc checkout gốc với Git tắt optional locks. Khớp 23/23 SHA-256 trong `docs/evidence/bd-02/baseline.json` trước và sau. Giữ các hunk S2-07 trong CURRENT_STATE, IMPLEMENTATION_BACKLOG, RISK_REGISTER, p0-test-traceability, booking-transition-guard và atomic-paid-to-confirmed. Loại phần demo/DEC-012, biên nhận BD-01, thay đổi chỉ thêm newline và toàn bộ BD-02. Các số liệu tháng 10 là lịch sử fixture, tách khỏi lần chạy này.
- Năm tệp backend sửa sẵn, ba lớp worker mới và SQL gốc khớp baseline. Giữ sửa fixture RELEASED dùng created_at + 1 giây để thỏa điều kiện thời gian khi đồng hồ lệch, giữ nguyên kiểm tra từ chối. Mở rộng hai test mới của S2-07. Sửa riêng **từ HEAD** test CancellationPolicyMigrationTests của BD-01 để tái hiện chính xác nhánh V39. Không lấy thay đổi dò version tự động của tệp này trong checkout gốc.
- [Backlog](../../../IMPLEMENTATION_BACKLOG.md) ghi S2-02 CLOSED (23/09), S1-00B CLOSED (14/09), S0-16 DECIDED (12/09). [DEC-001 và phần làm rõ S0-16](../../../DECISION_LOG.md) quy định CONFIRMED, now >= endAt, quyền Owner offline và tách chặn tài chính khỏi completion. Đối chiếu V27/28, V29–32, V36, BookingTransitionPolicy và @EnableScheduling. S2-07 dùng lock ngày → booking → occupancy và kiểm tra generation trong giao dịch nghiệp vụ. Không mở quyền thanh toán hoặc payout.

## Hai lịch sử khác nhau

V42 là migration mới sau V40, giữ nguyên nội dung SQL của nguồn S2-07. Chỉ thêm bảng kỹ thuật booking_completion_attempts và partial index idx_bookings_completion_due. Không có backfill, IF NOT EXISTS, cập nhật bảng nghiệp vụ hay chỉnh lịch sử. Bản V39 nguyên văn ở `backend/src/test/resources/legacy-s207` chỉ được test lịch sử nạp thêm. Ứng dụng chỉ nạp `classpath:db/migration`. JAR có 40 migration, gồm V40 và V42, không có V39/V41 hoặc thư mục fixture.

| Trạng thái đầu | Kết quả thực nghiệm |
|---|---|
| PostgreSQL 17 mới | Flyway tạo V1–38 → V40 → V42, validate qua, migrate lần hai chạy 0 migration. |
| V38 có dữ liệu | V40 rồi V42. So sánh JSONB các bản ghi booking, history, payment, attempt, event, ledger và raw evidence. Kiểm tra cả ràng buộc bất biến và outcome sai. |
| V40 sạch có dữ liệu | Dùng chính SQL main đến target 40. Xác nhận chưa có V39, bảng hoặc index completion. Chèn thêm policy V40 hợp lệ cùng dữ liệu như trên. V42 chạy đầu tiên và duy nhất trong bản này. Toàn bộ history trước nâng cấp và dữ liệu so sánh giữ nguyên, LEGACY_UNKNOWN không có end_at, bảng retry rỗng, index đúng, validate qua, khởi động lại không chạy thêm migration. |
| V39 thật → V40 | Flyway chạy đúng V39 ở vị trí ban đầu trong container riêng. Chèn cả attempt SKIPPED, history và chứng cứ thanh toán. V40 áp dụng một lần và bảo toàn dữ liệu. Sau đó cấu hình chính ném FlywayValidateException với `applied migration not resolved locally: 39`. History đầy đủ và dữ liệu vẫn khớp trước/sau, cấu hình lịch sử vẫn validate qua. Đây là test chặn, **không phải** nâng V39 thành công lên V42. |

## Quy trình cho một lần triển khai sau khi được phép

1. Xác nhận đúng DB/schema, người chịu trách nhiệm giữ dữ liệu, khả năng khôi phục bản sao và thời gian bảo trì. Trên bản sao được phép, đọc history trong schema cấu hình, so checksum với bộ migration tương ứng và đối chiếu đối tượng. Ví dụ cho schema mặc định, chưa chạy trên DB thật.

```sql
BEGIN READ ONLY;
SELECT current_database(), current_schema();
SELECT installed_rank, version, script, checksum, success
FROM flyway_schema_history ORDER BY installed_rank;
SELECT to_regclass('stadium_cancellation_policies'),
       to_regclass('booking_completion_attempts'),
       to_regclass('idx_bookings_completion_due');
COMMIT;
```

2. Chỉ dùng đường nâng đã kiểm chứng khi history V1–38 và V40 đúng, không có V39/V41, không có lỗi, drift hoặc đối tượng completion trùng. Nếu V42 đã có, xác minh checksum và validation trước khi chấp nhận lần chạy không đổi. Với DB mới, kiểm tra schema trống. Không tự coi DB thiếu history là DB mới.
3. Nếu có V39, history lạ, checksum khác, hoặc vật thể trùng, **dừng trước startup**. Giữ DB, binary cũ và lịch sử tương ứng. Không thêm location fixture vào runtime, late-apply, bật outOfOrder, tắt validation, repair, xóa/đổi migration đã áp dụng hoặc reset DB. SQL giống nhau vẫn khác version trong history. Phân loại DB với chủ sở hữu. Nếu cần giữ dữ liệu, thiết kế và thử đường tương thích riêng trên bản sao có đủ lịch sử. Nếu được xác nhận có thể thay thế, phương án tách DB mới vẫn cần quyết định riêng. Không tự chuyển đổi ở bước này.
4. Với V40 hợp lệ, thử trên bản sao và đo thời gian khóa trước khi lên lịch. CREATE INDEX thông thường có thể chặn ghi bookings. Giữ ứng dụng cũ ngừng ghi trong cửa sổ nâng cấp, chạy Flyway chuẩn một lần, kiểm tra validation, history, index và dữ liệu **trước khi** mở worker. Worker mặc định tự chạy sau 60 giây và có thể hoàn tất booking đủ điều kiện. Theo dõi booking.completion.attempts, booking.completion.metadata.failures, history, thông báo và giải phóng occupancy. Nếu lỗi, dừng rollout và điều tra trên bản sao, không quay lùi SQL hoặc tự sửa trạng thái booking.

## Chạy lại tại thư mục gốc worktree

Dùng Java 21.0.12.1, Maven 3.9.11, Docker 28.0.4, postgres:17-alpine qua Testcontainers và Flyway 12.4.0. Không dùng profile local, compose dùng chung hoặc thông tin merchant thật.

```powershell
mvn.cmd -f backend/pom.xml "-Dtest=BookingCompletionMigrationTests,CancellationPolicyMigrationTests,BookingAutoCompletionIntegrationTests,BookingTransitionServiceTests,OwnerBookingManagementIntegrationTests" clean test
mvn.cmd -f backend/pom.xml clean verify
git -c core.safecrlf=false diff --check
```

Lượt targeted đầu tiên có 36/37 qua. Test mới tìm sai kiểu runnable khi Spring bọc tác vụ để theo dõi kết quả. Đã sửa để chọn đúng tên phương thức, chạy chính runnable đã đăng ký hai lần bằng Spring timer và kiểm tra sau từng lần. Bổ sung dữ liệu history thực vào fixture nâng cấp. Lượt **clean verify cuối cùng PASS 392/392, 59 suite, 0 failure/error/skip**, 3 phút 59 giây, bao gồm 37/37 test trên và đóng gói JAR. Không cộng lại các tập con. Xem verification.json để đối chiếu suite.

### Kiểm tra HTTP độc lập

Sau clean verify, từ cùng worktree trên Windows, dùng classpath của Surefire vừa tạo. [ScheduledHttpSmoke.java](ScheduledHttpSmoke.java) chạy riêng ngoài JAR và ngoài số đếm JUnit. Bản thử đầu phát hiện delay 3600000 ms của lớp cha, dừng trước tạo booking. DynamicPropertyRegistrar đặt 250 ms riêng cho tiến trình này, có assertion kiểm tra trước khi chạy.

```powershell
$ErrorActionPreference='Stop'
$report = Get-ChildItem backend/target/surefire-reports -Filter 'TEST-*.BookingAutoCompletionIntegrationTests.xml' | Select-Object -First 1
$xml = [xml](Get-Content -LiteralPath $report.FullName -Raw)
$cp = ($xml.testsuite.properties.property | Where-Object name -eq 'java.class.path').value
if (!$cp -or !$cp.Contains("$PWD\backend\target\test-classes")) { throw 'Check test classpath' }
New-Item -ItemType Directory -Path logs/s207-smoke -Force | Out-Null
$cp = $cp.Replace('\','/')
[IO.File]::WriteAllText("$PWD/logs/s207-smoke/classpath.args", ('-cp "logs/s207-smoke;' + $cp + '"'))
javac '@logs/s207-smoke/classpath.args' -proc:none -d logs/s207-smoke docs/evidence/s2-07/ScheduledHttpSmoke.java
if ($LASTEXITCODE -ne 0) {exit $LASTEXITCODE}
java '@logs/s207-smoke/classpath.args' com.footballbooking.booking.ScheduledHttpSmoke *> s207-smoke.log
$rc = $LASTEXITCODE
Get-Content s207-smoke.log -Tail 16
exit $rc
```

Exit 0. Máy chủ Spring Boot mở cổng ngẫu nhiên trên 127.0.0.1, PostgreSQL container mới, fixture offline CASH canonical, Clock test. POST /api/auth/login trả 200, GET /api/owner/bookings/{id} trả CONFIRMED, PATCH /api/owner/bookings/{id}/complete trước giờ trả 409. Chuyển Clock đến endAt và đợi scheduler tự chạy. GET trả COMPLETED, PATCH lặp trả 200. DB ghi SYSTEM_COMPLETION, thời gian release và completedAt bằng thời điểm chuyển, đúng một history và một notification. Không gọi trực tiếp worker trong smoke.

## Bàn giao tuần tự

- Dot kiểm tra lại base và danh sách tệp rồi điều phối xuất bản S2-07 riêng. Không đưa V39 vào main resources. Checkout gốc vẫn chứa thay đổi trộn lẫn, không áp trọn diff hoặc chép đè các tệp dùng chung.
- Sau khi S2-07 được xuất bản, tích hợp BD-02 trên base V42 sạch. Nếu V41 của BD-02 vẫn chưa áp dụng, chọn **V43** nếu còn trống hoặc số tiếp theo lớn hơn tip, cập nhật target kiểm thử lên V42, giữ test lịch sử V39 riêng. Không mang hunk thay thế CancellationPolicyMigrationTests từ checkout gốc. Nếu bất kỳ DB cần giữ đã chạy V41, dừng để xử lý lịch sử riêng. Không đánh số lại migration đã chạy. Kiểm chứng fresh, V40 → V42 → bản mới và V42 có dữ liệu → bản mới, validation/restart, smoke và regression trên đúng tập BD-02.
- Chưa kiểm chứng lịch sử DB thật, tải/khóa thực tế, khôi phục, frontend, tạo booking qua UI, merchant Sandbox, thanh toán thật, settlement/recovery/dispute, Pilot hay tích hợp BD-02. Không có commit, push hoặc cutover trong lần này.
