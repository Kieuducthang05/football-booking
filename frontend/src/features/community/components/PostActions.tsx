import { Link } from 'react-router-dom'

import { usePostReaction } from '../hooks/usePostReaction'
import type { CommunityPost, ReactionType } from '../types/community'
import { ReactionPicker } from './ReactionPicker'
import { ReactionSummary } from './ReactionSummary'

interface PostActionsProps {
  post: CommunityPost
  onShare: () => void
}

export function PostActions({ post, onShare }: PostActionsProps) {
  const reactionMutation = usePostReaction()

  const selectReaction = (reaction: ReactionType | null) => {
    if (reactionMutation.isPending) return
    reactionMutation.mutate({ postId: post.id, reaction })
  }

  return (
    <footer className="post-actions">
      <div className="post-actions__summary">
        <ReactionSummary summary={post.reactionSummary} />
        <span>
          {post.commentCount.toLocaleString('vi-VN')} bình luận ·{' '}
          {post.shareCount.toLocaleString('vi-VN')} lượt chia sẻ
        </span>
      </div>
      <div className="post-actions__buttons">
        <ReactionPicker
          selected={post.myReaction}
          disabled={reactionMutation.isPending}
          onSelect={selectReaction}
        />
        <Link
          className="post-action-link"
          to={`/community/posts/${post.id}#comments`}
        >
          Bình luận
        </Link>
        <button
          className="post-action-link"
          type="button"
          disabled={post.status !== 'ACTIVE'}
          onClick={onShare}
        >
          Chia sẻ
        </button>
      </div>
      {reactionMutation.isError && (
        <p className="form-field__error" role="alert">
          {reactionMutation.error instanceof Error
            ? reactionMutation.error.message
            : 'Không thể cập nhật cảm xúc.'}
        </p>
      )}
    </footer>
  )
}
