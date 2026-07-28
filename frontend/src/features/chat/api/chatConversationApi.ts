import { apiClient } from '../../../api/apiClient'
import type {
  ChatConversation,
  ChatReadState,
  CreateDirectConversationInput,
  CursorPage,
} from '../types/chat'

export async function getChatConversations(
  cursor: string | null,
  size = 20,
) {
  const response = await apiClient.get<CursorPage<ChatConversation>>(
    '/api/chat/conversations',
    { params: { cursor: cursor || undefined, size } },
  )
  return response.data
}

export async function getChatConversation(conversationId: number) {
  const response = await apiClient.get<ChatConversation>(
    `/api/chat/conversations/${conversationId}`,
  )
  return response.data
}

export async function createDirectConversation(
  input: CreateDirectConversationInput,
) {
  const response = await apiClient.post<ChatConversation>(
    '/api/chat/conversations/direct',
    input,
  )
  return response.data
}

export async function markChatConversationRead(
  conversationId: number,
  lastReadMessageId?: number,
) {
  const response = await apiClient.patch<ChatReadState>(
    `/api/chat/conversations/${conversationId}/read`,
    lastReadMessageId ? { lastReadMessageId } : {},
  )
  return response.data
}

export async function setChatConversationMuted(
  conversationId: number,
  enabled: boolean,
) {
  const response = await apiClient.patch<ChatConversation>(
    `/api/chat/conversations/${conversationId}/mute`,
    { enabled },
  )
  return response.data
}

export async function setChatConversationArchived(
  conversationId: number,
  enabled: boolean,
) {
  const response = await apiClient.patch<ChatConversation>(
    `/api/chat/conversations/${conversationId}/archive`,
    { enabled },
  )
  return response.data
}

export async function getChatUnreadCount() {
  const response = await apiClient.get<{ unreadCount: number }>(
    '/api/chat/unread-count',
  )
  return response.data.unreadCount
}

export async function blockChatUser(userId: number) {
  await apiClient.put(`/api/users/${userId}/block`)
}

export async function unblockChatUser(userId: number) {
  await apiClient.delete(`/api/users/${userId}/block`)
}
