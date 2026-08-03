import { Link } from 'react-router-dom'

import { PageContainer } from '../../../components/layout'
import { AdminPageHeader } from '../components/AdminPageHeader'

const adminSections = [
  {
    to: '/admin/users',
    title: 'Người dùng',
    description: 'Lọc tài khoản và quản lý trạng thái hoạt động.',
  },
  {
    to: '/admin/stadium-applications',
    title: 'Hồ sơ địa điểm',
    description: 'Duyệt hoặc từ chối hồ sơ đăng ký địa điểm sân bóng.',
  },
  {
    to: '/admin/stadiums',
    title: 'Địa điểm sân bóng',
    description: 'Tra cứu và quản lý các địa điểm đã được tạo.',
  },
  {
    to: '/admin/bookings',
    title: 'Tổng quan booking',
    description: 'Tra cứu booking toàn hệ thống theo các bộ lọc backend.',
  },
]

export function AdminDashboardPage() {
  return (
    <PageContainer className="admin-page">
      <AdminPageHeader
        eyebrow="Admin"
        title="Khu vực quản trị"
        description="Các chức năng bên dưới tương ứng trực tiếp với endpoint admin hiện có."
      />

      <div className="admin-dashboard-grid">
        {adminSections.map((section) => (
          <Link className="admin-dashboard-card" to={section.to} key={section.to}>
            <h2>{section.title}</h2>
            <p>{section.description}</p>
            <span>Đi đến quản lý →</span>
          </Link>
        ))}
      </div>

      <p className="admin-api-note">
        Nhật ký kiểm toán chưa có endpoint trong OpenAPI nên không được hiển thị tại frontend.
      </p>
    </PageContainer>
  )
}
