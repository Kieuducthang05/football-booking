# Frontend Football Booking – Workflow theo từng giai đoạn

Bộ tài liệu này dùng để xây dựng frontend cho dự án đặt sân bóng đá dựa trên backend Spring Boot hiện có.

## Stack thống nhất

```text
React + TypeScript + Vite
React Router
TanStack Query
Axios
React Hook Form
Zod
CSS Modules hoặc Tailwind CSS
Vitest + React Testing Library
```

## Nguyên tắc để tiết kiệm token

1. Không yêu cầu AI làm toàn bộ frontend trong một lần.
2. Mỗi lần chỉ thực hiện một file workflow.
3. Luôn cung cấp API contract hoặc file `openapi.json`.
4. Chỉ gửi các file liên quan trực tiếp đến task.
5. Yêu cầu AI không giải thích dài, chỉ sửa code và báo file đã thay đổi.
6. Sau mỗi task phải chạy build, lint hoặc test trước khi chuyển bước.
7. Không yêu cầu tạo lại code đã tồn tại.
8. Dùng component dùng chung thay vì lặp code.
9. Dùng TypeScript type sinh từ OpenAPI nếu backend có Swagger.
10. Khi báo lỗi, chỉ gửi log lỗi và các file liên quan.

## Thứ tự thực hiện

1. `00-api-contract.md`
2. `01-project-foundation.md`
3. `02-shared-layout-and-ui.md`
4. `03-authentication.md`
5. `04-public-stadiums.md`
6. `05-availability-and-booking.md`
7. `06-customer-bookings-and-profile.md`
8. `07-owner-dashboard.md`
9. `08-owner-stadium-and-field.md`
10. `09-owner-pricing-and-hours.md`
11. `10-owner-booking-management.md`
12. `11-payment-review-notification.md`
13. `12-admin.md`
14. `13-testing.md`
15. `14-production-and-deployment.md`
16. `15-token-saving-prompts.md`

## Quy trình dùng mỗi file

```text
Đọc prerequisite
→ chuẩn bị API/backend cần thiết
→ giao đúng prompt ngắn cho AI
→ kiểm tra file thay đổi
→ chạy checklist
→ commit Git
→ chuyển sang file tiếp theo
```

## Lưu ý

Tên endpoint trong tài liệu là tên dự kiến. Nếu backend thực tế khác, ưu tiên `openapi.json` hoặc Swagger của backend.
