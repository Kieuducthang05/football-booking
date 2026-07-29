import { Link } from 'react-router-dom'

import { resolveApiAssetUrl } from '../../../api/assetUrl'
import type { ChatConversation } from '../types/chat'
import { PresenceBadge } from './PresenceBadge'

interface ConversationListItemProps {
  conversation: ChatConversation
  selected?: boolean
}

function formatConversationTime(value: string) {
  return new Intl.DateTimeFormat('vi-VN', {
    day: '2-digit',
    month: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  }).format(new Date(value))
}

export function ConversationListItem({
  conversation,
  selected = false,
}: ConversationListItemProps) {
  const participant = conversation.otherParticipant
  const initial = participant.fullName.trim().charAt(0).toLocaleUpperCase('vi-VN')
  const preview = conversation.lastMessage?.preview || 'Bắt đầu cuộc trò chuyện'

  return (
    <Link
      className={`conversation-list-item ${selected ? 'conversation-list-item--selected' : ''}`}
      to={`/messages/${conversation.id}`}
      aria-current={selected ? 'page' : undefined}
    >
      <span className="chat-avatar" aria-hidden="true">
        {participant.avatarUrl
          ? <img src={resolveApiAssetUrl(participant.avatarUrl)} alt="" />
          : initial || '?'}
        <PresenceBadge online={participant.online} showLabel={false} />
      </span>
      <span className="conversation-list-item__body">
        <span className="conversation-list-item__heading">
          <strong>{participant.fullName}</strong>
          <time dateTime={conversation.updatedAt}>
            {formatConversationTime(conversation.updatedAt)}
          </time>
        </span>
        <span className="conversation-list-item__preview">
          <span>{conversation.lastMessage?.senderId === participant.id ? '' : 'Bạn: '}{preview}</span>
          {conversation.unreadCount > 0 && (
            <span className="conversation-unread">
              {conversation.unreadCount > 99 ? '99+' : conversation.unreadCount}
            </span>
          )}
        </span>
      </span>
    </Link>
  )
}
