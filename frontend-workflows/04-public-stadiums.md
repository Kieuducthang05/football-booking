# 04 – Danh sách và chi tiết sân công khai

## Mục tiêu

Cho phép người dùng tìm sân và xem đầy đủ thông tin trước khi đặt.

## Trang

```text
StadiumListPage
StadiumDetailPage
```

## Chức năng danh sách

```text
tìm theo từ khóa
lọc city
lọc district
lọc field type
lọc mức giá nếu backend hỗ trợ
sort
pagination
```

## Chức năng chi tiết

```text
tên sân
địa chỉ
mô tả
hình ảnh
giờ hoạt động
sân con
loại sân
giá tham khảo
rating
nút chọn sân
```

## Workflow

```text
Đọc query params từ URL
→ gọi stadium API
→ hiển thị loading/error/empty
→ render cards
→ cập nhật URL khi filter
→ mở chi tiết
→ gọi detail API
→ hiển thị fields ACTIVE
```

## Files gợi ý

```text
features/stadiums/api/
features/stadiums/hooks/
features/stadiums/components/
features/stadiums/pages/
features/stadiums/types/
```

## Checklist

- [ ] Danh sách lấy từ backend.
- [ ] Có loading.
- [ ] Có error.
- [ ] Có empty state.
- [ ] Search hoạt động.
- [ ] Filter hoạt động.
- [ ] Pagination hoạt động.
- [ ] Filter được lưu trên URL.
- [ ] Chi tiết sân hoạt động.
- [ ] Chỉ hiển thị dữ liệu public.
- [ ] Không hiển thị dữ liệu nhạy cảm owner.
- [ ] Card responsive.
- [ ] Không gọi API lặp vô hạn.
- [ ] Query key chứa filter đầy đủ.
- [ ] Build thành công.

## Prompt tiết kiệm token

```text
Thực hiện file 04-public-stadiums.md.
Dùng endpoint và model trong openapi.json.
Chỉ làm danh sách, filter, pagination và chi tiết sân.
Tái sử dụng shared components hiện có.
Không tạo mock data nếu API hoạt động.
Cuối cùng chạy build và chỉ báo file thay đổi.
```
