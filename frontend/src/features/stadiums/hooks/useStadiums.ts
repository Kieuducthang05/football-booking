import { keepPreviousData, useQuery } from '@tanstack/react-query'

import { getPublicStadium, getPublicStadiums } from '../api/stadiumApi'
import type { StadiumSearchFilters } from '../types/stadium'

export const stadiumQueryKeys = {
  all: ['public-stadiums'] as const,
  list: (filters: StadiumSearchFilters) => [...stadiumQueryKeys.all, 'list', filters] as const,
  detail: (id: number) => [...stadiumQueryKeys.all, 'detail', id] as const,
}

export function useStadiums(filters: StadiumSearchFilters) {
  return useQuery({
    queryKey: stadiumQueryKeys.list(filters),
    queryFn: () => getPublicStadiums(filters),
    placeholderData: keepPreviousData,
  })
}

export function useStadium(id: number) {
  return useQuery({
    queryKey: stadiumQueryKeys.detail(id),
    queryFn: () => getPublicStadium(id),
    enabled: Number.isSafeInteger(id) && id > 0,
  })
}
