import { useEffect, useRef } from 'react'

import { PageContainer } from '../../../components/layout'
import { EmptyState, ErrorMessage } from '../../../components/ui'
import { CommunityFeedSkeleton } from '../components/CommunityFeedSkeleton'
import { PostCard } from '../components/PostCard'
import { PostComposer } from '../components/PostComposer'
import { useCommunityFeed } from '../hooks/useCommunityFeed'

const SCROLL_KEY = 'community:feed-scroll'

export function CommunityFeedPage() {
  const feedQuery = useCommunityFeed()
  const restoredScroll = useRef(false)
  const posts = feedQuery.data?.pages.flatMap((page) => page.content) ?? []

  useEffect(() => () => {
    try {
      sessionStorage.setItem(SCROLL_KEY, String(window.scrollY))
    } catch {
      // Scroll restoration is best effort.
    }
  }, [])

  useEffect(() => {
    if (restoredScroll.current || posts.length === 0) return
    restoredScroll.current = true
    try {
      const position = Number(sessionStorage.getItem(SCROLL_KEY))
      if (Number.isFinite(position) && position > 0) {
        requestAnimationFrame(() => window.scrollTo({ top: position }))
      }
    } catch {
      // Keep the browser's default position when storage is unavailable.
    }
  }, [posts.length])

  return (
    <PageContainer className="community-page">
      <header className="community-page__hero">
        <div>
          <p className="page-eyebrow">Football Booking Community</p>
          <h1>Cộng đồng bóng đá</h1>
          <p>
            Tìm đồng đội, chia sẻ khoảnh khắc và kết nối với những người cùng đam mê.
          </p>
        </div>
        <div className="community-page__guideline">
          <strong>Chơi đẹp cả trên sân lẫn diễn đàn</strong>
          <span>Hãy tôn trọng, bảo vệ thông tin cá nhân và báo cáo nội dung xấu.</span>
        </div>
      </header>

      <div className="community-layout">
        <main className="community-feed">
          <PostComposer
            onCreated={() => {
              window.scrollTo({ top: 0, behavior: 'smooth' })
            }}
          />

          {feedQuery.isPending ? (
            <CommunityFeedSkeleton />
          ) : feedQuery.isError ? (
            <ErrorMessage
              title="Chưa thể tải bảng tin"
              message={feedQuery.error instanceof Error
                ? feedQuery.error.message
                : 'Đã có lỗi xảy ra khi tải bài viết.'}
              onRetry={() => void feedQuery.refetch()}
            />
          ) : posts.length === 0 ? (
            <EmptyState
              title="Cộng đồng đang chờ bài viết đầu tiên"
              description="Hãy chia sẻ một câu chuyện, lịch giao hữu hoặc kinh nghiệm chơi bóng."
            />
          ) : (
            <>
              <div className="community-post-list" aria-live="polite">
                {posts.map((post) => <PostCard post={post} key={post.id} />)}
              </div>
              {feedQuery.hasNextPage && (
                <button
                  className="button button--secondary community-load-more"
                  type="button"
                  disabled={feedQuery.isFetchingNextPage}
                  onClick={() => void feedQuery.fetchNextPage()}
                >
                  {feedQuery.isFetchingNextPage ? 'Đang tải thêm...' : 'Tải thêm bài viết'}
                </button>
              )}
            </>
          )}
        </main>

        <aside className="community-sidebar" aria-label="Thông tin cộng đồng">
          <section>
            <h2>Gợi ý đăng bài</h2>
            <ul>
              <li>Tìm đội hoặc đối thủ giao hữu.</li>
              <li>Chia sẻ đánh giá sân và trải nghiệm.</li>
              <li>Hỏi đáp chiến thuật, luật và dụng cụ.</li>
            </ul>
          </section>
          <section>
            <h2>Nguyên tắc</h2>
            <p>Nội dung có thể bị ẩn khi vi phạm tiêu chuẩn cộng đồng.</p>
          </section>
        </aside>
      </div>
    </PageContainer>
  )
}
