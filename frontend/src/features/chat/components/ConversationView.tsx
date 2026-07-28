import { Link } from 'react-router-dom'
import { useEffect } from 'react'

import { ErrorMessage, LoadingSpinner } from '../../../components/ui'
import { useChat } from '../hooks/useChat'
import { useConversation } from '../hooks/useConversations'
import { ChatErrorBanner } from './ChatErrorBanner'
import { ChatHeader } from './ChatHeader'
import { MessageComposer } from './MessageComposer'
import { MessageList } from './MessageList'
import { TypingIndicator } from './TypingIndicator'

interface ConversationViewProps {
  conversationId: number
}

export function ConversationView({ conversationId }: ConversationViewProps) {
  const conversationQuery = useConversation(conversationId)
  const {
    setActiveConversation,
    typingByConversation,
  } = useChat()

  useEffect(() => {
    setActiveConversation(conversationId)
    return () => setActiveConversation(null)
  }, [conversationId, setActiveConversation])

  if (conversationQuery.isPending) {
    return (
      <section className="conversation-view conversation-view--state">
        <LoadingSpinner label="Đang mở cuộc trò chuyện..." size="large" />
      </section>
    )
  }

  if (conversationQuery.isError) {
    return (
      <section className="conversation-view conversation-view--state">
        <ErrorMessage
          title="Không thể mở cuộc trò chuyện"
          message={conversationQuery.error instanceof Error
            ? conversationQuery.error.message
            : 'Cuộc trò chuyện không tồn tại hoặc bạn không có quyền truy cập.'}
          onRetry={() => void conversationQuery.refetch()}
        />
        <Link className="button button--secondary" to="/messages">
          Quay lại tin nhắn
        </Link>
      </section>
    )
  }

  const conversation = conversationQuery.data
  const typing = typingByConversation[conversationId]

  return (
    <section className="conversation-view">
      <ChatHeader conversation={conversation} />
      <ChatErrorBanner />
      <MessageList conversation={conversation} />
      {typing && (
        <TypingIndicator userName={conversation.otherParticipant.fullName} />
      )}
      <MessageComposer
        conversationId={conversation.id}
        blocked={conversation.blocked}
        blockedByOther={conversation.blockedByOther}
      />
    </section>
  )
}
