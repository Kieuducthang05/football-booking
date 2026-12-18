# Đặt sân theo ca cố định

> Hướng triển khai bổ sung 2026-12-15: [kế hoạch demo BD-00..10](booking-demo-implementation-plan.md) hoàn thiện policy, create/cancel/expiry và completion với payment/refund MOCK. Những mục đó chưa được triển khai bởi việc cập nhật tài liệu này. Quy tắc fixed slot, authority backend và canonical occupancy vẫn giữ nguyên; chỉ mock tương tác provider theo DEC-012.

## Quy tắc tương thích

- Booking mới luôn yêu cầu plan `PUBLISHED` phù hợp ngày đặt và ca cố định.
- Không còn fallback runtime sang `field_prices` hoặc payload
  `startTime`/`endTime`. Nếu không có ca hợp lệ, API trả lỗi nghiệp vụ.
- Booking cũ giữ `pricingMode = HOURLY_LEGACY`; dữ liệu và tổng tiền cũ không
  bị tính lại.
- Booking ca cố định dùng `pricingMode = FIXED_SLOT` và lưu snapshot
  `slotTemplateId`, thời lượng, giá ca và `totalPrice`.
- Từ V26, booking mới còn lưu immutable authoritative `bookingPrice`,
  `grossAmount`, `currency = VND` với `financialSnapshotProvenance = NATIVE`.
  Các field cũ vẫn được giữ để backward compatibility.
- Cancellation-policy snapshot có storage riêng và provenance độc lập. S1-06
  không đoán/fabricate policy: production online create fail closed cho tới khi
  S2-05A cung cấp một policy hợp lệ; valid-policy path ghi snapshot `NATIVE`.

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

Với ca cố định, client tạo booking bằng request body dưới đây và header bắt buộc
`Idempotency-Key: <UUID>`:

```json
{
  "fieldId": 42,
  "bookingDate": "2026-08-01",
  "slotTemplateId": 123,
  "contactName": "Nguyễn Văn A",
  "contactPhone": "+84901234567"
}
```

Client không gửi giờ, giá hoặc status. Backend resolve lại plan/override, lấy
giá/giờ/status authoritative, rồi dùng `UnifiedOccupancyCommandService` để ghi
booking `PENDING_PAYMENT`, occupancy, source generation, history và event trong
cùng transaction. Payload tampering không thể override snapshot. Partial unique
exact-slot index và GiST active-range exclusion là lớp bảo vệ cuối cùng.

Idempotency được scope theo customer. First commit trả `201`; cùng key và cùng
normalized intent trả `200` với cùng booking; cùng key nhưng khác intent trả
`409 IDEMPOTENCY_KEY_REUSE_CONFLICT`. Thiếu/sai UUID trả stable `400`. Attempt
rollback không consume key, nên client phải reuse key sau timeout/network error.

Khi hủy booking, ca xuất hiện lại là `AVAILABLE`. Payment, notification và
owner booking tiếp tục dùng event booking hiện có. Payment creation dùng
authoritative `grossAmount`; nếu financial provenance là `LEGACY_UNKNOWN`, nó
fail closed với `BOOKING_FINANCIAL_SNAPSHOT_REQUIRES_REVIEW`.

## Immutable snapshot foundation (V26)

- Financial amounts dùng `NUMERIC(19,0)`, không float/double; currency hiện chỉ
  chấp nhận `VND`.
- Financial và cancellation-policy provenance là hai component độc lập với các
  giá trị `NATIVE`, `LEGACY_EXACT`, `LEGACY_DERIVED_EXACT`, `LEGACY_UNKNOWN`.
- Derived-exact snapshot bắt buộc lưu derivation rule/version để audit.
- Cancellation-policy payload dùng child table normalized cho ordered tiers,
  cutoff và refund percentage, kèm snapshot schema version và optional policy
  identity/version. Snapshot hoàn chỉnh có thể reconstruct qua read API.
- Snapshot columns không có application update path và được bảo vệ khỏi UPDATE
  bằng database trigger. Tier UPDATE cũng bị từ chối.
- S2-05A vẫn sở hữu authoritative policy persistence/configuration/versioning,
  tier validation và cancellation calculation. Tại cutover, task đó phải bắt
  buộc complete `NATIVE` policy snapshot cho mọi booking new-flow.

## Canonical time foundation (V27/V28)

- `bookingDate`, `startTime` và `endTime` vẫn tồn tại để tương thích, nhưng
  booking mới dùng immutable `startAt/endAt` (`Instant` ↔ PostgreSQL
  `TIMESTAMPTZ`) làm temporal source of truth.
- Backend resolve `bookingDate + slotTemplateId` trong
  `Asia/Ho_Chi_Minh`; client không gửi authoritative `startAt/endAt`. JVM hoặc
  database session timezone khác không làm thay đổi instant đã persist.
- Booking range dùng half-open interval `[startAt,endAt)`, vì vậy hai ca
  `18:00–19:00` và `19:00–20:00` là liền kề, không overlap. Thay đổi slot
  template sau creation không recompute lịch sử booking.
- Online booking ở trạng thái `PENDING_PAYMENT` ghi `expiresAt` đúng bằng
  authoritative `createdAt + 10 phút`; boundary hết hạn là `now >= expiresAt`.
  S1-00B chỉ cung cấp timestamp/boundary foundation, không tạo scheduler hoặc
  state transition/release job.
- `completedAt` và `cancelledAt` là instant thực tế của transition hiện có,
  không suy ra completion từ `endAt`. Service và history dùng cùng instant từ
  injected `Clock` để test deterministic.
- V27 chỉ backfill legacy range khi local date/time có đúng một HCM offset,
  range hợp lệ và start trước end. Gap, overlap lịch sử, thiếu hoặc invalid
  evidence giữ canonical range null với `LEGACY_UNKNOWN`; không đoán offset,
  slot hoặc fabricate timestamp. Legacy `PENDING_PAYMENT` có range canonical
  hợp lệ được backfill `expiresAt = createdAt + 10 phút`; unresolved row vẫn
  không nhận partial timestamp. Rule/version của derived-exact row được lưu để
  audit.
- V28 bảo vệ canonical start/end/provenance khỏi UPDATE và cho phép lifecycle
  timestamps chỉ chuyển từ null sang actual transition instant một lần. API
  expose additive ISO-8601 offset/UTC fields; local fields cũ vẫn readable.

## Occupancy persistence foundation (V29)

- `field_occupancy_days` định danh và hỗ trợ lock tuần tự theo
  `(fieldId, bookingDate)`. `field_slot_occupancies` lưu canonical field/date,
  optional plan/template, immutable `startAt/endAt`, generated half-open
  `TSTZRANGE`, source identity, actor/correlation và one-way release history.
- Six source types được biểu diễn: online booking, offline booking, owner block,
  closure, legacy booking và legacy quarantine. Source/occupancy UUID được
  preallocate để domain row và ledger row có thể tham chiếu nhau trong cùng
  transaction.
- Composite foreign keys bắt buộc plan/template thuộc đúng field. Nullable
  composite occupancy references trên booking/override là expand-compatible;
  khi được gắn, `MATCH FULL`, unique reference và deferred commit-time triggers
  từ chối partial/orphan/source mismatch hoặc active/inactive lifecycle drift.
- V29 tạo durable legacy quarantine case/mapping nhưng không fabricate hoặc
  backfill historical occupancy. S1-02 sở hữu preflight/protective backfill.
- Production booking/override write paths chưa chuyển sang ledger. Active
  exact-slot partial unique và GiST range exclusion chưa được bật; S1-03 sở hữu
  hai final conflict guards sau S1-02.

## Dữ liệu giá legacy

Bảng `field_prices` và migration V7 vẫn được giữ nguyên để bảo toàn dữ liệu,
khả năng rollback và lịch sử triển khai. Không còn code runtime đọc bảng này.
Chưa được drop bảng trong đợt dọn mã nguồn.

V26 chỉ copy `total_price` lịch sử khi đó là whole-VND, non-negative evidence
trực tiếp và gắn `LEGACY_EXACT`; không đọc current `field_prices`. Row không đủ
evidence vẫn đọc được qua legacy columns nhưng financial snapshot là
`LEGACY_UNKNOWN`. Historical cancellation policy không được backfill từ current
configuration/default.

Chỉ xem xét drop trong một nhiệm vụ database riêng sau khi đã audit production,
xác nhận mọi booking cũ có snapshot đầy đủ, xác nhận reporting không truy vấn
bảng, có backup/restore test và hoàn tất kế hoạch rollback.

## Mã lỗi cần xử lý

- `SLOT_ALREADY_BOOKED`: ca vừa được người khác đặt; refetch availability.
- `SLOT_NOT_AVAILABLE`: ca bị khóa, đóng hoặc bảo trì.
- `FIELD_NOT_AVAILABLE`: sân/cụm sân không hoạt động.
- `SLOT_PLAN_CONFLICT`: plan publish bị trùng hiệu lực.
- `SLOT_PLAN_OUTSIDE_OPERATING_HOURS`: ca nằm ngoài giờ hoạt động.
