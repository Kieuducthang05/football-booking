export interface AvailabilitySlot {
  startTime: string
  endTime: string
  unitPrice: number
  totalPrice: number
}

export interface CreateBookingRequest {
  fieldId: number
  bookingDate: string
  startTime: string
  endTime: string
  contactName: string
  contactPhone: string
  notes?: string
}

export type BookingStatus =
  | 'PENDING_PAYMENT'
  | 'PENDING_CONFIRMATION'
  | 'CONFIRMED'
  | 'COMPLETED'
  | 'CANCELLED'
  | 'REJECTED'
  | 'EXPIRED'

export interface Booking {
  id: number
  bookingCode: string
  fieldId: number
  bookingDate: string
  startTime: string
  endTime: string
  unitPrice: number
  totalPrice: number
  status: BookingStatus
  contactName: string
  contactPhone: string
  notes?: string | null
  createdAt: string
  updatedAt: string
}
