export type BookingPricingMode = 'FIXED_SLOT' | 'HOURLY_LEGACY'
export type SlotAvailabilityStatus =
  | 'AVAILABLE'
  | 'BOOKED'
  | 'BLOCKED'
  | 'MAINTENANCE'
  | 'CLOSED'
  | 'UNAVAILABLE'

export interface AvailabilitySlot {
  slotTemplateId: number
  bookingDate: string
  startTime: string
  endTime: string
  durationMinutes: number
  priceAmount: number
  status: SlotAvailabilityStatus
}

export interface CreateBookingRequest {
  fieldId: number
  bookingDate: string
  slotTemplateId: number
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
  pricingMode: BookingPricingMode
  slotTemplateId: number | null
  durationMinutes: number | null
  fixedSlotPrice: number | null
  status: BookingStatus
  contactName: string
  contactPhone: string
  notes?: string | null
  createdAt: string
  updatedAt: string
}
