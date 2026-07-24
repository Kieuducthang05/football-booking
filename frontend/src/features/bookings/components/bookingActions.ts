import type { BookingStatus } from '../types/booking'

const cancellableStatuses = new Set<BookingStatus>([
  'PENDING_PAYMENT',
  'PENDING_CONFIRMATION',
  'CONFIRMED',
])

export function canCancelBooking(status: BookingStatus) {
  return cancellableStatuses.has(status)
}
