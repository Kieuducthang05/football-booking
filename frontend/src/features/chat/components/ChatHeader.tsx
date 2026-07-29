import { useState } from 'react'
import { Link } from 'react-router-dom'

import { resolveApiAssetUrl } from '../../../api/assetUrl'
import { ConfirmDialog } from '../../../components/ui'
import {
  useChatBlock,
  useConversationPreference,
} from '../hooks/useConversations'
import type { ChatConversation } from '../types/chat'
import { PresenceBadge } from './PresenceBadge'

interface ChatHeaderProps {
  conversation: ChatConversation
}

export function ChatHeader({ conversation }: ChatHeaderProps) {
  const preferences = useConversationPreference(conversation.id)
  const blocks = useChatBlock(
    conversation.id,
    conversation.otherParticipant.id,
  )
  const [confirmBlock, setConfirmBlock] = useState(false)
  const [error, setError] = useState<string>()

  const block = async () => {
    setError(undefined)
    try {
      await blocks.block.mutateAsync()
      setConfirmBlock(false)
    } catch (blockError) {
      setConfirmBlock(false)
      setError(blockError instanceof Error
        ? blockError.message
        : 'Không thể chặn người dùng.')
    }
  }

  const unblock = async () => {
    setError(undefined)
    try {
      await blocks.unblock.mutateAsync()
    } catch (unblockError) {
      setError(unblockError instanceof Error
        ? unblockError.message
        : 'Không thể bỏ chặn người dùng.')
    }
  }

  const toggleMute = async () => {
    setError(undefined)
    try {
      await preferences.mute.mutateAsync(!conversation.muted)
    } catch (preferenceError) {
      setError(preferenceError instanceof Error
        ? preferenceError.message
        : 'Không thể cập nhật thông báo.')
    }
  }

  const toggleArchive = async () => {
    setError(undefined)
    try {
      await preferences.archive.mutateAsync(!conversation.archived)
    } catch (preferenceError) {
      setError(preferenceError instanceof Error
        ? preferenceError.message
        : 'Không thể cập nhật lưu trữ.')
    }
  }

  return (
    <header className="chat-header">
      <Link className="chat-header__back" to="/messages" aria-label="Quay lại">
        ←
      </Link>
      <span className="chat-avatar" aria-hidden="true">
        {conversation.otherParticipant.avatarUrl
          ? <img src={resolveApiAssetUrl(conversation.otherParticipant.avatarUrl)} alt="" />
          : conversation.otherParticipant.fullName.charAt(0).toLocaleUpperCase('vi-VN')}
      </span>
      <span className="chat-header__identity">
        <strong>{conversation.otherParticipant.fullName}</strong>
        <PresenceBadge online={conversation.otherParticipant.online} />
      </span>
      <details className="chat-header__menu">
        <summary aria-label="Mở tùy chọn cuộc trò chuyện">•••</summary>
        <div>
          <button
            type="button"
            disabled={preferences.mute.isPending}
            onClick={() => void toggleMute()}
          >
            {conversation.muted ? 'Bật thông báo' : 'Tắt thông báo'}
          </button>
          <button
            type="button"
            disabled={preferences.archive.isPending}
            onClick={() => void toggleArchive()}
          >
            {conversation.archived ? 'Bỏ lưu trữ' : 'Lưu trữ'}
          </button>
          {conversation.blockedByMe ? (
            <button
              type="button"
              disabled={blocks.unblock.isPending}
              onClick={() => void unblock()}
            >
              Bỏ chặn
            </button>
          ) : !conversation.blockedByOther ? (
            <button
              className="chat-header__danger"
              type="button"
              onClick={() => setConfirmBlock(true)}
            >
              Chặn người dùng
            </button>
          ) : null}
        </div>
      </details>
      {error && <small className="chat-header__error" role="alert">{error}</small>}
      <ConfirmDialog
        isOpen={confirmBlock}
        title={`Chặn ${conversation.otherParticipant.fullName}?`}
        message="Hai bên sẽ không thể gửi tin nhắn hoặc trạng thái đang nhập cho tới khi bạn bỏ chặn."
        confirmLabel="Chặn"
        isDangerous
        isLoading={blocks.block.isPending}
        onCancel={() => setConfirmBlock(false)}
        onConfirm={() => void block()}
      />
    </header>
  )
}
