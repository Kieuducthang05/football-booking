# Workflow 11 – Thanh toán

## Bảng `payments`

`id`, `booking_id`, `amount`, `method`, `status`, provider, payment reference,
provider transaction id, refund reference, paid/refunded time, failed/refund reason,
timestamps và `version`.

Method: `CASH`, `BANK_TRANSFER`, `VNPAY`, `MOMO`.

Status: `PENDING`, `PAID`, `FAILED`, `CANCELLED`, `REFUNDED`.

## Workflow online

```text
Kiểm tra booking
→ tạo PENDING
→ tạo payment URL
→ provider callback
→ xác minh chữ ký
→ cập nhật PAID
→ cập nhật booking trong transaction
```

MVP có thể bắt đầu với `CASH` và thanh toán tại sân.

## API

```http
POST  /api/payments
GET   /api/payments?bookingId={bookingId}
GET   /api/payments/{id}
POST  /api/payments/callbacks/{provider}

GET   /api/owner/bookings/{bookingId}/payments
PATCH /api/owner/payments/{paymentId}/paid
```

Callback online dùng header `X-Payment-Signature` là HMAC-SHA256 của payload
chuẩn hóa gồm provider, payment reference, provider transaction id, amount,
status và failure reason. Endpoint callback không cần JWT nhưng luôn bắt buộc chữ
ký hợp lệ.

## Checklist

- [x] Amount lấy từ booking, không tin client.
- [x] Provider transaction id unique nếu áp dụng.
- [x] Callback được xác minh.
- [x] Callback idempotent.
- [x] PAID không quay lại PENDING.
- [x] Payment và booking cập nhật transaction.
- [x] Có xử lý FAILED và REFUNDED.
- [x] Không lưu/log dữ liệu thẻ.
- [x] Test callback lặp và amount sai.

## Kết quả triển khai

- Migration `V10__create_payments.sql` tạo bảng `payments`, check constraint cho
  method/status/provider, unique payment reference, partial unique cho
  `(provider, provider_transaction_id)`, unique refund reference và chỉ cho phép
  một payment `PENDING`/`PAID` trên mỗi booking.
- Customer tạo và đọc payment của chính mình. Request tạo payment chỉ nhận
  `bookingId` và `method`; `amount` luôn snapshot từ `bookings.total_price`, kể cả
  khi client gửi thêm amount giả. Online payment chuyển booking sang
  `PENDING_PAYMENT` và trả payment URL; chọn `CASH` giữ booking ở
  `PENDING_CONFIRMATION` để thanh toán tại sân.
- Callback `BANK_TRANSFER`, `VNPAY`, `MOMO` xác minh HMAC-SHA256 bằng
  `PAYMENT_CALLBACK_SECRET` trước khi tra cứu payment. Callback kiểm tra provider,
  amount và transaction id; callback lặp trả trạng thái hiện có, `PAID` không bị
  callback `FAILED` đưa lùi, còn callback xung đột trả `409`.
- Callback thành công cập nhật payment `PAID`, booking
  `PENDING_PAYMENT → PENDING_CONFIRMATION`, status history và event trong cùng
  transaction. Callback thất bại ghi `FAILED` cùng lý do và cho phép tạo lần thử
  mới có kiểm soát.
- Owner có thể xem payment của booking thuộc sân mình và ghi nhận `CASH` đã thu;
  thao tác lặp là idempotent và owner khác nhận `404`.
- Khi customer hủy hoặc owner từ chối booking, consumer đồng bộ khóa payment:
  `PENDING → CANCELLED`, `PAID → REFUNDED`, đồng thời lưu `refund_reference`, lý do
  và thời điểm hoàn. Sự kiện lặp là no-op; callback thanh toán hợp lệ đến sau lúc
  booking đã hủy cũng được ghi nhận và chuyển thẳng sang `REFUNDED` thay vì làm
  sống lại booking.
- API không nhận, lưu hoặc log số thẻ/CVV. Callback secret bắt buộc tối thiểu 32
  byte và được cấu hình tách khỏi JWT secret.
- `PaymentIntegrationTests` chạy trên PostgreSQL thật, bao phủ amount phía server,
  ownership/role, chữ ký sai, amount sai, callback lặp, `PAID` không lùi trạng
  thái, transaction id trùng, `FAILED` + retry, `CASH`, refund khi owner reject và
  callback đến muộn sau khi customer hủy.
