# BD-02 — Hạ tầng và hợp đồng MOCK

> Tài liệu lịch sử tại V43. Xem [checkout BD-03](mock-checkout.md) cho capability, sổ áp dụng V44 và thao tác khách hàng hiện tại.

Chỉ lưu observation; không checkout, không PAID/CONFIRMED, không gọi central guard bằng evidence VNPay giả. BD-03 sẽ bổ sung entry point/source mock và sổ áp dụng effect riêng. BD-04 mới có refund observation/executor. Không có route điều khiển clock/job hoặc setter trạng thái trong BD-02.

## Isolation và bootstrap

- `demo` + `app.payment.mock.enabled=true` mới đăng ký controller observation. Cờ mặc định false. Bật ngoài demo hoặc trộn demo với local/staging/prod/production bị chặn trước khi tạo datasource.
- Demo chỉ nhận URL PostgreSQL local/`postgres-demo`, tên `football_booking_demo_*`, role `football_booking_demo`, không nhận query options. Runtime kiểm tra database/role và đúng một marker `DEMO` trước Flyway. Marker thiếu hoặc schema có dữ liệu nhưng chưa có Flyway history bị từ chối; không tự gắn marker cho DB cũ.
- `backend/compose.demo.yaml` dùng volume `football-booking-demo-data`, port loopback 5544, password bắt buộc `DEMO_DB_PASSWORD`. `scripts/demo/bootstrap-marker.sql` chỉ chạy initdb trên DB mới, từ chối public tables đã tồn tại. Không truncate/delete/reset dữ liệu. Không chạy chung compose production.
- Profile demo cho phép baseline **0** chỉ sau marker guard và chỉ khi schema ban đầu có duy nhất marker; V1..V43 vẫn phải chạy. Seed policy BD-01 dùng explicit stadium/owner, marker và idempotency, không policy mặc định toàn hệ thống.
- VNPay gateway/config/callback controller và SMTP sender không đăng ký trong demo, kể cả khi mock flag tắt. Gateway dependency trong demo từ chối checkout/sign/observation thật; không chứa merchant credentials. Google client ID mặc định rỗng. Email reset trong demo là no-op và không log code.
- Migrations mở rộng method/provider với `MOCK`. Trigger chặn ghi payment/refund MOCK ngoài DB demo có marker/role. Bảng attempt/event VNPay vẫn chỉ nhận VNPAY; không sửa V35..V40.

## HTTP và identity

`GET /api/capabilities` public: `paymentMode`, `mockObservations`, `mockCheckout=false`, `demoLabel`. Nhãn: “Thanh toán mô phỏng — không phát sinh giao dịch thật”. UI checkout chưa thuộc task này; client không được suy ra checkout từ capability observation.

`POST /api/demo/payments/{paymentId}/observations`: customer sở hữu booking. Payload chỉ có `outcome` (`SUCCESS|FAILURE|TIMEOUT`), `commandKey` (8–96 ký tự ASCII chữ/số/underscore/hyphen), `retryOf` UUID tùy chọn. Unknown fields, amount/status/clock do client gửi bị 400. Server lấy amount/currency/booking/payment/customer và sinh attemptId/eventId/correlation từ backend.

`GET` cùng đường dẫn trả lịch sử immutable theo sequence database; reload không tạo charge. Response có attempt/event/payment/booking identity, amount, VND, provenance MOCK, outcome, retryOf, commandKey, `effectStatus=NOT_APPLIED`, observedAt.

| Trường hợp | Hợp đồng |
|---|---|
| Lần đầu | MOCK/PENDING, booking PENDING_PAYMENT, now < expiresAt; retryOf phải null |
| Cùng payment + key + outcome + retryOf | Replay đúng response/identity đã lưu, kể cả sau expiry |
| Cùng key đổi payload | 409 MOCK_COMMAND_CONFLICT |
| Attempt FAILURE | Key mới phải chỉ `retryOf` attempt cuối; cùng payment/obligation, không sửa evidence cũ |
| TIMEOUT | 409 MOCK_ATTEMPT_UNRESOLVED cho charge mới; chỉ replay/read; không coi là failure |
| SUCCESS | Cũng chặn charge mới; chỉ observation, chưa tác động tài chính |
| Foreign customer/object | 404; Owner/Admin | 403; chưa login | 401 |
| Không MOCK | 409 MOCK_PAYMENT_REQUIRED |
| Booking/payment không còn mở hoặc expiresAt bằng now | 409 MOCK_PAYMENT_NOT_OPEN |
| Retry sai parent | 409 MOCK_RETRY_INVALID |

Không automatic retry. Không endpoint cho client giải quyết TIMEOUT bằng charge mới. BD-03 phải bổ sung reconciliation cùng attempt identity và sổ effect, không sửa outcome cũ. Retry effect không được đồng nghĩa retry charge. Refund ACK/retry thuộc BD-04 và không dùng các route này cho CASH.

Transaction: lock booking → payment → append attempt/event; re-read Clock sau lock. Không sửa occupancy nên không lấy day guard hoặc occupancy lock. Khi BD-03 áp dụng effect có occupancy phải dùng day guard trước booking theo kế hoạch. Unique(payment,key), unique(retryOf), FK payment/booking/amount/method/provider/customer và FK retry cùng payment bảo vệ identity. Event insert failure rollback cả attempt. Evidence không UPDATE/DELETE; effect sau này phải nằm ở ledger riêng.

## Giới hạn xác minh

Kiểm thử HTTP qua server TCP local + đăng nhập thật + PostgreSQL Testcontainers; fixture dựng payment MOCK trực tiếp chỉ để thử foundation, không dùng fixture đó để tuyên bố checkout/confirmation thành công. Browser/UI checkout, refund, clock/jobs và toàn vòng đời BD-03..10 chưa xác minh tại BD-02.


Runtime bàn giao mới: V43 sau V42. V39/V41 từng chạy trong thử nghiệm cũ không được hỗ trợ nâng tại chỗ bằng artifact này; không chỉnh Flyway history hoặc cutover. Các log V41 trong checkout gốc là lịch sử, không phải gate V43.
