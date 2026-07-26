import { apiClient } from '../../../api/apiClient'
import type {
  AdminBooking,
  AdminBookingFilters,
  AdminOwnerRequest,
  AdminOwnerRequestStatus,
  AdminPage,
  AdminStadium,
  AdminStadiumFilters,
  AdminUser,
  AdminUserFilters,
  AdminUserStatus,
} from '../types/admin'

export async function getAdminUsers(filters: AdminUserFilters) {
  const response = await apiClient.get<AdminPage<AdminUser>>('/api/admin/users', {
    params: filters,
  })
  return response.data
}

export async function changeAdminUserStatus(
  userId: number,
  status: Extract<AdminUserStatus, 'ACTIVE' | 'BLOCKED'>,
  reason?: string,
) {
  const normalizedReason = reason?.trim()
  const response = await apiClient.patch<AdminUser>(
    `/api/admin/users/${userId}/status`,
    normalizedReason ? { status, reason: normalizedReason } : { status },
  )
  return response.data
}

export async function getAdminOwnerRequests(status?: AdminOwnerRequestStatus) {
  const response = await apiClient.get<AdminOwnerRequest[]>(
    '/api/admin/owner-requests',
    { params: { status } },
  )
  return response.data
}

export async function getAdminOwnerRequest(requestId: number) {
  const response = await apiClient.get<AdminOwnerRequest>(`/api/admin/owner-requests/${requestId}`)
  return response.data
}

export async function approveAdminOwnerRequest(requestId: number) {
  const response = await apiClient.patch<AdminOwnerRequest>(
    `/api/admin/owner-requests/${requestId}/approve`,
  )
  return response.data
}

export async function rejectAdminOwnerRequest(requestId: number, rejectionReason: string) {
  const response = await apiClient.patch<AdminOwnerRequest>(
    `/api/admin/owner-requests/${requestId}/reject`,
    { rejectionReason: rejectionReason.trim() },
  )
  return response.data
}

export async function getAdminStadiums(filters: AdminStadiumFilters) {
  const response = await apiClient.get<AdminPage<AdminStadium>>('/api/admin/stadiums', {
    params: filters,
  })
  return response.data
}

export async function approveAdminStadium(stadiumId: number) {
  const response = await apiClient.patch<AdminStadium>(
    `/api/admin/stadiums/${stadiumId}/approve`,
  )
  return response.data
}

export async function rejectAdminStadium(stadiumId: number, reason: string) {
  const response = await apiClient.patch<AdminStadium>(
    `/api/admin/stadiums/${stadiumId}/reject`,
    { reason: reason.trim() },
  )
  return response.data
}

export async function getAdminBookings(filters: AdminBookingFilters) {
  const response = await apiClient.get<AdminPage<AdminBooking>>('/api/admin/bookings', {
    params: filters,
  })
  return response.data
}
