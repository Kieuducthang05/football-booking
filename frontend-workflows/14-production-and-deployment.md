# 14 – Build production và deploy frontend

## Mục tiêu

Tạo frontend production kết nối backend online an toàn.

## Workflow

### Bước 1: Environment production

```env
VITE_API_BASE_URL=https://api.example.com
```

Không chứa:

```text
DB_PASSWORD
JWT_SECRET
PAYMENT_CALLBACK_SECRET
```

### Bước 2: Build

```powershell
npm run build
npm run preview
```

### Bước 3: Kiểm tra route SPA

Host phải fallback về:

```text
/index.html
```

### Bước 4: Deploy

Có thể dùng:

```text
Vercel
Netlify
Cloudflare Pages
```

### Bước 5: CORS backend

Backend phải cho phép domain frontend thật.

### Bước 6: Smoke test

```text
home
login
stadium list
stadium detail
booking
owner dashboard
admin nếu có
```

## Checklist

- [ ] Build thành công.
- [ ] Không có TypeScript error.
- [ ] Production API URL đúng.
- [ ] Không còn localhost trong bundle production.
- [ ] Không có secret trong frontend.
- [ ] HTTPS hoạt động.
- [ ] CORS đúng domain.
- [ ] Reload route con không 404.
- [ ] Error page hoạt động.
- [ ] Mobile responsive.
- [ ] Lighthouse cơ bản đạt mức chấp nhận.
- [ ] Có monitoring lỗi frontend nếu cần.
- [ ] Smoke test hoàn thành.

## Prompt tiết kiệm token

```text
Thực hiện file 14-production-and-deployment.md.
Chỉ chuẩn hóa build production, env, SPA routing và checklist deploy.
Không thay đổi business logic.
Tìm và báo mọi localhost hoặc secret bị hard-code.
```
