import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'

import {
  cancelMyOwnerRequest,
  createOwnerRequest,
  getMyOwnerRequest,
} from '../api/ownerRequestApi'
import type { CreateOwnerRequestRequest } from '../types/ownerRequestTypes'

export const ownerRequestQueryKeys = {
  all: ['owner-request'] as const,
  mine: () => [...ownerRequestQueryKeys.all, 'me'] as const,
}

export function useMyOwnerRequest(options?: { enabled?: boolean }) {
  return useQuery({
    queryKey: ownerRequestQueryKeys.mine(),
    queryFn: getMyOwnerRequest,
    enabled: options?.enabled ?? true,
  })
}

export function useCreateOwnerRequest() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (payload: CreateOwnerRequestRequest) => createOwnerRequest(payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ownerRequestQueryKeys.mine() })
    },
  })
}

export function useCancelOwnerRequest() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: cancelMyOwnerRequest,
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ownerRequestQueryKeys.mine() })
    },
  })
}
