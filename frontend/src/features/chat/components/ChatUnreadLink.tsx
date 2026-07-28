import { Link } from 'react-router-dom'

import { useChatUnreadCount } from '../hooks/useConversations'

export function ChatUnreadLink() {
  const unreadQuery = useChatUnreadCount()
  const unreadCount = unreadQuery.data ?? 0
  const label = unreadCount > 0
    ? `Tin nhắn, ${unreadCount} chưa đọc`
    : 'Tin nhắn'

  return (
    <Link className="chat-unread-link" to="/messages" aria-label={label}>
      <span aria-hidden="true">💬</span>
      {unreadCount > 0 && (
        <span className="chat-unread-link__count" aria-hidden="true">
          {unreadCount > 99 ? '99+' : unreadCount}
        </span>
      )}
    </Link>
  )
}
