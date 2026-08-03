export type NotificationType =
  | 'STADIUM_APPLICATION_SUBMITTED'
  | 'STADIUM_APPLICATION_APPROVED'
  | 'STADIUM_APPLICATION_REJECTED'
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
  | 'POST_COMMENTED'
  | 'COMMENT_REPLIED'
  | 'POST_SHARED'
  | 'POST_REACTED'
  | 'COMMUNITY_CONTENT_MODERATED'
  | 'CONTENT_REPORT_RESOLVED'
  | 'CHAT_MESSAGE_RECEIVED'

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
