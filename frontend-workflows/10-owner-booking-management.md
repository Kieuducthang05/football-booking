# 10 – Owner quản lý booking

## Mục tiêu

Cho OWNER xem và xử lý booking thuộc sân của mình.

## Chức năng

```text
list booking
filter stadium
filter field
filter date
filter status
detail
confirm
reject
complete
```

## Workflow status action

```text
mở booking
→ đọc status hiện tại
→ chỉ hiển thị action hợp lệ
→ confirm action
→ gọi API
→ invalidate list/detail/dashboard
→ hiển thị toast
```

## Trường hợp lỗi

```text
booking đã bị customer hủy
booking đã được owner khác xử lý
status không còn hợp lệ
không có quyền ownership
network error
```

## Checklist

- [x] Owner chỉ thấy booking thuộc mình.
- [x] Filter hoạt động.
- [x] Pagination hoạt động.
- [x] Chi tiết đầy đủ.
- [x] Confirm đúng API.
- [x] Reject yêu cầu lý do nếu backend bắt buộc.
- [x] Complete đúng API.
- [x] Action dựa trên status.
- [x] Chống click lặp.
- [x] Conflict trạng thái hiển thị đúng.
- [x] Cache list/detail/dashboard được cập nhật.
- [x] Không cho sửa trực tiếp status từ dropdown tùy ý.
- [x] Có test confirm/reject.

## Kết quả triển khai

- Route `/owner/bookings` dùng API phân trang của backend và hỗ trợ đồng thời bộ lọc địa điểm, sân, ngày sử dụng, trạng thái; filter và trang hiện tại được lưu trên URL.
- Route `/owner/bookings/:id` hiển thị lịch đặt, địa điểm/sân, thông tin khách hàng, giá, ghi chú và các mốc thời gian từ dữ liệu backend.
- Action được suy ra trực tiếp từ status mới nhất: `PENDING_CONFIRMATION` chỉ có confirm/reject, `CONFIRMED` chỉ có complete, các status còn lại không có action thay đổi trạng thái.
- Reject bắt buộc lý do, loại bỏ khoảng trắng đầu/cuối trước khi gọi API và giới hạn 1000 ký tự theo contract backend. Không có dropdown sửa status tùy ý.
- Mỗi action có cả khóa đồng bộ và trạng thái disabled khi request đang chạy để chặn submit lặp. Sau khi request kết thúc, kể cả conflict, cache list, detail và dashboard đều được invalidate; response thành công được ghi ngay vào cache detail trước khi refetch.
- Conflict `BOOKING_STATUS_TRANSITION_NOT_ALLOWED` hiển thị thông báo dữ liệu đã thay đổi và refetch status backend để ẩn action không còn hợp lệ.
- Đã thêm test cho filter/phân trang, ma trận action theo status, confirm/reject/complete, chống submit lặp, conflict và invalidation cache. Toàn bộ 45 test frontend và production build đều chạy thành công.

## Prompt tiết kiệm token

```text
Thực hiện file 10-owner-booking-management.md.
Chỉ làm owner booking list, detail và status actions.
Action phải dựa trên status backend.
Bắt buộc chống submit lặp và refresh cache.
Không sửa customer booking form.
```
