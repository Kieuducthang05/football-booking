import type { BookingStatus } from '../../bookings/types/booking'
import type { OwnerBooking, OwnerBookingStatusAction } from '../types/ownerBooking'

const ownerActionsByStatus: Record<
  BookingStatus,
  readonly OwnerBookingStatusAction[]
> = {
  PENDING_PAYMENT: [],
  PENDING_CONFIRMATION: ['confirm', 'reject'],
  CONFIRMED: [],
  COMPLETED: [],
  CANCELLED: [],
  REJECTED: [],
  EXPIRED: [],
}

export function getOwnerBookingStatusActions(status: BookingStatus, booking?: OwnerBooking): readonly OwnerBookingStatusAction[] {
  if (status === 'CONFIRMED' && booking?.source === 'OFFLINE_BOOKING'
    && booking.ownerActions?.complete === true) return ['complete']
  return ownerActionsByStatus[status]
}
