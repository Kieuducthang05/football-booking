# 09 – Owner quản lý giờ hoạt động và bảng giá

## Mục tiêu

Cho OWNER cấu hình thời gian mở cửa và giá thuê sân.

## Chức năng

```text
lịch hoạt động 7 ngày
đóng cửa theo ngày
giờ mở/đóng
danh sách pricing rule
tạo/sửa/xóa pricing rule
effective date
```

## UI đề xuất

```text
OperatingHoursForm
WeeklyScheduleTable
PriceRuleList
PriceRuleForm
OverlapWarning
```

## Workflow

### Operating hours

```text
load lịch hiện tại
→ sửa 7 ngày
→ validate open < close
→ submit batch
→ hiển thị success/error
```

### Pricing

```text
chọn field
→ load rules
→ create/edit rule
→ validate time và price
→ gửi backend
→ hiển thị conflict nếu overlap
```

## Checklist

- [x] Hiển thị đủ 7 ngày.
- [x] Có chế độ closed.
- [x] Validate open time < close time.
- [x] Không gửi giờ khi closed nếu backend không cần.
- [x] Pricing list đúng field.
- [x] Price >= 0.
- [x] Start time < end time.
- [x] Effective date hợp lệ.
- [x] Lỗi overlap backend hiển thị đúng.
- [x] Sau save dữ liệu được refresh.
- [x] Không tự quyết định rule nghiệp vụ thay backend.
- [x] Form responsive.
- [x] Có test validation thời gian.

## Prompt tiết kiệm token

```text
Thực hiện file 09-owner-pricing-and-hours.md.
Chỉ làm operating hours và field pricing.
Dùng backend làm nguồn xác nhận overlap.
Frontend chỉ validate lỗi cơ bản.
Không sửa booking flow.
```
