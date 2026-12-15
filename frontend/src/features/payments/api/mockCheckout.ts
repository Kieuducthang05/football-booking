import { apiClient } from '../../../api/apiClient'
import { getBookingPayments } from './paymentApi'

interface Capabilities {
  paymentMode: 'MOCK' | 'VNPAY'
  mockObservations: boolean
  mockCheckout: boolean
  bookingCancellation?: boolean
}

export interface MockCommand {
  outcome: 'SUCCESS' | 'FAILURE' | 'TIMEOUT'
  commandKey: string
  retryOf?: string | null
}

interface Observation extends MockCommand {
  attemptId: string
  eventId: string
  effectStatus: 'NOT_APPLIED' | 'APPLIED'
}

export async function getCapabilities() {
  return (await apiClient.get<Capabilities>('/api/capabilities')).data
}

export async function getMockState(bookingId: number) {
  const payments = await getBookingPayments(bookingId)
  const payment = payments[0]
  if (!payment) return {}
  if (payments.length !== 1 || payment.method !== 'MOCK' || payment.provider !== 'MOCK'
    || payment.bookingId !== bookingId) throw new Error('Giao dịch không thuộc luồng mô phỏng.')
  const response = await apiClient.get<Observation[]>(`/api/demo/payments/${payment.id}/observations`)
  return { payment, last: response.data.at(-1) }
}

export async function checkout(bookingId: number, command: MockCommand) {
  return (await apiClient.post<Observation>(`/api/demo/bookings/${bookingId}/checkout`, command)).data
}
