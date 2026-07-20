# Workflow 11 – Thanh toán

## Bảng `payments`

`id`, `booking_id`, `amount`, `method`, `status`, provider, transaction id, paid_at, failed_reason, timestamps.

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

## Checklist

- [ ] Amount lấy từ booking, không tin client.
- [ ] Provider transaction id unique nếu áp dụng.
- [ ] Callback được xác minh.
- [ ] Callback idempotent.
- [ ] PAID không quay lại PENDING.
- [ ] Payment và booking cập nhật transaction.
- [ ] Có xử lý FAILED và REFUNDED.
- [ ] Không lưu/log dữ liệu thẻ.
- [ ] Test callback lặp và amount sai.
