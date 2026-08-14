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
          <svg className="post-action-icon" viewBox="0 0 24 24" aria-hidden="true">
            <path d="M20.5 11.5a8.3 8.3 0 0 1-8.5 8 9.3 9.3 0 0 1-3.4-.7L4 20l1.3-3.8a7.7 7.7 0 0 1-1.8-4.7 8.3 8.3 0 0 1 8.5-8 8.3 8.3 0 0 1 8.5 8Z" />
          </svg>
          Bình luận
        </Link>
        <button
          className="post-action-link"
          type="button"
          disabled={post.status !== 'ACTIVE'}
          onClick={onShare}
        >
          <svg className="post-action-icon" viewBox="0 0 24 24" aria-hidden="true">
            <path d="m13.5 5 6 5.5-6 5.5v-3.2c-4.5 0-7.4 1.4-9 4.2.5-5.2 3.5-8 9-8V5Z" />
          </svg>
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
