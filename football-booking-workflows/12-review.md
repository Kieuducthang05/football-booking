# Workflow 12 – Đánh giá sân

## Bảng `reviews`

`id`, `booking_id`, `customer_id`, `stadium_id`, `rating`, `comment`, `status`, timestamps.

## API

```http
POST   /api/bookings/{id}/review
GET    /api/stadiums/{id}/reviews
PUT    /api/reviews/{id}
DELETE /api/reviews/{id}
```

## Workflow

```text
Tìm booking
→ kiểm tra thuộc customer
→ phải COMPLETED
→ chưa review
→ rating 1..5
→ tạo review
→ cập nhật rating tổng hợp nếu dùng
```

## Checklist

- [x] `booking_id` unique.
- [x] Rating constraint 1–5.
- [x] Chưa COMPLETED không review được.
- [x] Chỉ chủ booking được review.
- [x] Mỗi booking một review.
- [x] Chỉ sửa review của chính mình.
- [x] Public reviews có phân trang.
- [x] Rating trung bình tính đúng.
- [x] Có test review trùng và sai ownership.
