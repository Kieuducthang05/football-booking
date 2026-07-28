import type { QueryClient } from '@tanstack/react-query'

import type {
  ChatConversation,
  ChatMessage,
  ChatPresencePayload,
  ChatReadState,
  ChatSocketEvent,
} from '../types/chat'
import { chatQueryKeys } from '../hooks/chatQueryKeys'
import {
  applyConversationWithUnreadDelta,
  patchChatPresence,
  patchConversationReadState,
  patchServerMessage,
  upsertServerMessage,
} from './chatCache'

export function routeChatEvent(
  queryClient: QueryClient,
  event: ChatSocketEvent,
  currentUserId: number,
) {
  switch (event.type) {
    case 'MESSAGE_CREATED':
      upsertServerMessage(queryClient, event.payload as ChatMessage)
      break
    case 'MESSAGE_UPDATED':
    case 'MESSAGE_DELETED':
      patchServerMessage(queryClient, event.payload as ChatMessage)
      break
    case 'CONVERSATION_UPDATED':
      applyConversationWithUnreadDelta(
        queryClient,
        event.payload as ChatConversation,
      )
      break
    case 'READ_UPDATED':
      patchConversationReadState(
        queryClient,
        event.payload as ChatReadState,
        currentUserId,
      )
      break
    case 'PRESENCE_CHANGED':
      patchChatPresence(queryClient, event.payload as ChatPresencePayload)
      break
    case 'USER_BLOCKED':
      if (event.conversationId) {
        void queryClient.invalidateQueries({
          queryKey: chatQueryKeys.conversation(event.conversationId),
        })
      }
      void queryClient.invalidateQueries({
        queryKey: chatQueryKeys.conversations(),
      })
      break
    case 'TYPING_STARTED':
    case 'TYPING_STOPPED':
      break
  }
}
