import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'

import { ConfirmDialog } from '../../../components/ui'
import {
  useDeletePost,
  useUpdatePost,
} from '../hooks/useCreatePost'
import { postBodySchema } from '../schemas/postSchemas'
import type { CommunityPost } from '../types/community'
import { PostActions } from './PostActions'
import { PostHeader } from './PostHeader'
import { PostMediaGallery } from './PostMediaGallery'
import { ReportContentModal } from './ReportContentModal'
import { SharePostModal } from './SharePostModal'

interface PostCardProps {
  post: CommunityPost
  detail?: boolean
}

export function PostCard({ post, detail = false }: PostCardProps) {
  const navigate = useNavigate()
  const [isEditing, setIsEditing] = useState(false)
  const [editBody, setEditBody] = useState(post.body ?? '')
  const [editError, setEditError] = useState<string>()
  const [isDeleting, setIsDeleting] = useState(false)
  const [isSharing, setIsSharing] = useState(false)
  const [isReporting, setIsReporting] = useState(false)
  const [statusMessage, setStatusMessage] = useState<string>()
  const updateMutation = useUpdatePost(post.id)
  const deleteMutation = useDeletePost()

  const updatePost = async () => {
    if (updateMutation.isPending) return
    const result = postBodySchema.safeParse(editBody)
    if (!result.success) {
      setEditError(result.error.issues[0]?.message)
      return
    }
    if (!result.data && post.media.length === 0 && !post.sharedPost) {
      setEditError('Bài viết phải có nội dung hoặc hình ảnh.')
      return
    }

    setEditError(undefined)
    try {
      await updateMutation.mutateAsync({ body: result.data || null })
      setIsEditing(false)
      setStatusMessage('Đã cập nhật bài viết.')
    } catch (error) {
      setEditError(error instanceof Error ? error.message : 'Không thể cập nhật bài viết.')
    }
  }

  const deletePost = async () => {
    if (deleteMutation.isPending) return
    try {
      await deleteMutation.mutateAsync(post.id)
      setIsDeleting(false)
      if (detail) navigate('/community', { replace: true })
    } catch {
      setIsDeleting(false)
      setStatusMessage('Không thể xóa bài viết. Vui lòng thử lại.')
    }
  }

  const original = post.sharedPost

  return (
    <article className={`community-post ${detail ? 'community-post--detail' : ''}`}>
      <PostHeader
        post={post}
        onEdit={() => {
          setEditBody(post.body ?? '')
          setIsEditing(true)
        }}
        onDelete={() => setIsDeleting(true)}
        onReport={() => setIsReporting(true)}
      />

      {isEditing ? (
        <div className="post-edit-form">
          <label>
            <span className="sr-only">Chỉnh sửa nội dung bài viết</span>
            <textarea
              value={editBody}
              rows={4}
              maxLength={5_000}
              onChange={(event) => setEditBody(event.target.value)}
            />
          </label>
          <div>
            <small>{editBody.length}/5000</small>
            <button
              className="button button--secondary"
              type="button"
              disabled={updateMutation.isPending}
              onClick={() => {
                setIsEditing(false)
                setEditError(undefined)
              }}
            >
              Hủy
            </button>
            <button
              className="button"
              type="button"
              disabled={updateMutation.isPending}
              onClick={() => void updatePost()}
            >
              {updateMutation.isPending ? 'Đang lưu...' : 'Lưu thay đổi'}
            </button>
          </div>
          {editError && <p className="form-field__error" role="alert">{editError}</p>}
        </div>
      ) : post.body ? (
        <p className="community-post__body">{post.body}</p>
      ) : null}

      <PostMediaGallery media={post.media} authorName={post.author.fullName} />

      {original && (
        <article className={`shared-post ${!original.available || original.status !== 'ACTIVE' ? 'shared-post--unavailable' : ''}`}>
          {original.available && original.status === 'ACTIVE' && original.author ? (
            <>
              <header>
                <strong>{original.author.fullName}</strong>
                <Link to={`/community/posts/${original.id}`}>Xem bài gốc</Link>
              </header>
              {original.body && <p className="community-post__body">{original.body}</p>}
              <PostMediaGallery media={original.media} authorName={original.author.fullName} />
            </>
          ) : (
            <p>Nội dung gốc hiện không thể xem.</p>
          )}
        </article>
      )}

      <PostActions post={post} onShare={() => setIsSharing(true)} />

      {statusMessage && (
        <p className="community-inline-status" role="status">{statusMessage}</p>
      )}

      <ConfirmDialog
        isOpen={isDeleting}
        title="Xóa bài viết?"
        message="Bài viết sẽ bị xóa khỏi cộng đồng và không thể khôi phục."
        confirmLabel="Xóa bài"
        isDangerous
        isLoading={deleteMutation.isPending}
        onCancel={() => setIsDeleting(false)}
        onConfirm={() => void deletePost()}
      />
      <SharePostModal
        isOpen={isSharing}
        post={post}
        onClose={() => setIsSharing(false)}
        onShared={(sharedPost) => navigate(`/community/posts/${sharedPost.id}`)}
      />
      <ReportContentModal
        isOpen={isReporting}
        targetType="POST"
        targetId={post.id}
        onClose={() => setIsReporting(false)}
        onReported={() => setStatusMessage('Đã gửi báo cáo để quản trị viên xem xét.')}
      />
    </article>
  )
}
