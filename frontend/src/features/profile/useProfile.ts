import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useSessionMutation as useMutation } from '../../api/useSessionMutation'

import { changePassword, getProfile, updateProfile } from './profileApi'

export const profileQueryKeys = {
  all: ['profile'] as const,
  current: () => [...profileQueryKeys.all, 'current'] as const,
}

export function useProfile() {
  return useQuery({
    queryKey: profileQueryKeys.current(),
    queryFn: getProfile,
  })
}

export function useUpdateProfile() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: updateProfile,
    onSuccess: (profile) => {
      queryClient.setQueryData(profileQueryKeys.current(), profile)
    },
    onSettled: () => {
      void queryClient.invalidateQueries({ queryKey: profileQueryKeys.current() })
    },
  })
}

export function useChangePassword() {
  return useMutation({
    mutationFn: changePassword,
  })
}
