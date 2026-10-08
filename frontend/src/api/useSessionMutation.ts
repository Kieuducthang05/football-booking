import {
  useMutation,
  type DefaultError,
  type QueryClient,
  type UseMutationOptions,
} from '@tanstack/react-query'
import { useRef } from 'react'

import { getAuthSessionGeneration, sessionChangedError } from './apiClient'

// AuthProvider remounts consumers at login/logout, but a pending mutation can
// outlive its component. Guard queued writes and cache callbacks as well as HTTP.
export function useSessionMutation<TData = unknown, TError = DefaultError, TVariables = void, TContext = unknown>(
  options: UseMutationOptions<TData, TError, TVariables, TContext>,
  queryClient?: QueryClient,
) {
  const generation = useRef(getAuthSessionGeneration()).current
  const isCurrent = () => generation === getAuthSessionGeneration()
  const assertCurrent = () => { if (!isCurrent()) throw sessionChangedError() }

  return useMutation<TData, TError, TVariables, TContext>({
    ...options,
    onMutate: async (...args) => {
      assertCurrent()
      const context = await options.onMutate?.(...args)
      assertCurrent()
      return context as TContext
    },
    mutationFn: options.mutationFn && (async (...args) => {
      assertCurrent()
      const data = await options.mutationFn!(...args)
      assertCurrent()
      return data
    }),
    onSuccess: (...args) => { if (isCurrent()) return options.onSuccess?.(...args) },
    onError: (...args) => { if (isCurrent()) return options.onError?.(...args) },
    onSettled: (...args) => { if (isCurrent()) return options.onSettled?.(...args) },
  }, queryClient)
}
