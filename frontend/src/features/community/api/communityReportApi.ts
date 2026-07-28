import { apiClient } from '../../../api/apiClient'
import type { ContentReport, CreateContentReportRequest } from '../types/community'

export async function reportCommunityContent(payload: CreateContentReportRequest) {
  const response = await apiClient.post<ContentReport>('/api/content-reports', payload)
  return response.data
}
