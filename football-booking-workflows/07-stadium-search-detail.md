# Workflow 07 – Tìm kiếm và xem chi tiết sân

## API

```http
GET /api/stadiums
GET /api/stadiums/{id}
GET /api/stadiums/{id}/fields
```

Filter: `keyword`, `city`, `district`, `fieldType`, `minPrice`, `maxPrice`, `date`, `page`, `size`, `sort`.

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

- [ ] Tìm theo keyword, city, district.
- [ ] Lọc field type và giá.
- [ ] Có phân trang và sort.
- [ ] Chỉ trả stadium/field ACTIVE.
- [ ] Không lộ dữ liệu owner nhạy cảm.
- [ ] Không trả entity JPA trực tiếp.
- [ ] Kiểm tra N+1 query.
- [ ] Có test not-found.
