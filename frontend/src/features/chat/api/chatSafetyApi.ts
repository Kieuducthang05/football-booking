import { apiClient } from '../../../api/apiClient'
import type { ContentReportReason } from '../../community/types/community'

export async function reportChatMessage(
  messageId: number,
  reason: ContentReportReason,
  description?: string | null,
) {
  const response = await apiClient.post('/api/content-reports', {
    targetType: 'MESSAGE',
    targetId: messageId,
    reason,
    description: description || null,
  })
  return response.data
}
