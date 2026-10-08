import { QueryClient, QueryClientProvider, onlineManager } from '@tanstack/react-query'
import { act, renderHook, waitFor } from '@testing-library/react'
import axios from 'axios'
import type { PropsWithChildren } from 'react'
import { afterEach, expect, it, vi } from 'vitest'

import { advanceAuthSession } from './apiClient'
import { useSessionMutation } from './useSessionMutation'

function deferred<T>() {
  let resolve!: (value: T) => void
  let reject!: (error: Error) => void
  const promise = new Promise<T>((done, fail) => { resolve = done; reject = fail })
  return { promise, resolve, reject }
}
function harness() {
  const client = new QueryClient({ defaultOptions: { mutations: { retry: false } } })
  const wrapper = ({ children }: PropsWithChildren) => <QueryClientProvider client={client}>{children}</QueryClientProvider>
  return { client, wrapper }
}
afterEach(() => { onlineManager.setOnline(true) })

it('rejects a write when identity changes during asynchronous preparation', async () => {
  const ready = deferred<void>()
  const onMutate = vi.fn(() => ready.promise)
  const mutationFn = vi.fn(async () => 'secret')
  const onError = vi.fn()
  const onSettled = vi.fn()
  const { wrapper } = harness()
  const { result } = renderHook(() => useSessionMutation({ mutationFn, onMutate, onError, onSettled }), { wrapper })
  let pending!: Promise<string>
  act(() => { pending = result.current.mutateAsync(undefined) })
  const rejected = expect(pending).rejects.toSatisfy(axios.isCancel)
  await waitFor(() => expect(onMutate).toHaveBeenCalledOnce())
  advanceAuthSession()
  await act(async () => { ready.resolve(); await rejected })
  expect(mutationFn).not.toHaveBeenCalled()
  expect(onError).not.toHaveBeenCalled()
  expect(onSettled).not.toHaveBeenCalled()
})

it.each(['resolve', 'reject'])('does not let an old mutation %s repopulate the cache through callbacks', async (outcome) => {
  const response = deferred<string>()
  const { client, wrapper } = harness()
  const restoreOldData = vi.fn(() => { client.setQueryData(['private'], 'old-secret') })
  const mutationFn = vi.fn(() => response.promise)
  const { result, unmount } = renderHook(() => useSessionMutation({ mutationFn, onSuccess: restoreOldData, onError: restoreOldData, onSettled: restoreOldData }), { wrapper })
  let pending!: Promise<string>
  act(() => { pending = result.current.mutateAsync() })
  const rejected = expect(pending).rejects.toBeInstanceOf(Error)
  await waitFor(() => expect(mutationFn).toHaveBeenCalledOnce())
  advanceAuthSession()
  client.clear()
  unmount()
  await act(async () => {
    if (outcome === 'resolve') response.resolve('old-secret')
    else response.reject(new Error('failed old write'))
    await rejected
  })
  expect(restoreOldData).not.toHaveBeenCalled()
  expect(client.getQueryData(['private'])).toBeUndefined()
})

it('rejects a queued offline write after an account switch', async () => {
  onlineManager.setOnline(false)
  const { wrapper } = harness()
  const mutationFn = vi.fn(async () => 'created')
  const { result } = renderHook(() => useSessionMutation({ mutationFn }), { wrapper })
  let pending!: Promise<string>
  act(() => { pending = result.current.mutateAsync() })
  const rejected = expect(pending).rejects.toSatisfy(axios.isCancel)
  await waitFor(() => expect(result.current.isPaused).toBe(true))
  advanceAuthSession()
  await act(async () => { onlineManager.setOnline(true); await rejected })
  expect(mutationFn).not.toHaveBeenCalled()
})

it('still supplies optimistic context and callbacks within the same session', async () => {
  const { wrapper } = harness()
  const onSuccess = vi.fn()
  const onSettled = vi.fn()
  const { result } = renderHook(() => useSessionMutation({
    mutationFn: async (id: number) => `result-${id}`,
    onMutate: (id: number) => ({ previous: id }),
    onSuccess, onSettled,
  }), { wrapper })
  await act(async () => { expect(await result.current.mutateAsync(4)).toBe('result-4') })
  expect(onSuccess).toHaveBeenCalledWith('result-4', 4, { previous: 4 }, expect.anything())
  expect(onSettled).toHaveBeenCalledOnce()
})
