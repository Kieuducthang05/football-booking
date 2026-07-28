import type {
  ContentReport,
  ContentReportStatus,
  ContentTargetType,
} from '../../community'

export type AdminContentReport = ContentReport

export interface AdminContentReportFilters {
  status?: ContentReportStatus
  page: number
  size: number
}

export interface AdminContentReportPage {
  content: AdminContentReport[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  first: boolean
  last: boolean
}

export interface ResolveContentReportRequest {
  status: Extract<ContentReportStatus, 'RESOLVED' | 'REJECTED'>
  resolution: string
}

export interface ModerateCommunityContentRequest {
  targetType: Extract<ContentTargetType, 'POST' | 'COMMENT'>
  targetId: number
  action: 'hide' | 'restore'
  reason?: string
}

export interface AdminChatContextMessage {
  id: number
  senderId: number
  senderName: string
  type: 'TEXT' | 'IMAGE' | 'FILE' | 'MIXED' | 'SYSTEM'
  content?: string | null
  status: 'ACTIVE' | 'DELETED_FOR_EVERYONE'
  editedAt?: string | null
  createdAt: string
  reported: boolean
}

export interface AdminChatReportContext {
  reportId: number
  conversationId: number
  reportedMessageId: number
  messages: AdminChatContextMessage[]
}
