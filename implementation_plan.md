# Kế hoạch triển khai màn hình Yêu cầu trở thành chủ sân (Become Pitch Owner Request)

Dự án đã hỗ trợ sẵn các API phía Backend cho việc đăng ký và quản lý yêu cầu trở thành chủ sân (`/api/owner-requests`), tuy nhiên phía Frontend hiện mới chỉ có màn hình duyệt yêu cầu của Admin mà chưa có màn hình cho Khách hàng (Customer) nộp và theo dõi trạng thái yêu cầu của mình.

Kế hoạch này sẽ xây dựng hoàn chỉnh tính năng và giao diện phía Frontend cho phép Khách hàng đăng ký trở thành chủ sân.

## User Review Required

> [!NOTE]
> - Màn hình mới sẽ nằm ở đường dẫn `/become-owner` (được bảo vệ bởi `RoleRoute` dành cho khách hàng/người dùng đã đăng nhập).
> - Đồng thời, đường dẫn đến trang này sẽ được bổ sung vào Thanh điều hướng (Navigation Menu) cho khách hàng và trên trang Hồ sơ cá nhân (`/account`).

## Proposed Changes

---

### [Frontend - Feature Owner Request]

#### [NEW] [ownerRequestTypes.ts](file:///c:/project/football-booking/frontend/src/features/owner-request/types/ownerRequestTypes.ts)
- Định nghĩa các TypeScript interfaces: `OwnerRequestResponse`, `CreateOwnerRequestRequest`, `OwnerRequestStatus` ('PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED').

#### [NEW] [ownerRequestApi.ts](file:///c:/project/football-booking/frontend/src/features/owner-request/api/ownerRequestApi.ts)
- Hàm `createOwnerRequest(payload)`: gọi `POST /api/owner-requests`
- Hàm `getMyOwnerRequest()`: gọi `GET /api/owner-requests/me`
- Hàm `cancelMyOwnerRequest()`: gọi `PATCH /api/owner-requests/me/cancel`

#### [NEW] [ownerRequestSchemas.ts](file:///c:/project/football-booking/frontend/src/features/owner-request/ownerRequestSchemas.ts)
- Schema Zod để validate thông tin form đăng ký: `businessName` (bắt buộc), `contactPhone` (bắt buộc, đúng định dạng SĐT), `verificationDocuments` (ít nhất 1 URL minh chứng/giấy tờ).

#### [NEW] [useOwnerRequest.ts](file:///c:/project/football-booking/frontend/src/features/owner-request/hooks/useOwnerRequest.ts)
- React Query hooks: `useMyOwnerRequest`, `useCreateOwnerRequest`, `useCancelOwnerRequest`.

#### [NEW] [BecomeOwnerPage.tsx](file:///c:/project/football-booking/frontend/src/features/owner-request/pages/BecomeOwnerPage.tsx)
- Giao diện đăng ký & theo dõi trạng thái yêu cầu làm chủ sân:
  - Nếu trạng thái là `PENDING`: Hiển thị thông báo đang chờ duyệt, thông tin đã gửi và nút "Hủy yêu cầu".
  - Nếu trạng thái là `REJECTED`: Hiển thị lý do từ chối và nút/form để gửi lại yêu cầu mới.
  - Nếu chưa từng gửi hoặc yêu cầu trước đã bị hủy (`CANCELLED`): Hiển thị form nhập thông tin Đăng ký (Tên cơ sở kinh doanh, SĐT liên hệ, URL giấy tờ minh chứng).
  - Nếu vai trò đã là `OWNER` hoặc `ADMIN`: Hiển thị thông báo tài khoản đã có quyền quản lý sân.

#### [NEW] [index.ts](file:///c:/project/football-booking/frontend/src/features/owner-request/index.ts)
- Re-export các components, hooks và pages của feature `owner-request`.

#### [NEW] [BecomeOwnerPage.test.tsx](file:///c:/project/football-booking/frontend/src/features/owner-request/BecomeOwnerPage.test.tsx)
- Unit/Integration tests cho giao diện đăng ký chủ sân và xử lý trạng thái yêu cầu.

---

### [Frontend - Navigation & Routing]

#### [MODIFY] [navigation.ts](file:///c:/project/football-booking/frontend/src/config/navigation.ts)
- Thêm item `{ label: 'Đăng ký chủ sân', to: '/become-owner' }` vào mục `customer` trong `navigationByRole`.

#### [MODIFY] [AppRoutes.tsx](file:///c:/project/football-booking/frontend/src/routes/AppRoutes.tsx)
- Khai báo route `/become-owner` sử dụng component `BecomeOwnerPage` trong nhóm các route cần đăng nhập.

#### [MODIFY] [ProfilePage.tsx](file:///c:/project/football-booking/frontend/src/features/profile/ProfilePage.tsx)
- Bổ sung banner/link gợi ý người dùng đăng ký làm chủ sân nếu tài khoản hiện tại có vai trò `CUSTOMER`.

---

## Verification Plan

### Automated Tests
1. Chạy unit/integration tests cho feature mới:
   ```bash
   npm --prefix frontend test -- BecomeOwnerPage.test.tsx
   ```
2. Chạy toàn bộ test suite của Frontend để đảm bảo không gãy tính năng cũ:
   ```bash
   npm --prefix frontend test
   ```

### Manual Verification
1. Đăng nhập tài khoản Customer.
2. Truy cập thanh điều hướng hoặc truy cập đường dẫn `/become-owner`.
3. Điền form đăng ký chủ sân với các thông tin mẫu và nhấn "Gửi yêu cầu".
4. Xác nhận trạng thái chuyển sang "Đang chờ duyệt" và kiểm tra nút "Hủy yêu cầu" hoạt động chính xác.
