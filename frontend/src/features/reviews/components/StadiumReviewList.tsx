import { useEffect, useState } from 'react'

import { EmptyState, ErrorMessage, LoadingSpinner, Pagination } from '../../../components/ui'
import { useStadiumReviews } from '../hooks/useReviews'

interface StadiumReviewListProps {
  stadiumId: number
}

function formatReviewDate(value: string) {
  return new Intl.DateTimeFormat('vi-VN', {
    dateStyle: 'medium',
  }).format(new Date(value))
}

function ReviewStars({ rating }: { rating: number }) {
  return (
    <span className="review-stars" aria-label={`${rating} trên 5 sao`}>
      {Array.from({ length: 5 }, (_, index) => (
        <span
          className={index < rating ? 'review-stars__active' : ''}
          aria-hidden="true"
          key={index}
        >
          ★
        </span>
      ))}
    </span>
  )
}

export function StadiumReviewList({ stadiumId }: StadiumReviewListProps) {
  const [page, setPage] = useState(0)
  const reviewsQuery = useStadiumReviews(stadiumId, page)

  useEffect(() => {
    setPage(0)
  }, [stadiumId])

  const reviewsPage = reviewsQuery.data

  return (
    <section className="stadium-detail-section stadium-reviews" aria-labelledby="stadium-reviews-title">
      <div className="stadium-detail-section__heading">
        <div>
          <h2 id="stadium-reviews-title">Đánh giá từ khách hàng</h2>
          <p>
            {reviewsPage
              ? `${reviewsPage.totalElements} đánh giá đã đăng`
              : 'Trải nghiệm thực tế từ người đã đặt sân'}
          </p>
        </div>
        {reviewsQuery.isFetching && !reviewsQuery.isPending && <span>Đang cập nhật…</span>}
      </div>

      {reviewsQuery.isPending ? (
        <LoadingSpinner label="Đang tải đánh giá..." />
      ) : reviewsQuery.isError ? (
        <ErrorMessage
          message={reviewsQuery.error instanceof Error
            ? reviewsQuery.error.message
            : 'Không thể tải danh sách đánh giá.'}
          onRetry={() => void reviewsQuery.refetch()}
        />
      ) : !reviewsPage || reviewsPage.content.length === 0 ? (
        <EmptyState
          title="Chưa có đánh giá"
          description="Hãy là người đầu tiên chia sẻ trải nghiệm sau khi hoàn thành booking."
        />
      ) : (
        <>
          <div className="stadium-review-list">
            {reviewsPage.content.map((review) => (
              <article className="stadium-review-card" key={review.id}>
                <header>
                  <div>
                    <strong>{review.customerName}</strong>
                    <ReviewStars rating={review.rating} />
                  </div>
                  <time dateTime={review.createdAt}>{formatReviewDate(review.createdAt)}</time>
                </header>
                <p>{review.comment || 'Khách hàng không để lại nhận xét.'}</p>
              </article>
            ))}
          </div>
          <Pagination
            currentPage={reviewsPage.page + 1}
            totalPages={reviewsPage.totalPages}
            onPageChange={(nextPage) => setPage(nextPage - 1)}
          />
        </>
      )}
    </section>
  )
}
