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

- [ ] Hiển thị đủ 7 ngày.
- [ ] Có chế độ closed.
- [ ] Validate open time < close time.
- [ ] Không gửi giờ khi closed nếu backend không cần.
- [ ] Pricing list đúng field.
- [ ] Price >= 0.
- [ ] Start time < end time.
- [ ] Effective date hợp lệ.
- [ ] Lỗi overlap backend hiển thị đúng.
- [ ] Sau save dữ liệu được refresh.
- [ ] Không tự quyết định rule nghiệp vụ thay backend.
- [ ] Form responsive.
- [ ] Có test validation thời gian.

## Prompt tiết kiệm token

```text
Thực hiện file 09-owner-pricing-and-hours.md.
Chỉ làm operating hours và field pricing.
Dùng backend làm nguồn xác nhận overlap.
Frontend chỉ validate lỗi cơ bản.
Không sửa booking flow.
```
