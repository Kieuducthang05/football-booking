export type PaymentMethod = 'CASH' | 'BANK_TRANSFER' | 'VNPAY' | 'MOMO'

export type PaymentStatus = 'PENDING' | 'PAID' | 'FAILED' | 'CANCELLED' | 'REFUNDED'

export type PaymentProvider = 'BANK_TRANSFER' | 'VNPAY' | 'MOMO'

export interface Payment {
  id: number
  bookingId: number
  amount: number
  method: PaymentMethod
  status: PaymentStatus
  provider?: PaymentProvider | null
  paymentReference: string
  paymentUrl?: string | null
  providerTransactionId?: string | null
  refundReference?: string | null
  paidAt?: string | null
  refundedAt?: string | null
  failedReason?: string | null
  refundReason?: string | null
  createdAt: string
  updatedAt: string
}

export interface CreatePaymentRequest {
  bookingId: number
  method: PaymentMethod
}
