import {
  keepPreviousData,
  useQuery,
  useQueryClient,
} from '@tanstack/react-query'
import { useSessionMutation as useMutation } from '../../../api/useSessionMutation'

import {
  getAdminContentReport,
  getAdminChatReportContext,
  getAdminContentReports,
  moderateCommunityContent,
  resolveAdminContentReport,
} from '../api/moderationApi'
import type {
  AdminContentReportFilters,
  ModerateCommunityContentRequest,
  ResolveContentReportRequest,
} from '../types/contentReport'

export const contentReportQueryKeys = {
  all: ['admin', 'content-reports'] as const,
  list: (filters: AdminContentReportFilters) => [
    ...contentReportQueryKeys.all,
    'list',
    filters,
  ] as const,
  detail: (reportId: number) => [
    ...contentReportQueryKeys.all,
    'detail',
    reportId,
  ] as const,
}

export function useAdminContentReports(filters: AdminContentReportFilters) {
  return useQuery({
    queryKey: contentReportQueryKeys.list(filters),
    queryFn: () => getAdminContentReports(filters),
    placeholderData: keepPreviousData,
  })
}

export function useAdminContentReport(reportId?: number) {
  return useQuery({
    queryKey: contentReportQueryKeys.detail(reportId ?? 0),
    queryFn: () => getAdminContentReport(reportId!),
    enabled: Number.isSafeInteger(reportId) && Number(reportId) > 0,
  })
}

export function useAdminChatReportContext() {
  return useMutation({
    mutationFn: ({
      reportId,
      auditReason,
    }: {
      reportId: number
      auditReason: string
    }) => getAdminChatReportContext(reportId, auditReason),
  })
}

export function useResolveContentReport() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({
      reportId,
      payload,
    }: {
      reportId: number
      payload: ResolveContentReportRequest
    }) => resolveAdminContentReport(reportId, payload),
    onSuccess: (report) => {
      queryClient.setQueryData(contentReportQueryKeys.detail(report.id), report)
      void queryClient.invalidateQueries({ queryKey: contentReportQueryKeys.all })
    },
  })
}

export function useModerateCommunityContent() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (payload: ModerateCommunityContentRequest) => (
      moderateCommunityContent(payload)
    ),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: contentReportQueryKeys.all })
      void queryClient.invalidateQueries({ queryKey: ['community'] })
    },
  })
}
