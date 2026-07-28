export const chatQueryKeys = {
  all: ['chat'] as const,
  conversations: () => [...chatQueryKeys.all, 'conversations'] as const,
  conversation: (conversationId: number) => [
    ...chatQueryKeys.all,
    'conversation',
    conversationId,
  ] as const,
  messages: (conversationId: number) => [
    ...chatQueryKeys.all,
    'messages',
    conversationId,
  ] as const,
  users: (query: string) => [...chatQueryKeys.all, 'users', query] as const,
  unreadTotal: () => [...chatQueryKeys.all, 'unread-total'] as const,
}
