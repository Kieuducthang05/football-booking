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

- [ ] Owner xem được stadium của mình.
- [ ] Create stadium hoạt động.
- [ ] Edit stadium hoạt động.
- [ ] Status action đúng backend.
- [ ] Validation hiển thị rõ.
- [ ] Field list theo stadium.
- [ ] Create field hoạt động.
- [ ] Edit field hoạt động.
- [ ] Unique field name lỗi được hiển thị.
- [ ] Không gửi ownerId từ UI.
- [ ] Confirm trước delete/disable.
- [ ] Invalidate cache đúng.
- [ ] Không lặp form create/edit.
- [ ] Có test form quan trọng.

## Prompt tiết kiệm token

```text
Thực hiện file 08-owner-stadium-and-field.md.
Chỉ làm CRUD stadium và field cho owner theo OpenAPI.
Tái sử dụng cùng một form cho create/edit.
Không gửi ownerId từ frontend.
Không sửa pricing, booking hoặc admin.
```
