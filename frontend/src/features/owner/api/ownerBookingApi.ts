import { apiClient } from '../../../api/apiClient'
import type { PageResponse } from '../../stadiums/types/stadium'
import type {
  CreateOwnerOfflineBookingRequest,
  OwnerBooking,
  OwnerBookingCatalog,
  OwnerBookingFilters,
} from '../types/ownerBooking'
import {
  getOwnerFields,
  getOwnerStadiums,
} from './ownerStadiumApi'

export async function getOwnerBookings(filters: OwnerBookingFilters) {
  const response = await apiClient.get<PageResponse<OwnerBooking>>(
    '/api/owner/bookings',
    { params: filters },
  )

  return response.data
}

export async function getOwnerBooking(bookingId: number) {
  const response = await apiClient.get<OwnerBooking>(
    `/api/owner/bookings/${bookingId}`,
  )

  return response.data
}

export async function createOwnerOfflineBooking(
  request: CreateOwnerOfflineBookingRequest,
) {
  const response = await apiClient.post<OwnerBooking>(
    '/api/owner/bookings',
    request,
  )

  return response.data
}

export async function confirmOwnerBooking(bookingId: number) {
  const response = await apiClient.patch<OwnerBooking>(
    `/api/owner/bookings/${bookingId}/confirm`,
  )

  return response.data
}

export async function rejectOwnerBooking(bookingId: number, reason: string) {
  const response = await apiClient.patch<OwnerBooking>(
    `/api/owner/bookings/${bookingId}/reject`,
    { reason },
  )

  return response.data
}

export async function completeOwnerBooking(bookingId: number) {
  const response = await apiClient.patch<OwnerBooking>(
    `/api/owner/bookings/${bookingId}/complete`,
  )

  return response.data
}

export async function getOwnerBookingCatalog(): Promise<OwnerBookingCatalog> {
  const stadiums = await getOwnerStadiums()
  const fieldsByStadium = await Promise.all(
    stadiums.map((stadium) => getOwnerFields(stadium.id)),
  )

  return {
    stadiums,
    fields: fieldsByStadium.flat(),
  }
}

export async function markCashPaid(bookingId: number, receipt: {
  commandKey: string
  reason: string
  reference: string
}) {
  await apiClient.patch(`/api/owner/bookings/${bookingId}/mark-paid`, receipt)
}
