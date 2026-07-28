import {
  QueryClient,
  QueryClientProvider,
  type InfiniteData,
} from '@tanstack/react-query'
import { act, renderHook, waitFor } from '@testing-library/react'
import type { PropsWithChildren } from 'react'
import { describe, expect, it, vi } from 'vitest'

import { AuthContext, type AuthContextValue } from '../../auth/authContext'
import { sendChatMessage } from '../api/chatMessageApi'
import type {
  ChatMessage,
  ChatMessageItem,
  CursorPage,
  OptimisticChatMessage,
} from '../types/chat'
import { chatQueryKeys } from './chatQueryKeys'
import { inferDraftMessageType, useSendMessage } from './useMessages'

vi.mock('../api/chatMessageApi', () => ({
  sendChatMessage: vi.fn(),
  getChatMessages: vi.fn(),
  updateChatMessage: vi.fn(),
  deleteChatMessage: vi.fn(),
}))

const mockedSendMessage = vi.mocked(sendChatMessage)

describe('useSendMessage', () => {
  it('uses the backend IMAGE and FILE message types for attachment-only drafts', () => {
    const image = {
      id: 11,
      fileName: 'pitch.png',
      contentType: 'image/png',
      fileSize: 128,
      contentUrl: '/api/files/11/content',
    }
    const document = {
      id: 12,
      fileName: 'rules.pdf',
      contentType: 'application/pdf',
      fileSize: 256,
      contentUrl: '/api/files/12/content',
    }

    expect(inferDraftMessageType(null, [image])).toBe('IMAGE')
    expect(inferDraftMessageType(null, [image, document])).toBe('FILE')
    expect(inferDraftMessageType('Xem tệp', [document])).toBe('MIXED')
  })

  it('retries with the same clientMessageId and leaves one server message', async () => {
    const queryClient = new QueryClient({
      defaultOptions: {
        queries: { retry: false },
        mutations: { retry: false },
      },
    })
    queryClient.setQueryData<InfiniteData<CursorPage<ChatMessageItem>>>(
      chatQueryKeys.messages(8),
      {
        pageParams: [null],
        pages: [{ content: [], nextCursor: null, hasNext: false }],
      },
    )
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
    const serverMessage: ChatMessage = {
      id: 81,
      conversationId: 8,
      senderId: 5,
      clientMessageId: 'stable-client-id',
      type: 'TEXT',
      content: 'Hello',
      attachments: [],
      status: 'ACTIVE',
      editedAt: null,
      createdAt: '2026-07-28T10:00:00Z',
      mine: true,
    }
    mockedSendMessage
      .mockRejectedValueOnce(new Error('Network down'))
      .mockResolvedValueOnce(serverMessage)

    const { result } = renderHook(() => useSendMessage(8), { wrapper })
    const input = {
      clientMessageId: 'stable-client-id',
      content: 'Hello',
      attachmentFileIds: [],
      optimisticAttachments: [],
    }
    await act(async () => {
      await expect(result.current.mutateAsync(input)).rejects.toThrow('Network down')
    })
    const failed = queryClient
      .getQueryData<InfiniteData<CursorPage<ChatMessageItem>>>(
        chatQueryKeys.messages(8),
      )
      ?.pages[0].content[0] as OptimisticChatMessage
    expect(failed).toMatchObject({
      clientMessageId: 'stable-client-id',
      deliveryStatus: 'FAILED',
    })

    act(() => result.current.retry(failed))
    await waitFor(() => expect(mockedSendMessage).toHaveBeenCalledTimes(2))
    await waitFor(() => {
      const messages = queryClient
        .getQueryData<InfiniteData<CursorPage<ChatMessageItem>>>(
          chatQueryKeys.messages(8),
        )
        ?.pages[0].content
      expect(messages).toHaveLength(1)
      expect(messages?.[0]).toMatchObject({
        id: 81,
        clientMessageId: 'stable-client-id',
        deliveryStatus: 'SENT',
      })
    })
    expect(mockedSendMessage.mock.calls[0][1].clientMessageId).toBe(
      mockedSendMessage.mock.calls[1][1].clientMessageId,
    )
  })
})
