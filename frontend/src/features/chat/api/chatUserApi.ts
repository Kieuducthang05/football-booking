import { apiClient } from '../../../api/apiClient'
import type { ChatUserSearchResult, PageResponse } from '../types/chat'

export async function searchChatUsers(query: string, page = 0, size = 20) {
  const response = await apiClient.get<PageResponse<ChatUserSearchResult>>(
    '/api/chat/users',
    { params: { query, page, size } },
  )
  return response.data
}
