import { useSessionMutation as useMutation } from '../../../api/useSessionMutation'

import { reportCommunityContent } from '../api/communityReportApi'

export function useCommunityReport() {
  return useMutation({
    mutationFn: (payload: Parameters<typeof reportCommunityContent>[0]) => (
      reportCommunityContent(payload)
    ),
  })
}
