import type {
  ContentReportReason,
  ReactionType,
} from '../types/community'

export const reactionMeta: Record<ReactionType, { emoji: string; label: string }> = {
  LIKE: { emoji: '👍', label: 'Thích' },
  LOVE: { emoji: '❤️', label: 'Yêu thích' },
  HAHA: { emoji: '😄', label: 'Haha' },
  WOW: { emoji: '😮', label: 'Wow' },
  SAD: { emoji: '😢', label: 'Buồn' },
  ANGRY: { emoji: '😠', label: 'Phẫn nộ' },
}

export const reportReasonLabels: Record<ContentReportReason, string> = {
  SPAM: 'Nội dung rác',
  HARASSMENT: 'Quấy rối hoặc bắt nạt',
  SCAM: 'Lừa đảo',
  INAPPROPRIATE: 'Nội dung không phù hợp',
  OTHER: 'Lý do khác',
}

export const roleLabels = {
  CUSTOMER: 'Thành viên',
  OWNER: 'Chủ sân',
  OWNER_STAFF: 'Nhân viên sân',
  ADMIN: 'Quản trị viên',
} as const

export function formatCommunityTime(value: string) {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value

  const difference = Date.now() - date.getTime()
  const minutes = Math.floor(difference / 60_000)
  if (minutes < 1) return 'Vừa xong'
  if (minutes < 60) return `${minutes} phút trước`

  const hours = Math.floor(minutes / 60)
  if (hours < 24) return `${hours} giờ trước`

  return new Intl.DateTimeFormat('vi-VN', {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(date)
}
