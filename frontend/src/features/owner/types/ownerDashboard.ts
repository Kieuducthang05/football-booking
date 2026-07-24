import type { Booking } from '../../bookings/types/booking'

export interface OwnerDashboardData {
  stadiumCount: number
  fieldCount: number
  todayBookingCount: number
  pendingConfirmationCount: number
  recentBookings: Booking[]
  fieldNames: Record<number, string>
}
