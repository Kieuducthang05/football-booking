import { keepPreviousData, useQuery, useQueryClient } from '@tanstack/react-query'
import { useSessionMutation as useMutation } from '../../../api/useSessionMutation'

import { stadiumQueryKeys } from '../../stadiums/hooks/useStadiums'
import {
  createBookingReview,
  deleteReview,
  getStadiumReviews,
  updateReview,
} from '../api/reviewApi'
import type { ReviewPayload } from '../types/review'

export const reviewQueryKeys = {
  all: ['reviews'] as const,
  stadium: (stadiumId: number) => [...reviewQueryKeys.all, 'stadium', stadiumId] as const,
  stadiumPage: (stadiumId: number, page: number, size: number) => [
    ...reviewQueryKeys.stadium(stadiumId),
    page,
    size,
  ] as const,
}

function useRefreshStadiumReviews() {
  const queryClient = useQueryClient()

  return (stadiumId: number) => {
    void queryClient.invalidateQueries({ queryKey: reviewQueryKeys.stadium(stadiumId) })
    void queryClient.invalidateQueries({ queryKey: stadiumQueryKeys.detail(stadiumId) })
    void queryClient.invalidateQueries({ queryKey: stadiumQueryKeys.all, exact: false })
  }
}

export function useStadiumReviews(stadiumId: number, page: number, size = 5) {
  return useQuery({
    queryKey: reviewQueryKeys.stadiumPage(stadiumId, page, size),
    queryFn: () => getStadiumReviews(stadiumId, page, size),
    enabled: Number.isSafeInteger(stadiumId) && stadiumId > 0,
    placeholderData: keepPreviousData,
  })
}

export function useCreateBookingReview() {
  const refreshStadiumReviews = useRefreshStadiumReviews()

  return useMutation({
    mutationFn: ({ bookingId, payload }: {
      bookingId: number
      payload: ReviewPayload
    }) => createBookingReview(bookingId, payload),
    onSuccess: (review) => refreshStadiumReviews(review.stadiumId),
  })
}

export function useUpdateReview() {
  const refreshStadiumReviews = useRefreshStadiumReviews()

  return useMutation({
    mutationFn: ({ reviewId, payload }: {
      reviewId: number
      payload: ReviewPayload
    }) => updateReview(reviewId, payload),
    onSuccess: (review) => refreshStadiumReviews(review.stadiumId),
  })
}

export function useDeleteReview() {
  const refreshStadiumReviews = useRefreshStadiumReviews()

  return useMutation({
    mutationFn: ({ reviewId }: { reviewId: number; stadiumId: number }) => deleteReview(reviewId),
    onSuccess: (_data, variables) => refreshStadiumReviews(variables.stadiumId),
  })
}
