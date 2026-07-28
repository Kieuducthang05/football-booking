import { useParams } from 'react-router-dom'

import { PageContainer } from '../../../components/layout'
import { ErrorMessage } from '../../../components/ui'
import { ConversationList } from '../components/ConversationList'
import { ConversationView } from '../components/ConversationView'

export function ConversationPage() {
  const { conversationId: rawConversationId } = useParams()
  const conversationId = Number(rawConversationId)
  const valid = Number.isSafeInteger(conversationId) && conversationId > 0

  if (!valid) {
    return (
      <PageContainer className="messages-page">
        <ErrorMessage
          title="Đường dẫn không hợp lệ"
          message="Mã cuộc trò chuyện không đúng."
        />
      </PageContainer>
    )
  }

  return (
    <PageContainer className="messages-page messages-page--conversation">
      <div className="chat-workspace">
        <ConversationList selectedConversationId={conversationId} />
        <ConversationView conversationId={conversationId} />
      </div>
    </PageContainer>
  )
}
