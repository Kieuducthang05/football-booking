import { useState } from 'react'

import { ConfirmDialog } from '../../../components/ui'
import { ReportContentModal } from '../../community/components/ReportContentModal'
import {
  useDeleteMessage,
  useUpdateMessage,
} from '../hooks/useMessages'
import type {
  ChatMessageItem,
  OptimisticChatMessage,
} from '../types/chat'
import { isServerChatMessage } from '../types/chat'
import { ChatAttachmentView } from './ChatAttachmentView'

interface MessageBubbleProps {
  message: ChatMessageItem
  showReadReceipt?: boolean
  interactionBlocked?: boolean
  onRetry: (message: OptimisticChatMessage) => void
}

function formatMessageTime(value: string) {
  return new Intl.DateTimeFormat('vi-VN', {
    hour: '2-digit',
    minute: '2-digit',
    day: '2-digit',
    month: '2-digit',
  }).format(new Date(value))
}

export function MessageBubble({
  message,
  showReadReceipt = false,
  interactionBlocked = false,
  onRetry,
}: MessageBubbleProps) {
  const updateMessage = useUpdateMessage()
  const deleteMessage = useDeleteMessage()
  const [isEditing, setIsEditing] = useState(false)
  const [editContent, setEditContent] = useState(message.content ?? '')
  const [isDeleting, setIsDeleting] = useState(false)
  const [isReporting, setIsReporting] = useState(false)
  const [actionError, setActionError] = useState<string>()
  const serverMessage = isServerChatMessage(message) ? message : undefined
  const canModify = Boolean(
    serverMessage
    && serverMessage.mine
    && serverMessage.status === 'ACTIVE'
    && Date.now() - new Date(serverMessage.createdAt).getTime() <= 15 * 60_000,
  )

  const saveEdit = async () => {
    if (!serverMessage || !canModify || interactionBlocked || updateMessage.isPending) return
    const content = editContent.trim()
    if (!content) {
      setActionError('Nội dung tin nhắn không được để trống.')
      return
    }
    setActionError(undefined)
    try {
      await updateMessage.mutateAsync({
        messageId: serverMessage.id,
        content,
      })
      setIsEditing(false)
    } catch (error) {
      setActionError(error instanceof Error
        ? error.message
        : 'Không thể sửa tin nhắn.')
    }
  }

  const confirmDelete = async () => {
    if (!serverMessage || deleteMessage.isPending) return
    setActionError(undefined)
    try {
      await deleteMessage.mutateAsync(serverMessage.id)
      setIsDeleting(false)
    } catch (error) {
      setIsDeleting(false)
      setActionError(error instanceof Error
        ? error.message
        : 'Không thể thu hồi tin nhắn.')
    }
  }

  return (
    <article
      className={`message-row ${message.mine ? 'message-row--mine' : ''}`}
      data-message-id={message.id}
    >
      <div className={`message-bubble ${message.status !== 'ACTIVE' ? 'message-bubble--deleted' : ''}`}>
        {isEditing && !interactionBlocked ? (
          <div className="message-edit">
            <textarea
              rows={3}
              maxLength={4_000}
              value={editContent}
              onChange={(event) => setEditContent(event.target.value)}
            />
            <div>
              <button
                type="button"
                disabled={updateMessage.isPending}
                onClick={() => {
                  setIsEditing(false)
                  setActionError(undefined)
                }}
              >
                Hủy
              </button>
              <button
                type="button"
                disabled={updateMessage.isPending}
                onClick={() => void saveEdit()}
              >
                {updateMessage.isPending ? 'Đang lưu...' : 'Lưu'}
              </button>
            </div>
          </div>
        ) : (
          <>
            {message.content && <p>{message.content}</p>}
            {message.attachments.length > 0 && (
              <div className="message-attachments">
                {message.attachments.map((attachment) => (
                  <ChatAttachmentView
                    attachment={attachment}
                    key={attachment.id}
                  />
                ))}
              </div>
            )}
          </>
        )}

        <footer className="message-bubble__footer">
          <time dateTime={message.createdAt}>
            {formatMessageTime(message.createdAt)}
          </time>
          {message.editedAt && <span>Đã chỉnh sửa</span>}
          {message.deliveryStatus === 'SENDING' && <span>Đang gửi...</span>}
          {message.deliveryStatus === 'FAILED' && (
            <button
              type="button"
              onClick={() => onRetry(message)}
            >
              Gửi lại
            </button>
          )}
          {showReadReceipt && <span>Đã xem</span>}
        </footer>

        {serverMessage?.status === 'ACTIVE' && (
          <details className="message-menu">
            <summary aria-label="Mở thao tác tin nhắn" title="Thao tác">⋯</summary>
            <div>
              {canModify && (
                <>
                  {!interactionBlocked && (
                    <button type="button" onClick={() => setIsEditing(true)}>
                      Chỉnh sửa
                    </button>
                  )}
                  <button type="button" onClick={() => setIsDeleting(true)}>
                    Thu hồi
                  </button>
                </>
              )}
              {!serverMessage.mine && (
                <button type="button" onClick={() => setIsReporting(true)}>
                  Báo cáo
                </button>
              )}
            </div>
          </details>
        )}
      </div>

      {actionError && (
        <small className="message-row__error" role="alert">{actionError}</small>
      )}

      <ConfirmDialog
        isOpen={isDeleting}
        title="Thu hồi tin nhắn?"
        message="Tin nhắn sẽ được thay bằng thông báo đã thu hồi cho cả hai người."
        confirmLabel="Thu hồi"
        isDangerous
        isLoading={deleteMessage.isPending}
        onCancel={() => setIsDeleting(false)}
        onConfirm={() => void confirmDelete()}
      />
      {serverMessage && (
        <ReportContentModal
          isOpen={isReporting}
          targetType="MESSAGE"
          targetId={serverMessage.id}
          onClose={() => setIsReporting(false)}
        />
      )}
    </article>
  )
}
