# Workflow 03 – Đăng ký trở thành chủ sân

## Bảng `owner_requests`

`id`, `user_id`, `business_name`, `contact_phone`, tài liệu xác minh, `status`, `reviewed_by`, `reviewed_at`, `rejection_reason`, timestamps.

Trạng thái: `PENDING`, `APPROVED`, `REJECTED`, `CANCELLED`.

## API

```http
POST  /api/owner-requests
GET   /api/owner-requests/me
PATCH /api/owner-requests/me/cancel
GET   /api/admin/owner-requests
PATCH /api/admin/owner-requests/{id}/approve
PATCH /api/admin/owner-requests/{id}/reject
```

## Workflow gửi yêu cầu

```text
CUSTOMER đăng nhập
→ kiểm tra chưa là OWNER
→ không có request PENDING
→ validate hồ sơ
→ tạo PENDING
```

## Workflow duyệt

```text
ADMIN kiểm tra request PENDING
→ transaction
→ APPROVED
→ đổi role user thành OWNER
→ lưu người duyệt
→ thông báo
```

## Checklist

- [ ] Có migration `owner_requests`.
- [ ] Một user không có nhiều request PENDING.
- [ ] CUSTOMER gửi được request.
- [ ] OWNER không gửi lại request.
- [ ] Chỉ ADMIN approve/reject.
- [ ] Approve chạy trong transaction.
- [ ] Approve đổi role thành OWNER.
- [ ] Reject bắt buộc lý do.
- [ ] Không xử lý lại request đã kết thúc.
- [ ] Có test hai admin xử lý đồng thời.
