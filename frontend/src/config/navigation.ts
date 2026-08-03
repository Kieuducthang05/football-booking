export type UserRole = 'public' | 'customer' | 'owner' | 'admin'

export interface NavigationItem {
  label: string
  to: string
  end?: boolean
}

export const navigationByRole: Record<UserRole, NavigationItem[]> = {
  public: [
    { label: 'Trang chủ', to: '/', end: true },
    { label: 'Tìm sân', to: '/fields' },
    { label: 'Cộng đồng', to: '/community' },
  ],
  customer: [
    { label: 'Cộng đồng', to: '/community' },
    { label: 'Tin nhắn', to: '/messages' },
    { label: 'Tìm sân', to: '/fields' },
    { label: 'Lịch đặt của tôi', to: '/bookings' },
    { label: 'Đăng ký địa điểm sân bóng', to: '/stadium-application' },
    { label: 'Tài khoản', to: '/account' },
  ],
  owner: [
    { label: 'Tổng quan', to: '/owner', end: true },
    { label: 'Cộng đồng', to: '/community' },
    { label: 'Tin nhắn', to: '/messages' },
    { label: 'Địa điểm', to: '/owner/stadiums' },
    { label: 'Đăng ký thêm địa điểm', to: '/stadium-application' },
    { label: 'Giờ & lịch ca', to: '/owner/schedules' },
    { label: 'Lịch đặt sân', to: '/owner/bookings' },
    { label: 'Hồ sơ', to: '/owner/profile' },
  ],
  admin: [
    { label: 'Tổng quan', to: '/admin', end: true },
    { label: 'Cộng đồng', to: '/community' },
    { label: 'Tin nhắn', to: '/messages' },
    { label: 'Người dùng', to: '/admin/users' },
    { label: 'Hồ sơ địa điểm', to: '/admin/stadium-applications' },
    { label: 'Địa điểm', to: '/admin/stadiums' },
    { label: 'Booking', to: '/admin/bookings' },
    { label: 'Báo cáo nội dung', to: '/admin/content-reports' },
  ],
}
