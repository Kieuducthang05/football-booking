import {
  useMutation,
  useQuery,
  useQueryClient,
} from '@tanstack/react-query'

import {
  completeOwnerBooking,
  confirmOwnerBooking,
  createOwnerOfflineBooking,
  getOwnerBooking,
  getOwnerBookingCatalog,
  getOwnerBookings,
  rejectOwnerBooking,
} from '../api/ownerBookingApi'
import type {
  CreateOwnerOfflineBookingRequest,
  OwnerBookingFilters,
  OwnerBookingStatusActionRequest,
} from '../types/ownerBooking'

export const ownerBookingQueryKeys = {
  all: ['owner-bookings'] as const,
  lists: () => [...ownerBookingQueryKeys.all, 'list'] as const,
  list: (filters: OwnerBookingFilters) => [
    ...ownerBookingQueryKeys.lists(),
    filters,
  ] as const,
  details: () => [...ownerBookingQueryKeys.all, 'detail'] as const,
  detail: (bookingId: number) => [
    ...ownerBookingQueryKeys.details(),
    bookingId,
  ] as const,
  catalog: () => [...ownerBookingQueryKeys.all, 'catalog'] as const,
}

export function useOwnerBookings(filters: OwnerBookingFilters) {
  return useQuery({
    queryKey: ownerBookingQueryKeys.list(filters),
    queryFn: () => getOwnerBookings(filters),
  })
}

export function useOwnerBooking(bookingId: number | undefined) {
  return useQuery({
    queryKey: ownerBookingQueryKeys.detail(bookingId ?? 0),
    queryFn: () => getOwnerBooking(bookingId as number),
    refetchInterval: query => query.state.data?.status === 'CONFIRMED' ? 15000 : false,
    enabled: bookingId !== undefined
      && Number.isSafeInteger(bookingId)
      && bookingId > 0,
  })
}

export function useOwnerBookingCatalog() {
  return useQuery({
    queryKey: ownerBookingQueryKeys.catalog(),
    queryFn: getOwnerBookingCatalog,
  })
}

export function useCreateOwnerOfflineBooking() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (request: CreateOwnerOfflineBookingRequest) => (
      createOwnerOfflineBooking(request)
    ),
    onSuccess: async (booking) => {
      await Promise.all([
        queryClient.invalidateQueries({
          queryKey: ownerBookingQueryKeys.lists(),
        }),
        queryClient.invalidateQueries({
          queryKey: ['owner-dashboard'],
        }),
        queryClient.invalidateQueries({
          queryKey: ['field-availability', booking.fieldId, booking.bookingDate],
        }),
      ])
    },
  })
}

export function useOwnerBookingStatusAction(bookingId: number) {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({
      action,
      reason,
    }: OwnerBookingStatusActionRequest) => {
      if (action === 'confirm') {
        return confirmOwnerBooking(bookingId)
      }

      if (action === 'reject') {
        return rejectOwnerBooking(bookingId, reason ?? '')
      }

      return completeOwnerBooking(bookingId)
    },
    onSuccess: (updatedBooking) => {
      queryClient.setQueryData(
        ownerBookingQueryKeys.detail(updatedBooking.id),
        updatedBooking,
      )
    },
    onSettled: async () => {
      await Promise.all([
        queryClient.invalidateQueries({
          queryKey: ownerBookingQueryKeys.lists(),
        }),
        queryClient.invalidateQueries({
          queryKey: ownerBookingQueryKeys.detail(bookingId),
        }),
        queryClient.invalidateQueries({
          queryKey: ['owner-dashboard'],
        }),
      ])
    },
  })
}
