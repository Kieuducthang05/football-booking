import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useSessionMutation as useMutation } from '../../../api/useSessionMutation'

import {
  cancelMyBooking,
  createBooking,
  getFieldAvailability,
  getMyBooking,
  getMyBookings,
  getStadiumAvailability,
} from '../api/bookingApi'
import type { Booking } from '../types/booking'

export const availabilityQueryKeys = {
  all: ['field-availability'] as const,
  detail: (fieldId: number, date: string) => [
    ...availabilityQueryKeys.all,
    fieldId,
    date,
  ] as const,
  stadium: (stadiumId: number, date: string) => [
    'stadium-availability',
    stadiumId,
    date,
  ] as const,
}

export const bookingQueryKeys = {
  all: ['bookings'] as const,
  mine: () => [...bookingQueryKeys.all, 'mine'] as const,
  detail: (bookingId: number) => [...bookingQueryKeys.all, 'detail', bookingId] as const,
}

export function useFieldAvailability(fieldId: number | undefined, date: string) {
  return useQuery({
    queryKey: availabilityQueryKeys.detail(fieldId ?? 0, date),
    queryFn: () => getFieldAvailability(fieldId!, date),
    enabled: fieldId !== undefined && Number.isSafeInteger(fieldId) && fieldId > 0 && Boolean(date),
  })
}

export function useStadiumAvailability(stadiumId: number | undefined, date: string) {
  return useQuery({
    queryKey: availabilityQueryKeys.stadium(stadiumId ?? 0, date),
    queryFn: () => getStadiumAvailability(stadiumId!, date),
    enabled: stadiumId !== undefined
      && Number.isSafeInteger(stadiumId)
      && stadiumId > 0
      && Boolean(date),
  })
}

export function useCreateBooking() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: createBooking,
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: bookingQueryKeys.mine() })
    },
  })
}

export function useMyBookings() {
  return useQuery({
    queryKey: bookingQueryKeys.mine(),
    queryFn: getMyBookings,
  })
}

export function useMyBooking(bookingId: number | undefined) {
  return useQuery({
    queryKey: bookingQueryKeys.detail(bookingId ?? 0),
    queryFn: () => getMyBooking(bookingId!),
    enabled: bookingId !== undefined && Number.isSafeInteger(bookingId) && bookingId > 0,
  })
}

export function useCancelMyBooking() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: cancelMyBooking,
    onSuccess: (updatedBooking) => {
      queryClient.setQueryData(
        bookingQueryKeys.detail(updatedBooking.id),
        updatedBooking,
      )
      queryClient.setQueryData<Booking[]>(
        bookingQueryKeys.mine(),
        (bookings) => bookings?.map((booking) => (
          booking.id === updatedBooking.id ? updatedBooking : booking
        )),
      )
      void queryClient.invalidateQueries({
        queryKey: availabilityQueryKeys.detail(
          updatedBooking.fieldId,
          updatedBooking.bookingDate,
        ),
      })
    },
    onSettled: (_data, _error, bookingId) => {
      void queryClient.invalidateQueries({ queryKey: bookingQueryKeys.mine() })
      void queryClient.invalidateQueries({ queryKey: bookingQueryKeys.detail(bookingId) })
    },
  })
}
