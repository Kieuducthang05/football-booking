import { useParams } from 'react-router-dom'

import { apiClient } from '../../../api/apiClient'
import { PageContainer } from '../../../components/layout'
import { ErrorMessage, LoadingSpinner, StatusBadge } from '../../../components/ui'
import { AdminPageHeader } from '../components/AdminPageHeader'
import { useAdminOwnerRequest } from '../hooks/useAdmin'

export function AdminOwnerRequestDetailPage() {
  const requestId = Number(useParams().id)
  const query = useAdminOwnerRequest(requestId)
  if (query.isPending) return <PageContainer className="admin-page"><LoadingSpinner label="Loading owner request..." size="large" /></PageContainer>
  if (query.isError || !query.data) return <PageContainer className="admin-page"><ErrorMessage message="Unable to load owner request." onRetry={() => void query.refetch()} /></PageContainer>
  const request = query.data
  const openEvidence = async (evidenceId: number) => {
    const response = await apiClient.get(`/api/owner-request-files/${evidenceId}/content`, { responseType: 'blob' })
    const url = URL.createObjectURL(response.data)
    window.open(url, '_blank', 'noopener,noreferrer')
    window.setTimeout(() => URL.revokeObjectURL(url), 60_000)
  }
  return (
    <PageContainer className="admin-page">
      <AdminPageHeader eyebrow="Admin / Owner requests" title={request.businessName} description="Review the complete business, address and evidence profile." />
      <section className="admin-table-card">
        <StatusBadge status={request.status} />
        <dl>
          <dt>Representative</dt><dd>{request.representativeName || '-'}</dd>
          <dt>Contact</dt><dd>{request.contactPhone} · {request.contactEmail || '-'}</dd>
          <dt>Address</dt><dd>{[request.addressLine, request.ward, request.district, request.city].filter(Boolean).join(', ') || '-'}</dd>
          <dt>Location note</dt><dd>{request.locationNote || '-'}</dd>
        </dl>
        {request.googleMapsUrl && <p><a href={request.googleMapsUrl} target="_blank" rel="noopener noreferrer">Open Google Maps</a></p>}
        <h2>Evidence</h2>
        <ul>
          {(request.evidences ?? []).map((evidence) => <li key={evidence.id}>{evidence.title || evidence.originalFileName || (evidence.externalUrl && <a href={evidence.externalUrl} target="_blank" rel="noopener noreferrer">External document</a>)} — {evidence.category}{evidence.sourceType === 'FILE' && <button type="button" className="button button--secondary button--small" onClick={() => void openEvidence(evidence.id)}>View/download</button>}</li>)}
        </ul>
      </section>
    </PageContainer>
  )
}
