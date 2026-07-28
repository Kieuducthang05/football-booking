import { QueryClient, type InfiniteData } from '@tanstack/react-query'
import { describe, expect, it } from 'vitest'

import { chatQueryKeys } from '../hooks/chatQueryKeys'
import type {
  ChatConversation,
  ChatMessage,
  ChatMessageItem,
  ChatSocketEvent,
  CursorPage,
  OptimisticChatMessage,
} from '../types/chat'
import { routeChatEvent } from './chatEventRouter'

function conversation(
  id: number,
  unreadCount: number,
  updatedAt: string,
): ChatConversation {
  return {
    id,
    type: 'DIRECT',
    otherParticipant: {
      id: id + 10,
      fullName: `User ${id}`,
      role: 'OWNER',
      online: false,
    },
    unreadCount,
    lastReadMessageId: null,
    otherParticipantLastReadMessageId: null,
    muted: false,
    archived: false,
    blocked: false,
    blockedByMe: false,
    blockedByOther: false,
    updatedAt,
  }
}

function event(
  type: ChatSocketEvent['type'],
  conversationId: number,
  payload: unknown,
): ChatSocketEvent {
  return {
    eventId: crypto.randomUUID(),
    type,
    occurredAt: '2026-07-28T10:00:00Z',
    conversationId,
    payload,
  }
}

describe('chat event router', () => {
  it('reorders conversations and applies the exact server unread delta', () => {
    const client = new QueryClient()
    const older = conversation(1, 1, '2026-07-28T08:00:00Z')
    const newer = conversation(2, 0, '2026-07-28T09:00:00Z')
    client.setQueryData<InfiniteData<CursorPage<ChatConversation>>>(
      chatQueryKeys.conversations(),
      {
        pageParams: [null],
        pages: [{ content: [newer, older], nextCursor: null, hasNext: false }],
      },
    )
    client.setQueryData(chatQueryKeys.unreadTotal(), 1)

    const updated = {
      ...older,
      unreadCount: 3,
      updatedAt: '2026-07-28T10:00:00Z',
    }
    routeChatEvent(client, event('CONVERSATION_UPDATED', 1, updated), 99)

    const pages = client.getQueryData<
      InfiniteData<CursorPage<ChatConversation>>
    >(chatQueryKeys.conversations())
    expect(pages?.pages[0].content.map((item) => item.id)).toEqual([1, 2])
    expect(client.getQueryData(chatQueryKeys.unreadTotal())).toBe(3)
  })

  it('replaces an optimistic message and deduplicates a repeated server event', () => {
    const client = new QueryClient()
    const optimistic: OptimisticChatMessage = {
      id: 'client-1',
      conversationId: 7,
      senderId: 5,
      clientMessageId: 'client-1',
      type: 'TEXT',
      content: 'Xin chào',
      attachments: [],
      status: 'ACTIVE',
      createdAt: '2026-07-28T10:00:00Z',
      mine: true,
      deliveryStatus: 'SENDING',
    }
    client.setQueryData<InfiniteData<CursorPage<ChatMessageItem>>>(
      chatQueryKeys.messages(7),
      {
        pageParams: [null],
        pages: [{
          content: [optimistic],
          nextCursor: null,
          hasNext: false,
        }],
      },
    )
    const server: ChatMessage = {
      ...optimistic,
      id: 77,
      deliveryStatus: 'SENT',
    }
    const created = event('MESSAGE_CREATED', 7, server)

    routeChatEvent(client, created, 5)
    routeChatEvent(client, created, 5)

    const pages = client.getQueryData<
      InfiniteData<CursorPage<ChatMessageItem>>
    >(chatQueryKeys.messages(7))
    expect(pages?.pages[0].content).toHaveLength(1)
    expect(pages?.pages[0].content[0]).toMatchObject({
      id: 77,
      clientMessageId: 'client-1',
      deliveryStatus: 'SENT',
    })
  })

  it('accepts an attachment-only IMAGE message emitted by the backend', () => {
    const client = new QueryClient()
    client.setQueryData<InfiniteData<CursorPage<ChatMessageItem>>>(
      chatQueryKeys.messages(9),
      {
        pageParams: [null],
        pages: [{ content: [], nextCursor: null, hasNext: false }],
      },
    )
    const imageMessage: ChatMessage = {
      id: 91,
      conversationId: 9,
      senderId: 15,
      clientMessageId: 'image-message',
      type: 'IMAGE',
      content: null,
      attachments: [{
        id: 71,
        fileName: 'san-bong.png',
        contentType: 'image/png',
        fileSize: 512,
        contentUrl: '/api/files/71/content',
      }],
      status: 'ACTIVE',
      editedAt: null,
      createdAt: '2026-07-28T10:00:00Z',
      mine: false,
    }

    routeChatEvent(
      client,
      event('MESSAGE_CREATED', 9, imageMessage),
      99,
    )

    expect(client.getQueryData<
      InfiniteData<CursorPage<ChatMessageItem>>
    >(chatQueryKeys.messages(9))?.pages[0].content[0]).toMatchObject({
      id: 91,
      type: 'IMAGE',
      attachments: [{ contentType: 'image/png' }],
    })
  })

  it('syncs the peer read receipt without resetting the current user unread count', () => {
    const client = new QueryClient()
    const current = conversation(3, 4, '2026-07-28T10:00:00Z')
    client.setQueryData(chatQueryKeys.conversation(3), current)
    client.setQueryData(chatQueryKeys.unreadTotal(), 4)

    routeChatEvent(client, event('READ_UPDATED', 3, {
      conversationId: 3,
      userId: current.otherParticipant.id,
      lastReadMessageId: 42,
      unreadCount: 0,
      readAt: '2026-07-28T10:01:00Z',
    }), 99)

    expect(client.getQueryData<ChatConversation>(
      chatQueryKeys.conversation(3),
    )).toMatchObject({
      unreadCount: 4,
      otherParticipantLastReadMessageId: 42,
    })
    expect(client.getQueryData(chatQueryKeys.unreadTotal())).toBe(4)
  })
})
