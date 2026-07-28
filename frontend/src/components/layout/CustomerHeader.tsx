import { navigationByRole } from '../../config/navigation'
import { NotificationBell } from '../../features/notifications/components/NotificationBell'
import { ChatUnreadLink } from '../../features/chat/components/ChatUnreadLink'
import { Brand } from './Brand'
import { NavigationLinks } from './NavigationLinks'

interface CustomerHeaderProps {
  userName?: string
  onLogout?: () => void
}

export function CustomerHeader({ userName = 'Khách hàng', onLogout }: CustomerHeaderProps) {
  return (
    <header className="site-header">
      <div className="site-header__inner">
        <Brand />
        <NavigationLinks className="header-nav" items={navigationByRole.customer} />
        <div className="user-menu">
          <ChatUnreadLink />
          <NotificationBell />
          <span className="user-menu__name">{userName}</span>
          <button className="button button--ghost" type="button" onClick={onLogout}>Đăng xuất</button>
        </div>
      </div>
    </header>
  )
}
