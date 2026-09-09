# Decision Log của Football Booking

Trạng thái: `Proposed`, `Accepted`, `Rejected`, `Superseded`. Các quyết định ảnh hưởng tiền, trạng thái hoặc quyền phải được chủ dự án chấp thuận trước implementation phụ thuộc.

## Quyết định đã được Master Plan khóa

### DEC-000 Kiến trúc và thứ tự triển khai

- **Status:** Accepted theo Final Master Plan v1.0.
- **Date:** 2026-09-09.
- **Decision:** React; Spring Boot monolith; PostgreSQL là source of truth; Redis chỉ cache/temporary/realtime; Docker + Caddy. Không tự ý rewrite, microservices, queue, Kubernetes, cluster hoặc multi-region. Thứ tự Stage 0 → 7, rồi mới Scale.
- **Consequence:** mọi đề xuất scale lớn cần ADR với bottleneck đo được, benchmark, cost, migration và rollback.

### DEC-006 Business timezone

- **Status:** Accepted ở mức nguyên tắc; chi tiết implementation còn Proposed.
- **Decision:** lưu instant/audit bằng UTC/timestamptz; áp dụng business timezone Asia/Ho_Chi_Minh.
- **Open detail:** booking start/end nên persist canonical instant hay date/time + zone/version; cần chốt ở DEC-005.

## Quyết định cần chủ dự án chấp thuận

### DEC-001 Booking state machine

- **Status:** Proposed — BLOCKER Stage 1/2.
- **Context:** Master Plan yêu cầu `PENDING_PAYMENT -> CONFIRMED` khi payment verified, expiration, cancellation, completion và late callback to `NEEDS_REVIEW`. Code hiện thêm `PENDING_CONFIRMATION`, `REJECTED` và cho owner confirm.
- **Câu hỏi cần quyết định:**
  1. Với online payment, thanh toán thành công có xác nhận booking ngay hay vẫn cần owner confirm?
  2. Với cash/offline booking, trạng thái và guard nào cho phép confirm mà không có online payment?
  3. Owner có quyền `complete` thủ công hay system tự complete sau `endAt`; nếu cả hai thì guard/precedence là gì?
  4. Admin override `CONFIRMED` được phép trong tình huống nào và có cần dual approval không?
- **Đề xuất:** online paid tự `CONFIRMED`; cash/offline dùng payment method/source rõ và owner acknowledgement; system completion idempotent; mọi admin override có reason/audit/correlation.

### DEC-002 Payment and late callback state machine

- **Status:** Proposed — BLOCKER Stage 2.
- **Câu hỏi cần quyết định:**
  1. Chấp nhận tập trạng thái `CREATED, PENDING, PAID, FAILED, EXPIRED, PARTIALLY_REFUNDED, REFUNDED` không?
  2. Late paid sau booking expire/cancel có luôn vào booking `NEEDS_REVIEW`, hay có trường hợp auto-refund sau provider acknowledgement?
  3. Có lưu toàn bộ callback/IPN raw payload đã redacted và signature verification result để điều tra không; retention bao lâu?
- **Đề xuất:** persist immutable gateway event; late paid tạo review case và không reclaim slot; chỉ ghi `REFUNDED` sau provider success được verify.

### DEC-003 Money flow

- **Status:** Proposed — BLOCKER tuyệt đối cho tiền thật.
- **Câu hỏi cần quyết định:**
  1. Merchant of record là platform hay từng owner?
  2. Gateway chuyển tiền vào tài khoản platform hay trực tiếp owner?
  3. Ai chịu payment fee và fee có hoàn lại không?
  4. Platform thu commission theo phần trăm, số cố định hay chưa thu trong Pilot 0?
  5. Owner receivable được công nhận lúc `PAID`, `CONFIRMED`, `COMPLETED` hay sau cửa sổ khiếu nại?
  6. Settlement cho owner là thủ công hay tự động trong Pilot 0; chu kỳ và trạng thái nào?
  7. Khi refund, tiền lấy từ platform balance hay khấu trừ owner receivable/settlement đã trả?
  8. Currency chỉ VND và quy tắc làm tròn là gì?
- **Đề xuất tối thiểu nếu platform giữ tiền:** persist `grossAmount`, `paymentFee`, `platformFee`, `ownerReceivable`, `refundedAmount`, `settlementStatus`; ledger/attempt tách khỏi payment aggregate.

### DEC-004 Cancellation and refund policy

- **Status:** Proposed — BLOCKER Stage 2.
- **Câu hỏi cần quyết định:**
  1. User được hủy trước giờ đá bao lâu và nhận hoàn bao nhiêu phần trăm?
  2. Owner hủy/reject có phải hoàn 100% và có penalty/visibility consequence không?
  3. Manual block/field closure đụng booking đã confirmed xử lý thế nào?
  4. Cash booking hủy có tạo refund record hay chỉ cancellation record?
  5. Admin được miễn/đổi phí hủy trong trường hợp nào?
  6. Cutoff tính theo Asia/Ho_Chi_Minh và policy nào áp dụng nếu policy đổi sau lúc booking?
  7. No-show/dispute để ngoài Pilot 0 hoàn toàn hay cần một manual outcome có audit?
- **Đề xuất:** versioned policy snapshot trên booking; owner-caused cancellation hoàn 100%; admin exception bắt buộc reason; không hard-code trong controller/UI.

### DEC-005 Booking snapshot and canonical time

- **Status:** Proposed — BLOCKER Stage 1.
- **Câu hỏi cần quyết định:**
  1. Snapshot bắt buộc gồm tên stadium, field, địa chỉ đầy đủ, start/end, list price, discount, final amount và policy version có đúng không?
  2. Có cần snapshot phone/directions/field type không?
  3. Dữ liệu booking cũ backfill theo giá trị hiện tại hay đánh dấu unknown/source legacy?
  4. API canonical dùng UTC instant cộng business-zone display hay giữ local date/time cho public contract?
- **Đề xuất:** persist immutable snapshot tại create; lưu canonical `startAt/endAt` instant và business timezone/version; legacy unknown không được giả là historical truth.

### DEC-007 Gateway selection and merchant contract

- **Status:** Proposed — BLOCKER Stage 2.
- **Câu hỏi cần quyết định:** gateway đầu tiên cho Pilot 0 là VNPay, MoMo hay bank transfer; merchant sandbox/production account nào; callback URL và IP allowlist/certificate requirements nào?
- **Đề xuất:** chỉ một online gateway cho Pilot 0; bank transfer thủ công không được giả làm callback tự động; adapter theo official provider docs và sandbox certification.

### DEC-008 Pilot operating envelope

- **Status:** Proposed — BLOCKER Stage 4.
- **Câu hỏi cần quyết định:** khu vực, 3–5 sân, cohort user, support hours, on-call owner, stop thresholds, refund response time, RPO/RTO và kênh incident/status.
- **Đề xuất:** cohort nhỏ; dừng ngay khi double booking, duplicate charge, unexplained money mismatch hoặc restore vượt RTO.

## Những điều chưa được phép giả định

- Có trường `refund_reference` không đồng nghĩa gateway đã hoàn tiền.
- Owner confirm không tự động được xem là hợp lệ nếu chưa khóa cash/payment guard.
- Manual block không thay thế offline booking.
- Payment callback HMAC hiện tại không mặc nhiên đúng chuẩn gateway sẽ chọn.
- Backup script không đồng nghĩa restore gate đã đạt.
- Các decision Proposed không phải authorization để sửa schema hoặc business logic.
