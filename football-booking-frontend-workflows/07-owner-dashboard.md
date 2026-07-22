# 07 – Khung Owner Dashboard

## Mục tiêu

Tạo khu vực quản lý dành cho OWNER trước khi làm các chức năng chi tiết.

## Route

```text
/owner
/owner/stadiums
/owner/bookings
/owner/profile
```

## Dashboard hiển thị

Chỉ hiển thị dữ liệu backend thật sự hỗ trợ:

```text
số stadium
số field
booking hôm nay
booking chờ xác nhận
doanh thu nếu có API
```

## Workflow

```text
RoleRoute OWNER
→ OwnerLayout
→ sidebar
→ dashboard queries
→ summary cards
→ recent bookings
```

## Checklist

- [ ] Chỉ OWNER vào được.
- [ ] Owner layout responsive.
- [ ] Sidebar điều hướng đúng.
- [ ] Có loading/error.
- [ ] Không dùng số liệu mock khi đã có API.
- [ ] Nếu chưa có API thống kê, hiển thị chức năng hiện có thay vì tự đoán.
- [ ] Không gọi từng endpoint quá nhiều lần.
- [ ] Dashboard không lộ dữ liệu owner khác.
- [ ] Build thành công.

## Prompt tiết kiệm token

```text
Thực hiện file 07-owner-dashboard.md.
Chỉ tạo owner layout, routes và dashboard từ endpoint hiện có.
Không làm CRUD stadium/field trong task này.
Không tạo dữ liệu giả nếu backend thiếu API; ghi TODO ngắn.
```
