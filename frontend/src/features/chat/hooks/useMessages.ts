import {
  useInfiniteQuery,
  useQueryClient,
  type InfiniteData,
} from '@tanstack/react-query'
import { useCallback } from 'react'
import { useSessionMutation as useMutation } from '../../../api/useSessionMutation'

import { useAuth } from '../../auth'
import {
  deleteChatMessage,
  getChatMessages,
  sendChatMessage,
  updateChatMessage,
} from '../api/chatMessageApi'
import {
  patchServerMessage,
  upsertServerMessage,
  type MessagePages,
} from '../services/chatCache'
import type {
  ChatAttachment,
  ChatMessageItem,
  ChatMessageType,
  CursorPage,
  OptimisticChatMessage,
  SendOptimisticInput,
} from '../types/chat'
import { chatQueryKeys } from './chatQueryKeys'
import { getAuthSessionGeneration, sessionChangedError } from '../../../api/apiClient'

const MESSAGE_PAGE_SIZE = 30

export function inferDraftMessageType(
  content: string | null,
  attachments: ChatAttachment[],
): ChatMessageType {
  if (content && attachments.length > 0) return 'MIXED'
  if (attachments.length === 0) return 'TEXT'
  return attachments.every(
    (attachment) => attachment.contentType.startsWith('image/'),
  )
    ? 'IMAGE'
    : 'FILE'
}

export function useMessages(conversationId: number) {
  return useInfiniteQuery<
    CursorPage<ChatMessageItem>,
    Error,
    InfiniteData<CursorPage<ChatMessageItem>>,
    ReturnType<typeof chatQueryKeys.messages>,
    string | null
  >({
    queryKey: chatQueryKeys.messages(conversationId),
    queryFn: ({ pageParam }) => getChatMessages(
      conversationId,
      pageParam,
      MESSAGE_PAGE_SIZE,
    ),
    initialPageParam: null,
    getNextPageParam: (lastPage) => (
      lastPage.hasNext && lastPage.nextCursor
        ? lastPage.nextCursor
        : undefined
    ),
    enabled: Number.isSafeInteger(conversationId) && conversationId > 0,
  })
}

function optimisticMessage(
  conversationId: number,
  senderId: number,
  input: SendOptimisticInput,
): OptimisticChatMessage {
  const content = input.content?.trim() || null
  return {
    id: input.clientMessageId,
    conversationId,
    senderId,
    clientMessageId: input.clientMessageId,
    type: inferDraftMessageType(content, input.optimisticAttachments),
    content,
    attachments: input.optimisticAttachments,
    status: 'ACTIVE',
    createdAt: new Date().toISOString(),
    mine: true,
    deliveryStatus: 'SENDING',
  }
}

function putOptimistic(
  current: MessagePages | undefined,
  message: OptimisticChatMessage,
): MessagePages {
  if (!current || current.pages.length === 0) {
    return {
      pageParams: [null],
      pages: [{
        content: [message],
        nextCursor: null,
        hasNext: false,
      }],
    }
  }
  const pages = current.pages.map((page) => ({
    ...page,
    content: page.content.filter((item) => (
      item.clientMessageId !== message.clientMessageId
      || item.senderId !== message.senderId
    )),
  }))
  pages[0] = {
    ...pages[0],
    content: [...pages[0].content, message],
  }
  return { ...current, pages }
}

export function useSendMessage(conversationId: number) {
  const { user } = useAuth()
  const queryClient = useQueryClient()

  const mutation = useMutation({
    mutationFn: (input: SendOptimisticInput) => sendChatMessage(
      conversationId,
      {
        clientMessageId: input.clientMessageId,
        content: input.content,
        attachmentFileIds: input.attachmentFileIds,
      },
    ),
    onMutate: async (input) => {
      if (!user) return
      const generation = getAuthSessionGeneration()
      await queryClient.cancelQueries({
        queryKey: chatQueryKeys.messages(conversationId),
      })
      if (generation !== getAuthSessionGeneration()) throw sessionChangedError()
      const optimistic = optimisticMessage(conversationId, user.id, input)
      queryClient.setQueryData<MessagePages>(
        chatQueryKeys.messages(conversationId),
        (current) => putOptimistic(current, optimistic),
      )
    },
    onSuccess: (message) => {
      upsertServerMessage(queryClient, message)
      void queryClient.invalidateQueries({
        queryKey: chatQueryKeys.conversations(),
      })
      void queryClient.invalidateQueries({
        queryKey: chatQueryKeys.conversation(conversationId),
      })
      void queryClient.invalidateQueries({
        queryKey: chatQueryKeys.unreadTotal(),
      })
    },
    onError: (error, input) => {
      queryClient.setQueryData<MessagePages>(
        chatQueryKeys.messages(conversationId),
        (current) => current && ({
          ...current,
          pages: current.pages.map((page) => ({
            ...page,
            content: page.content.map((message): ChatMessageItem => {
              if (
                typeof message.id !== 'string'
                || message.clientMessageId !== input.clientMessageId
                || message.senderId !== user?.id
              ) {
                return message
              }
              const optimistic = message as OptimisticChatMessage
              return {
                ...optimistic,
                deliveryStatus: 'FAILED',
                errorMessage: error instanceof Error
                  ? error.message
                  : 'Không thể gửi tin nhắn.',
              }
            }),
          })),
        }),
      )
    },
  })

  const retry = useCallback((message: OptimisticChatMessage) => {
    mutation.mutate({
      clientMessageId: message.clientMessageId,
      content: message.content,
      attachmentFileIds: message.attachments.map((attachment) => attachment.id),
      optimisticAttachments: message.attachments,
    })
  }, [mutation])

  return { ...mutation, retry }
}

export function useUpdateMessage() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ messageId, content }: {
      messageId: number
      content: string
    }) => updateChatMessage(messageId, content),
    onSuccess: (message) => patchServerMessage(queryClient, message),
  })
}

export function useDeleteMessage() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: deleteChatMessage,
    onSuccess: (message) => {
      patchServerMessage(queryClient, message)
      void queryClient.invalidateQueries({
        queryKey: chatQueryKeys.conversations(),
      })
    },
  })
}
