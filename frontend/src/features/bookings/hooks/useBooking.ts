import { useEffect, useRef } from 'react'
import { useMutation, useQuery, useQueryClient, type QueryClient } from '@tanstack/react-query'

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

export function refreshAvailability(client: QueryClient) {
  return Promise.all([availabilityQueryKeys.all, ['stadium-availability']].map(queryKey =>
    client.invalidateQueries({ queryKey })))
}

export function detailInterval(booking?: Booking) {
  return booking?.status === 'PENDING_PAYMENT' || booking?.status === 'CONFIRMED'
    || booking?.paymentSummary?.refunds.some(r => r.status === 'REFUND_PENDING') ? 15000 : false
}

// A worker or the other role may commit while this detail page is open.
export function useBookingChanges(booking: Booking | undefined) {
  const client = useQueryClient()
  const previous = useRef<Booking | undefined>(undefined)
  useEffect(() => {
    const old = previous.current
    previous.current = booking
    if (!old || !booking || old.id !== booking.id) return
    if (old.paymentSummary !== booking.paymentSummary) {
      void client.invalidateQueries({ queryKey: ['payments', 'booking', booking.id] })
    }
    if (old.status === booking.status) return
    if (['EXPIRED', 'COMPLETED', 'CANCELLED'].includes(booking.status)) void refreshAvailability(client)
    void client.invalidateQueries({ queryKey: bookingQueryKeys.mine() })
    void client.invalidateQueries({ queryKey: ['owner-bookings', 'list'] })
  }, [booking, client])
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
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: bookingQueryKeys.mine() }),
        refreshAvailability(queryClient),
      ])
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
  const query = useQuery({
    refetchInterval: query => detailInterval(query.state.data),
    queryKey: bookingQueryKeys.detail(bookingId ?? 0),
    queryFn: () => getMyBooking(bookingId!),
    enabled: bookingId !== undefined && Number.isSafeInteger(bookingId) && bookingId > 0,
  })
  useBookingChanges(query.data)
  return query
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
      void refreshAvailability(queryClient)
    },
    onSettled: (_data, _error, bookingId) => {
      void queryClient.invalidateQueries({ queryKey: bookingQueryKeys.mine() })
      void queryClient.invalidateQueries({ queryKey: bookingQueryKeys.detail(bookingId) })
    },
  })
}
