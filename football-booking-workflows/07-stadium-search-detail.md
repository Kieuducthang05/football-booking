# Workflow 07 – Tìm kiếm và xem chi tiết sân

## API

```http
GET /api/stadiums
GET /api/stadiums/{id}
GET /api/stadiums/{id}/fields
```

Filter: `keyword`, `city`, `district`, `fieldType`, `minPrice`, `maxPrice`, `date`, `page`, `size`, `sort`.

- `page` bắt đầu từ `0`; `size` từ `1..100`.
- `sort` hỗ trợ `name`, `city`, `district`, `createdAt`, `minPrice` với định dạng `<field>,asc|desc`.
- Khi có `date`, sân phải mở cửa và có ít nhất một field/rule giá `ACTIVE` hiệu lực đúng thứ và ngày được chọn.

## Workflow tìm kiếm

```text
Validate filter
→ chỉ lấy ACTIVE
→ áp dụng keyword/địa chỉ/loại sân/giá
→ phân trang
→ trả DTO tóm tắt
```

## Workflow chi tiết

```text
Tìm stadium ACTIVE
→ fields ACTIVE
→ hình ảnh
→ giờ hoạt động
→ giá tham khảo
→ rating
→ trả DTO
```

## Checklist

- [x] Tìm theo keyword, city, district.
- [x] Lọc field type và giá.
- [x] Có phân trang và sort.
- [x] Chỉ trả stadium/field ACTIVE.
- [x] Không lộ dữ liệu owner nhạy cảm.
- [x] Không trả entity JPA trực tiếp.
- [x] Kiểm tra N+1 query.
- [x] Có test not-found.

## Kết quả triển khai

- API tìm kiếm: `GET /api/stadiums` trả response phân trang ổn định, hỗ trợ toàn bộ filter đã mô tả, validate khoảng giá/page/size/sort và chỉ truy vấn stadium `ACTIVE`.
- Lọc ngày: kết hợp giờ hoạt động, field `ACTIVE`, rule giá `ACTIVE`, thứ trong tuần và khoảng ngày hiệu lực; đây là lọc khả năng phục vụ theo cấu hình, việc loại lịch đã được đặt thuộc workflow 08.
- API chi tiết: `GET /api/stadiums/{id}` tổng hợp thông tin sân, giờ hoạt động, field `ACTIVE` và khoảng giá tham khảo; `GET /api/stadiums/{id}/fields` chỉ trả field `ACTIVE` cùng giá `ACTIVE`.
- DTO public: tách riêng DTO tóm tắt/chi tiết/field, không trả entity JPA và không lộ `ownerId`, trạng thái quản trị, version hay timestamps. Contract đã dành sẵn `imageUrls`, `averageRating`, `reviewCount`; dữ liệu ảnh/review sẽ được điền khi có nguồn dữ liệu tương ứng, hiện lần lượt trả danh sách rỗng, `null` và `0`.
- Hiệu năng: truy vấn danh sách dùng đúng hai câu SQL cố định (`COUNT` và truy vấn tổng hợp trang), không tăng theo số stadium; fields và prices ở trang chi tiết cũng được tải theo batch.
- Test: `StadiumSearchIntegrationTests` bao phủ filter, ngày/giá/loại sân, phân trang, sort, chỉ dữ liệu `ACTIVE`, DTO an toàn, not-found, validation và đo tự động số query. Toàn bộ 68 test của dự án chạy thành công trên PostgreSQL Testcontainers.
