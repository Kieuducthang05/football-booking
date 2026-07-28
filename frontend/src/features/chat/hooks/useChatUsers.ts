import { useQuery } from '@tanstack/react-query'

import { searchChatUsers } from '../api/chatUserApi'
import { chatQueryKeys } from './chatQueryKeys'

export function useChatUsers(query: string) {
  const normalized = query.trim()
  return useQuery({
    queryKey: chatQueryKeys.users(normalized),
    queryFn: () => searchChatUsers(normalized),
    enabled: normalized.length >= 2,
    staleTime: 60_000,
  })
}
