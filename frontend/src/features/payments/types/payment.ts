export type PaymentMethod = 'CASH' | 'BANK_TRANSFER' | 'VNPAY' | 'MOMO' | 'MOCK'
export type OnlinePaymentMethod = 'VNPAY'

export type PaymentStatus = 'UNPAID' | 'PENDING' | 'PAID' | 'FAILED' | 'NEEDS_REVIEW'

export type RefundStatus = 'REFUND_PENDING' | 'REFUNDED' | 'REFUND_FAILED' | 'NEEDS_REVIEW'

export type PaymentProvider = 'BANK_TRANSFER' | 'VNPAY' | 'MOMO' | 'MOCK'

export interface Refund {
  id: number
  amount: number
  originalPaidAmount: number
  method: PaymentMethod
  provider?: PaymentProvider | null
  status: RefundStatus
  attemptReference: string
  providerReference?: string | null
  providerRefundId?: string | null
  evidenceReference?: string | null
  reason?: string | null
  failureReason?: string | null
  reviewReason?: string | null
  acknowledgedAt?: string | null
  createdAt: string
  updatedAt: string
  version: number
}

export interface Payment {
  id: number
  bookingId: number
  amount: number
  method: PaymentMethod
  status: PaymentStatus
  provider?: PaymentProvider | null
  paymentReference: string
  paymentUrl?: string | null
  paymentAttemptId?: string | null
  providerTransactionReference?: string | null
  providerTransactionId?: string | null
  refundReference?: string | null
  paidAt?: string | null
  refundedAt?: string | null
  failedReason?: string | null
  refundReason?: string | null
  createdAt: string
  updatedAt: string
  version: number
  refunds: Refund[]
}

export interface CreatePaymentRequest {
  bookingId: number
  method: OnlinePaymentMethod
}
