import { useEffect, useState } from 'react'

import { Modal } from '../../../components/ui'
import { useSharePost } from '../hooks/useCreatePost'
import { sharePostSchema } from '../schemas/postSchemas'
import type { CommunityPost } from '../types/community'

async function copyText(value: string) {
  if (navigator.clipboard?.writeText) {
    await navigator.clipboard.writeText(value)
    return
  }

  const input = document.createElement('textarea')
  input.value = value
  input.style.position = 'fixed'
  input.style.opacity = '0'
  document.body.append(input)
  input.select()
  const copied = document.execCommand('copy')
  input.remove()
  if (!copied) throw new Error('Trình duyệt không hỗ trợ sao chép tự động.')
}

interface SharePostModalProps {
  isOpen: boolean
  post: CommunityPost
  onClose: () => void
  onShared?: (post: CommunityPost) => void
}

export function SharePostModal({
  isOpen,
  post,
  onClose,
  onShared,
}: SharePostModalProps) {
  const [body, setBody] = useState('')
  const [error, setError] = useState<string>()
  const [copyStatus, setCopyStatus] = useState<string>()
  const shareMutation = useSharePost(post.id)
  const original = post.sharedPost ?? post
  const canShare = original.status === 'ACTIVE' && original.author !== null
    && (!post.sharedPost || post.sharedPost.available)

  useEffect(() => {
    if (!isOpen) {
      setBody('')
      setError(undefined)
      setCopyStatus(undefined)
      shareMutation.reset()
    }
  }, [isOpen]) // eslint-disable-line react-hooks/exhaustive-deps

  const share = async () => {
    if (shareMutation.isPending || !canShare) return
    const result = sharePostSchema.safeParse({ body })
    if (!result.success) {
      setError(result.error.issues[0]?.message)
      return
    }

    setError(undefined)
    try {
      const sharedPost = await shareMutation.mutateAsync({
        body: result.data.body || null,
      })
      onShared?.(sharedPost)
      onClose()
    } catch (shareError) {
      setError(shareError instanceof Error
        ? shareError.message
        : 'Không thể chia sẻ bài viết.')
    }
  }

  const copyLink = async () => {
    setCopyStatus(undefined)
    try {
      await copyText(`${window.location.origin}/community/posts/${post.id}`)
      setCopyStatus('Đã sao chép liên kết.')
    } catch (copyError) {
      setCopyStatus(copyError instanceof Error
        ? copyError.message
        : 'Không thể sao chép liên kết.')
    }
  }

  return (
    <Modal
      isOpen={isOpen}
      title="Chia sẻ bài viết"
      onClose={onClose}
      footer={(
        <>
          <button
            className="button button--secondary"
            type="button"
            disabled={shareMutation.isPending}
            onClick={() => void copyLink()}
          >
            Sao chép liên kết
          </button>
          <button
            className="button"
            type="button"
            disabled={shareMutation.isPending || !canShare}
            onClick={() => void share()}
          >
            {shareMutation.isPending ? 'Đang chia sẻ...' : 'Chia sẻ ngay'}
          </button>
        </>
      )}
    >
      <div className="community-modal-form">
        <label>
          <span>Nội dung của bạn</span>
          <textarea
            value={body}
            rows={4}
            maxLength={5_000}
            placeholder="Bạn muốn nói gì về bài viết này?"
            onChange={(event) => setBody(event.target.value)}
          />
          <small>{body.length}/5000</small>
        </label>
        <article className="shared-post-preview">
          {canShare && original.author && <strong>{original.author.fullName}</strong>}
          <p>{canShare
            ? original.body || 'Bài viết có hình ảnh.'
            : 'Nội dung gốc hiện không thể xem.'}</p>
        </article>
        {copyStatus && <p className="community-copy-status" role="status">{copyStatus}</p>}
        {error && <p className="form-field__error" role="alert">{error}</p>}
      </div>
    </Modal>
  )
}
