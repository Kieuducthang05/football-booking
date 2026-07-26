import {
  keepPreviousData,
  useMutation,
  useQuery,
  useQueryClient,
} from '@tanstack/react-query'

import {
  approveAdminOwnerRequest,
  approveAdminStadium,
  changeAdminUserStatus,
  getAdminBookings,
  getAdminOwnerRequests,
  getAdminOwnerRequest,
  getAdminStadiums,
  getAdminUsers,
  rejectAdminOwnerRequest,
  rejectAdminStadium,
} from '../api/adminApi'
import type {
  AdminBookingFilters,
  AdminOwnerRequestStatus,
  AdminStadiumFilters,
  AdminUserFilters,
  AdminUserStatus,
} from '../types/admin'

export const adminQueryKeys = {
  all: ['admin'] as const,
  users: () => [...adminQueryKeys.all, 'users'] as const,
  userList: (filters: AdminUserFilters) => [...adminQueryKeys.users(), filters] as const,
  ownerRequests: (status?: AdminOwnerRequestStatus) => [
    ...adminQueryKeys.all,
    'owner-requests',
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

export function useAdminOwnerRequests(status?: AdminOwnerRequestStatus) {
  return useQuery({
    queryKey: adminQueryKeys.ownerRequests(status),
    queryFn: () => getAdminOwnerRequests(status),
  })
}

export function useAdminOwnerRequest(requestId: number) {
  return useQuery({
    queryKey: [...adminQueryKeys.all, 'owner-request', requestId],
    queryFn: () => getAdminOwnerRequest(requestId),
    enabled: Number.isFinite(requestId),
  })
}

export function useApproveAdminOwnerRequest() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: approveAdminOwnerRequest,
    onSuccess: () => {
      void queryClient.invalidateQueries({
        queryKey: [...adminQueryKeys.all, 'owner-requests'],
      })
    },
  })
}

export function useRejectAdminOwnerRequest() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({ requestId, rejectionReason }: {
      requestId: number
      rejectionReason: string
    }) => rejectAdminOwnerRequest(requestId, rejectionReason),
    onSuccess: () => {
      void queryClient.invalidateQueries({
        queryKey: [...adminQueryKeys.all, 'owner-requests'],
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

export function useApproveAdminStadium() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: approveAdminStadium,
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: adminQueryKeys.stadiums() })
    },
  })
}

export function useRejectAdminStadium() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({ stadiumId, reason }: { stadiumId: number; reason: string }) => (
      rejectAdminStadium(stadiumId, reason)
    ),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: adminQueryKeys.stadiums() })
    },
  })
}

export function useAdminBookings(filters: AdminBookingFilters) {
  return useQuery({
    queryKey: adminQueryKeys.bookingList(filters),
    queryFn: () => getAdminBookings(filters),
    placeholderData: keepPreviousData,
  })
}
