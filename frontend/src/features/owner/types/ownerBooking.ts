import type {
  Booking,
  BookingStatus,
} from '../../bookings/types/booking'
import type {
  OwnerField,
  OwnerStadium,
} from './ownerStadium'

export interface OwnerBookingFilters {
  stadiumId?: number
  fieldId?: number
  date?: string
  status?: BookingStatus
  page: number
  size: number
}

export interface OwnerBookingCatalog {
  stadiums: OwnerStadium[]
  fields: OwnerField[]
}

export type OwnerBookingStatusAction = 'confirm' | 'reject' | 'complete'

export interface OwnerBookingStatusActionRequest {
  action: OwnerBookingStatusAction
  reason?: string
}

export interface CreateOwnerOfflineBookingRequest {
  customerId: number
  fieldId: number
  bookingDate: string
  slotTemplateId: number
  contactName: string
  contactPhone: string
  notes?: string
}

export interface OwnerBooking extends Booking {
  ownerActions?: {
    paymentStatus: 'UNPAID' | 'PAID' | 'NEEDS_REVIEW' | 'PENDING' | 'FAILED' | null
    cancel: boolean
    markPaid: boolean
    complete: boolean
  } | null
}
