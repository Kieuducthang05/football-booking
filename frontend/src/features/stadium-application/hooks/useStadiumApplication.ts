import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useSessionMutation as useMutation } from '../../../api/useSessionMutation'

import {
  cancelMyStadiumApplication,
  createStadiumApplication,
  getMyStadiumApplication,
  uploadStadiumApplicationEvidence,
  deleteStadiumApplicationEvidence,
} from '../api/stadiumApplicationApi'
import type { CreateStadiumApplicationRequest, EvidenceCategory } from '../types/stadiumApplicationTypes'

export const stadiumApplicationQueryKeys = {
  all: ['stadium-application'] as const,
  mine: () => [...stadiumApplicationQueryKeys.all, 'me'] as const,
}

export function useMyStadiumApplication(options?: { enabled?: boolean }) {
  return useQuery({
    queryKey: stadiumApplicationQueryKeys.mine(),
    queryFn: getMyStadiumApplication,
    enabled: options?.enabled ?? true,
  })
}

export function useCreateStadiumApplication() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (payload: CreateStadiumApplicationRequest) => createStadiumApplication(payload),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: stadiumApplicationQueryKeys.mine() })
    },
  })
}

export function useCancelStadiumApplication() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: cancelMyStadiumApplication,
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: stadiumApplicationQueryKeys.mine() })
    },
  })
}

export function useUploadStadiumApplicationEvidence() {
  return useMutation({
    mutationFn: ({ file, category, title }: { file: File; category: EvidenceCategory; title?: string }) =>
      uploadStadiumApplicationEvidence(file, category, title),
  })
}

export function useDeleteStadiumApplicationEvidence() {
  return useMutation({
    mutationFn: deleteStadiumApplicationEvidence,
  })
}
