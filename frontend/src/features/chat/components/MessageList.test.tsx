import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'

import type { ChatConversation, ChatMessage } from '../types/chat'
import { MessageList } from './MessageList'

const mocks = vi.hoisted(() => ({
  fetchNextPage: vi.fn(),
  markRead: vi.fn(),
  message: {
    id: 31,
    conversationId: 7,
    senderId: 8,
    clientMessageId: 'message-31',
    type: 'TEXT',
    content: 'Tin nhắn mới nhất',
    attachments: [],
    status: 'ACTIVE',
    editedAt: null,
    createdAt: '2026-07-28T10:00:00Z',
    mine: false,
  },
}))

vi.mock('../hooks/useMessages', () => ({
  useMessages: () => ({
    data: {
      pageParams: [null],
      pages: [{
        content: [mocks.message],
        nextCursor: 'older',
        hasNext: true,
      }],
    },
    isPending: false,
    isError: false,
    hasNextPage: true,
    isFetchingNextPage: false,
    fetchNextPage: mocks.fetchNextPage,
    refetch: vi.fn(),
  }),
  useSendMessage: () => ({ retry: vi.fn() }),
}))

vi.mock('../hooks/useMarkConversationRead', () => ({
  useMarkConversationRead: () => ({
    isPending: false,
    mutate: mocks.markRead,
  }),
}))

vi.mock('./MessageBubble', () => ({
  MessageBubble: ({ message: item }: { message: ChatMessage }) => (
    <div>{item.content}</div>
  ),
}))

const conversation: ChatConversation = {
  id: 7,
  type: 'DIRECT',
  otherParticipant: {
    id: 8,
    fullName: 'Owner',
    role: 'OWNER',
    online: false,
  },
  unreadCount: 0,
  lastReadMessageId: null,
  otherParticipantLastReadMessageId: null,
  muted: false,
  archived: false,
  blocked: false,
  blockedByMe: false,
  blockedByOther: false,
  updatedAt: '2026-07-28T10:00:00Z',
}

describe('MessageList', () => {
  afterEach(() => {
    vi.restoreAllMocks()
    vi.clearAllMocks()
  })

  it('preserves the visible scroll position when older history is prepended', async () => {
    mocks.fetchNextPage.mockResolvedValueOnce({})
    let animationFrame: FrameRequestCallback | undefined
    vi.spyOn(window, 'requestAnimationFrame').mockImplementation((callback) => {
      animationFrame = callback
      return 1
    })
    const view = render(<MessageList conversation={conversation} />)
    const scroller = view.container.querySelector<HTMLDivElement>('.message-list')
    expect(scroller).not.toBeNull()
    let scrollHeight = 500
    Object.defineProperty(scroller!, 'scrollHeight', {
      configurable: true,
      get: () => scrollHeight,
    })
    scroller!.scrollTop = 50

    await userEvent.click(screen.getByRole('button', {
      name: 'Tải tin nhắn cũ hơn',
    }))
    await waitFor(() => expect(mocks.fetchNextPage).toHaveBeenCalledTimes(1))

    scrollHeight = 800
    act(() => animationFrame?.(0))
    expect(scroller!.scrollTop).toBe(350)
  })
})
