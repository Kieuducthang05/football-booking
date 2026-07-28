import { useChat } from '../hooks/useChat'

export function ChatErrorBanner() {
  const { connectionState, socketError } = useChat()

  if (connectionState === 'CONNECTED' && !socketError) return null

  const message = socketError?.message || (
    connectionState === 'CONNECTING'
      ? 'Đang kết nối chat thời gian thực...'
      : connectionState === 'RECONNECTING'
        ? 'Mất kết nối thời gian thực. Tin nhắn vẫn có thể gửi qua REST; hệ thống đang kết nối lại.'
        : connectionState === 'ERROR'
          ? 'Không thể kết nối chat thời gian thực.'
          : undefined
  )
  if (!message) return null

  return (
    <div
      className={`chat-error-banner ${connectionState === 'CONNECTING' ? 'chat-error-banner--info' : ''}`}
      role="status"
    >
      {message}
    </div>
  )
}
