# 15 – Cách giao task cho AI để tiết kiệm token

## Công thức prompt ngắn

Mỗi prompt chỉ cần 6 phần:

```text
1. Task
2. File workflow
3. File được phép sửa
4. API contract
5. Điều cấm
6. Lệnh kiểm tra
```

## Template chuẩn

```text
Thực hiện task: <tên task>.
Yêu cầu nằm trong: <file workflow>.
Chỉ đọc/sửa: <danh sách thư mục hoặc file>.
API contract: openapi.json.
Không tự thêm endpoint, không refactor ngoài phạm vi, không giải thích dài.
Sau khi sửa chạy: npm run build và <test liên quan>.
Kết quả chỉ gồm: file đã đổi, test pass/fail, lỗi còn lại.
```

## Ví dụ: Login

```text
Thực hiện đăng nhập theo 03-authentication.md.
Chỉ sửa src/features/auth, src/api/apiClient.ts và route guard.
Dùng openapi.json làm contract.
Không sửa layout hoặc stadium module.
Chạy npm run build và test auth.
Chỉ báo file thay đổi và kết quả test.
```

## Ví dụ: Booking

```text
Thực hiện create booking theo 05-availability-and-booking.md.
Chỉ sửa src/features/availability và src/features/bookings.
Bắt buộc xử lý 409, loading và submit lặp.
Không tự tính giá thay backend.
Chạy build và test booking.
```

## Ví dụ: Sửa lỗi

Không gửi toàn bộ dự án. Chỉ gửi:

```text
log lỗi
file gây lỗi
type/DTO liên quan
API response liên quan
```

Prompt:

```text
Sửa lỗi dưới đây, không refactor:
<log>
Các file liên quan:
<files>
Giữ nguyên API contract.
Sau khi sửa chạy đúng test đang fail.
Chỉ trả file đã sửa và nguyên nhân một câu.
```

## Khi nào dùng mức suy luận

```text
Normal/High:
UI, form, CRUD, route, table, pagination

Extra High:
Auth, cache phức tạp, dynamic filters, booking UI, owner status flow

Ultra:
Review toàn frontend, migration kiến trúc lớn, E2E toàn hệ thống,
security audit, lỗi xuyên nhiều module
```

## Quy tắc chia task

Một task tốt thường:

```text
1 feature
1–6 file chính
1 API group
1 checklist
1 commit
```

Không nên giao:

```text
Tạo toàn bộ frontend hoàn chỉnh
```

Nên giao:

```text
Tạo login form và nối POST /api/auth/login
```

## Checklist tiết kiệm token

- [ ] Mỗi prompt chỉ có một mục tiêu.
- [ ] Luôn giới hạn file được sửa.
- [ ] Luôn cung cấp OpenAPI.
- [ ] Không gửi lại file không liên quan.
- [ ] Không yêu cầu giải thích code nếu chưa cần.
- [ ] Yêu cầu chạy build/test.
- [ ] Dùng commit sau mỗi workflow.
- [ ] Không dùng Ultra cho CRUD đơn giản.
- [ ] Khi lỗi chỉ gửi log và file liên quan.
- [ ] Giữ component dùng chung ổn định, tránh tạo lại.
