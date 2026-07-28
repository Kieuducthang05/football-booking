import { useContext, useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'

import { AuthContext } from '../../auth/authContext'
import { useCreateDirectConversation } from '../hooks/useConversations'

interface ChatLauncherProps {
  otherUserId: number
  context?: {
    type: string
    id: number
  }
  label?: string
  className?: string
}

export function ChatLauncher({
  otherUserId,
  context,
  label = 'Nhắn tin',
  className = 'button button--secondary',
}: ChatLauncherProps) {
  const auth = useContext(AuthContext)
  const isAuthenticated = auth?.isAuthenticated ?? false
  const user = auth?.user ?? null
  const location = useLocation()
  const navigate = useNavigate()
  const createConversation = useCreateDirectConversation()
  const [error, setError] = useState<string>()

  if (user?.id === otherUserId) return null

  const openChat = async () => {
    if (!isAuthenticated) {
      navigate('/login', { state: { from: location } })
      return
    }
    if (createConversation.isPending) return

    setError(undefined)
    try {
      const conversation = await createConversation.mutateAsync({
        otherUserId,
        context,
      })
      navigate(`/messages/${conversation.id}`)
    } catch (openError) {
      setError(openError instanceof Error
        ? openError.message
        : 'Không thể mở cuộc trò chuyện.')
    }
  }

  return (
    <span className="chat-launcher">
      <button
        className={className}
        type="button"
        disabled={createConversation.isPending}
        onClick={() => void openChat()}
      >
        {createConversation.isPending ? 'Đang mở...' : label}
      </button>
      {error && <small className="form-field__error" role="alert">{error}</small>}
    </span>
  )
}
