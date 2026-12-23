# Đặc tả yêu cầu phần mềm Football Booking

**Phạm vi production và Pilot 0 · DEC-013 · quyết định ngày 23/12/2026**

Football Booking cho khách đặt ca cố định, chủ sân quản lý lịch và đơn tại quầy, bộ phận vận hành đối soát từng khoản thu, hoàn và chi. Mỗi ca có tối đa một lượt giữ hiệu lực. Mỗi biến động tiền phải truy ngược được tới đơn, người hoặc sự kiện tạo ra nó và bằng chứng kết quả.

[Quyết định](../DECISION_LOG.md#dec-013) có hiệu lực ở cấp thiết kế. [Rà soát trên BD-10](production-readiness-review.md) mô tả phần đã có và phần còn thiếu. [Kế hoạch DF](booking-demo-deferred-work.md#thứ-tự-thực-hiện) quy định điều kiện đóng từng việc. [Nhật ký](production-execution-log.md) ghi kết quả thực thi. Hiện chỉ có **DEMO_READY với payment/refund MOCK**. Chưa cho phép thu, hoàn hoặc chi tiền thật, kể cả trong Pilot.

## Truy vết

Mỗi hàng nối lựa chọn của chủ dự án với yêu cầu bắt buộc, công việc chịu trách nhiệm và [ca nghiệm thu](#nghiệm-thu). DF-10 kiểm tra lại toàn bộ trên cùng bản ứng viên. Các yêu cầu chung về lịch, quyền và giao dịch áp dụng xuyên suốt.

| DEC-013 | Yêu cầu | Việc triển khai | Backlog | Ca kiểm tra |
|---|---|---|---|---|
| Q1 B | [YC-01](#yc-01) · VNPay Sandbox | DF-01, DF-11, DF-12 | S2-02A, S3-02 | T01, T02, T03, T17 |
| Q2 tùy chỉnh | [YC-02](#yc-02) · nhận đơn và hết hạn | DF-02, DF-04 | S2-03A, S2-04A, S2-04 | T04, T05, T20 |
| Q3 A | [YC-03](#yc-03) · lần thử và thu muộn | DF-02, DF-05, DF-12 | S2-03, S2-03A, S2-06, S3-02 | T02, T03, T05, T09, T10, T17 |
| Q4 A | [YC-04](#yc-04) · nghĩa vụ hoàn | DF-03, DF-05 | S2-05, S2-06 | T07, T08, T09, T10 |
| Q5 A có xác nhận | [YC-05](#yc-05) · hủy theo chính sách lúc đặt | DF-04 | S2-05A, S2-04 | T05, T06, T07, T15 |
| Q6 đồng ý | [YC-06](#yc-06) · tiền mặt | DF-06 | S2-07, S2-08 | T11 |
| Q7 B | [YC-07](#yc-07) · quyền nhận và phần tranh chấp | DF-07, DF-08 | S2-09, S2-10, S2-11, S2-12 | T12, T13, T14, T21 |
| Q8 theo đề xuất | [YC-08](#yc-08) · kỳ tuần và chi thủ công | DF-07, DF-08 | S2-09, S2-11, S2-12 | T12, T13, T14, T22 |
| Q9 B | [YC-09](#yc-09) · xử lý sự cố | DF-09 | S3-01 | T16 |
| Q10 B | [YC-10](#yc-10) · phát hành từng bước | DF-11, DF-12, DF-10 | S3-02 | T01, T15, T17, T18, T19 |
| Q11 B | [YC-11](#yc-11) · khôi phục | DF-11, DF-10 | S3-02 | T18, T19 |

## Hợp đồng chung

- Khách chỉ xem và thao tác trên đơn của mình. Chủ sân chỉ quản lý sân thuộc quyền. Backend kiểm tra vai trò và đối tượng cho mọi lệnh, quyết định giá, nguồn, thời gian và hành động được phép. UI hiện lý do chặn, hạn theo giờ máy chủ, tải lại lịch, giá, đơn và tiền sau khi ghi. Người dùng xem được trạng thái vụ việc và kênh hỗ trợ.
- [Lịch ca cố định](fixed-slot-booking.md) dùng kế hoạch đã công bố và điều chỉnh còn hiệu lực. Đọc lịch qua `GET /api/fields/{fieldId}/availability`, kiểm tra lại khi `POST /api/bookings`. Tại thời điểm ghi, lưu cùng đơn giá trọn ca, VND, phiên bản chính sách, toàn bộ mốc và tỷ lệ, nguồn từng thành phần, mã ca, thời điểm bắt đầu và kết thúc bất biến. Bảo vệ đơn cũ thiếu nguồn, chuyển xem xét và không gán chính sách hiện hành.
- PostgreSQL bảo đảm không chồng lấn khoảng `[startAt,endAt)` cho đơn online, tại quầy, khóa/đóng sân và dữ liệu cũ được bảo vệ. Lệnh xung đột trả 409 và UI tải lại lịch. Dùng Clock phía server, lưu Instant/TIMESTAMPTZ, truyền ISO-8601 có múi giờ, diễn giải lịch nghiệp vụ theo `Asia/Ho_Chi_Minh`.
- Mỗi lệnh ghi có định danh gắn người gọi, loại lệnh và nội dung chuẩn hóa. Tạo online dùng `Idempotency-Key` UUID theo DEC-011. Lần đầu trả 201, gửi lại đúng lệnh trả 200 và đơn hiện tại, khác nội dung trả 409. Giao dịch hoàn tác không tiêu thụ khóa. Mã tương quan phục vụ truy vết riêng.
- Khóa ngày của sân theo thứ tự ổn định → đơn → thanh toán/hoàn → lượt giữ → sự kiện liên quan, đọc lại sau khóa. Ghi trạng thái, lịch sử, giữ/trả đúng lượt, nghĩa vụ và việc cần gửi trong cùng giao dịch khi áp dụng. Lỗi bất kỳ phải hoàn tác toàn bộ. Không gọi mạng trong khóa. Giữ lịch sử lượt cũ. Đóng ca hoặc lệnh mới vẫn có thể khiến ca vừa trả chưa thể đặt.
- Khi `now >= endAt`, hệ thống hoàn tất đơn còn `CONFIRMED` và trả lịch một lần. Chỉ chủ sân được hoàn tất thủ công đơn tại quầy của mình. Ghi `completedAt` thực tế, không suy từ lịch. Nợ tiền, tranh chấp và đối soát chặn quyết toán độc lập với hoàn tất.

## YC-01

**Xác minh thanh toán qua VNPay.** Demo, Sandbox và production tách dữ liệu, tài khoản và cấu hình. Chỉ demo có MOCK với profile, cờ và DB hợp lệ. Sai điều kiện phải từ chối, môi trường thật không có route hoặc bean demo. Không chuyển dữ liệu MOCK thành giao dịch VNPay. Kiểm thử từng lớp và chạy từ trình duyệt qua đúng tên miền đã đăng ký theo [runbook](vnpay-sandbox-closure-runbook.md).

1. Đồng bộ khai báo Compose, mẫu staging, tài liệu triển khai và CI. Nhóm cần truyền gồm `VNPAY_CONTRACT_VERSION`, `VNPAY_TMN_CODE`, `VNPAY_HASH_SECRET`, `VNPAY_PAYMENT_URL`, `VNPAY_RETURN_URL`, `VNPAY_IPN_URL`, `VNPAY_CURRENCY`, `VNPAY_RESPONSE_SUCCESS_CODE`, `VNPAY_TRANSACTION_SUCCESS_CODE`, `VNPAY_ORDER_TYPE`, `VNPAY_LOCALE`, `VNPAY_CHECKOUT_DURATION`. Xác nhận không còn nơi tiêu thụ hai biến cũ rồi loại khỏi phần bắt buộc. Nếu dùng kho bí mật cấp trực tiếp vào ứng dụng, kiểm tra đủ 12 thuộc tính sau khi nạp.
2. Kiểm tra cấu hình thiếu bằng CI với giá trị giả. Kiểm tra khởi động staging với cấu hình merchant được cấp. Từ chối khởi động cấu hình thanh toán sai trước khi cho nhận đơn. Tách tài khoản, tên miền và dữ liệu từng môi trường. Cấm dùng mật khẩu quản trị mẫu khi triển khai. Không ghi bí mật, URL thanh toán đầy đủ hoặc nội dung IPN thô vào log, ảnh chụp hay báo cáo.
3. **Lớp tiếp nhận** — Xác nhận IPN tới đúng địa chỉ, kiểm tra nguồn, mã tham chiếu, số tiền, tiền tệ và quan hệ đơn. Ghi sự kiện bền vững trước khi xử lý nghiệp vụ. Kiểm tra trạng thái trung gian bằng test tách lớp, tránh yêu cầu người vận hành bắt đúng thời điểm chuyển trạng thái.
4. **Lớp nghiệp vụ** — IPN thành công hợp lệ còn hạn phải dẫn tới một bản ghi xác nhận, payment `PAID`, booking `CONFIRMED` và giữ nguyên lịch. Nhận lại không nhân giao dịch. Trang Return chỉ hiển thị và tải lại trạng thái từ backend. Nếu chỉ có Return thì chờ IPN hoặc đối soát.
5. **Việc phải lấy từ merchant** — Bản hợp đồng áp dụng, URL đã đăng ký, quy tắc phản hồi IPN khi trùng hoặc xử lý chậm, khả năng tra cứu giao dịch, hoàn một phần/nhiều lần, cách xác nhận hoàn cuối cùng, tham chiếu được phép dùng lại, giới hạn thời gian và tần suất. Chưa xác minh được mục nào thì ghi người phụ trách và giữ tắt nghiệp vụ phụ thuộc. Không tự suy ra hỗ trợ từ ví dụ public.

Kiểm tra chữ ký, merchant, lần thử, mã giao dịch và mã kết quả theo hợp đồng. Giữ sự kiện chuẩn hóa cùng lịch sử thanh toán, giới hạn quyền đọc, xóa bản IPN thô đã che sau đúng 180 ngày. Không ghi thông tin định danh khách, bí mật hoặc dữ liệu ngân hàng vào hồ sơ Git.

## YC-02

**Tách thời điểm ngừng nhận đơn mới khỏi hạn thanh toán.** Chủ sân chỉ được chỉnh ngưỡng đặt trước và quy tắc nhận sát giờ tại sân mình. Áp dụng cả lúc xem lịch và khi ghi đơn mới. Từ chối đơn online mới nếu còn dưới 10 phút trước giờ đá. Biên đúng 10 phút trước giờ đá và cách xử lý sân chưa cấu hình còn mở tại S2-04A. Đơn đã tạo dùng `expiresAt = createdAt + 10 phút`. Không được truyền hạn từ client, gia hạn, rút ngắn khi đổi cấu hình hay cấp thêm thời gian khi thử lại. Đơn tại quầy không có hạn này.

**Ví dụ.** Ca bắt đầu 18:00, sân yêu cầu đặt trước ít nhất 30 phút. Khách đặt 17:25 có hạn thanh toán 17:35. Nếu thử lại lúc 17:32 thì còn 3 phút, dù khi đó sân đã ngừng nhận đơn mới. Khách khác đặt mới lúc 17:31 bị từ chối theo cấu hình của sân. Việc chủ sân đổi ngưỡng sau khi tạo đơn không rút ngắn hạn đã cấp.

Hết hạn khi `now >= expiresAt`, kể cả khi tác vụ quét chậm. Kiểm tra trên mọi đường tạo, thử lại, áp dụng kết quả và hủy. Tác vụ quét phải chạy lại an toàn sau lỗi, đo độ trễ và báo tồn đọng. Lưu cả giờ nhận và giờ xử lý IPN. Dùng thời điểm sau khóa để phân xử IPN đến trước hạn nhưng xử lý muộn là đề xuất cần chốt ở DF-02 và kiểm tra lại tại DF-05.

| Khi giữ khóa | Kết quả duy nhất được phép |
|---|---|
| Tạo đơn online mới | Kiểm tra điều kiện nhận đặt sát giờ của sân và thời gian giữ cố định theo Q2. Đơn được tạo thành công có `expiresAt = createdAt + 10 phút`. Trả lại kết quả cũ khi nhận lại đúng lệnh tạo đã thành công |
| Tạo hoặc tiếp tục thanh toán | Chỉ đơn online mới của đúng khách, đang `PENDING_PAYMENT`, có lịch hợp lệ, giờ hiện tại trước hạn và trước giờ đá. Không gia hạn khi tải lại. Đơn cũ thiếu dữ liệu chuyển xem xét |
| Chưa trả tiền và đã tới hạn | Chuyển `EXPIRED`, trả đúng lượt giữ sân, ghi lịch sử một lần. Giao dịch cổng còn chờ vẫn chờ. Nếu đã ghi nhận tiền nhưng trạng thái đơn mâu thuẫn thì khóa xử lý và tạo vụ việc |
| Khách hủy đơn đang chờ trước hạn | Chuyển `CANCELLED`, trả sân. Không hoàn khi chưa có bằng chứng đã thu. Nếu hủy đúng hạn, ưu tiên hết hạn |
| Khách hủy đơn đã xác nhận trước giờ đá | Áp dụng phiên bản lúc đặt, chọn mốc lớn nhất thỏa thời gian còn lại ≥ mốc. Tiền hoàn bằng 0 vẫn trả sân. Trước khi ghi phải tính lại mức hoàn |
| Chủ sân hủy đơn đã xác nhận trước giờ đá | Chỉ đúng chủ sân. Hoàn đủ phần đã thu chưa được hoàn hoặc giữ cho hoàn. Chưa thu thì không tạo yêu cầu hoàn |
| Hủy tại hoặc sau giờ đá | Từ chối hủy thông thường, mở hỗ trợ có lý do nếu cần. Hoàn tất tại hoặc sau giờ kết thúc theo S2-07 |
| Hai tác vụ cùng sửa một đơn | Đọc lại sau khóa. Nếu xác nhận thắng trước hạn, yêu cầu hủy chỉ được áp dụng theo quyền hủy đơn đã xác nhận và cần xác nhận lại nếu số tiền thay đổi. Nếu hủy hoặc hết hạn thắng, khoản thu mới đi theo YC-03 |

## YC-03

**Một Payment cho mỗi nghĩa vụ online.** Khi khách chọn VNPay qua `POST /api/payments`, khóa đơn và Payment. Tối đa một lần thử mở. Mỗi lần có attemptId và TxnRef riêng, giữ lịch sử bất biến. TxnRef phân biệt lần thử, một lần có thể có nhiều sự kiện. Bắt đầu từ `UNPAID → PENDING`, chỉ xác minh thành công mới ghi `PAID`. Chỉ thất bại dứt khoát mới ghi `FAILED` và cho `FAILED → PENDING` trên cùng Payment nếu đủ điều kiện YC-02. Không hạ `PAID`. Timeout không chứng minh thất bại. Tra cứu theo mã cũ, chưa thể kết luận thì đưa vào `NEEDS_REVIEW`.

Phân loại theo thứ tự dưới đây trước khi ghi tiền. Thành công đúng hạn ghi nguyên tử khoản thu, xác nhận, lịch sử và liên kết sự kiện. Với giao dịch mới đến muộn, ghi tiền đã thu và nghĩa vụ hoàn đủ, chỉ gửi sau commit. Không xác nhận lại đơn.

| Thứ tự | Tình huống sau kiểm tra nguồn và định danh | Kết quả bắt buộc |
|---|---|---|
| 1 | Dữ liệu không hợp lệ, sai đơn hoặc sai tiền | Không thay đổi đơn hoặc tiền. Ghi nguyên nhân đã loại dữ liệu nhạy cảm. Sai lệch có bằng chứng tin cậy thì chuyển đối soát |
| 2 | Cùng giao dịch đã xử lý, kể cả bản gửi lại khác mã sự kiện | Tìm theo cổng, merchant, mã giao dịch và quan hệ với lần thử. Trả kết quả đã lưu dù đơn đã hoàn tất hoặc hủy. Không tạo thêm hoàn tiền |
| 3 | Có giao dịch thành công khác cho nghĩa vụ đã thu hoặc dữ liệu liên kết mâu thuẫn | Giữ chứng cứ, mở vụ việc, chặn chi và thử lại. Kiểm tra tiền thực nhận trước khi quyết định hoàn riêng. Không ghi đè mã giao dịch đầu |
| 4 | Thành công mới, đơn còn hạn và lịch đúng | Áp dụng S2-03 một lần. Nếu thiếu liên kết lịch thì chuyển xem xét, không tự chiếm sân |
| 5 | Thành công mới khi đã hủy, hết hạn hoặc đúng hạn nhưng tác vụ quét chưa chạy | Ghi nhận đã thu, giữ đơn ở trạng thái kết thúc hoặc chuyển EXPIRED và trả lịch nếu chưa quét. Tạo nghĩa vụ hoàn toàn phần một lần. Giữ nguyên mọi lượt đặt mới của người khác |
| 6 | Cổng xác nhận thất bại dứt khoát | Ghi thất bại của lần thử. Chỉ thử lại nếu vẫn đang chờ, còn hạn và đủ điều kiện YC-02. Không hạ giao dịch đã thu, không hoàn tiền nếu chưa thu |
| 7 | Không có IPN, mất kết nối hoặc kết quả chưa rõ | Giữ chờ, tra cứu bằng mã cũ, không tạo lần thu hoặc hoàn mới. Quá ngưỡng chuyển người trực đối soát. Đơn vẫn có thể hết hạn đúng giờ |

**Hợp đồng xử lý IPN.** Thêm kết quả nghiệp vụ riêng cho thu muộn đã ghi nhận, gửi lặp, lỗi xác định và cần xem xét. Lưu liên kết sự kiện gốc, lần thử, nghĩa vụ, kết quả xử lý và thời gian. Lỗi kỹ thuật chưa lưu kết quả được phép chạy lại từ sự kiện bền vững. Lỗi nghiệp vụ đã đưa vào hàng chờ đối soát không được lặp vô hạn. Ánh xạ mã phản hồi ra bên ngoài theo hợp đồng merchant đã xác nhận. Không đoán mã phản hồi mới.

**Xung đột giữa hai lần thử.** Lần A được báo thất bại, khách mở lần B, sau đó cổng lại báo A thành công. Dù B chưa có kết quả, dừng tạo thêm lần thử, lưu chứng cứ của cả hai và đưa vào đối soát vì thông tin của A mâu thuẫn. Không gán khoản thu của A cho B. Nếu B cũng bị trừ tiền, tạo hồ sơ riêng cho khoản thu thừa và xác minh cách trả lại. Trước khi mở lại `FAILED → PENDING`, lưu liên kết lịch sử giữa lần thử và kết quả cũ.

## YC-04

**Giới hạn hoàn trên toàn khoản thu.** Hoàn là vòng đời riêng. Xét gửi lặp theo mã nghĩa vụ trước khi cấp thêm.

Với cùng một nghĩa vụ đã thu, dùng VND nguyên, tính bằng số thập phân chính xác và làm tròn HALF_UP đến 1 đồng. Khóa bản ghi cha trước khi đọc tổng. Mỗi yêu cầu chỉ được tính theo trạng thái hiện tại một lần.

```text
Mục tiêu       = làm tròn(số đã thu × tỷ lệ được hoàn / 100)
Đang giữ       = tổng REFUND_PENDING + REFUND_FAILED + NEEDS_REVIEW còn nghĩa vụ
Tạo thêm       = max(0, mục tiêu − đã hoàn − đang giữ)
Bất biến       = đã hoàn + đang giữ + tạo thêm ≤ số đã thu
```

Khi tổng cũ đã vượt trần, ngừng cấp thêm, mở vụ việc và khóa chi. Mức hoàn là 0 thì không tạo yêu cầu. Lỗi gửi chỉ thay đổi trạng thái lần gửi. Muốn bỏ nghĩa vụ phải có căn cứ, người duyệt và bản ghi giải tỏa riêng. Thử lại cùng nghĩa vụ không làm tăng tổng giữ.

**Ví dụ.** Thu 500.000 đồng, khách được hoàn 70% tức 350.000 đồng. Đã hoàn 100.000 đồng, còn 150.000 đồng đang đối soát. Chỉ được tạo thêm 100.000 đồng. Nếu bỏ qua phần đang đối soát sẽ tạo thêm 250.000 đồng, có thể hoàn vượt quyền lợi 150.000 đồng. Nếu đó là cùng yêu cầu được gửi lại, trả kết quả cũ trước khi tính thêm.

**Theo dõi nghĩa vụ và lần gửi.** Mỗi nghĩa vụ hoàn có mã nghiệp vụ duy nhất theo khoản thu và căn cứ hoàn. Mỗi lần gửi có mã riêng, tham chiếu cổng, số tiền, thời gian, trạng thái, bằng chứng và lần kiểm tra tiếp. Ghi yêu cầu và hàng đợi gửi trong cùng giao dịch. Worker đánh dấu đã nhận việc, gọi cổng sau commit, ghi xác nhận ở giao dịch khác. Nếu tiến trình dừng sau khi gửi thì tra cứu trước mọi lần gửi lại. Phản hồi tiếp nhận chưa chứng minh đã trả tiền. Chỉ chuyển `REFUNDED` khi có căn cứ cuối cùng. Đối chiếu cuối ngày các khoản thu, hoàn và chi theo từng mã và tổng tiền, không bù trừ sai lệch giữa các đơn.

Chỉ kết quả thất bại dứt khoát mới chuyển sang `REFUND_FAILED`. Khi chưa rõ, giữ nghĩa vụ trong `NEEDS_REVIEW`. Chỉ thử lại nếu đã đối soát, được phép và còn nghĩa vụ. Giữ khóa chống lặp của nghĩa vụ, tuân thủ hợp đồng merchant về tham chiếu mỗi lần gửi. Chuyển tiền từ đang giữ sang đã hoàn chỉ giảm quyền nhận một lần.

## YC-05

**Hủy theo phiên bản lúc đặt.** Cả online và tại quầy phải có chính sách hợp lệ của sân khi tạo, nguồn `NATIVE` cho đơn mới. Các mốc không âm, duy nhất, có mốc 0, tỷ lệ 0–100% và hủy sớm không được hưởng ít hơn hủy muộn. Từ chối nếu thiếu. Tính theo mốc lớn nhất không vượt `startAt - cancellationRequestedAt` của server, kể cả đúng mốc.

Trước khi hủy, khách thấy phiên bản, số đã thu, tỷ lệ, số giữ lại, số hoàn và thời điểm đổi mức. Tính lại dưới khóa. Nếu quyền lợi thay đổi, trả xung đột kèm dự tính mới, yêu cầu xác nhận lại trước mọi thay đổi. Chủ sân hủy trước giờ đá hoàn đủ số đã thu theo trần YC-04. Hủy thành công trả ca cả khi hoàn 0 đồng. Từ giờ đá chỉ tiếp nhận vụ việc hỗ trợ.

## YC-06

**Tiền mặt tại quầy.** Chỉ chủ sân tạo cho khách đã đăng ký. Ghi đồng thời đơn `CONFIRMED`, lượt giữ và `CASH/UNPAID` với nguồn OFFLINE. Thu tiền chuyển sang `PAID`. Hoàn đi từ `REFUND_PENDING` đến `REFUNDED` khi chủ sân xác nhận đã giao tiền, không tự thử lại. Chưa rõ chuyển xem xét.

- Tái sử dụng API chủ sân hiện có. Kiểm tra đồng thời đúng chủ, nguồn OFFLINE, phương thức CASH, trạng thái hợp lệ và số tiền do backend tính. Ghi người thu, giờ, lý do, tham chiếu nếu có và mã chống lặp. Không cho khách chọn CASH khi đặt online.
- Chủ sân có thể ghi nhận thu sau khi trận đã kết thúc nếu đơn chưa thanh toán và không bị hủy. Ghi nhận hoàn tiền mặt bằng xác nhận đã giao tiền của chính chủ sân, tách khỏi VNPay. Tranh chấp đưa vào hỗ trợ. Không đổi ngược `PAID` thành `UNPAID`.
- Thêm thao tác thu, xác nhận hoàn và lịch sử trên giao diện chủ sân. Báo cáo tách tiền chủ sân đã nhận với tiền nền tảng còn phải trả. Đơn CASH không sinh khoản nền tảng chuyển cho chủ sân.

## YC-07

**Quyền nhận và điều chỉnh.** Nền tảng thu hộ online, phí nền tảng bằng 0 trong Pilot 0, nền tảng chịu phí cổng. Quyền nhận bằng tiền đã thu trừ đã hoàn, phần còn giữ cho hoàn và phí nền tảng. Không chi nếu quyền nhận bằng 0.

Giữ [S2-09 đến S2-12](../IMPLEMENTATION_BACKLOG.md). Hoàn tất dùng thời điểm thực sự chuyển sang `COMPLETED`. Khách hủy còn phần chủ sân được hưởng dùng giờ kết thúc ban đầu. Cộng 24 giờ vào mốc tương ứng. Nếu còn tranh chấp, hoàn tiền hoặc đối soát chưa xong thì tiếp tục chặn. Gỡ chặn không làm chạy lại 24 giờ. Chủ sân hủy và không còn quyền nhận thì không chi.

**Q7 · Chỉ giữ phần liên quan.** [DEC-003](../DECISION_LOG.md) phân biệt điều chỉnh sau khi đã chi với việc chặn một đơn chưa đủ điều kiện quyết toán. Với điều chỉnh sau chi, tách phần đang giữ, phần đã khấu trừ và tiền chuyển đi. Tranh chấp của một khoản không tự động chặn toàn bộ doanh thu của chủ sân. Lệnh dừng khẩn cấp do sự cố hệ thống là trường hợp riêng.

- **Khi khóa sổ** — Tính theo từng chủ sân. Số khả dụng gồm phần đủ điều kiện chưa phân bổ và tiền đã giải tỏa. Loại tiền mặt, tiền đã chi, đang nằm trong lệnh khác và tiền đang giữ từ các kỳ trước. Khấu trừ nghĩa vụ `FINALIZED` chưa bù, sau đó giữ đúng phần thiếu của `RESERVED` và `NEEDS_REVIEW`. Mỗi bước tối đa bằng số khả dụng còn lại. Phần dương sau hai bước được đưa vào lệnh chi. Thiếu nguồn thì chuyển phần thiếu sang kỳ sau, không tự ghi nợ tài khoản ngân hàng.
- **Khi có kết quả** — Với `RELEASED`, trả phần đã giữ về số khả dụng đúng một lần. Với `FINALIZED`, chuyển phần giữ tương ứng thành khấu trừ, chỉ thu thêm phần còn thiếu. Nếu chỉ xác nhận một phần, giải tỏa phần dư. Giữ tham chiếu tới điều chỉnh và nguồn tiền qua từng kỳ. Không được đánh dấu trả hết khi còn tiền đang giữ.
- **Ví dụ qua hai kỳ** — Có 1.000.000 đồng đủ điều kiện, 200.000 đồng đã xác nhận phải trừ và 100.000 đồng đang tranh chấp. Kỳ này lập lệnh **700.000 đồng**, khấu trừ 200.000 đồng và giữ 100.000 đồng. Nếu giải tỏa hết, 100.000 đồng trở lại nguồn chi kỳ sau. Nếu xác nhận hết, khoản đã giữ bù đủ nghĩa vụ. Nếu chỉ xác nhận 40.000 đồng, 60.000 đồng trở lại nguồn chi. Khi chưa có kết luận, kỳ sau vẫn giữ nguyên 100.000 đồng cũ, không giữ thêm lần nữa.
- **Khóa và thứ tự** — Mọi giao dịch chạm vào quyền chi cùng một chủ sân lấy khóa chủ sân trước nhóm khóa ở [hợp đồng chung](#hợp-đồng-chung), hoặc tách thành giao dịch độc lập có bản ghi chặn chi được ghi nguyên tử và được kiểm tra lại dưới khóa. Chọn một cách thống nhất trước khi viết S2-11. Khuyến nghị Pilot dùng khóa chủ sân trước cho các lệnh tài chính liên quan, thử tải để đo thời gian chờ. Không lấy khóa chủ sân sau khi đã khóa đơn nếu tác vụ chi có thể đi ngược lại. Phân bổ theo thời điểm đủ điều kiện rồi ID, điều chỉnh theo thời điểm xác nhận rồi ID.

Gọi G là số đủ điều kiện chưa phân bổ, D là phần đã xác nhận chưa bù, H là phần còn thiếu cần giữ. Trừ `min(G,D)`, giữ `min(max(0,G-D),H)`, chi tối đa `max(0,G-D-H)`. Không trừ số dư tổng hợp lần nữa. Mỗi bộ hoàn/chủ sân/đơn chỉ có tối đa một điều chỉnh, giới hạn ở phần thực trả thuộc chủ sân đó. Lưu phân bổ bất biến và bút toán đối ứng, dựng lại được từng số dư.

## YC-08

**Quyết toán và chi trả.**

- **Q8 · Quyết toán tự động hằng tuần** — Dùng múi giờ `Asia/Ho_Chi_Minh`. Ngày và giờ chốt là tham số vận hành. Đến mốc chốt, hệ thống tự tổng hợp các khoản đã đủ thời gian giữ và đủ điều kiện, lập bảng quyết toán cho từng chủ sân. Khoản đủ điều kiện sau mốc chốt chuyển sang tuần kế tiếp. Lưu mã kỳ, mốc chốt, từng khoản nguồn, khấu trừ, tạm giữ, giải tỏa và số dự kiến chi. Chạy lại cùng kỳ hoặc phục hồi sau sự cố phải tiếp tục đúng bảng hiện có. Kỳ có số chi bằng 0 vẫn lưu đối soát.
- **Chuyển khoản thủ công trong Pilot** — Người lập đối chiếu bảng tuần và lập lệnh. Người khác duyệt đúng người thụ hưởng, số tiền và mã chi. Trước khi chuyển, kiểm tra lại điều kiện. Nếu thay đổi, hủy lệnh chưa gửi, tính lại và duyệt lại. Khi vào `PROCESSING`, cố định tham chiếu và phân bổ. Người vận hành chuyển khoản tại ngân hàng. Chỉ đánh dấu đã chi khi đối soát được chứng từ. Nếu chưa rõ kết quả, giữ phần đang chuyển ở `IN_PAYOUT` và cấm gửi lại. Thất bại xác định thì giải phóng phần lệnh chưa chi, tính lại và tạo lệnh mới. Không đảo các khoản khác đã thành công.
- **Hoàn phát sinh trong lúc chuyển khoản** — Trước `PROCESSING` thu hồi quyền chi, sau đó giữ điều chỉnh chờ kết quả ngân hàng. Nếu ngân hàng xác nhận thất bại, giải tỏa điều chỉnh tạm và tính lại nghĩa vụ trên khoản chưa chi trong cùng giao dịch. Nếu thành công thì giữ lịch sử đã chi và xử lý điều chỉnh theo phần thực trả. Không ghi nợ chủ sân hai lần.

Khoản đủ điều kiện đúng mốc khóa sổ thuộc kỳ đó. Chỉ lập lệnh số dương. Trạng thái chưa rõ của lệnh là `NEEDS_REVIEW`, phần quyết toán liên quan vẫn `IN_PAYOUT`. Khi ngân hàng xác nhận thành công, ghi `PAID` và tất toán phần tương ứng, giữ nguyên lịch sử khi có hoàn sau chi.

## YC-09

**Quyền Admin.** Chỉ cho phép lệnh đã được duyệt theo vai trò và đối tượng. DF-09 phải chốt danh mục và giới hạn trước khi cấp quyền. Mọi can thiệp tiền thủ công cần người khác duyệt. Không gán trực tiếp đã thu/đã hoàn, sửa số tiền, chiếm lại lịch hoặc xóa lịch sử. Nhật ký bất biến liên kết lệnh với vụ việc.

| Lệnh đề nghị | Điều kiện và kết quả |
|---|---|
| Xem dòng thời gian | Liên kết đơn, lượt giữ sân, lần thu, sự kiện, hoàn, quyết toán và chi qua mã tương quan. Chỉ hiển thị dữ liệu cần thiết theo vai trò |
| Kiểm tra lại giao dịch | Chỉ tra cứu, lưu bằng chứng mới, đưa kết quả qua cùng quy tắc tự động. Không cho nhập tay trạng thái đã thanh toán |
| Gửi lại yêu cầu hoàn | Có kết quả đối soát xác định được phép gửi lại, cùng nghĩa vụ, được duyệt, chưa vượt hạn mức. Kết quả chưa rõ thì từ chối |
| Tạm dừng / mở lại chi | Ghi lý do, phạm vi, người chịu trách nhiệm. Mở lại cần người duyệt khác và tính lại toàn bộ điều kiện |
| Kết thúc vụ việc | Có kết quả, chứng cứ, lý do và lịch sử. Còn khoản chưa rõ thì không đóng. Khi cần thay đổi tài chính, dùng lệnh nghiệp vụ riêng |

Mỗi lệnh thay đổi dữ liệu có bước xem trước, kiểm tra quyền phía server, mã yêu cầu, phiên bản bản ghi, người thực hiện, người duyệt nếu cần, trước/sau và thời gian. Từ chối nếu dữ liệu thay đổi sau khi xem trước. Cấm sửa trực tiếp tình trạng đơn, tiền và lịch để xử lý sự cố.

## YC-10

**Mở theo giai đoạn.** Kiểm thử nội bộ tách biệt không thu tiền. Chỉ đề nghị Pilot sau DF-10 và phê duyệt riêng. Một khu vực, tối đa 50 tài khoản mời, bắt đầu 1 sân, tăng đến 3 sân sau một chu kỳ hoàn tất, giữ 24 giờ, chi và đối soát khớp. Đánh giá sau 7 ngày hoạt động trước khi đề nghị mở rộng có kiểm soát. Chỉ mở công khai sau nghiệm thu.

**Khung giờ hỗ trợ trong Pilot.** Hỗ trợ khách 08:00–22:00 giờ Việt Nam, người trực sự cố tiền và dữ liệu có người thay thế cả ngoài giờ. Nếu chưa có người trực thì chưa bắt đầu Pilot. Khách phải xem được trạng thái vụ việc và kênh liên hệ. Phân biệt thời gian phản hồi ban đầu với thời gian giải quyết do cổng hoặc ngân hàng quyết định.

Một ca trùng lịch, thu/hoàn/chi trùng hoặc chênh lệch tiền chưa giải thích được là đủ để dừng ngay luồng liên quan. Nếu chưa khoanh vùng được, dừng toàn bộ nhận đơn và chi mới. Đo tải, độ trễ xử lý IPN, tồn đọng hết hạn, số tiền chờ đối soát và cảnh báo đến người trực. Ngưỡng hiệu năng và thời gian phản hồi cụ thể cần phê duyệt ở DF-11.

## YC-11

**Khôi phục.** RPO của DB tối đa 15 phút, RTO dịch vụ tối đa 2 giờ. Sao lưu nền hằng ngày và lưu liên tục nhật ký PostgreSQL ngoài máy chủ để khôi phục theo thời điểm hoặc dùng dịch vụ tương đương. Mã hóa, cảnh báo khi trễ, bảo vệ cả tệp chứng từ. Diễn tập trên đích riêng, ghi thời điểm sự cố, giao dịch cuối khôi phục, lúc bắt đầu và lúc dịch vụ hoạt động an toàn, bản ghi thiếu và chênh lệch. Dừng mở mới nếu vượt mục tiêu hoặc không truy nguyên được giao dịch.

**Dừng và mở lại.** Tách công tắc nhận đơn, mở checkout, gửi hoàn và gửi chi với việc nhận IPN. Khi dừng, giữ tiếp nhận, ghi log và đối soát. Chỉ dừng gửi hoàn tự động nếu chính luồng đó có rủi ro, tiếp tục ghi nghĩa vụ. Quay lại bản ứng dụng cũ nếu tương thích schema. Khi phục hồi dữ liệu, khóa gửi tiền cho tới khi khớp lịch, bảng sự kiện, yêu cầu đang gửi và sao kê cổng/ngân hàng. Chỉ mở lại sau khi xử lý nguyên nhân, chạy lại ca lỗi, có kết quả đối soát và người có thẩm quyền ký duyệt.

## Nghiệm thu

T01–T22 là yêu cầu kiểm chứng. T15 kiểm tra cả trường hợp V39 vắng đúng theo main và đích có lịch sử khác nhánh. Không coi khoảng trống V39/V41 đúng manifest là lỗi. Dùng PostgreSQL cô lập với kết nối độc lập cho khóa và ràng buộc, đồng hồ kiểm soát được cho biên thời gian, ghi thứ tự xen kẽ và lỗi khi chạy lặp. Giữ [hồi quy P0](p0-test-traceability.md) và [DT-01 đến DT-32](booking-demo-implementation-plan.md). Ghi từng kết quả theo [mẫu nhật ký](production-execution-log.md#bằng-chứng).

| Mã | Cách kiểm tra | Kết quả chấp nhận |
|---|---|---|
| T01 | Dựng Compose prod với cấu hình giả đủ/thiếu, chạy staging được cấp cấu hình, kiểm tra route | Đủ 12 thuộc tính, thiếu cấu hình quan trọng bị chặn, không có endpoint demo, không lộ bí mật. Sai profile/DB từ chối mock |
| T02 | Trình duyệt → tạo đơn → VNPay Sandbox → IPN hợp lệ trước hạn → tải lại | Một khoản thu, một xác nhận, đúng số tiền và lượt giữ. Return trước hoặc sau IPN cho cùng kết quả cuối |
| T03 | Thất bại rõ, chỉ có Return, mất phản hồi, bấm hai lần, sai tiền hoặc nguồn | Chỉ cho thử lại khi đã có thất bại rõ và còn hạn. Không xác nhận sai, không có hai lần thử đang mở. Lưu nguyên nhân |
| T04 | Kiểm tra ngay trước, đúng và sau hạn 10 phút của một đơn, kể cả khi tác vụ quét chưa chạy hoặc khởi động lại | Từ đúng hạn không mở checkout mới, không gia hạn khi tải lại. Lịch được trả đúng một lần |
| T05 | Hai khách, đơn tại quầy, khóa sân và đóng sân tranh cùng ca. Cho xác nhận, hủy và hết hạn chạy đua | Tối đa một lượt giữ còn hiệu lực. Có đúng một bên thắng nếu tất cả hợp lệ. Không để đơn đã trả tiền đúng hạn mất lịch do job |
| T06 | Đổi chính sách sau đặt, đúng mốc hoàn, 0%, 100%, số tiền lẻ, qua giờ đá, khách hoặc chủ sân khác | Đúng snapshot, làm tròn VND, không tạo hoàn 0 đồng. Từ chối sai quyền và sai giờ. Khi tiền thay đổi phải hỏi lại trước khi ghi |
| T07 | Gây lỗi giữa bước hủy, trả lịch, ghi lịch sử, tạo nghĩa vụ hoàn và tạo việc gửi | Mọi thay đổi cùng thành công hoặc cùng hoàn tác. Gửi lại cùng lệnh chỉ có một hiệu lực |
| T08 | Hoàn đồng thời, timeout sau gửi, dừng worker, cổng xác nhận trễ, lỗi đang xem xét | Không vượt mục tiêu hay trần đã thu, giữ đúng phần chờ, đối soát trước khi gửi lại. Chỉ xác nhận hoàn một lần |
| T09 | Thu mới đến sau hủy/hết hạn khi khách khác đã đặt lại | Giữ đơn cũ đã kết thúc, không ảnh hưởng đơn mới, ghi đúng một nghĩa vụ hoàn toàn phần |
| T10 | Gửi lại giao dịch đã thu sau hoàn một phần và sau hoàn tất. Thử thêm giao dịch khác mã và kết quả A mâu thuẫn sau khi mở lần B | Bản gửi lại không tăng tiền hoàn. Giao dịch khác mã có vụ việc riêng, không ghi đè giao dịch đầu. Không gán nhầm kết quả giữa hai lần thử |
| T11 | Chủ sân đúng/sai, đơn online/offline, thu đồng thời, hoàn tất khi chưa thu, hoàn tiền mặt | Ghi tiền và lịch sử một lần, hoàn tất độc lập với thu. Không sinh chi trả online từ khoản tiền mặt |
| T12 | Thử hai mốc 24 giờ, trước/đúng/sau mốc, mở tranh chấp ngay trước gửi chi | Không chi sớm, không cộng lại 24 giờ sau khi gỡ chặn, thu hồi quyền chi nếu có lỗi trước gửi |
| T13 | Hai người lập cùng lệnh chi, điều chỉnh đang giữ và đã xác nhận, số dư âm | Không phân bổ hai lần, dựng lại đúng số dư. Tính đúng ví dụ Q7, không chuyển khoản âm hoặc bằng 0 |
| T14 | Lô chi thành công một phần, ngân hàng chưa rõ kết quả, hoàn trong lúc gửi, xác nhận thất bại | Khoản đã trả giữ nguyên. Chưa rõ không gửi lại. Thất bại mở lệnh mới sau tính lại. Không khấu trừ hai lần |
| T15 | Tạo DB mới, nâng cấp từ bản đích đã kiểm kê, DB từng thiếu V39, snapshot cũ thiếu nguồn và dữ liệu demo | Chứng minh thứ tự và checksum. DB bất thường bị chặn, có kế hoạch riêng. Không tự bật out-of-order, không gán chính sách hiện tại cho đơn cũ hoặc đổi MOCK thành VNPay |
| T16 | Admin thiếu quyền, thiếu lý do, tự duyệt, xem trước cũ và gửi lệnh trùng | Từ chối đúng trường hợp, đủ lịch sử truy ngược, không có lệnh tự gán đã thu/đã hoàn |
| T17 | Playwright qua backend thật và Sandbox trên bản ứng viên, mất mạng và reload | Đủ chứng cứ toàn luồng từ giao diện đến DB. Chỉ ghi là kiểm thử nhà cung cấp cho tình huống thực sự do cổng phát sinh. Mô phỏng lỗi phải ghi rõ |
| T18 | Phục hồi DB và tệp sang nơi tách biệt, quay lại bản ứng dụng trước, đối soát giao dịch trong lúc gián đoạn | Đo đạt Q11, truy nguyên được giao dịch, không phát lại lệnh chuyển tiền, ghi thời gian khôi phục và người xác nhận |
| T19 | Tải theo Q10, ngắt worker, kiểm tra cảnh báo, diễn tập dừng và mở lại | Đạt ngưỡng đã duyệt. Người trực nhận cảnh báo, công tắc dừng có tác dụng, IPN vẫn được lưu và đối soát |
| T20 | Hai chủ sân cấu hình ngưỡng đặt trước khác nhau, đổi quy tắc khi đang giữ sân, thử sửa thời hạn, thử lại lúc phút thứ 7. Kiểm tra các mốc 9, 10 và 11 phút trước giờ đá sau khi chốt biên tại S2-04A | Chỉ sửa được điều kiện nhận đơn tại sân mình. UI và API đồng nhất. Mỗi đơn online được chấp nhận có đúng 10 phút. Thử lại còn 3 phút. Đơn tại quầy không có hạn online |
| T21 | Quyết toán nhiều tuần với 1.000.000 đồng đủ điều kiện, trừ 200.000 đồng và giữ 100.000 đồng. Kiểm tra tranh chấp kéo dài, giải tỏa, xác nhận toàn bộ hoặc một phần | Lệnh đầu 700.000 đồng. Không giữ lặp. Trả lại 100.000 đồng khi giải tỏa, 0 đồng khi xác nhận hết hoặc 60.000 đồng nếu xác nhận 40.000 đồng. Sổ đối chiếu khớp từng khoản |
| T22 | Chạy tự động đúng mốc tuần, khởi động lại giữa kỳ, chạy hai tiến trình, kiểm tra đơn vừa đủ 24 giờ hoặc đủ sau mốc, thử tự duyệt và giả lập kết quả ngân hàng chưa rõ | Một bảng cho mỗi chủ sân và kỳ. Không bỏ sót hoặc tính trùng qua tuần. Tác vụ không gửi tiền. Hai người khác nhau lập và duyệt, chuyển khoản thủ công, chưa rõ thì không gửi lại |
