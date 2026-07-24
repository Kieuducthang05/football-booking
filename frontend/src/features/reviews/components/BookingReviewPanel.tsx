import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'

import { ApiError } from '../../../api/apiError'
import { ConfirmDialog, ErrorMessage } from '../../../components/ui'
import {
  useCreateBookingReview,
  useDeleteReview,
  useUpdateReview,
} from '../hooks/useReviews'
import type { Review } from '../types/review'
import { RatingInput } from './RatingInput'

interface BookingReviewPanelProps {
  bookingId: number
}

export function BookingReviewPanel({ bookingId }: BookingReviewPanelProps) {
  const createMutation = useCreateBookingReview()
  const updateMutation = useUpdateReview()
  const deleteMutation = useDeleteReview()
  const [review, setReview] = useState<Review>()
  const [rating, setRating] = useState(5)
  const [comment, setComment] = useState('')
  const [submissionError, setSubmissionError] = useState<string>()
  const [alreadyReviewed, setAlreadyReviewed] = useState(false)
  const [wasDeleted, setWasDeleted] = useState(false)
  const [isDeleteOpen, setIsDeleteOpen] = useState(false)
  const isSaving = createMutation.isPending || updateMutation.isPending

  const submitReview = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (isSaving || rating < 1 || rating > 5) return

    setSubmissionError(undefined)
    const payload = {
      rating,
      comment: comment.trim() || null,
    }

    try {
      const savedReview = review
        ? await updateMutation.mutateAsync({ reviewId: review.id, payload })
        : await createMutation.mutateAsync({ bookingId, payload })
      setReview(savedReview)
      setRating(savedReview.rating)
      setComment(savedReview.comment ?? '')
    } catch (error) {
      if (error instanceof ApiError && error.code === 'REVIEW_ALREADY_EXISTS') {
        setAlreadyReviewed(true)
        setSubmissionError(undefined)
        return
      }

      setSubmissionError(error instanceof Error
        ? error.message
        : 'Không thể lưu đánh giá vào lúc này.')
    }
  }

  const confirmDelete = async () => {
    if (!review || deleteMutation.isPending) return

    setSubmissionError(undefined)
    try {
      await deleteMutation.mutateAsync({
        reviewId: review.id,
        stadiumId: review.stadiumId,
      })
      setIsDeleteOpen(false)
      setReview(undefined)
      setWasDeleted(true)
    } catch (error) {
      setIsDeleteOpen(false)
      setSubmissionError(error instanceof Error
        ? error.message
        : 'Không thể xóa đánh giá vào lúc này.')
    }
  }

  return (
    <section className="booking-review-card" aria-labelledby="booking-review-title">
      <div className="booking-review-card__heading">
        <div>
          <p className="page-eyebrow">Review</p>
          <h2 id="booking-review-title">Đánh giá sân</h2>
        </div>
        {review && <span>Đã đăng</span>}
      </div>

      {alreadyReviewed ? (
        <p className="booking-review-card__notice" role="status">
          Booking này đã có đánh giá nên không thể tạo thêm.
        </p>
      ) : wasDeleted ? (
        <p className="booking-review-card__notice" role="status">
          Đánh giá đã được xóa. Backend chỉ cho phép một đánh giá cho mỗi booking.
        </p>
      ) : (
        <form className="review-form" onSubmit={(event) => void submitReview(event)}>
          <RatingInput value={rating} disabled={isSaving} onChange={setRating} />
          <label className="review-form__comment" htmlFor={`review-comment-${bookingId}`}>
            <span>Nhận xét</span>
            <textarea
              id={`review-comment-${bookingId}`}
              rows={4}
              maxLength={2000}
              value={comment}
              disabled={isSaving}
              placeholder="Chia sẻ trải nghiệm của bạn (không bắt buộc)"
              onChange={(event) => setComment(event.target.value)}
            />
            <small>{comment.length}/2000 ký tự</small>
          </label>

          {submissionError && (
            <ErrorMessage title="Chưa thể lưu đánh giá" message={submissionError} />
          )}

          <div className="review-form__actions">
            {review && (
              <>
                <Link className="button button--secondary" to={`/fields/${review.stadiumId}`}>
                  Xem đánh giá tại sân
                </Link>
                <button
                  className="button button--danger-outline"
                  type="button"
                  disabled={isSaving}
                  onClick={() => setIsDeleteOpen(true)}
                >
                  Xóa đánh giá
                </button>
              </>
            )}
            <button className="button" type="submit" disabled={isSaving}>
              {isSaving
                ? 'Đang lưu...'
                : review
                  ? 'Lưu thay đổi'
                  : 'Gửi đánh giá'}
            </button>
          </div>
        </form>
      )}

      <ConfirmDialog
        isOpen={isDeleteOpen}
        title="Xóa đánh giá?"
        message="Đánh giá sẽ không còn hiển thị công khai và booking này không thể tạo đánh giá mới."
        confirmLabel="Xóa đánh giá"
        cancelLabel="Giữ đánh giá"
        isDangerous
        isLoading={deleteMutation.isPending}
        onCancel={() => !deleteMutation.isPending && setIsDeleteOpen(false)}
        onConfirm={() => void confirmDelete()}
      />
    </section>
  )
}
