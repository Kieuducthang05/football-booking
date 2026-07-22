# 11 – Thanh toán, đánh giá và thông báo

## Mục tiêu

Hoàn thiện các chức năng sau booking.

## A. Payment

Chỉ triển khai theo backend thực tế:

```text
payment method
checkout URL
payment status
payment result
retry nếu được phép
```

Không đưa payment secret vào frontend.

## B. Review

```text
tạo review cho booking COMPLETED
rating 1..5
comment
edit/delete nếu backend hỗ trợ
review list ở stadium detail
```

## C. Notification

```text
notification list
unread count
mark as read
mark all as read
link đến booking liên quan
```

## Checklist Payment

- [ ] Amount lấy từ response backend.
- [ ] Không gửi secret.
- [ ] Redirect checkout đúng URL backend trả về.
- [ ] Payment result xử lý success/failure/pending.
- [ ] Không tự đánh dấu PAID phía frontend.

## Checklist Review

- [ ] Chỉ hiển thị review action khi hợp lệ.
- [ ] Rating 1..5.
- [ ] Một booking không tạo review lặp.
- [ ] Review list có loading/error/empty.
- [ ] Sau tạo review, rating được refresh.

## Checklist Notification

- [ ] Hiển thị notification của user hiện tại.
- [ ] Unread count đúng.
- [ ] Mark read hoạt động.
- [ ] Mark all read hoạt động.
- [ ] Click notification điều hướng đúng.
- [ ] Không đọc notification của user khác.

## Prompt tiết kiệm token

```text
Thực hiện file 11-payment-review-notification.md theo API hiện có.
Chia thành 3 commit nhỏ: payment, review, notification.
Không tạo payment callback ở frontend.
Không lưu bất kỳ secret nào.
Sau mỗi phần chạy build trước khi sang phần tiếp theo.
```
