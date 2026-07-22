import { Link } from 'react-router-dom'

import { PageContainer } from '../../components/layout'
import { StatusBadge } from '../../components/ui'
import type { UserRole } from './types'
import { useAuth } from './useAuth'

const roleLabels: Record<UserRole, string> = {
  CUSTOMER: 'Khách hàng',
  OWNER: 'Chủ sân',
  OWNER_STAFF: 'Nhân viên sân',
  ADMIN: 'Quản trị viên',
}

interface SessionPageProps {
  title?: string
  description?: string
}

export function SessionPage({
  title = 'Tài khoản của tôi',
  description = 'Phiên đăng nhập đang hoạt động.',
}: SessionPageProps) {
  const { user } = useAuth()

  if (!user) {
    return null
  }

  return (
    <PageContainer>
      <section className="session-page" aria-labelledby="session-title">
        <div className="session-page__heading">
          <div>
            <p className="auth-card__eyebrow">Football Booking</p>
            <h1 id="session-title">{title}</h1>
            <p>{description}</p>
          </div>
          <StatusBadge status={user.status} label={user.status === 'ACTIVE' ? 'Đang hoạt động' : user.status} />
        </div>

        <dl className="session-details">
          <div><dt>Họ tên</dt><dd>{user.fullName}</dd></div>
          <div><dt>Email</dt><dd>{user.email}</dd></div>
          <div><dt>Vai trò</dt><dd>{roleLabels[user.role]}</dd></div>
          {user.phone && <div><dt>Số điện thoại</dt><dd>{user.phone}</dd></div>}
        </dl>
      </section>
    </PageContainer>
  )
}

export function ForbiddenPage() {
  return (
    <PageContainer>
      <section className="session-page session-page--centered" aria-labelledby="forbidden-title">
        <p className="auth-card__eyebrow">403</p>
        <h1 id="forbidden-title">Bạn không có quyền truy cập trang này</h1>
        <p>Quyền truy cập thực tế luôn được kiểm tra lại tại máy chủ.</p>
        <Link className="button" to="/account">Về trang tài khoản</Link>
      </section>
    </PageContainer>
  )
}
