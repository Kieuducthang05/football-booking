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

- [x] Chỉ OWNER vào được.
- [x] Owner layout responsive.
- [x] Sidebar điều hướng đúng.
- [x] Có loading/error.
- [x] Không dùng số liệu mock khi đã có API.
- [x] Nếu chưa có API thống kê, hiển thị chức năng hiện có thay vì tự đoán.
- [x] Không gọi từng endpoint quá nhiều lần.
- [x] Dashboard không lộ dữ liệu owner khác.
- [x] Build thành công.

Ghi chú: backend chưa có API thống kê doanh thu nên dashboard hiển thị TODO ngắn,
không tự tạo số liệu. CRUD stadium/field không nằm trong phạm vi task này.

## Prompt tiết kiệm token

```text
Thực hiện file 07-owner-dashboard.md.
Chỉ tạo owner layout, routes và dashboard từ endpoint hiện có.
Không làm CRUD stadium/field trong task này.
Không tạo dữ liệu giả nếu backend thiếu API; ghi TODO ngắn.
```
