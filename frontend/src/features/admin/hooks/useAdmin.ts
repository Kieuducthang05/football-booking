import {
  keepPreviousData,
  useQuery,
  useQueryClient,
} from '@tanstack/react-query'
import { useSessionMutation as useMutation } from '../../../api/useSessionMutation'

import {
  approveAdminStadiumApplication,
  changeAdminUserStatus,
  getAdminBookings,
  getAdminStadiumApplications,
  getAdminStadiumApplication,
  getAdminStadiums,
  getAdminUsers,
  rejectAdminStadiumApplication,
} from '../api/adminApi'
import type {
  AdminBookingFilters,
  AdminStadiumApplicationStatus,
  AdminStadiumFilters,
  AdminUserFilters,
  AdminUserStatus,
} from '../types/admin'

export const adminQueryKeys = {
  all: ['admin'] as const,
  users: () => [...adminQueryKeys.all, 'users'] as const,
  userList: (filters: AdminUserFilters) => [...adminQueryKeys.users(), filters] as const,
  stadiumApplications: (status?: AdminStadiumApplicationStatus) => [
    ...adminQueryKeys.all,
    'stadium-applications',
    status ?? 'ALL',
  ] as const,
  stadiums: () => [...adminQueryKeys.all, 'stadiums'] as const,
  stadiumList: (filters: AdminStadiumFilters) => [
    ...adminQueryKeys.stadiums(),
    filters,
  ] as const,
  bookings: () => [...adminQueryKeys.all, 'bookings'] as const,
  bookingList: (filters: AdminBookingFilters) => [
    ...adminQueryKeys.bookings(),
    filters,
  ] as const,
}

export function useAdminUsers(filters: AdminUserFilters) {
  return useQuery({
    queryKey: adminQueryKeys.userList(filters),
    queryFn: () => getAdminUsers(filters),
    placeholderData: keepPreviousData,
  })
}

export function useChangeAdminUserStatus() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({
      userId,
      status,
      reason,
    }: {
      userId: number
      status: Extract<AdminUserStatus, 'ACTIVE' | 'BLOCKED'>
      reason?: string
    }) => changeAdminUserStatus(userId, status, reason),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: adminQueryKeys.users() })
    },
  })
}

export function useAdminStadiumApplications(status?: AdminStadiumApplicationStatus) {
  return useQuery({
    queryKey: adminQueryKeys.stadiumApplications(status),
    queryFn: () => getAdminStadiumApplications(status),
  })
}

export function useAdminStadiumApplication(applicationId: number) {
  return useQuery({
    queryKey: [...adminQueryKeys.all, 'stadium-application', applicationId],
    queryFn: () => getAdminStadiumApplication(applicationId),
    enabled: Number.isFinite(applicationId),
  })
}

export function useApproveAdminStadiumApplication() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: approveAdminStadiumApplication,
    onSuccess: () => {
      void queryClient.invalidateQueries({
        queryKey: [...adminQueryKeys.all, 'stadium-applications'],
      })
    },
  })
}

export function useRejectAdminStadiumApplication() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({ applicationId, rejectionReason }: {
      applicationId: number
      rejectionReason: string
    }) => rejectAdminStadiumApplication(applicationId, rejectionReason),
    onSuccess: () => {
      void queryClient.invalidateQueries({
        queryKey: [...adminQueryKeys.all, 'stadium-applications'],
      })
    },
  })
}

export function useAdminStadiums(filters: AdminStadiumFilters) {
  return useQuery({
    queryKey: adminQueryKeys.stadiumList(filters),
    queryFn: () => getAdminStadiums(filters),
    placeholderData: keepPreviousData,
  })
}

export function useAdminBookings(filters: AdminBookingFilters) {
  return useQuery({
    queryKey: adminQueryKeys.bookingList(filters),
    queryFn: () => getAdminBookings(filters),
    placeholderData: keepPreviousData,
  })
}
