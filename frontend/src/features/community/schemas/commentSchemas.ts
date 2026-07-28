import { z } from 'zod'

import type { ContentReportReason } from '../types/community'

export const COMMENT_MAX_LENGTH = 2_000
export const REPORT_DESCRIPTION_MAX_LENGTH = 1_000

export const commentSchema = z.object({
  body: z.string()
    .trim()
    .min(1, 'Bình luận không được để trống.')
    .max(COMMENT_MAX_LENGTH, `Bình luận không được vượt quá ${COMMENT_MAX_LENGTH} ký tự.`),
})

export const reportReasons = [
  'SPAM',
  'HARASSMENT',
  'SCAM',
  'INAPPROPRIATE',
  'OTHER',
] as const satisfies readonly ContentReportReason[]

export const reportContentSchema = z.object({
  reason: z.enum(reportReasons, { message: 'Hãy chọn lý do báo cáo.' }),
  description: z.string()
    .trim()
    .max(
      REPORT_DESCRIPTION_MAX_LENGTH,
      `Mô tả không được vượt quá ${REPORT_DESCRIPTION_MAX_LENGTH} ký tự.`,
    ),
})
