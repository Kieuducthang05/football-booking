# Đặt sân theo ca cố định

## Quy tắc tương thích

- Booking mới luôn yêu cầu plan `PUBLISHED` phù hợp ngày đặt và ca cố định.
- Không còn fallback runtime sang `field_prices` hoặc payload
  `startTime`/`endTime`. Nếu không có ca hợp lệ, API trả lỗi nghiệp vụ.
- Booking cũ giữ `pricingMode = HOURLY_LEGACY`; dữ liệu và tổng tiền cũ không
  bị tính lại.
- Booking ca cố định dùng `pricingMode = FIXED_SLOT` và lưu snapshot
  `slotTemplateId`, thời lượng, giá ca và `totalPrice`.

## Vòng đời plan

1. Chủ sân cấu hình duration, break, khung giờ, ngày trong tuần và khoảng hiệu
   lực.
2. API preview sinh các ca; giá là giá trọn ca.
3. Plan được lưu ở trạng thái `DRAFT`. Draft có thể sửa hoặc xóa.
4. Publish kiểm tra giờ hoạt động và xung đột khoảng hiệu lực.
5. Plan đã publish không sửa cấu trúc trực tiếp. Dùng “Tạo phiên bản mới” cho
   lịch tương lai; plan nguồn tự kết thúc trước ngày phiên bản mới có hiệu lực.
6. Có thể deactivate plan không còn sử dụng.

## Override

Override áp dụng cho một ngày cụ thể, theo `FULL_DAY` hoặc `SLOT`. Nó có
thể khóa/mở ca, đánh dấu bảo trì/đóng cửa hoặc thay giá. Override cả ngày được
ưu tiên trước override từng ca; trạng thái không cho đặt luôn thắng giá riêng.

## Availability và booking

`GET /api/fields/{fieldId}/availability?date=YYYY-MM-DD` trả toàn bộ ca cố định
cùng `slotTemplateId`, giờ bắt đầu/kết thúc, thời lượng, giá trọn ca và status.
Chỉ `AVAILABLE` được chọn.

Với ca cố định, client tạo booking bằng:

```json
{
  "fieldId": 42,
  "bookingDate": "2026-08-01",
  "slotTemplateId": 123,
  "contactName": "Nguyễn Văn A",
  "contactPhone": "+84901234567"
}
```

Client không gửi giờ hoặc giá. Backend resolve lại plan/override, lấy giá và
giờ hiện tại, khóa field, kiểm tra overlap rồi lưu snapshot. Partial unique
index chỉ cho tối đa một booking còn hiệu lực trên cùng
`bookingDate + slotTemplateId`.

Khi hủy booking, ca xuất hiện lại là `AVAILABLE`. Payment, notification và
owner booking tiếp tục dùng `booking.totalPrice` và event booking hiện có.

## Dữ liệu giá legacy

Bảng `field_prices` và migration V7 vẫn được giữ nguyên để bảo toàn dữ liệu,
khả năng rollback và lịch sử triển khai. Không còn code runtime đọc bảng này.
Chưa được drop bảng trong đợt dọn mã nguồn.

Chỉ xem xét drop trong một nhiệm vụ database riêng sau khi đã audit production,
xác nhận mọi booking cũ có snapshot đầy đủ, xác nhận reporting không truy vấn
bảng, có backup/restore test và hoàn tất kế hoạch rollback.

## Mã lỗi cần xử lý

- `SLOT_ALREADY_BOOKED`: ca vừa được người khác đặt; refetch availability.
- `SLOT_NOT_AVAILABLE`: ca bị khóa, đóng hoặc bảo trì.
- `FIELD_NOT_AVAILABLE`: sân/cụm sân không hoạt động.
- `SLOT_PLAN_CONFLICT`: plan publish bị trùng hiệu lực.
- `SLOT_PLAN_OUTSIDE_OPERATING_HOURS`: ca nằm ngoài giờ hoạt động.
