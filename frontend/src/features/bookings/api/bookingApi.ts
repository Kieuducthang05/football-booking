import { apiClient } from '../../../api/apiClient'
import type {
  AvailabilitySlot,
  Booking,
  CreateBookingRequest,
  StadiumAvailabilitySlot,
} from '../types/booking'

export async function getFieldAvailability(fieldId: number, date: string) {
  const response = await apiClient.get<AvailabilitySlot[]>(
    `/api/fields/${fieldId}/availability`,
    {
      params: { date },
      skipAuthRefresh: true,
    },
  )

  return response.data
}

export async function getStadiumAvailability(stadiumId: number, date: string) {
  const response = await apiClient.get<StadiumAvailabilitySlot[]>(
    `/api/stadiums/${stadiumId}/availability`,
    {
      params: { date },
      skipAuthRefresh: true,
    },
  )

  return response.data
}

export interface CreateBookingCommand {
  request: CreateBookingRequest
  idempotencyKey: string
}

export async function createBooking(command: CreateBookingCommand) {
  const response = await apiClient.post<Booking>('/api/bookings', command.request, {
    headers: { 'Idempotency-Key': command.idempotencyKey },
  })

  return response.data
}

export async function getMyBookings() {
  const response = await apiClient.get<Booking[]>('/api/bookings/me')

  return response.data
}

export async function getMyBooking(bookingId: number) {
  const response = await apiClient.get<Booking>(`/api/bookings/${bookingId}`)

  return response.data
}

export async function cancelMyBooking(bookingId: number) {
  const response = await apiClient.patch<Booking>(`/api/bookings/${bookingId}/cancel`)

  return response.data
}
