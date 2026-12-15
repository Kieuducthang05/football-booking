# BD-03 — Checkout mô phỏng

**Thanh toán mô phỏng — không phát sinh giao dịch thật**. Chỉ dùng profile `demo`, cờ `app.payment.mock.enabled=true`, DB và role có marker theo [BD-02](mock-payment-foundation.md). Thiếu capability, sai profile hoặc thiếu quyền đều không mở checkout. Không cấu hình merchant, không gọi provider.

## Luồng khách hàng

Sau khi tạo đơn, chọn **Chi tiết và thanh toán** hoặc mở chi tiết qua **Lịch đặt của tôi**. Với đơn online còn hạn, chọn kịch bản và bấm **Thanh toán mô phỏng**. Mỗi lần tải lại, UI đọc booking, danh sách payment của booking và observation của payment từ server. Không phát POST khi tải trang.

| Kết quả | Dữ liệu sau commit | Thao tác tiếp |
|---|---|---|
| SUCCESS | MOCK/PAID, CONFIRMED, chỗ vẫn giữ, một dòng áp dụng và một lịch sử xác nhận | Đọc lại. Replay cùng lệnh trả đúng identity, kể cả sau hạn |
| FAILURE | Attempt có event FAILURE bất biến. Nghĩa vụ MOCK/PENDING, booking PENDING_PAYMENT | Thử lại trước hạn bằng key mới và retryOf trỏ đúng attempt cuối |
| TIMEOUT | Event TIMEOUT, MOCK/PENDING, PENDING_PAYMENT | **Kiểm tra lại** đọc cùng identity. Chưa có bằng chứng mới thì vẫn chưa rõ kết quả. Không chuyển FAILED, không mở lần trả mới |
| SUCCESS chỉ được lưu trước đó qua API BD-02 | NOT_APPLIED, chưa xác nhận | **Áp dụng lại kết quả** dùng đúng key, outcome và retryOf cũ trong cửa sổ cho phép |
| Không nhận được phản hồi HTTP | Không suy diễn kết quả | Đọc lại từ server. Lỗi đọc không mở nút thanh toán |

## HTTP

`GET /api/capabilities` trả `paymentMode=MOCK`, `mockObservations=true`, `mockCheckout=true` khi đủ điều kiện. Client chỉ hiện điều khiển mô phỏng cho source ONLINE_BOOKING. Nhánh VNPAY dùng luồng checkout cũ. CASH không thuộc checkout này.

`POST /api/demo/bookings/{bookingId}/checkout`, Bearer của CUSTOMER sở hữu booking. Command dùng DTO của BD-02. Ví dụ lần đầu

```json
{"outcome":"SUCCESS","commandKey":"demo-first-001"}
```

Server xác định customer từ principal, lấy booking theo path, chọn hoặc tạo một payment MOCK theo grossAmount nguyên VND của snapshot. Không nhận amount, paymentId, trạng thái, customer hoặc Clock trong body. HTTP 200 trả observation với attemptId, eventId, paymentId, bookingId, amount, currency, provenance, outcome, retryOf, commandKey, observedAt, effectStatus. API observation BD-02 vẫn chỉ ghi evidence. Cả hai đường đọc trạng thái áp dụng bằng cách ghép với sổ V44. Event gốc luôn giữ NOT_APPLIED.

| HTTP | Nguyên nhân |
|---|---|
| 400 | Sai DTO hoặc gửi trường ngoài hợp đồng |
| 401 / 403 / 404 | Chưa đăng nhập / sai vai trò / thiếu quyền trên đối tượng hoặc không tồn tại |
| 409 | MOCK_COMMAND_CONFLICT, MOCK_RETRY_INVALID, MOCK_ATTEMPT_UNRESOLVED, MOCK_PAYMENT_NOT_OPEN, MOCK_PAYMENT_REQUIRED |
| 409 | MOCK_BOOKING_INELIGIBLE, MOCK_AMOUNT_INVALID, MOCK_EFFECT_INCONSISTENT hoặc từ chối chuyển trạng thái |

## Transaction và provenance

1. Đọc scalar theo principal. Dùng lại lock của BookingCompletionBoundary cho day guard và booking, kiểm tra lại customer, source ONLINE_BOOKING, fixed slot, policy, thời gian và số tiền. Khóa payment trước occupancy. Không gọi release.
2. Xác minh claim đang giữ khớp nguồn, generation, field, ngày, khoảng giờ và template. Dùng lại MockObservationStore để xác minh quan hệ, command, retry và lưu attempt/event. Các lệnh cùng booking tuần tự hóa qua khóa. Replay đã paid kiểm tra identity trước khi xét cửa sổ thanh toán.
3. Chỉ với SUCCESS đã lưu và còn hạn mới đánh dấu PAID với transaction ID `MOCK-{attemptId}`. BookingTransitionService.execute gọi guard SYSTEM / MOCK_PAYMENT_SUCCESS, kiểm tra lại Clock tại transition, ghi lịch sử với correlation `MOCK-EVENT-{eventId}`. Nhánh xác minh provider thật từ chối MOCK.
4. Sổ mock_payment_completions chỉ chấp nhận SUCCESS cùng bộ event/attempt/payment/booking qua FK, unique từng identity và cấm UPDATE/DELETE. Ghép với V43 để truy nguyên khách, số tiền, VND và nguồn. Payment, booking, evidence mới, sổ và audit cùng commit hoặc rollback. Không ghi vào sổ VNPay.

V44 mở rộng allowlist audit và thêm ràng buộc cùng sổ riêng. Không đổi migration đã phát hành hoặc Flyway history. Hết hạn chặn checkout mới ngay tại mốc bằng. Không thực hiện xử lý callback muộn, expiry, hủy, refund hay settlement.
