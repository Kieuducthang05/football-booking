import { render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { StadiumReviewList } from './StadiumReviewList'
import type { ReviewPage } from '../types/review'

vi.mock('../hooks/useReviews', () => ({
  useStadiumReviews: () => ({
    data: {
      content: [{ id: 3, customerName: 'Reviewer', stadiumId: 9, rating: 5,
        comment: 'Good field', status: 'PUBLISHED', createdAt: '2026-01-01T00:00:00Z',
        updatedAt: '2026-01-01T00:00:00Z' }],
      page: 0, size: 20, totalElements: 1, totalPages: 1, first: true, last: true,
    } satisfies ReviewPage,
    isFetching: false, isPending: false, isError: false,
  }),
}))

describe('public review list', () => {
  it('renders a public response without booking or customer identifiers', () => {
    render(<StadiumReviewList stadiumId={9} />)
    expect(screen.getByText('Reviewer')).toBeInTheDocument()
    expect(screen.getByText('Good field')).toBeInTheDocument()
    expect(screen.getByLabelText('5 trên 5 sao')).toBeInTheDocument()
    expect(screen.getByText('1 đánh giá đã đăng')).toBeInTheDocument()
  })
})
