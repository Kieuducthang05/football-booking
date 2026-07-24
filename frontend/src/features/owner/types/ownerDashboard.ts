import type { Booking } from '../../bookings/types/booking'

export type OwnerStadiumStatus =
  | 'DRAFT'
  | 'PENDING_APPROVAL'
  | 'ACTIVE'
  | 'INACTIVE'
  | 'REJECTED'

export type OwnerFieldStatus = 'ACTIVE' | 'INACTIVE'

export interface OwnerStadium {
  id: number
  ownerId: number
  name: string
  description?: string | null
  address: string
  ward?: string | null
  district: string
  city: string
  latitude: number
  longitude: number
  phone: string
  status: OwnerStadiumStatus
  createdAt: string
  updatedAt: string
}

export interface OwnerField {
  id: number
  stadiumId: number
  name: string
  fieldType: 'FIVE_A_SIDE' | 'SEVEN_A_SIDE' | 'ELEVEN_A_SIDE'
  surfaceType?: string | null
  capacity?: number | null
  description?: string | null
  status: OwnerFieldStatus
  createdAt: string
  updatedAt: string
}

export interface OwnerDashboardData {
  stadiumCount: number
  fieldCount: number
  todayBookingCount: number
  pendingConfirmationCount: number
  recentBookings: Booking[]
  fieldNames: Record<number, string>
}
