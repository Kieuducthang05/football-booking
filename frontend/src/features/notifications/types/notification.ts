export type NotificationType =
  | 'OWNER_REQUEST_SUBMITTED'
  | 'OWNER_REQUEST_APPROVED'
  | 'OWNER_REQUEST_REJECTED'
  | 'STADIUM_APPROVED'
  | 'STADIUM_REJECTED'
  | 'BOOKING_CREATED'
  | 'BOOKING_CONFIRMED'
  | 'BOOKING_REJECTED'
  | 'BOOKING_COMPLETED'
  | 'BOOKING_CANCELLED'
  | 'BOOKING_STATUS_CHANGED'
  | 'PAYMENT_PAID'
  | 'PAYMENT_FAILED'
  | 'PAYMENT_CANCELLED'
  | 'PAYMENT_REFUNDED'

export interface Notification {
  id: number
  type: NotificationType
  title: string
  message: string
  referenceType?: string | null
  referenceId?: number | null
  readAt?: string | null
  createdAt: string
}

export interface NotificationPage {
  content: Notification[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  first: boolean
  last: boolean
}

export interface NotificationFilters {
  unread?: boolean
  page: number
  size: number
}
