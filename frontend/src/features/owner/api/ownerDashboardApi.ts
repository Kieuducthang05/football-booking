import { apiClient } from '../../../api/apiClient'
import type { PageResponse } from '../../stadiums/types/stadium'
import type { Booking, BookingStatus } from '../../bookings/types/booking'
import type {
  OwnerDashboardData,
  OwnerField,
  OwnerStadium,
} from '../types/ownerDashboard'

interface OwnerBookingFilters {
  date?: string
  status?: BookingStatus
  page: number
  size: number
}

export function getLocalDateString(date = new Date()) {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

export async function getOwnerStadiums() {
  const response = await apiClient.get<OwnerStadium[]>('/api/owner/stadiums')
  return response.data
}

export async function getOwnerFields(stadiumId: number) {
  const response = await apiClient.get<OwnerField[]>(
    `/api/owner/stadiums/${stadiumId}/fields`,
  )
  return response.data
}

export async function getOwnerBookings(filters: OwnerBookingFilters) {
  const response = await apiClient.get<PageResponse<Booking>>('/api/owner/bookings', {
    params: filters,
  })
  return response.data
}

export async function getOwnerDashboard(date: string): Promise<OwnerDashboardData> {
  const [stadiums, todayBookings, pendingBookings, recentBookings] = await Promise.all([
    getOwnerStadiums(),
    getOwnerBookings({ date, page: 0, size: 1 }),
    getOwnerBookings({
      status: 'PENDING_CONFIRMATION',
      page: 0,
      size: 1,
    }),
    getOwnerBookings({ page: 0, size: 5 }),
  ])

  // The backend exposes fields by stadium, so fetch each owned stadium exactly once.
  const fieldsByStadium = await Promise.all(
    stadiums.map((stadium) => getOwnerFields(stadium.id)),
  )
  const fields = fieldsByStadium.flat()

  return {
    stadiumCount: stadiums.length,
    fieldCount: fields.length,
    todayBookingCount: todayBookings.totalElements,
    pendingConfirmationCount: pendingBookings.totalElements,
    recentBookings: recentBookings.content,
    fieldNames: Object.fromEntries(fields.map((field) => [field.id, field.name])),
  }
}
