import { Link, useParams } from 'react-router-dom'

import { PageContainer } from '../../../components/layout'
import { ErrorMessage, LoadingSpinner } from '../../../components/ui'
import { CommentThread } from '../components/CommentThread'
import { PostCard } from '../components/PostCard'
import { useCommunityPost } from '../hooks/useCommunityFeed'

export function CommunityPostDetailPage() {
  const { postId } = useParams()
  const parsedPostId = Number(postId)
  const isValidId = Number.isSafeInteger(parsedPostId) && parsedPostId > 0
  const postQuery = useCommunityPost(parsedPostId)

  if (!isValidId) {
    return (
      <PageContainer className="community-page community-detail-page">
        <ErrorMessage
          title="Đường dẫn không hợp lệ"
          message="Mã bài viết không đúng."
        />
        <Link className="button button--secondary" to="/community">Về cộng đồng</Link>
      </PageContainer>
    )
  }

  return (
    <PageContainer className="community-page community-detail-page">
      <nav className="community-breadcrumb" aria-label="Điều hướng">
        <Link to="/community">← Trở lại cộng đồng</Link>
      </nav>

      {postQuery.isPending ? (
        <LoadingSpinner label="Đang tải bài viết..." size="large" />
      ) : postQuery.isError || !postQuery.data ? (
        <ErrorMessage
          title="Không thể mở bài viết"
          message={postQuery.error instanceof Error
            ? postQuery.error.message
            : 'Bài viết không tồn tại hoặc không còn khả dụng.'}
          onRetry={() => void postQuery.refetch()}
        />
      ) : (
        <div className="community-detail-layout">
          <PostCard post={postQuery.data} detail />
          <CommentThread postId={parsedPostId} />
        </div>
      )}
    </PageContainer>
  )
}
