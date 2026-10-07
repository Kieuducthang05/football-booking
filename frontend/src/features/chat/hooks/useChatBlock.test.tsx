import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, renderHook, waitFor } from '@testing-library/react'
import type { ReactNode } from 'react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { blockChatUser, unblockChatUser } from '../api/chatConversationApi'
import { communityQueryKeys } from '../../community/hooks/communityQueryKeys'
import { useChatBlock } from './useConversations'

vi.mock('../api/chatConversationApi', () => ({
  blockChatUser: vi.fn(),
  unblockChatUser: vi.fn(),
}))

describe('useChatBlock', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    vi.mocked(blockChatUser).mockResolvedValue(undefined)
    vi.mocked(unblockChatUser).mockResolvedValue(undefined)
  })

  it.each(['block', 'unblock'] as const)(
    'clears cached community content after %s succeeds',
    async (action) => {
      const client = new QueryClient({ defaultOptions: { mutations: { retry: false } } })
      const key = communityQueryKeys.post(41)
      client.setQueryData(key, { sharedPost: { body: 'Prior response' } })
      const wrapper = ({ children }: { children: ReactNode }) => (
        <QueryClientProvider client={client}>{children}</QueryClientProvider>
      )
      const { result } = renderHook(() => useChatBlock(5, 7), { wrapper })

      await act(async () => { await result.current[action].mutateAsync() })

      await waitFor(() => expect(client.getQueryData(key)).toBeUndefined())
      expect(action === 'block' ? blockChatUser : unblockChatUser).toHaveBeenCalledWith(7)
    },
  )

  it('keeps cached content when the block request fails', async () => {
    vi.mocked(blockChatUser).mockRejectedValue(new Error('network'))
    const client = new QueryClient({ defaultOptions: { mutations: { retry: false } } })
    const key = communityQueryKeys.post(41)
    client.setQueryData(key, { sharedPost: { body: 'Prior response' } })
    const wrapper = ({ children }: { children: ReactNode }) => (
      <QueryClientProvider client={client}>{children}</QueryClientProvider>
    )
    const { result } = renderHook(() => useChatBlock(5, 7), { wrapper })

    await act(async () => {
      await expect(result.current.block.mutateAsync()).rejects.toThrow('network')
    })

    expect(client.getQueryData(key)).toEqual({ sharedPost: { body: 'Prior response' } })
  })
})
