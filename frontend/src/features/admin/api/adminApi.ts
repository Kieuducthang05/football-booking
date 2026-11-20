import { apiClient } from '../../../api/apiClient'
import type {
  AdminBooking,
  AdminBookingFilters,
  AdminStadiumApplication,
  AdminStadiumApplicationStatus,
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

export async function getAdminStadiumApplications(status?: AdminStadiumApplicationStatus) {
  const response = await apiClient.get<AdminStadiumApplication[]>(
    '/api/admin/stadium-applications',
    { params: { status } },
  )
  return response.data
}

export async function getAdminStadiumApplication(applicationId: number) {
  const response = await apiClient.get<AdminStadiumApplication>(`/api/admin/stadium-applications/${applicationId}`)
  return response.data
}

export async function getAdminEvidenceBlob(evidenceId: number, signal: AbortSignal) {
  const response = await apiClient.get<Blob>(`/api/stadium-application-files/${evidenceId}/content`, {
    responseType: 'blob',
    signal,
  })
  return response.data
}

export async function approveAdminStadiumApplication(applicationId: number) {
  const response = await apiClient.patch<AdminStadiumApplication>(
    `/api/admin/stadium-applications/${applicationId}/approve`,
  )
  return response.data
}

export async function rejectAdminStadiumApplication(applicationId: number, rejectionReason: string) {
  const response = await apiClient.patch<AdminStadiumApplication>(
    `/api/admin/stadium-applications/${applicationId}/reject`,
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

export async function getAdminBookings(filters: AdminBookingFilters) {
  const response = await apiClient.get<AdminPage<AdminBooking>>('/api/admin/bookings', {
    params: filters,
  })
  return response.data
}
