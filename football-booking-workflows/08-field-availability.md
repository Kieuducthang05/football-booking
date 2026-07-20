# Workflow 08 – Kiểm tra khung giờ trống

## API

```http
GET /api/fields/{fieldId}/availability?date=YYYY-MM-DD
```

## Workflow

```text
Kiểm tra field/stadium ACTIVE
→ lấy operating hours
→ lấy pricing rules
→ lấy booking đang chiếm lịch
→ sinh slots
→ loại slot xung đột
→ tính giá
→ trả kết quả
```

## Trạng thái chiếm lịch

`PENDING_PAYMENT`, `PENDING_CONFIRMATION`, `CONFIRMED`.

Không chiếm lịch: `CANCELLED`, `REJECTED`, `EXPIRED`.

## Công thức xung đột

```text
existing.start < requested.end
AND existing.end > requested.start
```

API availability chỉ để hiển thị; lúc tạo booking phải kiểm tra lại trong transaction.

## Checklist

- [ ] Validate ngày.
- [ ] INACTIVE không có slot.
- [ ] Ngày đóng cửa trả rỗng.
- [ ] Slot nằm trong giờ hoạt động.
- [ ] Loại đúng slot trùng.
- [ ] Tính đúng giá slot.
- [ ] CANCELLED không chiếm lịch.
- [ ] CONFIRMED chiếm lịch.
- [ ] Test overlap một phần, bao phủ và chỉ chạm biên.
- [ ] Booking creation kiểm tra lại availability.
