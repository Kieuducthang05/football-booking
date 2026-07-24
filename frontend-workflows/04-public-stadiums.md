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

- [x] Danh sách lấy từ backend.
- [x] Có loading.
- [x] Có error.
- [x] Có empty state.
- [x] Search hoạt động.
- [x] Filter hoạt động.
- [x] Pagination hoạt động.
- [x] Filter được lưu trên URL.
- [x] Chi tiết sân hoạt động.
- [x] Chỉ hiển thị dữ liệu public.
- [x] Không hiển thị dữ liệu nhạy cảm owner.
- [x] Card responsive.
- [x] Không gọi API lặp vô hạn.
- [x] Query key chứa filter đầy đủ.
- [x] Build thành công.

Kết quả xác minh ngày 2026-07-24: danh sách và chi tiết gọi `GET /api/stadiums` và `GET /api/stadiums/{id}` theo public DTO. Search, city, district, field type, price, sort và page được đồng bộ với URL; query key chứa toàn bộ filter. Trang có loading/error/empty, pagination dùng chung và card/grid responsive; `npm run build` thành công.

## Prompt tiết kiệm token

```text
Thực hiện file 04-public-stadiums.md.
Dùng endpoint và model trong openapi.json.
Chỉ làm danh sách, filter, pagination và chi tiết sân.
Tái sử dụng shared components hiện có.
Không tạo mock data nếu API hoạt động.
Cuối cùng chạy build và chỉ báo file thay đổi.
```
