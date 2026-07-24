import { apiClient } from '../../../api/apiClient'
import type { CreatePaymentRequest, Payment } from '../types/payment'

export async function getBookingPayments(bookingId: number) {
  const response = await apiClient.get<Payment[]>('/api/payments', {
    params: { bookingId },
  })

  return response.data
}

export async function getMyPayment(paymentId: number) {
  const response = await apiClient.get<Payment>(`/api/payments/${paymentId}`)

  return response.data
}

export async function createPayment(request: CreatePaymentRequest) {
  const response = await apiClient.post<Payment>('/api/payments', request)

  return response.data
}
