import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'

import {
  cancelMyOwnerRequest,
  createOwnerRequest,
  getMyOwnerRequest,
  uploadOwnerEvidence,
  deleteOwnerEvidence,
} from '../api/ownerRequestApi'
import type { CreateOwnerRequestRequest, EvidenceCategory } from '../types/ownerRequestTypes'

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

export function useUploadOwnerEvidence() {
  return useMutation({
    mutationFn: ({ file, category, title }: { file: File; category: EvidenceCategory; title?: string }) => {
      if (typeof uploadOwnerEvidence !== 'function') return Promise.reject(new Error('Evidence upload is unavailable'))
      return uploadOwnerEvidence(file, category, title)
    },
  })
}

export function useDeleteOwnerEvidence() {
  return useMutation({
    mutationFn: (evidenceId: number) => typeof deleteOwnerEvidence === 'function'
      ? deleteOwnerEvidence(evidenceId)
      : Promise.resolve(),
  })
}
