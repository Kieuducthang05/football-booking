import type { InfiniteData, QueryClient } from '@tanstack/react-query'

import { chatQueryKeys } from '../hooks/chatQueryKeys'
import type {
  ChatConversation,
  ChatMessage,
  ChatMessageItem,
  ChatPresencePayload,
  ChatReadState,
  CursorPage,
} from '../types/chat'

export type ConversationPages = InfiniteData<CursorPage<ChatConversation>>
export type MessagePages = InfiniteData<CursorPage<ChatMessageItem>>

export function findCachedConversation(
  queryClient: QueryClient,
  conversationId: number,
) {
  const detail = queryClient.getQueryData<ChatConversation>(
    chatQueryKeys.conversation(conversationId),
  )
  if (detail) return detail

  const pages = queryClient.getQueryData<ConversationPages>(
    chatQueryKeys.conversations(),
  )
  return pages?.pages
    .flatMap((page) => page.content)
    .find((conversation) => conversation.id === conversationId)
}

export function upsertConversation(
  queryClient: QueryClient,
  conversation: ChatConversation,
) {
  queryClient.setQueryData(
    chatQueryKeys.conversation(conversation.id),
    conversation,
  )
  queryClient.setQueryData<ConversationPages>(
    chatQueryKeys.conversations(),
    (current) => {
      if (!current || current.pages.length === 0) return current

      const pages = current.pages.map((page) => ({
        ...page,
        content: page.content.filter((item) => item.id !== conversation.id),
      }))
      pages[0] = {
        ...pages[0],
        content: [conversation, ...pages[0].content],
      }
      return { ...current, pages }
    },
  )
}

export function applyConversationWithUnreadDelta(
  queryClient: QueryClient,
  conversation: ChatConversation,
) {
  const previous = findCachedConversation(queryClient, conversation.id)
  upsertConversation(queryClient, conversation)

  if (previous) {
    queryClient.setQueryData<number>(
      chatQueryKeys.unreadTotal(),
      (current) => current == null
        ? current
        : Math.max(0, current + conversation.unreadCount - previous.unreadCount),
    )
  } else {
    void queryClient.invalidateQueries({
      queryKey: chatQueryKeys.unreadTotal(),
    })
  }
}

function sameMessage(
  existing: ChatMessageItem,
  incoming: ChatMessage,
) {
  return existing.id === incoming.id
    || (
      existing.senderId === incoming.senderId
      && existing.clientMessageId === incoming.clientMessageId
    )
}

export function upsertServerMessage(
  queryClient: QueryClient,
  message: ChatMessage,
) {
  queryClient.setQueryData<MessagePages>(
    chatQueryKeys.messages(message.conversationId),
    (current) => {
      if (!current || current.pages.length === 0) return current

      const pages = current.pages.map((page) => ({
        ...page,
        content: page.content.filter((item) => !sameMessage(item, message)),
      }))
      pages[0] = {
        ...pages[0],
        content: [...pages[0].content, { ...message, deliveryStatus: 'SENT' }],
      }
      return { ...current, pages }
    },
  )
}

export function patchServerMessage(
  queryClient: QueryClient,
  message: ChatMessage,
) {
  queryClient.setQueryData<MessagePages>(
    chatQueryKeys.messages(message.conversationId),
    (current) => current && ({
      ...current,
      pages: current.pages.map((page) => ({
        ...page,
        content: page.content.map((item) => (
          sameMessage(item, message)
            ? { ...message, deliveryStatus: 'SENT' as const }
            : item
        )),
      })),
    }),
  )
}

export function patchConversationReadState(
  queryClient: QueryClient,
  readState: ChatReadState,
  currentUserId: number,
) {
  const current = findCachedConversation(
    queryClient,
    readState.conversationId,
  )
  if (!current) {
    void queryClient.invalidateQueries({
      queryKey: chatQueryKeys.conversation(readState.conversationId),
    })
    return
  }

  const updated = readState.userId === currentUserId
    ? {
        ...current,
        unreadCount: readState.unreadCount,
        lastReadMessageId: readState.lastReadMessageId,
      }
    : {
        ...current,
        otherParticipantLastReadMessageId: readState.lastReadMessageId,
      }
  applyConversationWithUnreadDelta(queryClient, updated)
}

export function patchChatPresence(
  queryClient: QueryClient,
  presence: ChatPresencePayload,
) {
  queryClient.setQueriesData<ChatConversation>(
    { queryKey: [...chatQueryKeys.all, 'conversation'] },
    (current) => current?.otherParticipant.id === presence.userId
      ? {
          ...current,
          otherParticipant: {
            ...current.otherParticipant,
            online: presence.online,
          },
        }
      : current,
  )
  queryClient.setQueryData<ConversationPages>(
    chatQueryKeys.conversations(),
    (current) => current && ({
      ...current,
      pages: current.pages.map((page) => ({
        ...page,
        content: page.content.map((conversation) => (
          conversation.otherParticipant.id === presence.userId
            ? {
                ...conversation,
                otherParticipant: {
                  ...conversation.otherParticipant,
                  online: presence.online,
                },
              }
            : conversation
        )),
      })),
    }),
  )
}
