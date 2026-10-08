import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useSessionMutation as useMutation } from '../../../api/useSessionMutation'

import {
  getOwnerOperatingHours,
  replaceOwnerOperatingHours,
} from '../api/ownerOperatingHoursApi'
import type { UpdateOperatingHoursRequest } from '../types/ownerOperatingHours'

export const ownerOperatingHoursQueryKeys = {
  all: ['owner-operating-hours'] as const,
  hours: (stadiumId: number) => [
    ...ownerOperatingHoursQueryKeys.all,
    stadiumId,
  ] as const,
}

function isValidId(value: number | undefined): value is number {
  return value !== undefined && Number.isSafeInteger(value) && value > 0
}

export function useOwnerOperatingHours(stadiumId: number | undefined) {
  return useQuery({
    queryKey: ownerOperatingHoursQueryKeys.hours(stadiumId ?? 0),
    queryFn: () => getOwnerOperatingHours(stadiumId as number),
    enabled: isValidId(stadiumId),
  })
}

export function useSaveOwnerOperatingHours(stadiumId: number) {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (payload: UpdateOperatingHoursRequest) => (
      replaceOwnerOperatingHours(stadiumId, payload)
    ),
    onSuccess: async (hours) => {
      queryClient.setQueryData(
        ownerOperatingHoursQueryKeys.hours(stadiumId),
        hours,
      )
      await queryClient.invalidateQueries({
        queryKey: ownerOperatingHoursQueryKeys.hours(stadiumId),
      })
    },
  })
}
