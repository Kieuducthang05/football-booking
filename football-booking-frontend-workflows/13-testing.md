# 13 – Kiểm thử frontend

## Mục tiêu

Bảo đảm các luồng chính hoạt động mà không cần test mọi chi tiết nhỏ.

## Công cụ

```text
Vitest
React Testing Library
MSW nếu cần mock API
Playwright cho E2E
```

## Unit/component test ưu tiên

```text
Login form validation
ProtectedRoute
RoleRoute
Stadium empty/error state
Booking conflict
Owner status action
```

## E2E ưu tiên

```text
đăng ký
→ đăng nhập
→ tìm sân
→ xem chi tiết
→ xem availability
→ tạo booking
→ xem my bookings
```

Owner:

```text
login owner
→ xem booking
→ confirm booking
```

## Không cần test quá mức

Không ưu tiên:

```text
snapshot toàn bộ trang
test CSS chi tiết
test implementation detail
test thư viện bên thứ ba
```

## Checklist

- [ ] `npm test` chạy thành công.
- [ ] Login form có test.
- [ ] Route guard có test.
- [ ] Booking conflict có test.
- [ ] Owner action có test.
- [ ] Có ít nhất một E2E customer flow.
- [ ] Có ít nhất một E2E owner flow.
- [ ] Test không phụ thuộc dữ liệu production.
- [ ] Test có dữ liệu seed riêng.
- [ ] CI chạy build và test.

## Prompt tiết kiệm token

```text
Thực hiện file 13-testing.md.
Chỉ viết test cho các luồng ưu tiên được liệt kê.
Không tạo snapshot test.
Không sửa production code trừ khi cần tăng testability.
Cuối cùng chạy test và báo test pass/fail.
```
