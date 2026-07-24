# 08 – Owner quản lý stadium và field

## Mục tiêu

Cho OWNER tạo, xem, sửa và vô hiệu hóa địa điểm cùng sân con.

## Stadium

```text
list
create
detail
edit
change status
delete/disable theo backend
```

## Field

```text
list theo stadium
create
edit
change status
delete/disable theo backend
```

## Workflow form

```text
load dữ liệu nếu edit
→ map sang form
→ validate Zod
→ submit DTO
→ xử lý validation backend
→ invalidate query
→ điều hướng
```

## Quy tắc frontend

- Không gửi `ownerId` nếu backend lấy từ token.
- Không cho nhập role hoặc ownership.
- Không hiển thị delete nếu backend chỉ hỗ trợ inactive.
- Phải confirm hành động nguy hiểm.
- Hiển thị status rõ ràng.

## Checklist

- [x] Owner xem được stadium của mình.
- [x] Create stadium hoạt động.
- [x] Edit stadium hoạt động.
- [x] Status action đúng backend.
- [x] Validation hiển thị rõ.
- [x] Field list theo stadium.
- [x] Create field hoạt động.
- [x] Edit field hoạt động.
- [x] Unique field name lỗi được hiển thị.
- [x] Không gửi ownerId từ UI.
- [x] Confirm trước delete/disable.
- [x] Invalidate cache đúng.
- [x] Không lặp form create/edit.
- [x] Có test form quan trọng.

Kết quả ngày 2026-07-24: đã triển khai các route owner cho danh sách, tạo, chi tiết và chỉnh sửa stadium; field được quản lý theo từng stadium. `StadiumForm` và `FieldForm` được tái sử dụng cho create/edit. Thao tác `DELETE` được hiển thị đúng là vô hiệu hóa vì backend chỉ chuyển status sang `INACTIVE`; các thay đổi trạng thái còn lại tuân theo transition của backend. DTO gửi từ UI không có `ownerId`. Production build thành công và toàn bộ 34 test frontend đều pass.

## Prompt tiết kiệm token

```text
Thực hiện file 08-owner-stadium-and-field.md.
Chỉ làm CRUD stadium và field cho owner theo OpenAPI.
Tái sử dụng cùng một form cho create/edit.
Không gửi ownerId từ frontend.
Không sửa pricing, booking hoặc admin.
```
