# Decision Log của Football Booking

**Quyết định hiện hành ngày 23/12/2026** — [DEC-013](#dec-013) ghi nhận Q1–Q11 đã được chủ dự án chốt. Các mục DEC-001 đến DEC-009 bên dưới đã tích hợp phần thay đổi tương ứng. DEC-012 tiếp tục điều chỉnh riêng phạm vi demo.

### DEC-012 Hoàn thiện booking trước, dùng thanh toán mock cho báo cáo

Phạm vi được duyệt ngày 15/12/2026. [BD-10](docs/evidence/bd-10/README.md) đạt DEMO_READY trên PostgreSQL với chính sách, lịch và quyền thực thi qua backend. Chỉ mô phỏng giao tiếp thu và hoàn trong demo có nhãn MOCK, profile, cờ và DB riêng. Ngoại lệ DEC-007 về mock và thứ tự làm phần dùng chung chỉ áp dụng cho demo. Cấm giả chứng cứ VNPay, bỏ qua kiểm tra hoặc dùng kết quả này để đóng [các việc production](docs/booking-demo-deferred-work.md).

Các quyết định Stage 0 và S0-14/15/16 tiếp tục áp dụng ngoài những điểm đã cập nhật theo DEC-013. Các trạng thái cũ `PAID_OFFLINE`, refund `FAILED` và `NONE` lưu trong DB, cùng luồng mới qua `PENDING_CONFIRMATION/REJECTED`, vẫn bị loại bỏ.

Trạng thái: `Proposed`, `Accepted`, `Rejected`, `Superseded`. Các quyết định ảnh hưởng tiền, trạng thái hoặc quyền phải được chủ dự án chấp thuận trước implementation phụ thuộc.

## Quyết định đã được Master Plan khóa

### DEC-000 Kiến trúc và thứ tự triển khai

- **Status:** Accepted theo Final Master Plan v1.0.
- **Date:** 2026-09-09.
- **Decision:** React; Spring Boot monolith; PostgreSQL là source of truth; Redis chỉ cache/temporary/realtime; Docker + Caddy. Không tự ý rewrite, microservices, queue, Kubernetes, cluster hoặc multi-region. Thứ tự Stage 0 → 7, rồi mới Scale.
- **Consequence:** mọi đề xuất scale lớn cần ADR với bottleneck đo được, benchmark, cost, migration và rollback.

### DEC-006 Business timezone

- **Status:** Accepted; canonical persistence được khóa bởi S0-16 ngày 2026-09-12.
- **Decision:** business timezone Pilot 0 là `Asia/Ho_Chi_Minh`. Booking date, fixed slot, cancellation cutoff, completion, closure và settlement business timing đều được diễn giải trong zone này; frontend/browser timezone không authoritative.
- **Persistence:** canonical instant/audit time dùng backend `Instant` hoặc tương đương và PostgreSQL `TIMESTAMPTZ`; API trả ISO-8601 có offset/UTC rõ ràng.

## Quyết định đã được chủ dự án chấp thuận ngày 2026-09-10

### DEC-001 Booking state machine

- **Status:** Accepted.
- **Context:** Master Plan yêu cầu `PENDING_PAYMENT -> CONFIRMED` khi payment verified, expiration, cancellation, completion và late callback to `NEEDS_REVIEW`. Code hiện thêm `PENDING_CONFIRMATION`, `REJECTED` và cho owner confirm.
- **Decision:** thanh toán online được gateway xác nhận thành công chỉ tự động chuyển đơn đang chờ còn hạn và có lịch hợp lệ sang `CONFIRMED`, không chờ owner xác nhận.
- **Decision bổ sung ngày 2026-09-10:** system tự chuyển booking sang `COMPLETED` sau khi thời gian booking kết thúc. Chỉ với booking offline/cash do Owner tạo, Owner được đánh dấu `COMPLETED` thủ công sau khi booking đã diễn ra.
- **Q9 · Xử lý sự cố** — Admin chỉ dùng lệnh nghiệp vụ được phân quyền, xem trước, có lý do và lưu vết. Can thiệp tiền thủ công cần người khác duyệt. Không cho phép tự gán trạng thái đã thu hoặc đã hoàn, thay số tiền, chiếm lại lịch hoặc xóa lịch sử.
- **Decision Package khóa cuối:** booking online mới tạo `PENDING_PAYMENT`; payment verified còn hạn và lịch hợp lệ chuyển `CONFIRMED`; đến hạn giữ mà chưa có kết quả thu phù hợp chuyển `EXPIRED`; customer có thể hủy `PENDING_PAYMENT` chưa paid hoặc hủy `CONFIRMED` theo policy snapshot; Owner có thể hủy booking `CONFIRMED` thuộc sân của mình và phải refund 100% nếu đã paid. Booking offline do Owner tạo đi thẳng `CONFIRMED`.
- **Completion clarification S0-16:** `CONFIRMED -> COMPLETED` khi `now >= endAt` và booking vẫn `CONFIRMED`; không được complete trước `endAt`. Online và offline/cash đều được system auto-complete; Owner chỉ được manual complete offline/cash sau `endAt`. `completedAt` là thời điểm transition commit, không phải mặc định bằng `endAt`. Payment `UNPAID/NEEDS_REVIEW`, unresolved refund, financial recovery hoặc support dispute không chặn completion; chúng chuyển/giữ settlement ở `BLOCKED` đến khi resolve và không cho `AVAILABLE_FOR_PAYOUT`.
- **Legacy:** `PENDING_CONFIRMATION` và `REJECTED` không dùng cho booking flow mới; chỉ giữ để đọc/xử lý legacy data cho đến migration riêng.
- **Consequence:** transition hiện tại từ payment success sang `PENDING_CONFIRMATION` phải được thay đổi ở Stage 2. Guard phải verify gateway, amount, reference và identity trước khi confirm. Completion job phải idempotent; manual completion phải kiểm tra source `CASH/OFFLINE` và thời điểm kết thúc. Admin recovery phải gọi cùng invariant/guard với command chuẩn, không được là setter trạng thái tự do.
- **Implementation evidence S2-02 — CLOSED 2026-09-23:** existing-booking status mutation đã gom vào `BookingTransitionService`; policy khóa exact pair, actor/source/identity, `expiresAt/startAt/endAt` boundary và persisted payment evidence (status/method/provider/reference/transaction/booking/amount). V36 ghi actor/source/reason/correlation, giữ legacy history không fabricated và enforce audit đầy đủ cho row mới. Generic payment callback không còn tự đổi booking; legacy Owner confirm/reject fail closed. Provider adapter/event, atomic paid-to-confirmed, scheduler, policy/refund và occupancy-release orchestration giữ nguyên ownership S2-02A/S2-03/S2-04/S2-05A/S2-07/S2-08.

### DEC-002 Payment and late callback state machine

- **Status:** Accepted; retention resolution được chốt ngày 2026-09-29.
- **Decision bổ sung ngày 2026-09-10, wording khóa cuối:** payment status chính thức là `UNPAID`, `PENDING`, `PAID`, `FAILED`, `NEEDS_REVIEW`. Refund là lifecycle riêng với status `REFUND_PENDING`, `REFUNDED`, `REFUND_FAILED`, `NEEDS_REVIEW`.
- **Q3 · Payment online** — Một nghĩa vụ thanh toán trên mỗi đơn mới, nhiều lần thử có định danh riêng, tối đa một lần đang mở. `UNPAID → PENDING` khi bắt đầu thanh toán. `PENDING → PAID` khi đã xác minh, `PENDING → FAILED` chỉ khi thất bại rõ ràng. Cho phép `FAILED → PENDING` trên cùng Payment qua lần thử mới nếu đơn còn hạn, đang chờ thanh toán và không có kết quả chưa rõ. Không gia hạn đơn. Timeout cần đối soát, bất thường chuyển `NEEDS_REVIEW`. Ghi lịch sử từng lần, xử lý trùng một lần, không hạ `PAID`.
- **Refund matrix khóa cuối:** tạo refund record tại `REFUND_PENDING` khi có refund intent; `REFUND_PENDING -> REFUNDED` chỉ sau xác nhận hoàn cuối cùng của cổng hoặc chủ sân xác nhận giao tiền mặt theo DEC-004; `REFUND_PENDING -> REFUND_FAILED` chỉ với failure rõ ràng/permanent; timeout/unknown/double-refund risk chuyển `NEEDS_REVIEW`; `REFUND_FAILED -> REFUND_PENDING` chỉ khi retryable và phải reconcile provider trước khi retry, reuse cùng refund intent/idempotency reference.
- **Booking cancel/expire không suy diễn payment outcome:** nếu booking `PENDING_PAYMENT -> CANCELLED` hoặc `PENDING_PAYMENT -> EXPIRED` khi payment đang `PENDING`, payment giữ `PENDING` cho đến callback/reconciliation. Attempt đó không còn được confirm/revive booking, không dùng cho normal flow và không được tạo attempt mới cho booking đã `CANCELLED/EXPIRED`.
- **Late callback khóa cuối:** late `PAID` chuyển payment `PENDING -> PAID`, giữ booking `CANCELLED/EXPIRED`, rồi tạo refund `REFUND_PENDING`; late `FAILED` chuyển payment `PENDING -> FAILED`, giữ booking và không tạo refund. Unknown outcome phải reconcile; kết quả vẫn unknown chuyển payment `NEEDS_REVIEW`. Duplicate/out-of-order callback idempotent; `PAID` không downgrade.
- **Q4 · Trần hoàn tiền** — `totalRefundedAmount + reservedRefundAmount <= originalPaidAmount`. Giữ tiền cho mọi nghĩa vụ hoàn còn mở ở `REFUND_PENDING`, `REFUND_FAILED` hoặc `NEEDS_REVIEW`. Mỗi nghĩa vụ tính một lần, kể cả khi thử lại. Đối soát trước khi gửi lại. Chỉ giải tỏa khi có bằng chứng và lịch sử. Kiểm tra trần dưới khóa thanh toán.
- **Decision:** late payment sau booking đã hết hạn hoặc bị hủy phải tự động gửi refund sau khi gateway xác nhận payment thành công. Booking không được chiếm lại slot. Chỉ chuyển sang `NEEDS_REVIEW` khi refund thất bại hoặc giao dịch có trạng thái bất thường.
- **Consequence:** payment và refund không dùng chung một status column/lifecycle. `REFUND_FAILED` không dùng chung tên `FAILED` của payment. `NONE` không được persist: khi chưa có refund intent thì không có refund record. Refund record chỉ được tạo khi có refund intent, bắt đầu ở `REFUND_PENDING`, và chỉ thành `REFUNDED` sau xác nhận hoàn cuối cùng của cổng hoặc xác nhận giao tiền mặt theo DEC-004. Payment offline/cash dùng `UNPAID` rồi `PAID`; provenance nằm ở field source/method riêng như `CASH`, `OFFLINE`, `VNPAY`, không encode trong status.
- **Retention resolution 2026-09-29:** normalized provider-event evidence được giữ cùng payment history. Redacted raw IPN payload chỉ phục vụ audit/reconciliation, được giữ đúng 180 ngày rồi xóa. Signing secret/credentials không được persist hoặc log.
- **Implementation evidence S2-01 — CLOSED 2026-09-20:** V35 và payment/refund domain đã tách persistence theo đúng hai tập status, tạo refund intent ở `REFUND_PENDING`, yêu cầu acknowledgement/evidence trước `REFUNDED`, giữ method/provider riêng và dùng optimistic version. Legacy `REFUNDED/CANCELLED` được chuyển fail closed, giữ evidence cũ nhưng không suy diễn provider success. Expand/migrate/contract boundary và phần còn lại của S2-02A/S2-05 được ghi tại `docs/payment-refund-persistence.md`.

### DEC-003 Money flow

- **Status:** Accepted cho Pilot 0; S0-15 và clarification package đã khóa settlement/payout arithmetic, lifecycle và concurrency boundary.
- **Quyết định** — Football Booking thu hộ tiền online. Pilot 0 chưa thu hoa hồng, nền tảng chịu phí cổng. `PAID` hoặc `CONFIRMED` riêng lẻ chưa đủ để chi. Áp dụng mốc giữ 24 giờ của từng đơn trước khi tổng hợp theo tuần. Tiền mặt do chủ sân trực tiếp thu và hoàn, không đưa vào lệnh chi.
- **Currency/arithmetic:** canonical currency là VND; mọi amount lưu/tính bằng integer VND, không dùng float/double; percentage dùng `HALF_UP` về 1 VND. Backend authoritative cho amount. `grossAmount = booking price`; `platformFee = 0` trong Pilot 0; gateway fee là platform expense, không cộng cho customer và không trừ owner receivable.
- **Receivable/refund reserve:** refund obligation làm giảm khả năng payout ngay khi được tạo. `reservedRefundAmount` là tổng refund ở `REFUND_PENDING`, `REFUND_FAILED`, refund `NEEDS_REVIEW`. `availableOwnerReceivable = originalPaidAmount - totalRefundedAmount - reservedRefundAmount - platformFee`; chuyển reserved sang `REFUNDED` không deduct hai lần. Chỉ recovery hợp lệ có reason/audit mới release obligation.
- **Settlement anchor/hold:** hold 24 giờ. Booking `COMPLETED` dùng canonical `completedAt`; customer-cancelled còn positive receivable dùng original `endAt`; owner-cancelled với entitlement 0 không payout. Eligibility là thời điểm muộn hơn giữa anchor + 24h và lúc mọi financial/recovery blocker được resolve. Blocker gồm refund pending/failed/review, payment review, financial recovery và reconciliation. Blocker không reset hold; blocker mới trước dispatch revoke availability.
- **Settlement statuses:** `PENDING`, `HOLDING`, `AVAILABLE_FOR_PAYOUT`, `IN_PAYOUT`, `BLOCKED`, `SETTLED`, `NO_PAYOUT`. `SETTLED` không rollback cho refund sau payout; dùng adjustment ledger.
- **Payout item statuses:** `CREATED`, `PROCESSING`, `PAID`, `FAILED`, `NEEDS_REVIEW`, `VOIDED`. Trước `PROCESSING` phải lock/re-read/recompute. Sau dispatch, amount/allocation/idempotency reference immutable. `FAILED` là terminal cho item; retry phải release allocation, recompute và tạo item mới. Unknown outcome vào `NEEDS_REVIEW` và không retry trước reconcile. Partial batch success được phép, item độc lập.
- **Q7 · Điều chỉnh sau chi trả** — `RESERVED` và `NEEDS_REVIEW` tạm giữ tối đa phần liên quan của đúng chủ sân. Chi phần còn khả dụng. `FINALIZED` dùng số đã giữ để bù nghĩa vụ một lần, chỉ trừ thêm phần thiếu. `RELEASED` trả phần giữ về nguồn chi. Giải tỏa phần dư khi xác nhận một phần. Mọi thay đổi có bản ghi đối ứng, giữ lịch sử bất biến.
- **Sổ điều chỉnh** — Theo dõi riêng số đã giữ, đã khấu trừ, đã giải tỏa và còn thiếu theo từng điều chỉnh, liên kết với nguồn tiền và kỳ. Số đã giữ kỳ trước tiếp tục gắn với nghĩa vụ đó đến khi có kết quả. Không trừ lại số dư điều chỉnh tổng hợp sau khi đã phân bổ.
- **Post-payout refund:** tạo adjustment `RESERVED` khi refund intent thành `REFUND_PENDING`; amount bằng phần refund attributable cho Owner nhưng không vượt phần đã payout. Khi refund `REFUNDED` thì adjustment `FINALIZED`; obligation bị hủy thì `RELEASED`; failed/review vẫn reserved. Adjustment chỉ offset đúng Owner; negative balance carry forward, không auto-debit Owner trong Pilot 0; account closure/unrecoverable case vào review. Mỗi refund/Owner/booking tối đa một adjustment.
- **Q7 · Tính số chi** — `G` là số dư đủ điều kiện chưa phân bổ, gồm các khoản đã giải tỏa, loại tiền mặt, phần đã chi, đang gửi và đang giữ. `D` là nghĩa vụ đã xác nhận chưa được bù. `H` là phần còn thiếu cần giữ cho nghĩa vụ chưa rõ. Trừ `min(G,D)`, sau đó tạm giữ `min(max(0,G-D),H)`. Số có thể chuyển là `max(0,G-D-H)`. Chuyển phần thiếu sang kỳ sau. Không đánh dấu đã thanh toán toàn bộ nếu còn khoản giữ.
- **Allocation/race:** payout claim serialize theo Owner; settlements FIFO `eligibleAt,id`, finalized adjustments FIFO `finalizedAt/createdAt,id`; allocations persist immutable/unique. Refund commit trước payout `PROCESSING` được reserve và revoke/recompute payout. Sau `PROCESSING`, refund dùng post-payout adjustment. Một settlement chỉ thuộc tối đa một active payout item; một finalized adjustment amount chỉ offset một lần. Việc giữ, khấu trừ và giải tỏa được quản lý theo từng phần của số tiền. Không gắn cùng một phần tiền với hai lệnh đang mở.
- **Consequence:** cần ledger riêng cho settlement, payout item/allocation, owner adjustment/allocation và immutable audit/correlation. Không suy luận payout từ booking/payment status và không mutate historical `SETTLED/PAID` records. Q8 quy định hệ thống tự quyết toán hằng tuần theo giờ Việt Nam, một bảng cho mỗi chủ sân và kỳ. Chạy lại không nhân bản. Trong Pilot, người lập và người duyệt khác nhau, chuyển khoản thủ công và đối soát ngân hàng trước khi ghi đã chi. Ngày, giờ chốt tuần là cấu hình vận hành chưa ấn định.

### DEC-004 Cancellation and refund policy

- **Status:** Accepted; S0-14 và final clarification đã khóa tier validation, selection, refund calculation và timing boundary.
- **Q5 · Hủy đơn** — Chủ sân cấu hình mốc và tỷ lệ hoàn. Đơn online và tại quầy giữ nguyên chính sách lúc đặt. Khách xem số đã thu, tỷ lệ, số tiền giữ lại và số sẽ hoàn trước khi hủy. Tính lại khi ghi, nếu quyền lợi thay đổi thì yêu cầu xác nhận lại. Chủ sân hủy trước giờ đá hoàn 100% khoản đã thu.
- **Customer boundary và selection:** backend tính `remainingTime = startAt - cancellationRequestedAt`. Boundary inclusive: tier match khi `remainingTime >= cutoff`; chọn cutoff lớn nhất thỏa điều kiện. Customer chỉ được normal cancel trước `startAt`; booking chuyển `CANCELLED` và release slot kể cả refund 0%. Từ `startAt` phải qua support/dispute/recovery.
- **Policy validity:** mọi policy bắt buộc có tier cutoff `0`; cutoff không âm và duy nhất; refund percentage trong `0..100`; normalize/sort cutoff giảm dần; refund percentage monotonic, hủy sớm không được hoàn thấp hơn hủy muộn. Stadium thiếu policy hợp lệ không nhận online booking mới; không dùng default policy.
- **Owner cancellation:** trước `startAt`, Owner của sân được `CONFIRMED -> CANCELLED`; nếu customer đã `PAID` thì refund 100%. Từ `startAt`, kể cả sau `endAt`, Owner không được normal cancel và phải dùng recovery/support có reason/audit.
- **Cash/offline refund:** tạo refund `REFUND_PENDING`; Owner là actor xác nhận đã giao tiền để chuyển `REFUNDED`; không đổi payment `PAID` về `UNPAID`. Lưu amount, source/method, actor, reason, timestamp; reference/note optional trong Pilot 0. Không auto-retry; dispute/không xác định chuyển `NEEDS_REVIEW`; không bắt buộc customer/admin acknowledgement hoặc chứng từ trong Pilot 0.
- **Q4 · Tính tiền hoàn** — `targetRefund = roundHalfUp(originalPaidAmount × applicableRefundPercentage / 100)` tính theo VND. `newRefundAmount = max(0, targetRefund - totalRefundedAmount - reservedRefundAmount)` theo DEC-002. Không tạo yêu cầu 0 đồng. Giữ trần trên toàn bộ các lần thử, không trừ tiền hai lần khi xác nhận hoàn.
- **Consequence:** policy phải versioned, thuộc stadium và snapshot trên booking; không đọc policy hiện hành cho booking cũ. Amount và eligibility chỉ do backend tính. Cutoff dùng canonical time/business timezone đã khóa tại DEC-006 và chi tiết persistence ở S0-16.

### DEC-005 Booking snapshot and canonical time

- **Status:** Accepted hoàn chỉnh; non-temporal snapshot và legacy provenance được project owner khóa ngày 2026-09-13, canonical time đã được khóa bởi S0-16 ngày 2026-09-12.
- **Mandatory authoritative snapshot cho booking mới:** persist immutable `bookingPrice/grossAmount`, `currency = VND` và `cancellationPolicySnapshot` chứa đúng policy identity/version nếu model có hỗ trợ, toàn bộ tiers, cutoff và refund percentage được áp dụng tại booking creation. Chỉ snapshot pricing component thực sự tồn tại trong Pilot 0, ví dụ platform fee/discount nếu domain có; không tạo charge mới.
- **References:** `stadiumId`, `fieldId`, `slotTemplateId`, `customerId`, `ownerId` tiếp tục là canonical references và không được duplicate thành snapshot semantics. `startAt/endAt` thuộc canonical temporal snapshot S0-16.
- **Presentation/audit snapshot:** `stadiumName`, `fieldName`, `slotLabel` có thể persist cho receipt/display nếu implementation design cần, nhưng không phải financial source of truth.
- **Immutability:** snapshot được freeze tại booking creation. Thay đổi stadium, field, slot template, price hoặc cancellation policy sau đó không được mutate booking cũ. Correction/recovery phải dùng explicit audited mechanism, không rewrite âm thầm.
- **Legacy provenance:** `NATIVE` = snapshot chính xác đã tồn tại từ creation; `LEGACY_EXACT` = backfill từ historical source chứng minh được giá trị tại thời điểm booking; `LEGACY_DERIVED_EXACT` = derive deterministic từ immutable historical data và bắt buộc ghi rule/version/provenance; `LEGACY_UNKNOWN` = thiếu historical evidence.
- **Legacy fail-closed:** cấm backfill price/policy/mutable fact từ current value. Record thiếu evidence phải giữ readable/auditable và đánh dấu `LEGACY_UNKNOWN`; operation financial/cancellation/recovery cần authoritative snapshot phải fail closed vào manual review/`NEEDS_REVIEW` theo domain. Booking mới sau migration không được thiếu mandatory snapshot.
- **Canonical booking time:** booking persist tối thiểu `startAt`, `endAt`, `createdAt`, `updatedAt`, cùng `expiresAt`, `completedAt`, `cancelledAt` khi applicable. `startAt/endAt/expiresAt` là absolute timestamps (`Instant`/equivalent, PostgreSQL `TIMESTAMPTZ`) và `startAt/endAt` là immutable booking snapshot.
- **Fixed-slot derivation:** request tạo booking mới chỉ gửi `fieldId`, business `bookingDate`, `slotTemplateId`. Backend load template, kết hợp local date/time trong `Asia/Ho_Chi_Minh`, chuyển thành canonical `startAt/endAt` rồi persist; frontend không gửi authoritative range. `bookingDate` vẫn là local business date và occupancy key là `field + bookingDate + slotTemplateId`.
- **Temporal semantics:** mọi range dùng half-open interval `[startAt,endAt)`. Online hold có `expiresAt = createdAt + 10 phút`; khi `now >= expiresAt` và chưa có `PAID` outcome phù hợp thì `PENDING_PAYMENT -> EXPIRED`. Cancellation dùng server `cancellationRequestedAt`; completion dùng canonical `endAt`. Backend dùng injectable authoritative `Clock`. Q2 cho chủ sân đặt điều kiện nhận đặt sát giờ và thời gian tối thiểu phải đặt trước. Thời hạn 10 phút do hệ thống ấn định cho toàn bộ luồng giữ sân và thanh toán. Chủ sân không thể cấu hình thời hạn này. Tải lại, thử thanh toán lại hoặc đổi quy tắc nhận đơn không đổi hạn đã cấp.
- **Closure/API:** full-day closure ngày D chặn mọi slot có `bookingDate = D`, tương đương `[startOfDay(D), startOfDay(D+1))` trong business zone; partial block tham chiếu slot template, không tạo arbitrary range. API trả ISO-8601 offset/UTC và frontend chỉ format presentation/countdown.
- **Legacy conversion:** legacy `booking_date + start_time + end_time` chỉ được resolve bằng `Asia/Ho_Chi_Minh` khi hợp lệ, deterministic và không đổi semantics. Migration không tự sửa, truncate, chọn slot/winner hoặc xóa dữ liệu bất thường.
- **Consequence:** migration/API phải biểu diễn provenance chính thức và phân biệt dữ liệu thiếu với snapshot thật; không được suy luận authority từ presentation snapshots.
- **Implementation sequencing clarification (project owner, 2026-09-13):** S1-00A là expand-compatible snapshot foundation và không chuyển cancellation-policy configuration/orchestration từ S2-05A sang Stage 1. Tại thời điểm đó nguồn chính sách chưa tồn tại nên, S1-00A cho phép `cancellationPolicySnapshot` vắng mặt và đánh dấu component policy là `LEGACY_UNKNOWN`; trạng thái này không phải policy hợp lệ và không được fabricate bằng default/current policy. BD-01 đã cung cấp nguồn này trên main. S2-05A kiểm chứng khi chuyển sang vận hành, mọi đơn mới phải có bản chụp đầy đủ và từ chối sân thiếu chính sách hợp lệ.
- **Component-specific provenance clarification (project owner, 2026-09-13):** provenance không phải booking-level aggregate. Persist tối thiểu `financialSnapshotProvenance` và `cancellationPolicySnapshotProvenance`, cùng derivation rule/version khi component là `LEGACY_DERIVED_EXACT`. Downstream operation kiểm tra component thực sự cần; policy unknown không làm mất exact financial evidence, và financial unknown không được dùng cho money operation.

### DEC-007 Gateway selection and merchant contract

- **Status:** Accepted cho lựa chọn provider; merchant credentials/contract vẫn là dependency triển khai.
- **Decision:** VNPay là payment gateway chính cho Pilot 0. Bank transfer là phương án dự phòng. MoMo chưa được ưu tiên ở giai đoạn đầu. Q1 yêu cầu thử toàn luồng qua VNPay Sandbox của merchant, bao gồm giao diện, backend, IPN và kết quả cuối trên DB. Giữ các kiểm thử từng thành phần. Return chỉ để hiển thị, xử lý nghiệp vụ dựa trên bằng chứng tin cậy.
- **Consequence:** Stage 2 chỉ xây adapter VNPay trước; bank transfer phải là luồng thủ công minh bạch và không giả làm callback gateway; không mở rộng abstraction cho MoMo khi chưa có requirement.
- **Merchant contract resolution 2026-09-29:** tích hợp theo merchant-approved VNPay Sandbox contract. Contract/version, TmnCode, Payment URL, registered Return/IPN URL và exact success codes lấy từ secure merchant configuration; merchant contract override public examples nếu khác. TmnCode/hash secret không hardcode hoặc commit. Sandbox contract test là closure gate của S2-02A.
- **Development/release gate clarification — Accepted by project owner 2026-10-07:** được triển khai và kiểm thử S2-03 bằng synthetic signed VNPay observations/mock fixtures trên S2-02A foundation đã có local PostgreSQL evidence. Dependency để bắt đầu S2-03 là S2-02 CLOSED + S2-02A local foundation PASS; không cần chờ merchant Sandbox execution. S2-02A vẫn IMPLEMENTED; CLOSURE BLOCKED và chỉ được CLOSED sau merchant-approved Sandbox contract test. Sandbox execution được giữ là gate bắt buộc trước bật thanh toán thực tế hoặc Pilot 0 và phải được kiểm tra lại tại S3-02 release gate. Local S2-03 implementation/test completion không chứng minh gateway thật hoặc mở release gate. Mock/synthetic credentials chỉ dùng trong isolated test fixtures; production vẫn dùng secure merchant configuration, full signature/merchant/reference/relation/currency/amount checks và PostgreSQL idempotency authority. Quyết định này không mở runtime mock-success endpoint, không bypass policy/occupancy guard và không đổi dependency của các task khác nếu chưa được chốt riêng.
- **Identity resolution 2026-09-29:** một Payment có nhiều immutable PaymentAttempt; mỗi attempt có immutable attemptId/TxnRef. TxnRef không phải event ID. Khi provider không có unique event ID, exact duplicate dùng deterministic SHA-256 của canonical signed payload và PostgreSQL là idempotency authority. Mọi observation khác cùng TxnRef vẫn được giữ; `PAID` không bị downgrade.

### S2-03 implementation details — 2026-10-07

These technical details implement accepted DEC-001/002/005/007/010 and the DEC-007 local-development exception; they are not new financial/business policy. IPN evidence ingestion commits before one atomic business transaction. Persisted event UUID is the only orchestration input; the existing adapter remains the sole signature/trust boundary. Combined locks are day guard → booking → payment → occupancy → event. V38 adds APPLIED/ALREADY_APPLIED, completion correlation/time, technical failure-attempt metadata and an immutable unique payment/booking/provider-charge completion ledger, without fabricated historical effects. Exact duplicates retry pending effects; distinct same-charge observations remain separate evidence and finalize with the original applied-event identity. The existing transition guard and synchronous persisted effects share the business transaction. A small scheduled worker replays only durable verified pending evidence, with explicit failure acknowledgment/audit. Terminal/split/missing occupancy and different-charge conditions remain fail closed under downstream ownership. S2-02A Sandbox closure and all real-payment/Pilot gates remain unchanged. Contract and verification map: `docs/atomic-paid-to-confirmed.md`.

### DEC-009 Offline and cash booking payment semantics

- **Status:** Accepted; tên `PAID_OFFLINE` bị loại bỏ và được supersede bởi tập status trong DEC-002.
- **Decision:** chỉ Owner được tạo offline/cash booking. Booking này không đi qua payment gateway. Payment source/method phải lưu provenance ở field riêng, ví dụ `CASH`, `OFFLINE`, `VNPAY`; payment status là `UNPAID` cho đến khi Owner xác nhận đã thu tiền, sau đó là `PAID`.
- **Consequence:** Customer không được tạo offline/cash booking hoặc tự chọn flow cash để đổi booking state. Owner mark-paid cần permission, object ownership, idempotency, actor, timestamp, reason/reference và audit. Source/method phải phân biệt offline `PAID` với gateway `PAID`. Q6 yêu cầu báo cáo thu và hoàn tại quầy có lưu vết riêng, không sinh khoản nền tảng chi trả cho chủ sân.

### DEC-010 Unified occupancy invariant

- **Status:** Accepted ngày 2026-09-10; PostgreSQL design S0-13 accepted ngày 2026-09-12.
- **Decision:** hệ thống mới chỉ cho fixed slot; không nhận arbitrary `startTime/endTime` từ frontend. Occupancy key là `field + booking_date + slot`. Online booking `PENDING_PAYMENT/CONFIRMED`, offline booking `CONFIRMED`, active owner block và active closure chiếm slot; legacy `PENDING_CONFIRMATION` chỉ chiếm slot trong thời gian tương thích. `CANCELLED`, `EXPIRED`, `REJECTED`, `COMPLETED` không chiếm slot.
- **Consequence:** mỗi occupancy key chỉ có tối đa một active record. Full-day closure chặn toàn bộ fixed slot của field trong ngày; partial closure/block chỉ chặn slot được chọn. Availability, create/update/cancel/release và recovery phải dùng cùng model. Redis/frontend/application pre-check chỉ hỗ trợ; PostgreSQL constraint là lớp bảo vệ cuối cùng.
- **Legacy migration:** không tự xóa/sửa/truncate/chọn winner. Record map chính xác, không conflict mới được migrate theo rule rõ; record không map hoặc overlap phải được report và đưa manual review trước khi bật invariant.
- **S1-03 readiness gate clarification (project owner, 2026-09-16):** `s1_03_ready = true` là precondition bắt buộc trên từng database/environment thực tế trước khi cài `ux_field_slot_occupancies_active_slot` hoặc `ex_field_slot_occupancies_active_range`. Nếu false hoặc thiếu readiness evidence, activation phải dừng trước enforcement DDL; không auto-resolve quarantine, chọn legacy winner, delete/truncate/remap/release record hoặc đánh dấu resolved thiếu evidence. Flyway/PostgreSQL activation phải transactional để failure giữ nguyên schema hợp lệ trước đó, không để constraint/extension được cài một phần. Tuple `3:3:3:false` chỉ là fixture âm có chủ đích; không phải bằng chứng production đang có ba case. Mỗi target production phải được đánh giá độc lập trước activation.
- **Legacy occupancy protection S0-16:** legacy active status gồm tối thiểu `PENDING_PAYMENT`, legacy `PENDING_CONFIRMATION`, `CONFIRMED`; `CANCELLED`, `EXPIRED`, `REJECTED`, `COMPLETED` không giữ sân. Khi range xác định được, mọi fixed slot thỏa `slotStart < legacyEnd AND slotEnd > legacyStart` phải bị chặn theo `[start,end)` dù record không map 1:1 với template. Khi range không map sạch, tiếp tục protective occupancy và manual review. Khi không xác định được range an toàn, fail closed: chặn toàn bộ `field + bookingDate`; nếu cả date/phạm vi không xác định, phải hoàn tất P0 migration/recovery review trước khi enable fixed-slot flow cho phạm vi liên quan.
- **Canonical PostgreSQL design S0-13:** chọn occupancy ledger chung có lifecycle/history thay vì constraint phân tán ở các domain tables. Mọi online/offline booking, block, closure và legacy protection claim vào `field_slot_occupancies`; release dùng `released_at` và không delete history. Partial unique constraint trên active `(field_id, booking_date, slot_template_id)` enforce exact key; GiST exclusion trên active `(field_id, tstzrange(start_at,end_at,'[)'))` enforce stronger cross-source range invariant, full-day closure và legacy range. Domain detail bắt buộc tham chiếu occupancy; deferred DB validation bảo đảm domain active/inactive state không lệch lifecycle occupancy.
- **Lock/error contract S0-13:** mọi write lock guard `(field_id,booking_date)` theo thứ tự tăng, rồi booking/domain rows, payment/refund khi applicable, rồi occupancy row; re-read sau lock và domain transition + reserve/release cùng transaction. PostgreSQL constraint names/SQLSTATE `23505`/`23P01` được map có chọn lọc thành `SLOT_OCCUPANCY_CONFLICT` HTTP 409; không parse message hoặc blind retry.
- **S1-04 source-history clarification (project owner, 2026-09-16):** replace/update không tạo booking/override business identity mới. Cùng một aggregate giữ stable source identity và có thể sở hữu nhiều occupancy generation. Aggregate trỏ tới generation current; mọi generation trước vẫn được link bất biến tới cùng aggregate, phải ở trạng thái released và không được rewrite/delete. Replacement atomically release generation cũ, tạo/link generation mới và đổi current reference; conflict rollback giữ generation cũ active/current. Quyết định này cho phép additive migration tối thiểu dù backlog ban đầu dự kiến không có migration, vì single current FK của V29 không đủ biểu diễn lịch sử nhiều generation.
- **S1-07 override retirement clarification (project owner, 2026-09-18):** owner block/closure dùng tombstone `deleted_at`, không dùng `AVAILABLE` làm trạng thái xóa và không hard-delete aggregate/history. Active list và business-key uniqueness chỉ xét `deleted_at IS NULL`; recreate sau delete tạo override/source identity mới. DELETE của đúng owner idempotent `204`, release current generation đúng một lần trong cùng unified transaction; UPDATE tombstone bị từ chối và không được resurrect. V34 là migration additive tối thiểu để giữ V32 `ON DELETE RESTRICT`/append-only generation history.
- **Design reference:** `docs/occupancy-postgresql-design.md` là source of truth chi tiết cho matrix, schema shape, migration quarantine, availability query và downstream PostgreSQL test matrix.

### DEC-011 Online booking create idempotency

- **Status:** Accepted bởi project owner ngày 2026-09-17 cho S1-06.
- **Command identity:** production `POST /api/bookings` bắt buộc header `Idempotency-Key` là UUID canonical. `X-Request-ID` chỉ dùng logging/tracing và không phải command identity. Client tạo key mới cho mỗi logical create command và reuse đúng key đó khi retry; key không được derive từ field/date/template hoặc UI state mutable.
- **Uniqueness:** `(authenticated customer, ONLINE_BOOKING_CREATE, Idempotency-Key)`; với booking-specific persistence, `(customer_id, create_command_key)` là representation được chấp thuận. Cùng UUID của customer khác không được replay hoặc lộ booking của nhau.
- **Replay:** first committed execution trả `201 Created`. Same customer + same key + same normalized client intent sau commit trả `200 OK` với canonical current `BookingResponse` của cùng booking, không tạo lại booking, occupancy, history/event hoặc snapshot. Rolled-back attempt không consume key.
- **Mismatch/error:** same customer + same key + different normalized intent trả `409 IDEMPOTENCY_KEY_REUSE_CONFLICT`. Missing key trả `400 IDEMPOTENCY_KEY_REQUIRED`; malformed/non-UUID key trả `400 INVALID_IDEMPOTENCY_KEY`.
- **Intent fingerprint:** persist deterministic fingerprint của normalized accepted `CreateBookingRequest` fields để phát hiện key reuse khác intent. Không include server-derived price/status/time/policy/availability. Fingerprint không phải identity; key mới với cùng business fields vẫn là command mới.
- **Persistence:** một additive S1-06 compatibility migration được authorise để thêm nullable legacy-compatible `create_command_key` và `create_command_fingerprint`, pair-consistency constraint và stable customer-scoped uniqueness. New S1-06 online bookings bắt buộc ghi cả hai; legacy rows được giữ `NULL/NULL`.
- **Occupancy correlation:** command key có thể làm S1-04 `correlationId`, nhưng không được overload thành `occupancyId` hoặc canonical domain `sourceId`.
- **Policy gate:** quyết định này không nới S0-14/S2-05A. Stadium thiếu authoritative valid cancellation policy vẫn fail closed; S1-06 không tạo default/fabricated policy hoặc implement S2-05A.

### DEC-008 Pilot operating envelope

- **Status — Accepted, 23/12/2026.** Q10 và Q11 đã chốt phạm vi và mục tiêu. Chưa phê duyệt mở Pilot.
- **Q10** — Nội bộ → Pilot ở một khu vực, từ 1 đến 3 sân và tối đa 50 tài khoản mời → mở rộng có kiểm soát → công khai sau nghiệm thu. Hỗ trợ 08:00–22:00, có người trực sự cố tiền và dữ liệu ngoài giờ. Đánh giá sau 7 ngày hoạt động. Dừng luồng liên quan nếu trùng lịch, thu, hoàn, chi hoặc lệch tiền chưa giải thích được. Tiếp tục tiếp nhận IPN và đối soát.
- **Q11** — Mục tiêu RPO của DB 15 phút, RTO dịch vụ 2 giờ. Sao lưu hằng ngày, lưu nhật ký liên tục và bản sao độc lập, diễn tập phục hồi và đối soát trước khi mở lại. Dừng mở mới khi không đạt mục tiêu khôi phục.

## Việc còn phải kiểm chứng trước khi vận hành

- **DEC-002:** retention đã resolved 2026-09-29; còn Pilot access/cleanup operational evidence.
- **DEC-007:** contract semantics đã resolved 2026-09-29; còn merchant-approved sandbox credentials/network execution evidence để đóng S2-02A và mở real-payment/Pilot release gate. Clarification 2026-10-07 cho phép S2-03 local implementation/test tiến hành trước gate này.
- **DEC-008** — Điền khu vực, danh sách sân, lịch trực và người phụ trách, kênh liên hệ, mốc chốt tuần, xác minh khả năng dừng và phục hồi. Các cấu hình và bằng chứng còn thiếu được ghi trong bản rà soát.

## Những điều chưa được phép giả định

- Có trường `refund_reference` không đồng nghĩa gateway đã hoàn tiền.
- Owner confirm không tự động được xem là hợp lệ nếu chưa khóa cash/payment guard.
- Manual block không thay thế offline booking.
- Deterministic VNPay fixture không thay thế merchant-approved Sandbox contract evidence.
- Backup script không đồng nghĩa restore gate đã đạt.
- Các decision Proposed không phải authorization để sửa schema hoặc business logic.

## S0-10 formal gate review — 2026-09-13

- **Historical result trước resolution/re-review:** GATE BLOCKED. Review không thay đổi hay tạo business decision mới.
- **Decision blocker tại thời điểm review:** DEC-005 khi đó chưa khóa danh sách snapshot phi thời gian và legacy provenance. Blocker này đã được đóng bởi resolution package ngay bên dưới.
- **Planning blockers:** cancellation policy implementation, official VNPay adapter foundation và canonical booking timestamp persistence chưa có task/AC/test ownership đầy đủ; offline booking dependency đang đi trước payment schema.
- **Quality blocker:** R-025 được xử lý theo disposition A cho formal gate; full backend suite phải xanh qua maintenance task có owner rõ trước re-review.
- **Reference:** `docs/s0-10-formal-gate-review.md`.

### S0-10 planning/decision blocker resolution — 2026-09-13

- **DEC-005:** blocker đã đóng bằng authoritative snapshot list, immutable semantics và legacy provenance/fail-closed policy ở trên.
- **Implementation ownership:** S1-00A = non-temporal snapshot; S1-00B = canonical timestamps; S2-02A = official VNPay foundation; S2-05A = cancellation policy/calculation/orchestration và customer object authorization.
- **Dependency:** S1-08 nay bắt buộc phụ thuộc S2-01; lifecycle timestamp consumers phụ thuộc S1-00B.
- **Quality prerequisite:** M0-01 sở hữu R-025 và yêu cầu full backend suite 160/160.
- **Gate state tại thời điểm resolution package:** planning/decision blockers đã resolved nhưng chưa tự re-open gate; M0-01 và formal re-review vẫn là prerequisites ở thời điểm ghi nhận này.

### S0-10 formal gate re-review — 2026-09-13

- **Result:** **GATE OPEN.** Đây là gate disposition dựa trên các decision đã accepted; không tạo hoặc thay đổi business decision.
- **Evidence:** M0-01 closed với backend 160/160; DEC-005 accepted hoàn chỉnh; A–O có implementation owner, AC, test layer và merge gate; dependency S2-01 → S1-08 cùng lifecycle consumers → S1-00B nhất quán; S0-13 không còn design-level occupancy bypass.
- **Authorization:** production implementation được phép bắt đầu theo backlog. Task đầu tiên là `S1-00A`; re-review không bắt đầu task này và không phải authorization cho Pilot 0.
- **Residual boundaries (updated 2026-09-29):** DEC-002 retention và DEC-007 contract semantics đã chốt; S2-02A PostgreSQL execution evidence đã PASS và chỉ còn merchant-approved Sandbox contract test trước closure. Tại mốc này DEC-008 còn chờ quyết định. Ngày 23/12/2026 đã chốt Q10–11, vẫn chờ bằng chứng vận hành trước Stage 4.
- **Reference:** `docs/s0-10-formal-gate-review.md`.

## DEC-013

**Chủ dự án đã chốt phương án production ngày 23/12/2026.** Bảng [Q1–Q11 và tiêu chí nghiệm thu](docs/production-srs.md#truy-vết) ghi chi tiết từng lựa chọn. Các thay đổi có hiệu lực ở cấp thiết kế, thay thế phần mâu thuẫn trong đề xuất trước ngày này. Giữ nguyên bằng chứng kiểm thử lịch sử và giới hạn demo DEC-012.

| Phạm vi | Quyết định | Nơi áp dụng |
|---|---|---|
| Q1 B · Q2 tùy chỉnh · Q3 A | Kiểm thử toàn luồng VNPay. Chủ sân cấu hình nhận đặt trước, hệ thống giữ đúng 10 phút cho đơn online. Một Payment có nhiều lần thử. | DEC-007, DEC-005, DEC-002 |
| Q4 A · Q5 A và bổ sung · Q6 đồng ý | Giữ phần tiền còn nghĩa vụ hoàn, áp dụng chính sách lúc đặt và xác nhận lại khi mức hoàn thay đổi. Chủ sân quản lý tiền mặt riêng. | DEC-002, DEC-004, DEC-009 |
| Q7 B · Q8 theo đề xuất · Q9 B | Chỉ giữ phần tranh chấp. Tự quyết toán hằng tuần, chuyển khoản thủ công trong Pilot. Admin xử lý bằng lệnh có kiểm soát. | DEC-003, DEC-001 |
| Q10 B · Q11 B | Thử nghiệm theo giai đoạn. RPO DB 15 phút, RTO 2 giờ. | DEC-008 |

Tham số kỹ thuật đề nghị trong bản rà soát, chẳng hạn ngưỡng tạo đơn khi còn đúng 10 phút, không phải quyết định mới của chủ dự án. Chưa có xác nhận triển khai, chạy Sandbox, chuyển tiền hay phát hành.
