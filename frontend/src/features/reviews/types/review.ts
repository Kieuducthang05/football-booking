export type ReviewStatus = 'PUBLISHED' | 'HIDDEN' | 'DELETED'

export interface Review {
  id: number
  bookingId: number
  customerId: number
  customerName: string
  stadiumId: number
  rating: number
  comment?: string | null
  status: ReviewStatus
  createdAt: string
  updatedAt: string
}

export interface ReviewPayload {
  rating: number
  comment?: string | null
}

export type PublicReview = Omit<Review, 'bookingId' | 'customerId'>

export interface ReviewPage {
  content: PublicReview[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  first: boolean
  last: boolean
}
