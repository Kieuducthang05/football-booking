import { useRef, useState, type ChangeEvent, type FormEvent } from 'react'

import {
  deleteTemporaryChatFile,
  uploadChatAttachment,
} from '../api/chatFileApi'
import { useChat } from '../hooks/useChat'
import { useSendMessage } from '../hooks/useMessages'
import { useTyping } from '../hooks/useTyping'
import type {
  ChatAttachment,
  StoredChatFile,
} from '../types/chat'

interface MessageComposerProps {
  conversationId: number
  blocked: boolean
  blockedByOther: boolean
}

interface PendingAttachment {
  key: string
  file: File
  progress: number
  status: 'UPLOADING' | 'UPLOADED' | 'FAILED'
  stored?: StoredChatFile
  error?: string
}

function toAttachment(file: StoredChatFile): ChatAttachment {
  return {
    id: file.id,
    fileName: file.originalFileName,
    contentType: file.contentType,
    fileSize: file.fileSize,
    contentUrl: file.contentUrl,
  }
}

export function MessageComposer({
  conversationId,
  blocked,
  blockedByOther,
}: MessageComposerProps) {
  const fileInputRef = useRef<HTMLInputElement>(null)
  const sendMessage = useSendMessage(conversationId)
  const { connectionState } = useChat()
  const typing = useTyping(conversationId)
  const [content, setContent] = useState('')
  const [attachments, setAttachments] = useState<PendingAttachment[]>([])
  const [error, setError] = useState<string>()

  const upload = async (key: string, file: File) => {
    setAttachments((current) => current.map((item) => (
      item.key === key
        ? { ...item, status: 'UPLOADING', progress: 0, error: undefined }
        : item
    )))
    try {
      const stored = await uploadChatAttachment(file, (progress) => {
        setAttachments((current) => current.map((item) => (
          item.key === key ? { ...item, progress } : item
        )))
      })
      setAttachments((current) => current.map((item) => (
        item.key === key
          ? { ...item, status: 'UPLOADED', progress: 100, stored }
          : item
      )))
    } catch (uploadError) {
      setAttachments((current) => current.map((item) => (
        item.key === key
          ? {
              ...item,
              status: 'FAILED',
              error: uploadError instanceof Error
                ? uploadError.message
                : 'Không thể tải tệp lên.',
            }
          : item
      )))
    }
  }

  const chooseFiles = (event: ChangeEvent<HTMLInputElement>) => {
    const files = Array.from(event.target.files ?? [])
    event.target.value = ''
    if (attachments.length + files.length > 5) {
      setError('Mỗi tin nhắn được đính kèm tối đa 5 tệp.')
      return
    }
    setError(undefined)
    for (const file of files) {
      const key = crypto.randomUUID()
      setAttachments((current) => [
        ...current,
        { key, file, progress: 0, status: 'UPLOADING' },
      ])
      void upload(key, file)
    }
  }

  const removeAttachment = (item: PendingAttachment) => {
    setAttachments((current) => current.filter(
      (candidate) => candidate.key !== item.key,
    ))
    if (item.stored?.status === 'TEMPORARY') {
      void deleteTemporaryChatFile(item.stored.id)
    }
  }

  const submit = async (event: FormEvent) => {
    event.preventDefault()
    if (blocked || sendMessage.isPending) return

    const trimmed = content.trim()
    const uploaded = attachments
      .map((item) => item.stored)
      .filter((item): item is StoredChatFile => Boolean(item))
    if (!trimmed && uploaded.length === 0) {
      setError('Hãy nhập nội dung hoặc chọn tệp đính kèm.')
      return
    }
    if (attachments.some((item) => item.status !== 'UPLOADED')) {
      setError('Hãy hoàn tất hoặc xóa các tệp tải lên chưa thành công.')
      return
    }

    setError(undefined)
    const input = {
      clientMessageId: crypto.randomUUID(),
      content: trimmed || null,
      attachmentFileIds: uploaded.map((file) => file.id),
      optimisticAttachments: uploaded.map(toAttachment),
    }
    setContent('')
    setAttachments([])
    typing.stop()
    try {
      await sendMessage.mutateAsync(input)
    } catch {
      // The optimistic bubble keeps the payload and exposes a same-ID retry.
    }
  }

  if (blocked) {
    return (
      <div className="message-composer message-composer--blocked" role="status">
        {blockedByOther
          ? 'Bạn không thể gửi tin nhắn vì người này đã chặn tương tác.'
          : 'Bạn đã chặn người này. Bỏ chặn để tiếp tục trò chuyện.'}
      </div>
    )
  }

  return (
    <form className="message-composer" onSubmit={(event) => void submit(event)}>
      {attachments.length > 0 && (
        <div className="message-composer__attachments">
          {attachments.map((item) => (
            <div className="pending-attachment" key={item.key}>
              <span>
                <strong>{item.file.name}</strong>
                <small>
                  {item.status === 'UPLOADING'
                    ? `Đang tải ${item.progress}%`
                    : item.status === 'FAILED'
                      ? item.error
                      : 'Đã tải lên'}
                </small>
              </span>
              {item.status === 'FAILED' && (
                <button
                  type="button"
                  onClick={() => void upload(item.key, item.file)}
                >
                  Thử lại
                </button>
              )}
              <button type="button" onClick={() => removeAttachment(item)}>
                Xóa
              </button>
            </div>
          ))}
        </div>
      )}

      <div className="message-composer__controls">
        <input
          ref={fileInputRef}
          className="sr-only"
          type="file"
          multiple
          accept=".jpg,.jpeg,.png,.webp,.pdf,.txt,image/jpeg,image/png,image/webp,application/pdf,text/plain"
          onChange={chooseFiles}
        />
        <button
          className="message-composer__attachment"
          type="button"
          aria-label="Đính kèm tệp"
          onClick={() => fileInputRef.current?.click()}
        >
          📎
        </button>
        <label>
          <span className="sr-only">Nội dung tin nhắn</span>
          <textarea
            rows={1}
            maxLength={4_000}
            value={content}
            placeholder="Nhập tin nhắn..."
            onChange={(event) => {
              setContent(event.target.value)
              typing.changed(Boolean(event.target.value.trim()))
            }}
            onKeyDown={(event) => {
              if (event.key === 'Enter' && !event.shiftKey) {
                event.preventDefault()
                event.currentTarget.form?.requestSubmit()
              }
            }}
          />
        </label>
        <button
          className="button"
          type="submit"
          disabled={sendMessage.isPending}
        >
          Gửi
        </button>
      </div>
      <div className="message-composer__status">
        <small>{content.length}/4000</small>
        {connectionState !== 'CONNECTED' && (
          <small>Realtime đang gián đoạn; gửi tin vẫn dùng kết nối bảo mật thông thường.</small>
        )}
      </div>
      {error && <p className="form-field__error" role="alert">{error}</p>}
    </form>
  )
}
