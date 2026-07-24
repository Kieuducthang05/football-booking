import { Link } from 'react-router-dom'

import { useUnreadNotificationCount } from '../hooks/useNotifications'

export function NotificationBell() {
  const unreadCountQuery = useUnreadNotificationCount()
  const unreadCount = unreadCountQuery.data ?? 0
  const label = unreadCount > 0
    ? `Thông báo, ${unreadCount} chưa đọc`
    : 'Thông báo'

  return (
    <Link className="notification-bell" to="/notifications" aria-label={label}>
      <span aria-hidden="true">🔔</span>
      {unreadCount > 0 && (
        <span className="notification-bell__count" aria-hidden="true">
          {unreadCount > 99 ? '99+' : unreadCount}
        </span>
      )}
    </Link>
  )
}
