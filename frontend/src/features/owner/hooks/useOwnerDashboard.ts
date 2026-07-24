import { useQuery } from '@tanstack/react-query'

import { getOwnerDashboard } from '../api/ownerDashboardApi'

export const ownerDashboardQueryKeys = {
  detail: (ownerId: number, date: string) => [
    'owner-dashboard',
    ownerId,
    date,
  ] as const,
}

export function useOwnerDashboard(ownerId: number | undefined, date: string) {
  return useQuery({
    queryKey: ownerDashboardQueryKeys.detail(ownerId ?? 0, date),
    queryFn: () => getOwnerDashboard(date),
    enabled: ownerId !== undefined && Number.isSafeInteger(ownerId) && ownerId > 0,
  })
}
