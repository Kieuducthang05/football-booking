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
    to: '/admin/owner-requests',
    title: 'Yêu cầu chủ sân',
    description: 'Duyệt hoặc từ chối hồ sơ đăng ký chủ sân.',
  },
  {
    to: '/admin/stadiums',
    title: 'Kiểm duyệt sân',
    description: 'Xem danh sách và xử lý sân chờ phê duyệt.',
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
