import { useQueryClient } from '@tanstack/react-query'
import { useSessionMutation as useMutation } from '../../../api/useSessionMutation'

import { useAuth } from '../../auth'
import { markChatConversationRead } from '../api/chatConversationApi'
import { patchConversationReadState } from '../services/chatCache'
import { chatQueryKeys } from './chatQueryKeys'

export function useMarkConversationRead(conversationId: number) {
  const { user } = useAuth()
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (lastReadMessageId?: number) => (
      markChatConversationRead(conversationId, lastReadMessageId)
    ),
    onSuccess: (readState) => {
      if (!user) return
      patchConversationReadState(queryClient, readState, user.id)
      void queryClient.invalidateQueries({
        queryKey: chatQueryKeys.unreadTotal(),
      })
    },
  })
}
