import { apiClient } from '../../../api/apiClient'
import type { Review, ReviewPage, ReviewPayload } from '../types/review'

export async function getStadiumReviews(stadiumId: number, page: number, size: number) {
  const response = await apiClient.get<ReviewPage>(`/api/stadiums/${stadiumId}/reviews`, {
    params: { page, size },
    skipAuthRefresh: true,
  })

  return response.data
}

export async function createBookingReview(bookingId: number, payload: ReviewPayload) {
  const response = await apiClient.post<Review>(`/api/bookings/${bookingId}/review`, payload)

  return response.data
}

export async function updateReview(reviewId: number, payload: ReviewPayload) {
  const response = await apiClient.put<Review>(`/api/reviews/${reviewId}`, payload)

  return response.data
}

export async function deleteReview(reviewId: number) {
  await apiClient.delete(`/api/reviews/${reviewId}`)
}
