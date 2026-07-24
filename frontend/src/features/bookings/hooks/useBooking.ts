import { useMutation, useQuery } from '@tanstack/react-query'

import { createBooking, getFieldAvailability } from '../api/bookingApi'

export const availabilityQueryKeys = {
  all: ['field-availability'] as const,
  detail: (fieldId: number, date: string) => [
    ...availabilityQueryKeys.all,
    fieldId,
    date,
  ] as const,
}

export function useFieldAvailability(fieldId: number | undefined, date: string) {
  return useQuery({
    queryKey: availabilityQueryKeys.detail(fieldId ?? 0, date),
    queryFn: () => getFieldAvailability(fieldId!, date),
    enabled: fieldId !== undefined && Number.isSafeInteger(fieldId) && fieldId > 0 && Boolean(date),
  })
}

export function useCreateBooking() {
  return useMutation({
    mutationFn: createBooking,
  })
}
