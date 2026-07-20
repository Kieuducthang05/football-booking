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

- [ ] `booking_id` unique.
- [ ] Rating constraint 1–5.
- [ ] Chưa COMPLETED không review được.
- [ ] Chỉ chủ booking được review.
- [ ] Mỗi booking một review.
- [ ] Chỉ sửa review của chính mình.
- [ ] Public reviews có phân trang.
- [ ] Rating trung bình tính đúng.
- [ ] Có test review trùng và sai ownership.
