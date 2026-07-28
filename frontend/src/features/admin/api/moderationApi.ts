import { apiClient } from '../../../api/apiClient'
import type {
  AdminContentReport,
  AdminContentReportFilters,
  AdminContentReportPage,
  AdminChatReportContext,
  ModerateCommunityContentRequest,
  ResolveContentReportRequest,
} from '../types/contentReport'

export async function getAdminContentReports(filters: AdminContentReportFilters) {
  const response = await apiClient.get<AdminContentReportPage>(
    '/api/admin/content-reports',
    { params: filters },
  )
  return response.data
}

export async function getAdminContentReport(reportId: number) {
  const response = await apiClient.get<AdminContentReport>(
    `/api/admin/content-reports/${reportId}`,
  )
  return response.data
}

export async function getAdminChatReportContext(
  reportId: number,
  auditReason: string,
) {
  const response = await apiClient.get<AdminChatReportContext>(
    `/api/admin/content-reports/${reportId}/message-context`,
    { params: { auditReason } },
  )
  return response.data
}

export async function resolveAdminContentReport(
  reportId: number,
  payload: ResolveContentReportRequest,
) {
  const response = await apiClient.patch<AdminContentReport>(
    `/api/admin/content-reports/${reportId}/resolve`,
    payload,
  )
  return response.data
}

export async function moderateCommunityContent({
  targetType,
  targetId,
  action,
  reason,
}: ModerateCommunityContentRequest) {
  const resource = targetType === 'POST' ? 'posts' : 'comments'
  await apiClient.patch(
    `/api/admin/community/${resource}/${targetId}/${action}`,
    { reason: reason?.trim() ?? '' },
  )
}
