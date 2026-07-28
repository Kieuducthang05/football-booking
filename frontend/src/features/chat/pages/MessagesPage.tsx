import { PageContainer } from '../../../components/layout'
import { ConversationList } from '../components/ConversationList'

export function MessagesPage() {
  return (
    <PageContainer className="messages-page">
      <div className="chat-workspace">
        <ConversationList />
        <section className="chat-welcome">
          <div aria-hidden="true">💬</div>
          <h2>Chọn một cuộc trò chuyện</h2>
          <p>Trao đổi với chủ sân và các thành viên cộng đồng trong một nơi.</p>
        </section>
      </div>
    </PageContainer>
  )
}
