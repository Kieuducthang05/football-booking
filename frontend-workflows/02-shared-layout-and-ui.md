# 02 – Layout và component dùng chung

## Mục tiêu

Tạo bộ khung giao diện dùng lại cho public, customer, owner và admin.

## Thành phần cần có

```text
AppLayout
PublicHeader
CustomerHeader
OwnerSidebar
AdminSidebar
Footer
PageContainer
LoadingSpinner
ErrorMessage
EmptyState
ConfirmDialog
Pagination
StatusBadge
FormField
Modal
Toast
```

## Workflow

### Bước 1: Tạo design tokens

Quy định:

```text
font size
spacing
border radius
shadow
breakpoints
màu success/warning/error
```

### Bước 2: Tạo layout responsive

```text
Desktop
Tablet
Mobile
```

### Bước 3: Tạo component trạng thái

Mọi trang dữ liệu phải có:

```text
loading
error
empty
success
```

### Bước 4: Tạo navigation

Menu theo role:

```text
Public
Customer
Owner
Admin
```

### Bước 5: Accessibility cơ bản

```text
label cho input
button có type
focus state
keyboard navigation
aria-label khi cần
```

## Checklist

- [x] Có layout public.
- [x] Có layout authenticated.
- [x] Có owner sidebar.
- [x] Có admin sidebar.
- [x] Responsive ở màn hình nhỏ.
- [x] Loading component dùng chung.
- [x] Error component dùng chung.
- [x] Empty state dùng chung.
- [x] Pagination dùng chung.
- [x] Status badge nhận enum.
- [x] Không lặp CSS giữa nhiều trang.
- [x] Không hard-code role trong nhiều component.
- [x] Build thành công.

Kết quả xác minh ngày 2026-07-24: `AppLayout` hỗ trợ public/customer/owner/admin; navigation theo role được tập trung trong `config/navigation.ts`; owner/admin dùng sidebar riêng. Bộ UI dùng chung gồm loading, error, empty, pagination, status badge, form field, modal, confirm dialog và toast. Design tokens và responsive breakpoint được dùng tập trung trong `src/styles`; `npm run build` thành công.

## Prompt tiết kiệm token

```text
Thực hiện file 02-shared-layout-and-ui.md.
Chỉ tạo component và layout dùng chung, chưa gọi API nghiệp vụ.
Ưu tiên code đơn giản, responsive, không thêm animation phức tạp.
Không giải thích thiết kế; chỉ liệt kê file thay đổi và cách kiểm tra.
```
