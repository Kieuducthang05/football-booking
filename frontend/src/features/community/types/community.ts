import type { UserRole } from '../../auth'

export const reactionTypes = ['LIKE', 'LOVE', 'HAHA', 'WOW', 'SAD', 'ANGRY'] as const
export type ReactionType = (typeof reactionTypes)[number]

export type CommunityContentStatus = 'ACTIVE' | 'HIDDEN' | 'DELETED'
export type StoredFileStatus = 'TEMPORARY' | 'ATTACHED' | 'DELETED'
export type StoredFilePurpose = 'POST_MEDIA'
export type ContentTargetType = 'POST' | 'COMMENT' | 'MESSAGE'
export type ContentReportReason =
  | 'SPAM'
  | 'HARASSMENT'
  | 'SCAM'
  | 'INAPPROPRIATE'
  | 'OTHER'
export type ContentReportStatus = 'PENDING' | 'REVIEWING' | 'RESOLVED' | 'REJECTED'

export interface CursorPage<TItem> {
  content: TItem[]
  nextCursor: string | null
  hasNext: boolean
}

export interface CommunityAuthor {
  id: number
  fullName: string
  avatarUrl?: string | null
  role: UserRole
}

export interface StoredFile {
  id: number
  purpose: StoredFilePurpose
  status: StoredFileStatus
  originalFileName: string
  contentType: string
  fileSize: number
  checksumSha256?: string | null
  createdAt: string
  expiresAt?: string | null
  attachedAt?: string | null
  contentUrl: string
}

export interface CommunityMedia {
  id: number
  originalFileName?: string | null
  contentType: string
  size: number
  contentUrl: string
  position: number
}

export type ReactionSummary = {
  total: number
} & Record<ReactionType, number>

export interface PostPermissions {
  canEdit: boolean
  canDelete: boolean
  canReport: boolean
}

export interface CommunityPost {
  id: number
  author: CommunityAuthor
  body?: string | null
  media: CommunityMedia[]
  visibility: 'MEMBERS_ONLY'
  status: CommunityContentStatus
  createdAt: string
  updatedAt?: string
  editedAt?: string | null
  reactionSummary: ReactionSummary
  myReaction?: ReactionType | null
  commentCount: number
  shareCount: number
  sharedPost?: SharedCommunityPost | null
  permissions: PostPermissions
}

export interface SharedCommunityPost {
  id: number
  author: CommunityAuthor | null
  body?: string | null
  media: CommunityMedia[]
  status: CommunityContentStatus | null
  createdAt: string | null
  available: boolean
}

export interface CommentPermissions {
  canEdit: boolean
  canDelete: boolean
  canReport: boolean
}

export interface CommunityComment {
  id: number
  postId: number
  author: CommunityAuthor
  parentCommentId?: number | null
  body: string
  status: CommunityContentStatus
  replyCount: number
  reactionCount?: number
  createdAt: string
  updatedAt?: string
  editedAt?: string | null
  permissions: CommentPermissions
}

export interface CreatePostRequest {
  body?: string | null
  mediaFileIds: number[]
}

export interface UpdatePostRequest {
  body?: string | null
}

export interface SetReactionRequest {
  type: ReactionType
}

export interface ReactionResponse {
  myReaction?: ReactionType | null
  summary: ReactionSummary
}

export interface CreateCommentRequest {
  body: string
}

export interface CreateShareRequest {
  body?: string | null
}

export interface CreateContentReportRequest {
  targetType: ContentTargetType
  targetId: number
  reason: ContentReportReason
  description?: string | null
}

export interface ContentReport {
  id: number
  reporterId: number
  targetType: ContentTargetType | 'USER'
  targetId: number
  reason: ContentReportReason
  description?: string | null
  status: ContentReportStatus
  reviewedBy?: number | null
  resolution?: string | null
  createdAt: string
  updatedAt: string
  reviewedAt?: string | null
}
