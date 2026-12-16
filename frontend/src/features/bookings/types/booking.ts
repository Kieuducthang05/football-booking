import type { Payment, Refund } from '../../payments/types/payment'

export type BookingAction = 'MOCK_CHECKOUT' | 'CANCEL' | 'MARK_PAID' | 'COMPLETE' | 'VNPAY'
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

export interface AvailableFieldSlot {
  fieldId: number
  fieldName: string
  fieldType: 'FIVE_A_SIDE' | 'SEVEN_A_SIDE' | 'ELEVEN_A_SIDE'
  slotTemplateId: number
  priceAmount: number
}

export interface StadiumAvailabilitySlot {
  bookingDate: string
  startTime: string
  endTime: string
  durationMinutes: number
  minPrice?: number | null
  maxPrice?: number | null
  availableFields: AvailableFieldSlot[]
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
  customerId?: number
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
  cancellationPolicySnapshot?: { policyVersion: number } | null
  allowedActions?: BookingAction[] | null
  serverTime?: string | null
  paymentSummary?: Pick<Payment, 'method' | 'status' | 'amount'> & {
    refunds: Pick<Refund, 'id' | 'amount' | 'status'>[]
  } | null
  expiresAt?: string | null
  source?: 'ONLINE_BOOKING' | 'OFFLINE_BOOKING' | null
  status: BookingStatus
  contactName: string
  contactPhone: string
  notes?: string | null
  createdAt: string
  updatedAt: string
}
