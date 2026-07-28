import {
  QueryClient,
  QueryClientProvider,
} from '@tanstack/react-query'
import { act, renderHook } from '@testing-library/react'
import type { PropsWithChildren } from 'react'
import { describe, expect, it, vi } from 'vitest'

import { AuthContext, type AuthContextValue } from '../../auth/authContext'
import { markChatConversationRead } from '../api/chatConversationApi'
import type { ChatConversation } from '../types/chat'
import { chatQueryKeys } from './chatQueryKeys'
import { useMarkConversationRead } from './useMarkConversationRead'

vi.mock('../api/chatConversationApi', () => ({
  markChatConversationRead: vi.fn(),
}))

const mockedMarkRead = vi.mocked(markChatConversationRead)

describe('useMarkConversationRead', () => {
  it('keeps unread state on failure and resets it only after server success', async () => {
    const queryClient = new QueryClient({
      defaultOptions: {
        queries: { retry: false },
        mutations: { retry: false },
      },
    })
    const conversation: ChatConversation = {
      id: 7,
      type: 'DIRECT',
      otherParticipant: {
        id: 8,
        fullName: 'Owner',
        role: 'OWNER',
        online: false,
      },
      unreadCount: 3,
      lastReadMessageId: null,
      otherParticipantLastReadMessageId: null,
      muted: false,
      archived: false,
      blocked: false,
      blockedByMe: false,
      blockedByOther: false,
      updatedAt: '2026-07-28T10:00:00Z',
    }
    queryClient.setQueryData(chatQueryKeys.conversation(7), conversation)
    queryClient.setQueryData(chatQueryKeys.unreadTotal(), 3)
    const auth: AuthContextValue = {
      user: {
        id: 5,
        email: 'customer@example.com',
        fullName: 'Customer',
        phone: null,
        role: 'CUSTOMER',
        status: 'ACTIVE',
        createdAt: '2026-07-28T00:00:00Z',
      },
      accessToken: 'token',
      isAuthenticated: true,
      isLoading: false,
      login: vi.fn(),
      logout: vi.fn(),
    }
    const wrapper = ({ children }: PropsWithChildren) => (
      <QueryClientProvider client={queryClient}>
        <AuthContext.Provider value={auth}>{children}</AuthContext.Provider>
      </QueryClientProvider>
    )
    const { result } = renderHook(
      () => useMarkConversationRead(7),
      { wrapper },
    )

    mockedMarkRead.mockRejectedValueOnce(new Error('Network down'))
    await act(async () => {
      await expect(result.current.mutateAsync(31)).rejects.toThrow('Network down')
    })
    expect(queryClient.getQueryData<ChatConversation>(
      chatQueryKeys.conversation(7),
    )?.unreadCount).toBe(3)
    expect(queryClient.getQueryData(chatQueryKeys.unreadTotal())).toBe(3)

    mockedMarkRead.mockResolvedValueOnce({
      conversationId: 7,
      userId: 5,
      lastReadMessageId: 31,
      unreadCount: 0,
      readAt: '2026-07-28T10:01:00Z',
    })
    await act(async () => {
      await result.current.mutateAsync(31)
    })
    expect(queryClient.getQueryData<ChatConversation>(
      chatQueryKeys.conversation(7),
    )).toMatchObject({
      unreadCount: 0,
      lastReadMessageId: 31,
    })
    expect(queryClient.getQueryData(chatQueryKeys.unreadTotal())).toBe(0)
  })
})
