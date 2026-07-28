import { apiClient } from '../../../api/apiClient'
import type {
  ChatMessage,
  CursorPage,
  SendChatMessageInput,
} from '../types/chat'

export async function getChatMessages(
  conversationId: number,
  before: string | null,
  size = 30,
) {
  const response = await apiClient.get<CursorPage<ChatMessage>>(
    `/api/chat/conversations/${conversationId}/messages`,
    { params: { before: before || undefined, size } },
  )
  return response.data
}

export async function sendChatMessage(
  conversationId: number,
  input: SendChatMessageInput,
) {
  const response = await apiClient.post<ChatMessage>(
    `/api/chat/conversations/${conversationId}/messages`,
    input,
  )
  return response.data
}

export async function updateChatMessage(messageId: number, content: string) {
  const response = await apiClient.patch<ChatMessage>(
    `/api/chat/messages/${messageId}`,
    { content },
  )
  return response.data
}

export async function deleteChatMessage(messageId: number) {
  const response = await apiClient.delete<ChatMessage>(
    `/api/chat/messages/${messageId}`,
  )
  return response.data
}
