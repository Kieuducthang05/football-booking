# BD-05 — Hủy booking trong demo

Chỉ profile `demo` trên DB riêng và `app.payment.mock.enabled=true` bật capability `bookingCancellation`. Cờ mặc định tắt. Ngoài demo giữ luồng hủy cũ, không thêm route Owner hoặc preview. Không cần migration sau V45.

## Thao tác từ màn hình chi tiết

Khách mở `/bookings/{id}` với đơn chờ thanh toán hoặc đã xác nhận. Chủ sân mở `/owner/bookings/{id}` với đơn đã xác nhận thuộc sân. Chọn **Hủy booking**, xem mức hoàn và xác nhận. Chủ sân phải nhập lý do. Khi có thay đổi, chọn **Xem lại mức hoàn**. Sau thành công, tải lại booking, thanh toán và dữ liệu lịch. Tiền mặt cần chủ sân giao tiền và xác nhận riêng theo [BD-04](demo-refunds.md). Khoản MOCK chờ worker và bằng chứng mô phỏng của Admin.

| Vai trò | Đọc trước khi xác nhận | Lệnh |
|---|---|---|
| CUSTOMER | GET /api/bookings/{id}/cancellation-preview | PATCH /api/bookings/{id}/cancel không body |
| OWNER | GET /api/owner/bookings/{id}/cancellation-preview | PATCH /api/owner/bookings/{id}/cancel với `{"reason":"Sửa mặt sân"}` từ 1 đến 500 ký tự, không để trống |

Preview chỉ đọc. Kết quả có status, method, paidAmount, cutoffMinutes, refundPercentage, entitlement (tổng quyền lợi), newRefund (phần còn cần tạo sau khi trừ mọi khoản đã hoàn hoặc giữ chỗ), currency VND và token. UI gửi token qua header `Cancellation-Preview`. API cho phép bỏ qua header để gọi trực tiếp, khi đó chấp nhận quyết định tại thời điểm thực thi. Token so sánh điều kiện đã xem, không cấp quyền. Server không nhận amount, actor, status hoặc giờ từ người dùng.

* Chỉ fixed slot trước startAt. Pending online của khách được hủy khi chưa có payment hoặc còn MOCK pending, giữ nguyên mọi evidence kể cả TIMEOUT. Không tạo refund.
* Confirmed cần snapshot policy có provenance đáng tin cậy. Không dùng policy hiện hành. Khách được hưởng tier có cutoff lớn nhất không vượt thời gian còn lại, kể cả bằng cutoff. Nhân số VND đã thu với tỷ lệ và làm tròn HALF_UP một lần tới đồng. Chủ sân hoàn 100% đã thu. OFFLINE CASH UNPAID luôn bằng 0. MOCK cần completion. Từ chối nguồn mâu thuẫn, nhiều payment hoặc VNPay.
* 400 cho payload sai, 401 thiếu đăng nhập, 403 sai vai trò, 404 sai khách hoặc sân. 409 CANCEL_STARTED khi tới giờ, CANCEL_NOT_ALLOWED khi trạng thái không hợp lệ, CANCELLATION_POLICY_REQUIRED khi thiếu policy, CANCEL_PAYMENT_INVALID hoặc REFUND_PAID_SOURCE_INVALID khi sai nguồn, CANCEL_PREVIEW_CHANGED khi cần xác nhận lại. Dữ liệu thời gian hoặc occupancy thiếu nhất quán cần kiểm tra trước khi thử lại.

## Thứ tự khóa trong transaction READ COMMITTED

1. Tra scalar theo quyền. Dùng BookingCompletionBoundary của S2-07 để khóa day guard theo thứ tự field và ngày, sau đó booking FOR UPDATE. Đọc lại scope, kiểm tra customer hoặc owner hiện tại. Owner giữ thêm SHARE trên field và stadium. Không tạo day guard thay cho dữ liệu thiếu.
2. Khóa booking tuần tự hóa hủy và checkout BD-03. Mỗi booking chỉ có một lần hủy. Dùng correlation ổn định `CANCEL-{id}` trong history và intent. Khi đã hủy, so khớp actor, source, correlation và lý do đã chuẩn hóa trước khi trả lại booking. Sai nội dung trả 409 CANCEL_REPLAY_CONFLICT. Không chạm claim của lần đặt sau.
3. Khóa các payment, kiểm chứng nguồn và đọc số tiền đã giữ theo BD-04. Tính quyền lợi dự kiến. Hủy đơn đã thu gọi DemoRefundStore.reserve MANDATORY trong cùng transaction. Chỉ ghi refund và intent khi phần tăng dương, chỉ MOCK có job. Preview bỏ qua reserve.
4. Khóa occupancy theo reference, kiểm tra source, generation, field, slot, ngày, khoảng thời gian và active. Đọc Clock lần cuối. Nếu bị chặn đến qua cutoff hoặc giờ bắt đầu, rollback. Khi Clock đứng yên, timestamp PostgreSQL có thể làm tròn lên tối đa 500 ns, đồng nhất với giờ tạo claim trong khoảng này. Nếu Clock lùi xa hơn thì từ chối.
5. Dùng cùng Instant cho quyết định, guard, cancelledAt, history và release. BookingTransitionService ghi history và phát event như các transition khác. Release ghi actor, reason và UUID từ correlation. Mọi lỗi ghi đều rollback cả transaction. Worker chỉ thấy job sau commit. Không gửi lệnh hoàn trong transaction hủy.
6. Nếu checkout thắng trước, hủy đánh giá lại trạng thái confirmed hoặc yêu cầu xem lại preview. Nếu hủy thắng, checkout mới không được confirm. Replay cùng charge đã áp dụng giữ nguyên khoản hoàn. Không xử lý expiry hoặc callback muộn trong thay đổi này.

Xem [test và giới hạn bằng chứng](evidence/bd-05/README.md).
