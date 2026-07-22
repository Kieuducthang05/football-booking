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
  ],
  customer: [
    { label: 'Tìm sân', to: '/fields' },
    { label: 'Lịch đặt của tôi', to: '/bookings' },
    { label: 'Tài khoản', to: '/account' },
  ],
  owner: [
    { label: 'Tổng quan', to: '/owner', end: true },
    { label: 'Quản lý sân', to: '/owner/fields' },
    { label: 'Lịch đặt sân', to: '/owner/bookings' },
    { label: 'Khung giờ', to: '/owner/time-slots' },
  ],
  admin: [
    { label: 'Tổng quan', to: '/admin', end: true },
    { label: 'Người dùng', to: '/admin/users' },
    { label: 'Chủ sân', to: '/admin/owners' },
    { label: 'Sân bóng', to: '/admin/fields' },
  ],
}
