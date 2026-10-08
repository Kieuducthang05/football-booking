import {
  useInfiniteQuery,
  useQuery,
  useQueryClient,
} from '@tanstack/react-query'
import { useSessionMutation as useMutation } from '../../../api/useSessionMutation'

import {
  blockChatUser,
  createDirectConversation,
  getChatConversation,
  getChatConversations,
  getChatUnreadCount,
  setChatConversationArchived,
  setChatConversationMuted,
  unblockChatUser,
} from '../api/chatConversationApi'
import {
  applyConversationWithUnreadDelta,
} from '../services/chatCache'
import { communityQueryKeys } from '../../community/hooks/communityQueryKeys'
import type { CreateDirectConversationInput } from '../types/chat'
import { chatQueryKeys } from './chatQueryKeys'

const CONVERSATION_PAGE_SIZE = 20

export function useConversations() {
  return useInfiniteQuery({
    queryKey: chatQueryKeys.conversations(),
    queryFn: ({ pageParam }) => getChatConversations(
      pageParam,
      CONVERSATION_PAGE_SIZE,
    ),
    initialPageParam: null as string | null,
    getNextPageParam: (lastPage) => (
      lastPage.hasNext && lastPage.nextCursor
        ? lastPage.nextCursor
        : undefined
    ),
  })
}

export function useConversation(conversationId: number) {
  return useQuery({
    queryKey: chatQueryKeys.conversation(conversationId),
    queryFn: () => getChatConversation(conversationId),
    enabled: Number.isSafeInteger(conversationId) && conversationId > 0,
  })
}

export function useChatUnreadCount() {
  return useQuery({
    queryKey: chatQueryKeys.unreadTotal(),
    queryFn: getChatUnreadCount,
    refetchInterval: 60_000,
  })
}

export function useCreateDirectConversation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (input: CreateDirectConversationInput) => (
      createDirectConversation(input)
    ),
    onSuccess: (conversation) => {
      applyConversationWithUnreadDelta(queryClient, conversation)
    },
  })
}

export function useConversationPreference(conversationId: number) {
  const queryClient = useQueryClient()

  const mute = useMutation({
    mutationFn: (enabled: boolean) => (
      setChatConversationMuted(conversationId, enabled)
    ),
    onSuccess: (conversation) => {
      applyConversationWithUnreadDelta(queryClient, conversation)
    },
  })
  const archive = useMutation({
    mutationFn: (enabled: boolean) => (
      setChatConversationArchived(conversationId, enabled)
    ),
    onSuccess: (conversation) => {
      applyConversationWithUnreadDelta(queryClient, conversation)
    },
  })
  return { mute, archive }
}

export function useChatBlock(conversationId: number, otherUserId: number) {
  const queryClient = useQueryClient()
  const refresh = () => {
    // Blocking affects shared originals, posts, comments and replies already cached.
    void queryClient.resetQueries({ queryKey: communityQueryKeys.all })
    void queryClient.invalidateQueries({
      queryKey: chatQueryKeys.conversation(conversationId),
    })
    void queryClient.invalidateQueries({
      queryKey: chatQueryKeys.conversations(),
    })
  }
  const block = useMutation({
    mutationFn: () => blockChatUser(otherUserId),
    onSuccess: refresh,
  })
  const unblock = useMutation({
    mutationFn: () => unblockChatUser(otherUserId),
    onSuccess: refresh,
  })
  return { block, unblock }
}
