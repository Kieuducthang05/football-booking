# 09 – Owner quản lý giờ hoạt động và lịch ca

## Mục tiêu

Cho OWNER cấu hình thời gian mở cửa, lịch ca cố định và giá trọn từng ca.

## Chức năng

```text
lịch hoạt động 7 ngày
đóng cửa theo ngày
giờ mở/đóng
draft/publish/version lịch ca
chọn thời lượng và sinh ca
đặt giá trọn từng ca
override theo ngày hoặc ca
```

## UI

```text
OperatingHoursForm
WeeklyScheduleTable
SlotPlanList
SlotPlanWizard
SlotOverrideManager
```

## Workflow

```text
chọn stadium và field
→ cập nhật giờ hoạt động
→ tạo hoặc chỉnh draft
→ sinh và xem trước danh sách ca
→ chỉnh giá trọn ca
→ lưu draft hoặc publish
→ cấu hình override khi cần
```

Route hiện tại: `/owner/schedules`.

## Checklist

- [x] Hiển thị đủ 7 ngày và chế độ đóng cửa.
- [x] Validate giờ mở cửa trước giờ đóng cửa.
- [x] Không gửi giờ cho ngày đóng cửa.
- [x] Quản lý plan theo đúng field.
- [x] Chọn duration/break và sinh ca.
- [x] Chỉnh giá trọn từng ca.
- [x] Hỗ trợ draft, publish, version và override.
- [x] Refresh cache sau mutation.
- [x] Không còn route, API, hook, type hoặc form giá theo giờ.
- [x] Responsive và có test validation/plan wizard.
