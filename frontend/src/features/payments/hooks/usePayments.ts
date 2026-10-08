import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useSessionMutation as useMutation } from '../../../api/useSessionMutation'

import { bookingQueryKeys } from '../../bookings/hooks/useBooking'
import { createPayment, getBookingPayments } from '../api/paymentApi'
import type { Payment } from '../types/payment'

export const paymentQueryKeys = {
  all: ['payments'] as const,
  booking: (bookingId: number) => [...paymentQueryKeys.all, 'booking', bookingId] as const,
}

export function useBookingPayments(bookingId: number) {
  return useQuery({
    queryKey: paymentQueryKeys.booking(bookingId),
    queryFn: () => getBookingPayments(bookingId),
    enabled: Number.isSafeInteger(bookingId) && bookingId > 0,
    refetchInterval: (query) => (
      query.state.data?.some((payment) => payment.status === 'PENDING') ? 5_000 : false
    ),
  })
}

export function useCreatePayment() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: createPayment,
    onSuccess: (createdPayment) => {
      queryClient.setQueryData<Payment[]>(
        paymentQueryKeys.booking(createdPayment.bookingId),
        (payments) => [
          createdPayment,
          ...(payments ?? []).filter((payment) => payment.id !== createdPayment.id),
        ],
      )
      void queryClient.invalidateQueries({
        queryKey: bookingQueryKeys.detail(createdPayment.bookingId),
      })
    },
  })
}
