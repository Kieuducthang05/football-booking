# 01 – Khởi tạo nền tảng frontend

## Mục tiêu

Tạo project React TypeScript chạy được, kết nối backend và có cấu trúc dễ mở rộng.

## Workflow

### Bước 1: Tạo project

```powershell
npm create vite@latest frontend -- --template react-ts
cd frontend
npm install
```

### Bước 2: Cài thư viện

```powershell
npm install react-router-dom @tanstack/react-query axios
npm install react-hook-form zod @hookform/resolvers
npm install clsx
```

### Bước 3: Tạo environment

`frontend/.env.local`:

```env
VITE_API_BASE_URL=http://localhost:8080
```

`frontend/.env.example`:

```env
VITE_API_BASE_URL=
```

### Bước 4: Tạo cấu trúc

```text
src/
├── app/
├── api/
├── components/
├── features/
├── layouts/
├── pages/
├── routes/
├── hooks/
├── types/
├── utils/
└── styles/
```

### Bước 5: Cấu hình provider

Trong `main.tsx`:

```text
BrowserRouter
QueryClientProvider
AuthProvider sau này
```

### Bước 6: Tạo API client

Yêu cầu:

```text
baseURL từ VITE_API_BASE_URL
timeout
Content-Type
Bearer token
chuẩn hóa lỗi
401 handler
```

### Bước 7: Tạo health page

Gọi:

```http
GET /api/health
```

Hiển thị:

```text
loading
backend UP
backend error
```

## Files cần có

```text
src/app/providers.tsx
src/app/App.tsx
src/api/apiClient.ts
src/api/apiError.ts
src/pages/HomePage.tsx
src/routes/AppRoutes.tsx
```

## Checklist

- [x] `npm run dev` thành công.
- [x] TypeScript không lỗi.
- [x] Router hoạt động.
- [x] TanStack Query hoạt động.
- [x] API base URL lấy từ env.
- [x] Không chứa secret backend.
- [x] Health API trả `UP`.
- [x] Có loading state.
- [x] Có error state.
- [x] `npm run build` thành công.

Kết quả xác minh ngày 2026-07-24: frontend dùng Vite + React + TypeScript, router và QueryClient được cấu hình trong `AppProviders`; Axios lấy `VITE_API_BASE_URL`, có timeout, interceptor Bearer/401 và chuẩn hóa lỗi. `HomePage` gọi `GET /api/health` với đủ loading/success/error; backend đã trả `UP` trong lần kiểm tra contract ngày 2026-07-22. `npm run dev`, `npm run test` (27/27) và `npm run build` đều thành công.

## Prompt tiết kiệm token

```text
Thực hiện file 01-project-foundation.md.
Chỉ tạo nền tảng React TypeScript, router, TanStack Query, Axios client và health page.
Không tạo auth hoặc module nghiệp vụ.
Không thêm thư viện ngoài danh sách.
Cuối cùng chỉ báo file đã tạo/sửa và lệnh kiểm tra.
```
