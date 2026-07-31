# Workflow 06 – Giờ hoạt động và lịch ca cố định

## Nguồn dữ liệu runtime

- `stadium_operating_hours`: lịch mở/đóng cửa theo ngày trong tuần.
- `field_slot_plans`, `field_slot_plan_days`, `field_slot_templates`,
  `field_slot_overrides`: lịch ca, giá trọn ca và ngoại lệ theo ngày.
- `field_prices`: bảng legacy chỉ được giữ để bảo toàn dữ liệu và rollback;
  không còn entity, repository, API hoặc luồng runtime đọc bảng này.

## API

```http
PUT  /api/owner/stadiums/{id}/operating-hours
GET  /api/stadiums/{id}/operating-hours

GET  /api/owner/fields/{fieldId}/slot-plans
POST /api/owner/fields/{fieldId}/slot-plans
GET  /api/owner/fields/{fieldId}/slot-plans/{planId}
PUT  /api/owner/fields/{fieldId}/slot-plans/{planId}
POST /api/owner/fields/{fieldId}/slot-plans/{planId}/publish
POST /api/owner/fields/{fieldId}/slot-plans/preview

GET  /api/owner/fields/{fieldId}/slot-overrides
POST /api/owner/fields/{fieldId}/slot-overrides
```

Các endpoint CRUD giá theo giờ cũ đã được gỡ.

## Workflow

```text
Kiểm tra ownership
→ cấu hình giờ hoạt động
→ tạo/preview plan ca
→ đặt giá trọn cho từng ca
→ kiểm tra hiệu lực và xung đột
→ publish
→ áp dụng override theo ngày nếu cần
```

## Quy tắc

- Ca phải nằm trong giờ hoạt động.
- Một booking mới phải chọn `bookingDate + slotTemplateId`.
- Backend resolve plan/override và quyết định thời gian, thời lượng, giá.
- Không fallback sang `field_prices`.
- Booking lưu snapshot; đổi giá ca không ảnh hưởng booking cũ.
- Booking lịch sử có thể không có `slotTemplateId` và luôn đọc snapshot đã lưu.

## Checklist

- [x] Hiển thị và lưu đủ lịch hoạt động 7 ngày.
- [x] Chặn `openTime >= closeTime`.
- [x] OWNER chỉ cấu hình sân thuộc quyền sở hữu.
- [x] Có draft, preview, publish, version và override lịch ca.
- [x] Giá là giá trọn ca.
- [x] Booking mới chỉ nhận `slotTemplateId`.
- [x] Không còn API hoặc fallback giá theo giờ.
- [x] Booking cũ tiếp tục dùng snapshot.
- [x] `field_prices` và migration cũ vẫn được giữ nguyên.
- [x] Có test migration, plan, availability, booking và concurrency.
