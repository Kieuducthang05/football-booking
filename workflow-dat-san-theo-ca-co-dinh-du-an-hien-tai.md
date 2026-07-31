# WORKFLOW TRIỂN KHAI ĐẶT SÂN THEO CA CỐ ĐỊNH LINH HOẠT

> Trạng thái sau cleanup ngày 30/07/2026: các mô tả `field_prices`, API giá
> theo giờ và fallback trong phần khảo sát/chiến lược chuyển đổi bên dưới chỉ
> là lịch sử của hệ thống trước khi chuyển đổi. Runtime hiện tại chỉ tạo
> booking từ `bookingDate + slotTemplateId`; xem `docs/fixed-slot-booking.md`.

> Dự án đã đối chiếu: `football-booking` trong file ZIP hiện tại
> Ngày đối chiếu: 30/07/2026
> Backend: Java 21, Spring Boot, Spring Security, JPA, PostgreSQL, Flyway
> Frontend: React 19, TypeScript, Vite, TanStack React Query
> Mục tiêu: thay luồng đặt giờ tự do/giá theo giờ bằng luồng **chủ sân cấu hình ca cố định và giá trọn ca**, trong khi vẫn bảo toàn booking và dữ liệu cũ.

---

## 1. Yêu cầu nghiệp vụ đã chốt

Mỗi **sân con** (`field`) có thể có lịch ca riêng.

Chủ sân được phép:

1. Chọn sân con cần cấu hình.
2. Tạo một lịch ca cho một hoặc nhiều ngày trong tuần.
3. Chọn thời lượng chung của lịch, ví dụ:
   - 60 phút;
   - 90 phút;
   - 120 phút;
   - hoặc số phút tùy chỉnh hợp lệ.
4. Nhập giờ bắt đầu, giờ kết thúc và thời gian nghỉ giữa hai ca.
5. Yêu cầu hệ thống tự sinh danh sách ca.
6. Xem trước các ca trước khi lưu.
7. Đặt một giá mặc định cho toàn bộ ca.
8. Sửa giá trọn gói riêng cho từng ca.
9. Bật hoặc tắt khả năng đặt online của từng ca.
10. Điều chỉnh giờ bắt đầu của một ca; giờ kết thúc phải được tính lại theo thời lượng chung.
11. Xóa một ca chưa sử dụng hoặc tạm khóa ca.
12. Tạo lịch ngày thường và cuối tuần khác nhau.
13. Tạo phiên bản lịch mới áp dụng từ một ngày tương lai.
14. Sao chép lịch sang ngày khác hoặc sân khác thuộc cùng chủ sân.
15. Khóa hoặc thay đổi giá của một ca trong ngày cụ thể.

Khách hàng được phép:

1. Chọn sân và ngày muốn đặt.
2. Xem các ca đã cấu hình cùng giá trọn ca.
3. Nhìn thấy trạng thái của từng ca.
4. Chỉ chọn ca `AVAILABLE`.
5. Không tự nhập giờ bắt đầu, giờ kết thúc hoặc giá.
6. Gửi `slotTemplateId` và `bookingDate` để tạo booking.
7. Nhận thông báo rõ ràng nếu ca vừa bị người khác đặt.

Ví dụ:

```text
Thứ Sáu, 07/08/2026

06:00–07:30     300.000 ₫     Còn trống
07:30–09:00     350.000 ₫     Đã đặt
16:30–18:00     500.000 ₫     Còn trống
18:00–19:30     700.000 ₫     Còn trống
19:30–21:00     750.000 ₫     Tạm khóa
21:00–22:30     650.000 ₫     Còn trống
```

---

## 2. Phạm vi MVP

### 2.1. Bắt buộc

- Một lịch ca có một thời lượng chung.
- Thời lượng từ 30 đến 240 phút, bước 15 phút.
- Chọn nhanh 60, 90 và 120 phút.
- Khoảng nghỉ từ 0 đến 60 phút, bước 5 phút.
- Sinh ca tự động theo cửa sổ thời gian.
- Giá lưu theo **trọn ca**, không phải giá mỗi giờ.
- Một lịch áp dụng cho nhiều ngày trong tuần.
- Lịch có khoảng ngày hiệu lực.
- Trạng thái lịch: `DRAFT`, `PUBLISHED`, `INACTIVE`.
- Ca có thể được bật/tắt đặt online.
- Có override theo ngày cụ thể để khóa ca hoặc đổi giá.
- Khách hàng chọn một ca cho một booking.
- Backend tự lấy giờ và giá từ database.
- Giá và thời gian được snapshot vào booking.
- Chống hai người đặt cùng một ca.
- Không làm hỏng payment, notification, review, owner booking và admin booking hiện có.
- Có unit test, integration test và frontend test.

### 2.2. Không làm trong MVP

- Một booking chứa nhiều ca.
- Đặt sân định kỳ.
- Chia tiền cho nhiều thành viên.
- Dynamic pricing theo nhu cầu.
- Ca qua ngày, ví dụ `23:00–01:00`.
- Thời lượng khác nhau trong cùng một lịch.
- Cơ chế giữ ca 5–10 phút nếu dự án chưa có trạng thái hold hoàn chỉnh.
- Xóa hoàn toàn bảng `field_prices` trong cùng đợt triển khai.

---

## 3. Trạng thái chính xác của dự án hiện tại

### 3.1. Database

Migration hiện tại đã đến:

```text
V18__make_stadium_district_optional.sql
```

Migration mới phải bắt đầu bằng:

```text
V19__create_fixed_field_slots.sql
```

Không sử dụng lại số `V13`, vì V13–V18 đã được dùng cho đăng ký chủ sân mở rộng, OAuth/password reset, file dùng chung, diễn đàn và chat.

Các bảng hiện tại liên quan:

- `fields` từ V6;
- `stadium_operating_hours` và `field_prices` từ V7;
- `bookings` từ V8;
- `booking_status_history` từ V9;
- `payments` từ V10.

### 3.2. Backend hiện tại

Các điểm phải thay đổi:

- `FieldPrice` lưu `price_per_hour`.
- `BookingPricingService` tìm một `FieldPrice` bao phủ toàn bộ khoảng thời gian rồi tính theo phút.
- `FieldAvailabilityService` đang cố định:

```java
private static final Duration SLOT_DURATION = Duration.ofHours(1);
```

- `AvailabilitySlotResponse` chưa có ID ca hoặc trạng thái.
- `CreateBookingRequest` đang nhận `startTime` và `endTime` từ frontend.
- `BookingService` đã dùng pessimistic lock trên `Field`, đây là nền tảng tốt để giữ.
- `BookingAvailabilityRepository` kiểm tra các booking chiếm chỗ theo khoảng thời gian.
- `StadiumService` và `PublicStadiumSearchRepository` đang tính `minPrice`/`maxPrice` từ `field_prices.price_per_hour`.
- `SecurityConfig` đang public `/api/fields/*/availability` và giới hạn `/api/owner/fields/**` cho OWNER.
- `FreshDatabaseMigrationTests` hiện kỳ vọng tổng cộng 18 migration.

### 3.3. Frontend hiện tại

Các điểm phải thay đổi:

- `OwnerPricingAndHoursPage` đang quản lý giờ hoạt động và bảng giá theo giờ.
- `PriceRuleForm`, `PriceRuleList` và `ownerPricingValidation` sử dụng `pricePerHour`.
- `AvailabilitySlot` chưa có `slotTemplateId`, `status` và `durationMinutes`.
- `AvailabilityGrid` chỉ render các slot được backend trả về, không phân biệt trạng thái.
- `BookingSummary` hiển thị `unitPrice/giờ`.
- `CreateBookingPage` lưu lựa chọn bằng `startTime/endTime` trên URL và gửi hai trường này khi tạo booking.
- React Query key hiện tại là `field-availability` theo `fieldId` và `date`.

### 3.4. Working tree hiện không sạch

Snapshot ZIP hiện có nhiều file đang modified và một số file workflow untracked. Codex phải:

- chạy `git status` trước khi sửa;
- không reset, checkout hoặc ghi đè thay đổi không liên quan;
- không dùng `git clean -fd`;
- chỉ sửa các file thuộc phạm vi chức năng này;
- review `git diff` theo từng phase.

---

## 4. Quyết định kiến trúc

### 4.1. Đặt module mới trong `pricing`

Không tạo một kiến trúc song song hoàn toàn mới. Lịch ca thuộc trách nhiệm vận hành và định giá, vì vậy đặt trong package hiện có:

```text
com.footballbooking.pricing.api
com.footballbooking.pricing.application
com.footballbooking.pricing.domain
com.footballbooking.pricing.infrastructure
```

### 4.2. Lịch mẫu, không tạo slot cho từng ngày trong năm

Database chỉ lưu:

- kế hoạch lịch ca;
- ngày trong tuần;
- mẫu từng ca;
- override theo ngày;
- booking thực tế.

Khi khách chọn ngày:

```text
Xác định thứ trong tuần
→ tìm lịch PUBLISHED còn hiệu lực
→ lấy mẫu ca
→ áp dụng override
→ đối chiếu booking đang chiếm chỗ
→ trả danh sách ca và trạng thái
```

### 4.3. Một lịch có thời lượng đồng nhất

Ví dụ:

```text
Lịch ngày thường: 90 phút/ca
Lịch cuối tuần: 120 phút/ca
```

Tất cả ca trong một plan phải có:

```text
endTime = startTime + durationMinutes
```

Nếu chỉnh `startTime`, backend phải tự tính lại `endTime`. Không cho frontend gửi một `endTime` tùy ý trái với thời lượng plan.

### 4.4. Giá là giá trọn ca

Ví dụ:

```text
18:00–19:30 = 700.000 ₫/ca
```

Không chia giá cho số phút và không dùng `pricePerHour` cho booking mới.

### 4.5. Giữ compatibility với dữ liệu cũ

- Không sửa migration V7 và V8.
- Không xóa `field_prices` ngay.
- Booking cũ vẫn đọc được bằng các cột hiện có.
- Luồng mới ưu tiên lịch ca đã publish.
- Có thể giữ fallback legacy cho field chưa có lịch ca, nhưng frontend owner phải hướng người dùng chuyển sang lịch ca mới.
- Khi đã có plan `PUBLISHED`, availability và booking của field đó phải dùng fixed slot, không trộn hai nguồn giá.

### 4.6. Không hard-delete lịch đã được sử dụng

- Plan `DRAFT` chưa có booking có thể xóa.
- Plan đã publish hoặc có booking chỉ được chuyển `INACTIVE`.
- Template đã được booking tham chiếu không được xóa cứng.
- Muốn đổi thời lượng hoặc cấu trúc ca trong tương lai, tạo version plan mới với `effectiveFrom` mới.

---

## 5. Thiết kế database V19

Tạo:

```text
backend/src/main/resources/db/migration/V19__create_fixed_field_slots.sql
```

### 5.1. `field_slot_plans`

Cột đề xuất:

```text
id
field_id
name
duration_minutes
break_minutes
window_start_time
window_end_time
effective_from
effective_to
status
created_at
updated_at
version
```

Constraint:

- `name` không rỗng;
- `duration_minutes` từ 30 đến 240 và chia hết cho 15;
- `break_minutes` từ 0 đến 60 và chia hết cho 5;
- `window_start_time < window_end_time`;
- `effective_to IS NULL OR effective_from <= effective_to`;
- status chỉ gồm `DRAFT`, `PUBLISHED`, `INACTIVE`.

Index:

```text
(field_id, status, effective_from, effective_to)
```

### 5.2. `field_slot_plan_days`

Cột:

```text
id
slot_plan_id
day_of_week
```

Constraint:

- unique `(slot_plan_id, day_of_week)`;
- day of week dùng đúng 7 giá trị đang có trong dự án;
- `ON DELETE CASCADE` khi xóa plan draft.

### 5.3. `field_slot_templates`

Cột:

```text
id
slot_plan_id
start_time
end_time
price_amount
is_bookable
display_order
created_at
updated_at
version
```

Constraint:

- `start_time < end_time`;
- `price_amount > 0`;
- `display_order >= 0`;
- unique `(slot_plan_id, start_time, end_time)`.

Lưu ý:

- Backend vẫn phải kiểm tra `Duration.between(start_time, end_time)` bằng `duration_minutes` của plan.
- Constraint cross-table không thể làm bằng CHECK thông thường, vì vậy phải kiểm tra ở service và test.

### 5.4. `field_slot_overrides`

MVP hỗ trợ hai phạm vi:

```text
SLOT
FULL_DAY
```

Cột:

```text
id
field_id
specific_date
override_scope
slot_template_id
availability_status
override_price
reason
created_at
updated_at
version
```

Quy tắc:

- `FULL_DAY` không cần `slot_template_id`.
- `SLOT` bắt buộc có `slot_template_id` thuộc field tương ứng.
- `override_price` nếu có phải lớn hơn 0.
- availability status gồm `AVAILABLE`, `BLOCKED`, `MAINTENANCE`, `CLOSED`.
- unique để không có hai override cho cùng field/ngày/phạm vi/slot.

### 5.5. Mở rộng `bookings`

Thêm các cột nullable hoặc có default để không phá dữ liệu cũ:

```text
pricing_mode
slot_template_id
slot_duration_minutes
fixed_slot_price
```

Giá trị `pricing_mode`:

```text
HOURLY_LEGACY
FIXED_SLOT
```

Quy tắc:

- dữ liệu cũ tự nhận `HOURLY_LEGACY`;
- booking mới nhận `FIXED_SLOT`;
- `slot_template_id`, `slot_duration_minutes`, `fixed_slot_price` bắt buộc về mặt service đối với booking mới;
- tiếp tục lưu `total_price` làm số tiền cuối cùng để payment hiện tại không bị hỏng;
- tạm thời đặt `unit_price = fixed_slot_price` cho booking fixed-slot để giữ compatibility với DTO cũ, nhưng frontend mới không được gắn nhãn `/giờ`;
- response bổ sung `pricingMode`, `slotTemplateId`, `durationMinutes`, `fixedSlotPrice`.

### 5.6. Unique index chống đặt trùng ca

Tạo partial unique index cho booking active:

```sql
CREATE UNIQUE INDEX ux_bookings_active_fixed_slot
ON bookings (field_id, booking_date, slot_template_id)
WHERE slot_template_id IS NOT NULL
  AND status IN ('PENDING_PAYMENT', 'PENDING_CONFIRMATION', 'CONFIRMED');
```

Đây là lớp bảo vệ cuối cùng bên cạnh transaction và field lock.

### 5.7. Cập nhật migration test

Sửa:

```text
backend/src/test/java/com/footballbooking/FreshDatabaseMigrationTests.java
```

- kỳ vọng migration count từ 18 thành 19;
- kiểm tra tồn tại các bảng slot;
- kiểm tra các cột mới trong `bookings`;
- kiểm tra upgrade từ V18 lên V19;
- không làm hỏng test nâng từ V14 đến schema hiện tại.

---

## 6. Domain model backend cần tạo

### 6.1. Entity và enum

Tạo trong `pricing/domain`:

```text
FieldSlotPlan.java
FieldSlotPlanDay.java
FieldSlotTemplate.java
FieldSlotOverride.java
FieldSlotPlanStatus.java
SlotAvailabilityStatus.java
SlotOverrideScope.java
BookingPricingMode.java hoặc đặt enum pricing mode trong booking/domain
```

Domain methods cần có:

- tạo plan;
- cập nhật metadata của draft;
- publish;
- deactivate;
- replace days;
- replace template list;
- thay đổi giá ca;
- bật/tắt ca;
- kiểm tra ngày hiệu lực;
- kiểm tra day of week;
- tính end time từ duration;
- ngăn sửa cấu trúc plan đã có booking.

### 6.2. Repository

Tạo trong `pricing/infrastructure`:

```text
FieldSlotPlanRepository.java
FieldSlotTemplateRepository.java
FieldSlotOverrideRepository.java
```

Query cần có:

- list plan theo field và owner;
- lấy plan detail cùng days/templates;
- lock plan khi update/publish;
- tìm plan published theo field, date, day of week;
- tìm plan xung đột theo field, day, date range và time window;
- lấy templates theo display order;
- lấy overrides theo field và date;
- kiểm tra template đã được booking sử dụng;
- lấy min/max fixed slot price cho public stadium.

Không phụ thuộc hoàn toàn vào derived-query nếu query trở nên khó đọc; dùng JPQL/native query có tên rõ ràng.

---

## 7. Service backend

### 7.1. `FieldSlotGenerationService`

Trách nhiệm:

- nhận `windowStart`, `windowEnd`, `durationMinutes`, `breakMinutes`, `defaultPrice`;
- sinh preview;
- không ghi database;
- trả cảnh báo nếu còn thời gian dư.

Thuật toán:

```text
cursor = windowStart
order = 0
while cursor + duration <= windowEnd:
    slotStart = cursor
    slotEnd = cursor + duration
    add slot
    cursor = slotEnd + break
    order++
remaining = duration từ cursor đến windowEnd
```

Ví dụ:

```text
06:00–23:00
90 phút/ca
0 phút nghỉ
```

Sinh đến `21:00–22:30`; còn 30 phút thì trả warning, không tạo ca `22:30–23:00`.

Validation:

- không qua ngày;
- duration hợp lệ;
- break hợp lệ;
- giá mặc định > 0;
- cửa sổ đủ ít nhất một ca;
- số ca không vượt giới hạn an toàn, ví dụ 100.

### 7.2. `FieldSlotPlanService`

Trách nhiệm owner CRUD:

- kiểm tra field thuộc current OWNER bằng `FieldRepository.findOwnedByIdForUpdate`;
- create draft;
- list/get detail;
- update draft;
- publish;
- deactivate;
- clone sang field khác cùng owner;
- bulk update price;
- bật/tắt template;
- tạo version mới từ plan cũ.

Khi publish phải kiểm tra:

1. Plan có ít nhất một day.
2. Plan có ít nhất một template.
3. Mọi template đúng duration.
4. Mọi template nằm trong window.
5. Templates không overlap.
6. Giá > 0.
7. Plan nằm trong giờ hoạt động của stadium cho mọi ngày áp dụng.
8. Không xung đột với plan published khác.
9. Field và stadium đang tồn tại; owner có quyền.

### 7.3. `FieldSlotResolutionService`

Trách nhiệm dùng chung cho availability và booking:

```text
resolve(fieldId, date)
```

Kết quả phải xác định:

- plan published phù hợp;
- templates;
- override full day;
- override từng slot;
- giá cuối cùng;
- trạng thái kinh doanh trước khi xét booking.

Thứ tự ưu tiên:

```text
FULL_DAY override
→ SLOT override
→ template mặc định
```

Nếu có nhiều plan phù hợp do dữ liệu lỗi, không tự chọn ngẫu nhiên; trả `SLOT_PLAN_CONFLICT` và log lỗi.

### 7.4. Thay `BookingPricingService`

Không tiếp tục dùng `FieldPrice.contains()` cho booking fixed-slot.

Tạo snapshot mới dựa trên:

```text
fieldId
bookingDate
slotTemplateId
```

Snapshot cần chứa:

```text
slotTemplateId
startTime
endTime
durationMinutes
fixedSlotPrice
totalPrice
pricingMode
```

Backend phải:

- kiểm tra template thuộc field;
- kiểm tra plan published và còn hiệu lực;
- kiểm tra đúng day of week;
- áp dụng override;
- từ chối ca bị khóa/đóng/bảo trì;
- không tin giá frontend.

Giữ hàm legacy riêng nếu cần fallback; không trộn code fixed slot và hourly trong một chuỗi điều kiện khó bảo trì.

---

## 8. API dành cho OWNER

Tuân theo pattern hiện tại `/api/owner/fields/**`.

### 8.1. Preview

```http
POST /api/owner/fields/{fieldId}/slot-plans/preview
```

Request:

```json
{
  "windowStartTime": "06:00",
  "windowEndTime": "23:00",
  "durationMinutes": 90,
  "breakMinutes": 0,
  "defaultPrice": 350000
}
```

Response:

```json
{
  "slots": [
    {
      "startTime": "06:00",
      "endTime": "07:30",
      "durationMinutes": 90,
      "priceAmount": 350000,
      "bookable": true,
      "displayOrder": 0
    }
  ],
  "remainingMinutes": 30,
  "warnings": [
    "Còn 30 phút cuối ngày, không đủ để tạo một ca hoàn chỉnh."
  ]
}
```

### 8.2. CRUD plan

```http
POST /api/owner/fields/{fieldId}/slot-plans
GET  /api/owner/fields/{fieldId}/slot-plans
GET  /api/owner/fields/{fieldId}/slot-plans/{planId}
PUT  /api/owner/fields/{fieldId}/slot-plans/{planId}
DELETE /api/owner/fields/{fieldId}/slot-plans/{planId}
```

`DELETE` chỉ cho draft chưa được sử dụng. Trường hợp khác trả conflict và hướng dẫn deactivate.

### 8.3. Publish và trạng thái

```http
POST  /api/owner/fields/{fieldId}/slot-plans/{planId}/publish
PATCH /api/owner/fields/{fieldId}/slot-plans/{planId}/status
POST  /api/owner/fields/{fieldId}/slot-plans/{planId}/versions
```

### 8.4. Bulk action và copy

```http
PATCH /api/owner/fields/{fieldId}/slot-plans/{planId}/slots/prices
PATCH /api/owner/fields/{fieldId}/slot-plans/{planId}/slots/{slotId}
POST  /api/owner/fields/{fieldId}/slot-plans/{planId}/copy
```

Copy request phải chỉ chấp nhận target field thuộc cùng owner.

### 8.5. Override

```http
POST   /api/owner/fields/{fieldId}/slot-overrides
GET    /api/owner/fields/{fieldId}/slot-overrides?from=&to=
PUT    /api/owner/fields/{fieldId}/slot-overrides/{overrideId}
DELETE /api/owner/fields/{fieldId}/slot-overrides/{overrideId}
```

### 8.6. DTO/class đề xuất

Trong `pricing/api`:

```text
GenerateSlotPreviewRequest.java
GeneratedSlotResponse.java
SlotPlanPreviewResponse.java
CreateFieldSlotPlanRequest.java
UpdateFieldSlotPlanRequest.java
FieldSlotPlanSummaryResponse.java
FieldSlotPlanDetailResponse.java
FieldSlotTemplateResponse.java
ChangeSlotPlanStatusRequest.java
BulkUpdateSlotPriceRequest.java
UpdateSlotTemplateRequest.java
CopySlotPlanRequest.java
UpsertFieldSlotOverrideRequest.java
FieldSlotOverrideResponse.java
OwnerFieldSlotController.java
OwnerFieldSlotOverrideController.java
```

Tên cụ thể có thể điều chỉnh theo convention, nhưng không gộp mọi request vào một DTO khổng lồ.

---

## 9. Availability public

Giữ endpoint hiện tại để giảm phạm vi phá vỡ:

```http
GET /api/fields/{fieldId}/availability?date=2026-08-07
```

Sửa `AvailabilitySlotResponse` thành tối thiểu:

```text
slotTemplateId
date
startTime
endTime
durationMinutes
priceAmount
status
pricingMode
```

Status:

```text
AVAILABLE
BOOKED
BLOCKED
MAINTENANCE
CLOSED
UNAVAILABLE
```

### Quyết định hiển thị

Backend nên trả **tất cả ca đã cấu hình trong ngày**, không chỉ các ca trống. Điều này giúp frontend hiển thị đầy đủ lịch và trạng thái.

Các ca đã qua trong ngày hiện tại nên trả `UNAVAILABLE` hoặc loại bỏ nhất quán. Khuyến nghị trả `UNAVAILABLE` để người dùng hiểu lịch ngày đó.

### Legacy fallback

Nếu field chưa có plan published:

- có thể tiếp tục trả slot legacy 1 giờ từ `field_prices` trong giai đoạn chuyển đổi;
- response đặt `pricingMode = HOURLY_LEGACY` và `slotTemplateId = null`;
- frontend mới không cho tạo fixed booking từ slot null nếu nhóm triển khai quyết định tắt booking legacy;
- hoặc duy trì nhánh create legacy có kiểm soát đến khi owner chuyển đổi.

Codex phải chọn và test một chiến lược rõ ràng. Khuyến nghị an toàn nhất:

```text
Có plan PUBLISHED → chỉ dùng fixed slots
Không có plan PUBLISHED → giữ availability + booking legacy tạm thời
```

---

## 10. Tạo booking mới

### 10.1. Request mới

Mục tiêu cuối:

```json
{
  "fieldId": 12,
  "bookingDate": "2026-08-07",
  "slotTemplateId": 45,
  "contactName": "Nguyễn Văn A",
  "contactPhone": "+84901234567",
  "notes": ""
}
```

Không nhận giá từ frontend.

Trong giai đoạn compatibility, có thể để `startTime/endTime` nullable cho legacy, nhưng validation phải đảm bảo chỉ một trong hai mode:

```text
FIXED_SLOT: slotTemplateId có giá trị, start/end không được dùng
LEGACY: slotTemplateId null, start/end bắt buộc
```

Frontend hiện tại phải chuyển hoàn toàn sang fixed slot khi backend sẵn sàng.

### 10.2. Luồng service

Trong `BookingService.create()`:

1. Kiểm tra ngày không ở quá khứ.
2. Lấy current customer.
3. Lock field bằng `findByIdForUpdate()` như code hiện tại.
4. Kiểm tra field/stadium active.
5. Resolve slot từ backend.
6. Kiểm tra slot AVAILABLE.
7. Kiểm tra conflict theo khoảng thời gian.
8. Lưu booking với snapshot.
9. Bắt lỗi unique index nếu có concurrent race.
10. Map thành `SLOT_ALREADY_BOOKED`, không trả lỗi SQL thô.
11. Publish `BookingCreatedEvent` như hiện tại.
12. Không thay đổi event contract nếu không cần thiết.

### 10.3. Chống concurrency

Giữ ba lớp:

```text
Pessimistic lock trên field
+ overlap query hiện tại
+ partial unique index fixed slot
```

Test bắt buộc hai request đồng thời nhận kết quả:

```text
201 và 409
```

Database chỉ có một booking active cho ca đó.

### 10.4. Snapshot

Booking mới phải lưu:

```text
start_time
end_time
slot_duration_minutes
fixed_slot_price
total_price
pricing_mode = FIXED_SLOT
slot_template_id
```

Khi owner đổi giá plan, booking cũ không đổi.

### 10.5. Response

Mở rộng `BookingResponse`:

```text
pricingMode
slotTemplateId
durationMinutes
fixedSlotPrice
```

Giữ các field cũ để không phá màn owner/admin/payment hiện tại.

---

## 11. Cập nhật public stadium search và giá hiển thị

Hiện tại:

- `StadiumService.loadPublicFields()` lấy min/max từ `FieldPrice.pricePerHour`.
- `PublicStadiumSearchRepository` join `field_prices` và lọc/sort `price_per_hour`.

Phải sửa để:

1. Ưu tiên min/max từ `field_slot_templates.price_amount` thuộc plan `PUBLISHED` còn hiệu lực.
2. Nếu field chưa có fixed plan, có thể fallback `field_prices`.
3. Khi query có `date`, chỉ xét plan áp dụng đúng ngày và đúng day of week.
4. Không tính template `is_bookable = false` vào giá tham khảo.
5. Không dùng plan `DRAFT` hoặc `INACTIVE`.
6. Cập nhật `StadiumSearchIntegrationTests`.

Lưu ý ngữ nghĩa UI:

```text
Giá từ 300.000 ₫/ca
```

Không tiếp tục ghi `/giờ` cho giá fixed slot.

Nếu một stadium còn lẫn field legacy và fixed, response nên có `pricingMode` hoặc text trung tính “Giá từ …” để không gây hiểu lầm.

---

## 12. Security

Sửa `SecurityConfig` tối thiểu:

- giữ public `GET /api/fields/*/availability`;
- owner slot APIs nằm dưới `/api/owner/fields/**`, hiện đã yêu cầu role OWNER;
- kiểm tra thứ tự matcher để không vô tình cho OWNER_STAFF sửa lịch nếu chưa có nghiệp vụ staff;
- hiện `/api/owner/fields/**` dùng `hasRole("OWNER")`, nên giữ OWNER-only cho MVP;
- customer booking vẫn qua `/api/bookings/**` và `hasRole("CUSTOMER")`.

Ngoài route security, service luôn phải kiểm tra ownership. Không dựa duy nhất vào URL matcher.

---

## 13. Frontend OWNER

### 13.1. Trang chính

Giữ route:

```text
/owner/pricing-hours
```

Đổi nội dung thành:

```text
Giờ hoạt động và lịch ca
```

Giữ phần `OperatingHoursForm` hiện có. Thay phần `Bảng giá sân` bằng `Lịch ca của sân`.

### 13.2. File cần tạo

Trong `frontend/src/features/owner`:

```text
types/ownerSlotPlan.ts
api/ownerSlotPlanApi.ts
hooks/useOwnerSlotPlans.ts
ownerSlotPlanValidation.ts
components/SlotPlanList.tsx
components/SlotPlanWizard.tsx
components/SlotPlanBasicStep.tsx
components/SlotPlanDaysStep.tsx
components/SlotGenerationForm.tsx
components/SlotPreviewTable.tsx
components/SlotPriceEditor.tsx
components/SlotPlanReviewStep.tsx
components/SlotOverrideManager.tsx
components/SlotPlanStatusBadge.tsx
```

Có thể tách ít component hơn nếu code vẫn dễ đọc, nhưng không để toàn bộ wizard hàng trăm dòng trong một page.

### 13.3. File cần sửa

```text
frontend/src/features/owner/pages/OwnerPricingAndHoursPage.tsx
frontend/src/features/owner/index.ts
frontend/src/styles/components.css
frontend/src/features/owner/OwnerPricingAndHours.test.tsx
```

Các file legacy:

```text
PriceRuleForm.tsx
PriceRuleList.tsx
ownerPricingValidation.ts
ownerPricingApi.ts
useOwnerPricing.ts
```

- vẫn giữ phần operating hours;
- tách code price rule legacy khỏi operating hours;
- không xóa vội nếu compatibility vẫn dùng;
- loại bỏ khỏi UI chính sau khi slot plan hoàn thiện.

### 13.4. Wizard đề xuất

#### Bước 1 – Thông tin lịch

- tên lịch;
- ngày hiệu lực;
- trạng thái ban đầu là draft.

#### Bước 2 – Ngày áp dụng

- checkbox thứ Hai đến Chủ nhật;
- chọn nhanh ngày thường;
- chọn nhanh cuối tuần;
- chọn tất cả.

#### Bước 3 – Sinh ca

- giờ bắt đầu;
- giờ kết thúc;
- duration;
- break;
- giá mặc định;
- nút `Xem trước các ca`.

#### Bước 4 – Chỉnh ca và giá

Bảng:

```text
STT | Bắt đầu | Kết thúc | Thời lượng | Giá/ca | Cho đặt | Hành động
```

Tính năng:

- nhập giá riêng;
- chọn nhiều ca và đặt giá hàng loạt;
- bật/tắt ca;
- xóa ca draft;
- chỉnh start time, tự tính end time;
- cảnh báo overlap;
- cảnh báo thời gian dư.

#### Bước 5 – Kiểm tra và lưu

- tóm tắt field;
- days;
- hiệu lực;
- duration;
- tổng số ca;
- khoảng giá;
- lưu draft hoặc publish.

### 13.5. UX bắt buộc

- Loading, error, empty state.
- Form validation tiếng Việt.
- Modal/confirm dialog theo component hiện có.
- Không mất dữ liệu khi chuyển step.
- Cảnh báo khi rời wizard chưa lưu.
- Responsive desktop/mobile.
- Button bị disable đúng lúc mutation pending.
- Không để TODO hoặc placeholder.

---

## 14. Frontend CUSTOMER

### 14.1. Types

Sửa:

```text
frontend/src/features/bookings/types/booking.ts
```

`AvailabilitySlot` mới:

```ts
interface AvailabilitySlot {
  slotTemplateId: number | null
  bookingDate: string
  startTime: string
  endTime: string
  durationMinutes: number
  priceAmount: number
  status: SlotAvailabilityStatus
  pricingMode: 'FIXED_SLOT' | 'HOURLY_LEGACY'
}
```

`CreateBookingRequest` fixed-slot:

```ts
interface CreateBookingRequest {
  fieldId: number
  bookingDate: string
  slotTemplateId: number
  contactName: string
  contactPhone: string
  notes?: string
}
```

### 14.2. Availability grid

Sửa:

```text
frontend/src/features/bookings/components/AvailabilityGrid.tsx
```

- key bằng `slotTemplateId + date`, không bằng cặp giờ;
- render status badge/text;
- disabled với mọi status khác AVAILABLE;
- giá hiển thị `₫/ca` hoặc chỉ số tiền;
- aria-label mô tả giờ, giá, trạng thái;
- selected slot dùng ID.

### 14.3. Booking summary

Sửa:

```text
frontend/src/features/bookings/components/BookingSummary.tsx
```

Hiển thị:

```text
Ca: 18:00–19:30
Thời lượng: 90 phút
Giá ca: 700.000 ₫
Tổng tiền: 700.000 ₫
```

Bỏ nhãn `/giờ` đối với fixed slot.

### 14.4. Create booking page

Sửa:

```text
frontend/src/features/bookings/pages/CreateBookingPage.tsx
```

- URL dùng `slotId`, không dùng `startTime/endTime` cho luồng mới;
- selected slot được tìm bằng `slotTemplateId`;
- submit gửi `slotTemplateId`;
- sau thành công invalidate availability;
- nếu backend trả `SLOT_ALREADY_BOOKED`, refetch và bỏ selected slot;
- nếu `SLOT_PRICE_CHANGED`, cập nhật dữ liệu và yêu cầu chọn/xác nhận lại;
- không cho submit slot null hoặc status không AVAILABLE.

### 14.5. Query invalidation

Sửa `useCreateBooking()` hoặc page để:

- invalidate availability của đúng field/date;
- invalidate booking list;
- giữ success navigation hiện tại;
- khi cancel booking, invalidate availability tương ứng để ca mở lại.

Hiện `useCancelMyBooking()` chưa invalidate `field-availability`; cần bổ sung từ booking response có field/date.

### 14.6. CSS

Sửa `frontend/src/styles/components.css`:

- màu/trạng thái available, booked, blocked, maintenance, closed;
- giữ contrast và disabled state rõ ràng;
- responsive một cột trên mobile;
- không chỉ dùng màu để truyền đạt trạng thái.

---

## 15. Error code nghiệp vụ

Tạo và dùng nhất quán:

```text
INVALID_SLOT_DURATION
INVALID_SLOT_BREAK
INVALID_SLOT_WINDOW
INVALID_SLOT_PRICE
SLOT_PLAN_NOT_FOUND
SLOT_PLAN_NOT_ACTIVE
SLOT_PLAN_CONFLICT
SLOT_PLAN_OUTSIDE_OPERATING_HOURS
SLOT_PLAN_HAS_BOOKINGS
SLOT_OVERLAP
SLOT_NOT_FOUND
SLOT_NOT_AVAILABLE
SLOT_ALREADY_BOOKED
SLOT_BLOCKED
SLOT_MAINTENANCE
SLOT_CLOSED
SLOT_PRICE_CHANGED
INVALID_SLOT_OVERRIDE
FIELD_NOT_AVAILABLE
```

Không trả exception SQL, Hibernate hoặc stack trace cho client.

---

## 16. Test backend bắt buộc

### 16.1. Unit test

Tạo hoặc mở rộng:

```text
FieldSlotGenerationServiceTests
FieldSlotPlanServiceTests
FieldSlotResolutionServiceTests
BookingPricingServiceTests
BookingServiceTests
FieldAvailabilityServiceTests
```

Cases:

- sinh ca 60 phút;
- sinh ca 90 phút;
- sinh ca 120 phút;
- sinh ca có break;
- phần cuối không đủ ca;
- duration tùy chỉnh hợp lệ;
- duration không chia hết cho 15;
- giá <= 0;
- slot overlap;
- slot sai duration plan;
- plan không có day;
- plan ngoài operating hours;
- date range invalid;
- override full day;
- override giá;
- override block;
- plan conflict;
- nhiều plan phù hợp phải báo lỗi.

### 16.2. Integration test pricing/owner

Mở rộng hoặc tạo:

```text
PricingIntegrationTests
FieldSlotPlanIntegrationTests
```

Cases:

- OWNER tạo draft;
- publish;
- list/detail;
- OWNER khác không xem/sửa;
- CUSTOMER bị 403;
- clone sang field cùng owner;
- không clone sang field owner khác;
- draft delete được;
- published không hard delete;
- version lịch tương lai;
- bulk price update;
- optimistic version conflict nếu có.

### 16.3. Availability integration

Sửa:

```text
FieldAvailabilityIntegrationTests
```

Cases:

- trả đủ slot và status;
- booked slot vẫn xuất hiện với BOOKED;
- cancelled booking mở lại AVAILABLE;
- inactive field trả empty/unavailable theo contract;
- full-day closed;
- maintenance;
- override price;
- ngày không có plan;
- ngày hiện tại và ca đã qua;
- fixed plan ưu tiên legacy price.

### 16.4. Booking integration

Sửa:

```text
BookingIntegrationTests
```

Cases:

- tạo booking bằng slotTemplateId;
- request không gửi giá;
- backend dùng đúng slot price;
- giả mạo field/template bị từ chối;
- slot inactive/blocked;
- plan hết hiệu lực;
- booking snapshot đúng;
- đổi giá sau booking không đổi booking cũ;
- hai request cùng slot tạo tối đa một booking;
- adjacent slot vẫn đặt được;
- cancel mở lại slot;
- payment flow vẫn đọc đúng totalPrice.

### 16.5. Stadium search integration

Sửa:

```text
StadiumSearchIntegrationTests
StadiumIntegrationTests
```

Cases:

- min/max price lấy từ fixed slots;
- lọc theo date;
- không tính draft/inactive/unbookable;
- fallback legacy nếu được giữ;
- sort minPrice đúng.

### 16.6. Migration test

Sửa `FreshDatabaseMigrationTests` theo mục database.

---

## 17. Test frontend bắt buộc

### 17.1. Owner

Sửa:

```text
frontend/src/features/owner/OwnerPricingAndHours.test.tsx
```

Cases:

- tải stadium và field;
- empty state;
- preview 90 phút;
- warning thời gian dư;
- chỉnh giá từng ca;
- bulk price;
- bật/tắt ca;
- validate days;
- validate price;
- save draft;
- publish;
- API overlap error;
- loading và error state.

### 17.2. Customer

Sửa:

```text
frontend/src/features/bookings/pages/CreateBookingPage.test.tsx
```

Cases:

- hiển thị tất cả slot/status;
- chỉ chọn AVAILABLE;
- selected bằng ID;
- summary hiện giá/ca;
- submit payload có slotTemplateId;
- không gửi start/end/price trong fixed mode;
- conflict làm refetch;
- success invalidate đúng cache;
- đổi field/date reset selected slot.

### 17.3. Booking list/detail

Sửa test hiển thị:

- fixed slot không gắn `/giờ`;
- legacy booking vẫn hiển thị hợp lý;
- duration mới hiển thị đúng.

---

## 18. Thứ tự thực hiện cho Codex

Không triển khai toàn bộ trong một diff khổng lồ. Thực hiện lần lượt.

### Phase 0 – Khảo sát và khóa contract

Mục tiêu:

- đọc lại code;
- xác nhận V19;
- xác nhận compatibility strategy;
- liệt kê file sẽ sửa;
- không sửa code.

Done khi:

- contract API fixed slot rõ ràng;
- quyết định fallback legacy rõ ràng;
- không còn câu hỏi kiến trúc.

### Phase 1 – Migration và domain

- tạo V19;
- entity/enum/repository;
- update Booking entity;
- migration tests.

Done khi backend compile và migration test pass.

### Phase 2 – Slot generation và owner backend

- preview;
- CRUD draft;
- validation;
- publish/deactivate;
- ownership;
- service tests.

Done khi owner integration tests pass.

### Phase 3 – Override và versioning

- override ngày;
- clone/version;
- conflict detection;
- test.

Done khi lịch ngày thường/cuối tuần và ngày đặc biệt hoạt động.

### Phase 4 – Availability

- resolution service;
- sửa availability response/service;
- trạng thái;
- legacy fallback;
- tests.

Done khi API trả đúng slot/giá/status.

### Phase 5 – Booking fixed-slot

- request/response;
- snapshot;
- concurrency;
- unique index handling;
- regression payment/event.

Done khi concurrent test pass và booking cũ vẫn đọc được.

### Phase 6 – Public search/detail price

- stadium min/max;
- filter/sort/date;
- tests.

Done khi không còn dependency bắt buộc vào hourly price cho field fixed-slot.

### Phase 7 – Frontend owner

- types/API/hooks;
- wizard;
- preview/editor;
- test;
- CSS.

Done khi owner tạo/publish plan từ UI.

### Phase 8 – Frontend customer

- availability grid;
- booking summary;
- submit slot ID;
- invalidation;
- tests.

Done khi khách đặt được ca mà không nhập giờ.

### Phase 9 – Regression và cleanup

- backend full tests;
- frontend tests/build;
- Playwright nếu môi trường cho phép;
- OpenAPI update;
- docs update;
- review diff;
- xóa dead code chỉ khi chắc chắn.

---

## 19. Prompt Codex theo phase

### Prompt Phase 0

```text
Đọc toàn bộ dự án hiện tại và file workflow này. Chỉ khảo sát, chưa sửa code. Xác nhận migration tiếp theo là V19, mô tả chính xác luồng pricing/availability/booking hiện tại, liệt kê các file sẽ sửa/tạo, chỉ ra dependency với stadium search, payment, notification và frontend. Chốt một compatibility strategy rõ ràng cho field_prices và booking cũ. Không reset hoặc ghi đè các thay đổi đang có trong working tree.
```

### Prompt Phase 1

```text
Thực hiện Phase 1 của workflow: migration V19, domain model, repository và mở rộng Booking theo fixed slot. Không làm controller/frontend. Cập nhật FreshDatabaseMigrationTests và các unit test domain cần thiết. Giữ nguyên migration V1–V18 và dữ liệu cũ. Chạy backend compile/test liên quan rồi báo cáo diff.
```

### Prompt Phase 2

```text
Thực hiện Phase 2: slot generation preview và owner backend CRUD/publish. Bám đúng package pricing hiện tại, dùng ownership/locking convention đang có. Bổ sung validation và integration test. Không làm frontend và không mở rộng ngoài workflow.
```

### Prompt Phase 3

```text
Thực hiện Phase 3: override theo ngày, clone plan và tạo version lịch tương lai. Không cho sửa cấu trúc lịch đã ảnh hưởng booking. Bổ sung conflict detection và test đầy đủ.
```

### Prompt Phase 4

```text
Thực hiện Phase 4: thay FieldAvailabilityService bằng resolution từ fixed slot, giữ endpoint hiện tại, trả đầy đủ status và áp dụng override. Thực hiện compatibility fallback đã chốt. Cập nhật test availability. Không làm booking create ở phase này.
```

### Prompt Phase 5

```text
Thực hiện Phase 5: tạo booking bằng slotTemplateId, backend tự lấy giờ/giá, lưu snapshot, giữ event/payment hiện tại, chống concurrent bằng field lock + overlap query + unique index. Cập nhật integration test, đặc biệt test 2 request cùng slot.
```

### Prompt Phase 6

```text
Thực hiện Phase 6: cập nhật StadiumService và PublicStadiumSearchRepository để min/max/filter/sort dùng fixed slot published và fallback legacy theo strategy. Cập nhật tests. Không thay đổi UI.
```

### Prompt Phase 7

```text
Thực hiện Phase 7: frontend OWNER quản lý lịch ca trên route /owner/pricing-hours. Giữ OperatingHoursForm, thay khu vực price rule bằng slot plan wizard. Tạo types/API/hooks/components, validation tiếng Việt, responsive CSS và tests. Không để TODO/placeholder.
```

### Prompt Phase 8

```text
Thực hiện Phase 8: frontend CUSTOMER hiển thị slot và status, chọn bằng slotTemplateId, summary giá/ca, submit fixed slot, xử lý conflict và React Query invalidation. Cập nhật tests và không gửi giá/start/end trong fixed mode.
```

### Prompt Phase 9

```text
Thực hiện Phase 9: review toàn bộ git diff của chức năng fixed slot. Không thêm tính năng mới. Chạy backend full tests, frontend tests và build; sửa regression về booking, payment, notification, public stadium price, owner permission, cache và migration. Cập nhật OpenAPI/docs. Báo cáo chính xác test nào chạy được hoặc không chạy được.
```

---

## 20. Lệnh kiểm tra

### Backend trên Windows PowerShell

```powershell
cd backend
.\mvnw.cmd test
```

Test chọn lọc trong quá trình làm:

```powershell
.\mvnw.cmd -Dtest=FreshDatabaseMigrationTests test
.\mvnw.cmd -Dtest=PricingIntegrationTests test
.\mvnw.cmd -Dtest=FieldAvailabilityIntegrationTests test
.\mvnw.cmd -Dtest=BookingIntegrationTests test
.\mvnw.cmd -Dtest=StadiumSearchIntegrationTests test
```

### Frontend

```powershell
cd frontend
npm test
npm run build
npm run test:e2e
```

Nếu `node_modules` trong ZIP được cài trên hệ điều hành khác, xóa và cài lại trước khi kết luận code lỗi:

```powershell
Remove-Item node_modules -Recurse -Force
npm ci
```

---

## 21. Checklist hoàn thành

### Database

- [x] V19 đúng số thứ tự.
- [x] Không sửa V1–V18.
- [x] Có 4 bảng fixed-slot.
- [x] Booking có snapshot fields.
- [x] Có partial unique index chống đặt trùng.
- [x] Migration fresh và upgrade đều pass.

### Backend owner

- [x] OWNER tạo draft.
- [x] Sinh preview đúng duration/break.
- [x] Chỉnh giá từng ca.
- [x] Bulk price.
- [x] Bật/tắt ca.
- [x] Publish validation đầy đủ.
- [x] Owner khác bị chặn.
- [x] Version tương lai không ảnh hưởng booking cũ.
- [x] Override hoạt động.

### Availability và booking

- [x] Trả slotTemplateId.
- [x] Trả status.
- [x] Giá trọn ca.
- [x] Backend không tin frontend.
- [x] Không đặt được blocked/booked slot.
- [x] Concurrent tạo tối đa một booking.
- [x] Cancel mở lại ca.
- [x] Booking cũ vẫn đọc được.
- [x] Payment vẫn dùng totalPrice đúng.

### Public stadium

- [x] Min/max fixed slot đúng.
- [x] Filter date đúng.
- [x] Sort price đúng.
- [x] Không tính draft/inactive.
- [x] Text giá không gây hiểu nhầm `/giờ`.

### Frontend owner

- [x] Wizard đầy đủ.
- [x] Validation tiếng Việt.
- [x] Preview và warning.
- [x] Price editor.
- [x] Publish/deactivate.
- [x] Responsive.
- [x] Test pass.

### Frontend customer

- [x] Hiển thị đủ status.
- [x] Chỉ AVAILABLE được chọn.
- [x] URL/selection dùng slot ID.
- [x] Payload không gửi giá.
- [x] Summary hiển thị giá/ca.
- [x] Conflict refetch.
- [x] Cache invalidation đúng.
- [x] Test pass.

### Chất lượng

- [x] Không có secret mới.
- [x] Không thêm `node_modules`, `dist`, `target`.
- [x] Không reset thay đổi không liên quan.
- [x] Không còn TODO/placeholder.
- [x] OpenAPI khớp code.
- [x] Git diff đã review.

---

## 22. Tiêu chí nghiệm thu cuối cùng

Chức năng chỉ hoàn thành khi:

1. Mỗi field có thể dùng duration khác field khác.
2. Một plan đảm bảo duration đồng nhất.
3. Hệ thống tự sinh đúng ca.
4. Chủ sân chỉnh được giá trọn từng ca.
5. Có lịch ngày thường/cuối tuần khác nhau.
6. Có hiệu lực theo thời gian và version mới.
7. Có khóa/đổi giá theo ngày cụ thể.
8. Khách chỉ chọn ca có sẵn.
9. Backend tự xác định giờ và giá.
10. Không thể đặt trùng ca.
11. Booking cũ không bị thay đổi.
12. Public stadium hiển thị giá fixed slot chính xác.
13. Payment, notification và owner booking không regression.
14. Backend test, frontend test và build thành công.

---

## 23. Mức suy nghĩ Codex nên dùng

Khuyến nghị:

```text
GPT-5.6 Sol — Extra High
```

Dùng `Extra High` cho Phase 0–8 vì thay đổi đi qua migration, JPA, concurrency, native SQL, REST contract, React Query và nhiều màn hình.

Lượt review cuối dùng mức cao nhất có sẵn, ví dụ `Max`, để kiểm tra:

- migration upgrade;
- race condition;
- owner permission;
- plan conflict;
- booking snapshot;
- public search SQL;
- payment regression;
- frontend/backend contract;
- cache invalidation;
- test coverage.

Không yêu cầu Codex làm tất cả phase trong một lượt. Mỗi phase nên là một lượt riêng và review diff trước khi tiếp tục.

---

## 24. Checklist cleanup cơ chế giá theo giờ

### Inventory và khóa legacy

- [x] Tìm toàn repository các reference `FieldPrice`, `pricePerHour`,
  `BookingPricingService`, API và UI giá theo giờ.
- [x] Xác minh payment/refund dùng snapshot `booking.totalPrice`.
- [x] Xác minh owner/admin/history dùng snapshot thời gian và giá.
- [x] Create booking chỉ nhận `fieldId`, `bookingDate`, `slotTemplateId` và
  thông tin liên hệ.
- [x] Availability không fallback sang ca một giờ hoặc `field_prices`.

### Backend

- [x] Xóa controller, DTO, entity, repository và service giá theo giờ.
- [x] Thay mixed pricing service bằng `FixedSlotBookingResolver`.
- [x] Public stadium min/max/filter/sort chỉ dùng ca fixed đã publish.
- [x] Xóa security matcher và OpenAPI path của API giá theo giờ.
- [x] Giữ snapshot và nullable compatibility cho booking lịch sử.

### Frontend

- [x] Xóa `PriceRuleForm`, `PriceRuleList`, `OverlapWarning`.
- [x] Xóa API/hook/type/validation giá theo giờ.
- [x] Route owner chuyển sang `/owner/schedules`.
- [x] Customer chỉ chọn ca và gửi `slotTemplateId`.
- [x] Giữ giờ và giá snapshot trong màn hình lịch sử/owner/admin.

### Database và hồi quy

- [x] Không sửa migration V1–V18.
- [x] Không drop hoặc xóa dữ liệu `field_prices`.
- [x] Maven compile và full backend test pass.
- [x] Frontend type-check, unit/component test, build và E2E pass.
- [x] Payment, refund, notification, review, owner, admin, search và
  concurrency được kiểm tra hồi quy.
