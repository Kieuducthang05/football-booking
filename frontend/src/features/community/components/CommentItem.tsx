import { useState } from 'react'

import { resolveApiAssetUrl } from '../../../api/assetUrl'
import { ConfirmDialog, ErrorMessage, LoadingSpinner } from '../../../components/ui'
import {
  useCommentReplies,
  useCreateCommentReply,
  useDeleteComment,
  useUpdateComment,
} from '../hooks/usePostComments'
import { commentSchema } from '../schemas/commentSchemas'
import type { CommunityComment } from '../types/community'
import { formatCommunityTime, roleLabels } from './communityFormatters'
import { CommentComposer } from './CommentComposer'
import { ReportContentModal } from './ReportContentModal'

interface CommentItemProps {
  postId: number
  comment: CommunityComment
  isReply?: boolean
}

export function CommentItem({
  postId,
  comment,
  isReply = false,
}: CommentItemProps) {
  const [showReplies, setShowReplies] = useState(false)
  const [showReplyComposer, setShowReplyComposer] = useState(false)
  const [isEditing, setIsEditing] = useState(false)
  const [editBody, setEditBody] = useState(comment.body)
  const [editError, setEditError] = useState<string>()
  const [isDeleting, setIsDeleting] = useState(false)
  const [isReporting, setIsReporting] = useState(false)
  const [statusMessage, setStatusMessage] = useState<string>()
  const repliesQuery = useCommentReplies(comment.id, showReplies && !isReply)
  const replyMutation = useCreateCommentReply(postId, comment.id)
  const updateMutation = useUpdateComment()
  const deleteMutation = useDeleteComment(postId)
  const initial = comment.author.fullName.trim().charAt(0).toLocaleUpperCase('vi-VN') || '?'

  const update = async () => {
    const result = commentSchema.safeParse({ body: editBody })
    if (!result.success) {
      setEditError(result.error.issues[0]?.message)
      return
    }

    setEditError(undefined)
    try {
      await updateMutation.mutateAsync({ commentId: comment.id, body: result.data.body })
      setIsEditing(false)
    } catch (error) {
      setEditError(error instanceof Error ? error.message : 'Không thể sửa bình luận.')
    }
  }

  const remove = async () => {
    try {
      await deleteMutation.mutateAsync(comment.id)
      setIsDeleting(false)
    } catch (error) {
      setIsDeleting(false)
      setStatusMessage(error instanceof Error ? error.message : 'Không thể xóa bình luận.')
    }
  }

  const replies = repliesQuery.data?.pages.flatMap((page) => page.content) ?? []

  return (
    <article className={`community-comment ${isReply ? 'community-comment--reply' : ''}`}>
      <div className="community-avatar community-avatar--small" aria-hidden="true">
        {comment.author.avatarUrl
          ? <img src={resolveApiAssetUrl(comment.author.avatarUrl)} alt="" />
          : <span>{initial}</span>}
      </div>
      <div className="community-comment__content">
        <div className="community-comment__bubble">
          <header>
            <div>
              <strong>{comment.author.fullName}</strong>
              <small>{roleLabels[comment.author.role]}</small>
            </div>
            {(comment.permissions.canEdit
              || comment.permissions.canDelete
              || comment.permissions.canReport) && (
              <details className="comment-menu">
                <summary aria-label="Mở menu bình luận">•••</summary>
                <div>
                  {comment.permissions.canEdit && comment.status === 'ACTIVE' && (
                    <button type="button" onClick={() => setIsEditing(true)}>Chỉnh sửa</button>
                  )}
                  {comment.permissions.canDelete && (
                    <button type="button" onClick={() => setIsDeleting(true)}>Xóa</button>
                  )}
                  {comment.permissions.canReport && comment.status === 'ACTIVE' && (
                    <button type="button" onClick={() => setIsReporting(true)}>Báo cáo</button>
                  )}
                </div>
              </details>
            )}
          </header>
          {isEditing ? (
            <div className="comment-edit">
              <textarea
                value={editBody}
                rows={3}
                maxLength={2_000}
                onChange={(event) => setEditBody(event.target.value)}
              />
              <div>
                <button
                  className="button button--secondary"
                  type="button"
                  onClick={() => {
                    setIsEditing(false)
                    setEditBody(comment.body)
                    setEditError(undefined)
                  }}
                >
                  Hủy
                </button>
                <button
                  className="button"
                  type="button"
                  disabled={updateMutation.isPending}
                  onClick={() => void update()}
                >
                  {updateMutation.isPending ? 'Đang lưu...' : 'Lưu'}
                </button>
              </div>
              {editError && <span className="form-field__error" role="alert">{editError}</span>}
            </div>
          ) : (
            <p className={comment.status === 'DELETED' ? 'community-comment__deleted' : ''}>
              {comment.status === 'DELETED' ? 'Bình luận đã bị xóa.' : comment.body}
            </p>
          )}
        </div>

        <div className="community-comment__meta">
          <time dateTime={comment.createdAt}>{formatCommunityTime(comment.createdAt)}</time>
          {comment.editedAt && <span>Đã chỉnh sửa</span>}
          {!isReply && comment.status === 'ACTIVE' && (
            <button type="button" onClick={() => setShowReplyComposer((value) => !value)}>
              Trả lời
            </button>
          )}
          {!isReply && comment.replyCount > 0 && (
            <button type="button" onClick={() => setShowReplies((value) => !value)}>
              {showReplies ? 'Ẩn trả lời' : `Xem ${comment.replyCount} trả lời`}
            </button>
          )}
        </div>

        {showReplyComposer && !isReply && (
          <CommentComposer
            label={`Trả lời ${comment.author.fullName}`}
            placeholder={`Trả lời ${comment.author.fullName}...`}
            submitLabel="Trả lời"
            autoFocus
            isSubmitting={replyMutation.isPending}
            onCancel={() => setShowReplyComposer(false)}
            onSubmit={async (body) => {
              await replyMutation.mutateAsync({ body })
              setShowReplyComposer(false)
              setShowReplies(true)
            }}
          />
        )}

        {showReplies && !isReply && (
          <div className="community-replies">
            {repliesQuery.isPending ? (
              <LoadingSpinner label="Đang tải câu trả lời..." />
            ) : repliesQuery.isError ? (
              <ErrorMessage
                message={repliesQuery.error instanceof Error
                  ? repliesQuery.error.message
                  : 'Không thể tải câu trả lời.'}
                onRetry={() => void repliesQuery.refetch()}
              />
            ) : (
              <>
                {replies.map((reply) => (
                  <CommentItem
                    postId={postId}
                    comment={reply}
                    isReply
                    key={reply.id}
                  />
                ))}
                {repliesQuery.hasNextPage && (
                  <button
                    className="community-load-more-link"
                    type="button"
                    disabled={repliesQuery.isFetchingNextPage}
                    onClick={() => void repliesQuery.fetchNextPage()}
                  >
                    {repliesQuery.isFetchingNextPage ? 'Đang tải...' : 'Xem thêm trả lời'}
                  </button>
                )}
              </>
            )}
          </div>
        )}

        {statusMessage && <p className="form-field__error" role="alert">{statusMessage}</p>}
      </div>

      <ConfirmDialog
        isOpen={isDeleting}
        title="Xóa bình luận?"
        message="Bình luận sẽ được thay bằng thông báo đã xóa; các câu trả lời vẫn được giữ."
        confirmLabel="Xóa bình luận"
        isDangerous
        isLoading={deleteMutation.isPending}
        onCancel={() => setIsDeleting(false)}
        onConfirm={() => void remove()}
      />
      <ReportContentModal
        isOpen={isReporting}
        targetType="COMMENT"
        targetId={comment.id}
        onClose={() => setIsReporting(false)}
        onReported={() => setStatusMessage('Đã gửi báo cáo bình luận.')}
      />
    </article>
  )
}
