import { Link } from 'react-router-dom'

import { navigationByRole } from '../../config/navigation'
import { useAuth } from '../../features/auth'
import { ChatUnreadLink } from '../../features/chat/components/ChatUnreadLink'
import { NotificationBell } from '../../features/notifications/components/NotificationBell'
import { Brand } from './Brand'
import { NavigationLinks } from './NavigationLinks'

export function PublicHeader() {
  const { logout, user } = useAuth()
  const navigationRole = user?.role === 'ADMIN'
    ? 'admin'
    : user?.role === 'OWNER' || user?.role === 'OWNER_STAFF'
      ? 'owner'
      : user ? 'customer' : 'public'

  return (
    <header className="site-header">
      <div className="site-header__inner">
        <Brand />
        <NavigationLinks
          className="header-nav"
          items={navigationByRole[navigationRole]}
        />
        {user ? (
          <div className="user-menu">
            <ChatUnreadLink />
            <NotificationBell />
            <span className="user-menu__name">{user.fullName}</span>
            <button
              className="button button--ghost"
              type="button"
              onClick={() => void logout()}
            >
              Đăng xuất
            </button>
          </div>
        ) : (
          <div className="header-actions">
            <Link className="button button--ghost" to="/login">Đăng nhập</Link>
            <Link className="button" to="/register">Đăng ký</Link>
          </div>
        )}
      </div>
    </header>
  )
}
