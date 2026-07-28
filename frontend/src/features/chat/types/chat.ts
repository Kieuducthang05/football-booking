import type { UserRole } from '../../auth'

export type ChatConnectionState =
  | 'DISCONNECTED'
  | 'CONNECTING'
  | 'CONNECTED'
  | 'RECONNECTING'
  | 'ERROR'

export type ChatMessageStatus = 'ACTIVE' | 'DELETED_FOR_EVERYONE'
export type ChatMessageType = 'TEXT' | 'IMAGE' | 'FILE' | 'MIXED' | 'SYSTEM'
export type ChatDeliveryStatus = 'SENDING' | 'FAILED' | 'SENT'

export interface CursorPage<TItem> {
  content: TItem[]
  nextCursor: string | null
  hasNext: boolean
}

export interface PageResponse<TItem> {
  content: TItem[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  first: boolean
  last: boolean
}

export interface ChatUser {
  id: number
  fullName: string
  avatarUrl?: string | null
  role: UserRole
  online: boolean
}

export type ChatUserSearchResult = Omit<ChatUser, 'online'>

export interface ChatAttachment {
  id: number
  fileName: string
  contentType: string
  fileSize: number
  contentUrl: string
}

export interface StoredChatFile {
  id: number
  purpose: 'CHAT_ATTACHMENT'
  status: 'TEMPORARY' | 'ATTACHED' | 'DELETED'
  originalFileName: string
  contentType: string
  fileSize: number
  checksumSha256?: string | null
  expiresAt?: string | null
  attachedAt?: string | null
  createdAt: string
  contentUrl: string
}

export interface ChatMessage {
  id: number
  conversationId: number
  senderId: number
  clientMessageId: string
  type: ChatMessageType
  content?: string | null
  attachments: ChatAttachment[]
  status: ChatMessageStatus
  editedAt?: string | null
  createdAt: string
  mine: boolean
  deliveryStatus?: 'SENT'
}

export interface OptimisticChatMessage
  extends Omit<ChatMessage, 'id' | 'deliveryStatus'> {
  id: string
  deliveryStatus: 'SENDING' | 'FAILED'
  errorMessage?: string
}

export type ChatMessageItem = ChatMessage | OptimisticChatMessage

export interface LastChatMessage {
  id: number
  preview: string
  senderId: number
  status: ChatMessageStatus
  createdAt: string
}

export interface ChatConversation {
  id: number
  type: 'DIRECT'
  otherParticipant: ChatUser
  lastMessage?: LastChatMessage | null
  unreadCount: number
  lastReadMessageId?: number | null
  otherParticipantLastReadMessageId?: number | null
  muted: boolean
  archived: boolean
  blocked: boolean
  blockedByMe: boolean
  blockedByOther: boolean
  updatedAt: string
}

export interface ChatReadState {
  conversationId: number
  userId: number
  lastReadMessageId?: number | null
  unreadCount: number
  readAt: string
}

export interface ChatTypingPayload {
  conversationId: number
  userId: number
  typing: boolean
  expiresAt: string
}

export interface ChatPresencePayload {
  userId: number
  online: boolean
}

export type ChatEventType =
  | 'MESSAGE_CREATED'
  | 'MESSAGE_UPDATED'
  | 'MESSAGE_DELETED'
  | 'CONVERSATION_UPDATED'
  | 'READ_UPDATED'
  | 'TYPING_STARTED'
  | 'TYPING_STOPPED'
  | 'PRESENCE_CHANGED'
  | 'USER_BLOCKED'

export interface ChatSocketEvent {
  eventId: string
  type: ChatEventType
  occurredAt: string
  conversationId?: number | null
  payload: unknown
}

export interface ChatSocketError {
  code: string
  message: string
}

export interface ChatContextValue {
  connectionState: ChatConnectionState
  socketError?: ChatSocketError
  typingByConversation: Readonly<Record<number, ChatTypingPayload | undefined>>
  sendTyping: (conversationId: number, typing: boolean) => boolean
  setActiveConversation: (conversationId: number | null) => void
}

export interface CreateDirectConversationInput {
  otherUserId: number
  context?: {
    type: string
    id: number
  }
}

export interface SendChatMessageInput {
  clientMessageId: string
  content?: string | null
  attachmentFileIds: number[]
}

export interface SendOptimisticInput extends SendChatMessageInput {
  optimisticAttachments: ChatAttachment[]
}

export function isServerChatMessage(
  message: ChatMessageItem,
): message is ChatMessage {
  return typeof message.id === 'number'
}
