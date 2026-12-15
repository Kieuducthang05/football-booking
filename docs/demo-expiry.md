# BD-06 — Hết hạn và callback MOCK

Chỉ dùng DB demo riêng, role và marker [BD-02](mock-payment-foundation.md), profile `demo` và `app.payment.mock.enabled=true`. Dữ liệu giả. Không gọi provider. Không thêm API đặt giờ, số tiền hay trạng thái. VNPay giữ [hợp đồng S2-03](atomic-paid-to-confirmed.md), gồm replay terminal. CASH giữ quy tắc [BD-04](demo-refunds.md).

## Hết hạn

Booking online fixed slot NATIVE có `expiresAt = createdAt + 10 phút` theo BookingTemporalSnapshot. Hạn lấy từ DB. Trước hạn 1 ns còn được xác nhận. Từ đúng hạn, pending chưa paid chuyển EXPIRED. Không đổi PENDING của payment thành FAILED.

* Scheduler và `POST /api/demo/jobs/expiry/run` (ADMIN, không body) gọi cùng DemoExpiryWorker. Response 200 gồm expired, skipped, failed cho một batch. Thiếu đăng nhập 401, sai vai trò 403. Mặc định quét sau mỗi 30000 ms, tối đa 20 đơn, chỉnh bằng app.booking.expiry.delay-ms và app.booking.expiry.batch-size (1..100). Mỗi đơn một transaction timeout 10 giây, lock timeout của BookingCompletionBoundary mặc định 5 giây.
* Quét scalar theo expires_at và id, cắt Clock xuống microsecond khi truy vấn để tránh làm tròn sớm. Bỏ qua paid và payment ngoài MOCK. Day guard theo thứ tự field/ngày → booking FOR UPDATE → đọc lại scope, status và thế hệ retry → khóa tất cả payment → khóa claim đúng nguồn, generation, field, slot và khoảng giờ. Kiểm tra lại Clock. Cả worker và callback dùng DemoExpiry.expireLocked, BookingTransitionService.executeAt và releaseAt trên cùng Instant. Lịch sử SYSTEM / PAYMENT_EXPIRATION có correlation EXPIRY-{bookingId}. Release chỉ trên claim cũ. Nếu hủy đã commit thì worker bỏ qua. Nếu expiry thắng, hủy bị từ chối.
* Không commit claim trung gian. Mất transaction trước commit để lại đơn có thể quét lại. Sau rollback, transaction độc lập ghi lỗi theo thế hệ trong booking_expiry_retries. Đợi 5, 10, 20, 40 giây, dừng tự động sau lỗi thứ năm để điều tra. Một lỗi không hủy các đơn còn lại. Nếu ghi metadata cũng lỗi, lần quét kế vẫn đọc trạng thái nghiệp vụ. Counter Micrometer booking.expiry.attempts có nhãn outcome expired, skipped, failed hoặc metadata_failure. Số đếm theo tiến trình, lịch retry theo DB.

## Gửi kết quả cho một lần thanh toán có sẵn

Khách sở hữu booking có thể dùng `POST /api/demo/payments/{paymentId}/observations?attemptId={uuid}`. Lấy cả hai id từ response [checkout](mock-checkout.md) hoặc GET observations. Ví dụ sau TIMEOUT, gửi body sau với key mới cho lần báo kết quả này.

```json
{"outcome":"SUCCESS","commandKey":"delivery_001"}
```

* attemptId là identity khoản thu do server đã cấp. commandKey là identity lần báo kết quả trên payment. Callback không kèm retryOf. Không có attemptId thì giữ luồng tạo evidence BD-02 trước hạn. Gửi lại SUCCESS đã lưu nhưng chưa áp dụng sau khi đóng qua observations hoặc checkout sẽ xử lý chính evidence đó. Checkout mới khi hết hạn vẫn trả 409. Không tạo charge mới từ TIMEOUT.
* 400 payload sai, 401 thiếu login, 403 sai role, 404 ngoài quyền sở hữu, 409 MOCK_ATTEMPT_UNKNOWN, MOCK_RETRY_INVALID, MOCK_COMMAND_CONFLICT, MOCK_PAYMENT_NOT_OPEN hoặc sai nguồn. GET trả các attempt gốc rồi các callback, mỗi nhóm theo sequence. Trường callback phân biệt hai nhóm. Các lần báo kết quả khác nhau dùng eventId khác nhau.
* Sau khóa day và booking, xác minh lại customer, nguồn online, policy, snapshot, duy nhất một payment MOCK đúng gross VND, relation và identity. Nếu vẫn pending thì khóa claim trước quyết định theo Clock. Với đơn đã hủy hoặc hết hạn, không tra hay sửa claim của lần đặt thay thế. Payment đã giữ khóa trước khi gọi lại BD-04. Chỉ payment mới chuyển sang PAID được tạo reservation late, nên không có refund cũ phải khóa sau claim. Worker hoàn chỉ thấy job sau commit.
* Trước hạn, SUCCESS đầu tiên xác nhận qua guard MOCK_PAYMENT_SUCCESS. Đúng hoặc sau hạn thì expiry và release trước khi áp dụng SUCCESS trong cùng transaction. CANCELLED hoặc EXPIRED giữ nguyên, ghi PAID với transaction MOCK-{attemptId}, reserve toàn phần qua DemoRefundStore với correlation LATE-{eventId}. Lỗi bất kỳ rollback cả evidence mới, booking, history, claim, payment, intent và job. Không chạy hoàn trong transaction này.
* Replay key và payload trả cùng identity. SUCCESS khác key trên charge đã áp dụng trả ALREADY_APPLIED. Khác charge trên payment PAID lưu NEEDS_REVIEW, không tăng tiền. FAILURE và TIMEOUT lưu NOT_APPLIED, không hạ PAID hoặc mở retry mới. Trang chi tiết dùng charge đã áp dụng, hiển thị review và các khoản hoàn dù có callback sai thứ tự.
* V46 thêm index, bảng retry, callback bất biến FK về attempt MOCK và view mock_applied_charges ghép sổ V44 với SUCCESS đã áp dụng từ callback. BD-04 kiểm tra view cùng transaction ID, payment và booking. Ghi tuần tự dưới khóa payment. Không sửa version hoặc history Flyway cũ.

Xem [ma trận và giới hạn kiểm thử](evidence/bd-06/README.md).
