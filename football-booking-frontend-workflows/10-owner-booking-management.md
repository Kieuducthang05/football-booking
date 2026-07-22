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

- [ ] Owner chỉ thấy booking thuộc mình.
- [ ] Filter hoạt động.
- [ ] Pagination hoạt động.
- [ ] Chi tiết đầy đủ.
- [ ] Confirm đúng API.
- [ ] Reject yêu cầu lý do nếu backend bắt buộc.
- [ ] Complete đúng API.
- [ ] Action dựa trên status.
- [ ] Chống click lặp.
- [ ] Conflict trạng thái hiển thị đúng.
- [ ] Cache list/detail/dashboard được cập nhật.
- [ ] Không cho sửa trực tiếp status từ dropdown tùy ý.
- [ ] Có test confirm/reject.

## Prompt tiết kiệm token

```text
Thực hiện file 10-owner-booking-management.md.
Chỉ làm owner booking list, detail và status actions.
Action phải dựa trên status backend.
Bắt buộc chống submit lặp và refresh cache.
Không sửa customer booking form.
```
