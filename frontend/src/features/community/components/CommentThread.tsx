import { EmptyState, ErrorMessage, LoadingSpinner } from '../../../components/ui'
import {
  useCreatePostComment,
  usePostComments,
} from '../hooks/usePostComments'
import { CommentComposer } from './CommentComposer'
import { CommentItem } from './CommentItem'

interface CommentThreadProps {
  postId: number
}

export function CommentThread({ postId }: CommentThreadProps) {
  const commentsQuery = usePostComments(postId)
  const createMutation = useCreatePostComment(postId)
  const comments = commentsQuery.data?.pages.flatMap((page) => page.content) ?? []

  return (
    <section className="comment-thread" id="comments" aria-labelledby="comments-title">
      <header>
        <div>
          <p className="page-eyebrow">Trao đổi</p>
          <h2 id="comments-title">Bình luận</h2>
        </div>
      </header>

      <CommentComposer
        label="Viết bình luận mới"
        isSubmitting={createMutation.isPending}
        onSubmit={async (body) => {
          await createMutation.mutateAsync({ body })
        }}
      />

      {commentsQuery.isPending ? (
        <LoadingSpinner label="Đang tải bình luận..." size="large" />
      ) : commentsQuery.isError ? (
        <ErrorMessage
          message={commentsQuery.error instanceof Error
            ? commentsQuery.error.message
            : 'Không thể tải bình luận.'}
          onRetry={() => void commentsQuery.refetch()}
        />
      ) : comments.length === 0 ? (
        <EmptyState
          title="Chưa có bình luận"
          description="Hãy bắt đầu cuộc trò chuyện một cách tích cực và tôn trọng."
        />
      ) : (
        <div className="community-comment-list">
          {comments.map((comment) => (
            <CommentItem postId={postId} comment={comment} key={comment.id} />
          ))}
          {commentsQuery.hasNextPage && (
            <button
              className="button button--secondary community-load-more"
              type="button"
              disabled={commentsQuery.isFetchingNextPage}
              onClick={() => void commentsQuery.fetchNextPage()}
            >
              {commentsQuery.isFetchingNextPage ? 'Đang tải...' : 'Tải thêm bình luận'}
            </button>
          )}
        </div>
      )}
    </section>
  )
}
