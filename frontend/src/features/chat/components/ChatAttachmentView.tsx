import { useEffect, useState } from 'react'

import { getChatAttachmentBlob } from '../api/chatFileApi'
import type { ChatAttachment } from '../types/chat'

interface ChatAttachmentViewProps {
  attachment: ChatAttachment
}

function formatFileSize(bytes: number) {
  if (bytes < 1_024) return `${bytes} B`
  if (bytes < 1_048_576) return `${(bytes / 1_024).toFixed(1)} KB`
  return `${(bytes / 1_048_576).toFixed(1)} MB`
}

export function ChatAttachmentView({
  attachment,
}: ChatAttachmentViewProps) {
  const isImage = attachment.contentType.startsWith('image/')
  const [source, setSource] = useState<string>()
  const [error, setError] = useState<string>()
  const [isDownloading, setIsDownloading] = useState(false)

  useEffect(() => {
    if (!isImage) return
    let disposed = false
    let objectUrl: string | undefined

    void getChatAttachmentBlob(attachment.id)
      .then((blob) => {
        if (disposed) return
        objectUrl = URL.createObjectURL(blob)
        setSource(objectUrl)
      })
      .catch(() => {
        if (!disposed) setError('Không thể tải ảnh.')
      })

    return () => {
      disposed = true
      if (objectUrl) URL.revokeObjectURL(objectUrl)
    }
  }, [attachment.id, isImage])

  const download = async () => {
    if (isDownloading) return
    setIsDownloading(true)
    setError(undefined)
    try {
      const blob = await getChatAttachmentBlob(attachment.id)
      const objectUrl = URL.createObjectURL(blob)
      const anchor = document.createElement('a')
      anchor.href = objectUrl
      anchor.download = attachment.fileName
      anchor.rel = 'noopener'
      anchor.click()
      window.setTimeout(() => URL.revokeObjectURL(objectUrl), 0)
    } catch {
      setError('Không thể tải tệp đính kèm.')
    } finally {
      setIsDownloading(false)
    }
  }

  return (
    <figure className={`chat-attachment ${isImage ? 'chat-attachment--image' : ''}`}>
      {isImage && (
        source
          ? <img src={source} alt={attachment.fileName} loading="lazy" />
          : <div className="chat-attachment__placeholder">{error || 'Đang tải ảnh...'}</div>
      )}
      <figcaption>
        <span>
          <strong>{attachment.fileName}</strong>
          <small>{formatFileSize(attachment.fileSize)}</small>
        </span>
        <button
          type="button"
          disabled={isDownloading}
          onClick={() => void download()}
        >
          {isDownloading ? 'Đang tải...' : 'Tải xuống'}
        </button>
      </figcaption>
      {error && !isImage && <small className="form-field__error">{error}</small>}
    </figure>
  )
}
