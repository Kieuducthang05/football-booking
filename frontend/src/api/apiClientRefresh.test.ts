import { afterEach, expect, it, vi } from 'vitest'
import { refreshAccessTokenOnce, setAccessTokenRefreshHandler } from './apiClient'

afterEach(() => setAccessTokenRefreshHandler(async () => null))

it('shares one rotating token refresh for concurrent HTTP and socket callers', async () => {
  let resolve!: (token: string) => void
  const request = new Promise<string>((done) => { resolve = done })
  const refresh = vi.fn().mockReturnValue(request)
  setAccessTokenRefreshHandler(refresh)
  const first = refreshAccessTokenOnce()
  const second = refreshAccessTokenOnce()
  expect(refresh).toHaveBeenCalledOnce()
  resolve('new-token')
  expect(await Promise.all([first, second])).toEqual(['new-token', 'new-token'])
  refresh.mockResolvedValue('next-token')
  expect(await refreshAccessTokenOnce()).toBe('next-token')
  expect(refresh).toHaveBeenCalledTimes(2)
})
