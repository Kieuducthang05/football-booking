import type { BookingStatus } from '../../bookings/types/booking'
import type { OwnerBookingStatusAction } from '../types/ownerBooking'

const ownerActionsByStatus: Record<
  BookingStatus,
  readonly OwnerBookingStatusAction[]
> = {
  PENDING_PAYMENT: [],
  PENDING_CONFIRMATION: ['confirm', 'reject'],
  CONFIRMED: ['complete'],
  COMPLETED: [],
  CANCELLED: [],
  REJECTED: [],
  EXPIRED: [],
}

export function getOwnerBookingStatusActions(status: BookingStatus) {
  return ownerActionsByStatus[status]
}
