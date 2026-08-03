import { useParams } from 'react-router-dom'

import { apiClient } from '../../../api/apiClient'
import { PageContainer } from '../../../components/layout'
import { ErrorMessage, LoadingSpinner, StatusBadge } from '../../../components/ui'
import { AdminPageHeader } from '../components/AdminPageHeader'
import { useAdminStadiumApplication } from '../hooks/useAdmin'

export function AdminStadiumApplicationDetailPage() {
  const applicationId = Number(useParams().id)
  const query = useAdminStadiumApplication(applicationId)
  if (query.isPending) return <PageContainer className="admin-page"><LoadingSpinner label="Đang tải hồ sơ địa điểm..." size="large" /></PageContainer>
  if (query.isError || !query.data) return <PageContainer className="admin-page"><ErrorMessage message="Không thể tải hồ sơ địa điểm." onRetry={() => void query.refetch()} /></PageContainer>
  const application = query.data
  const openEvidence = async (evidenceId: number) => {
    const response = await apiClient.get(`/api/stadium-application-files/${evidenceId}/content`, { responseType: 'blob' })
    const url = URL.createObjectURL(response.data)
    window.open(url, '_blank', 'noopener,noreferrer')
    window.setTimeout(() => URL.revokeObjectURL(url), 60_000)
  }
  return (
    <PageContainer className="admin-page">
      <AdminPageHeader eyebrow="Admin / Stadium applications" title={application.businessName} description="Kiểm tra đầy đủ thông tin địa điểm, liên hệ và minh chứng." />
      <section className="admin-table-card">
        <StatusBadge status={application.status} />
        <dl>
          <dt>Loại hồ sơ</dt><dd>{application.applicantRole === 'CUSTOMER' ? 'Địa điểm đầu tiên' : 'Địa điểm bổ sung'}</dd>
          <dt>Người đại diện</dt><dd>{application.representativeName || '-'}</dd>
          <dt>Liên hệ</dt><dd>{application.contactPhone} · {application.contactEmail || '-'}</dd>
          <dt>Địa chỉ</dt><dd>{[application.addressLine, application.ward, application.district, application.city].filter(Boolean).join(', ') || '-'}</dd>
          <dt>Ghi chú vị trí</dt><dd>{application.locationNote || '-'}</dd>
        </dl>
        {application.googleMapsUrl && <p><a href={application.googleMapsUrl} target="_blank" rel="noopener noreferrer">Mở Google Maps</a></p>}
        <h2>Minh chứng</h2>
        <ul>
          {(application.evidences ?? []).map((evidence) => <li key={evidence.id}>{evidence.title || evidence.originalFileName || (evidence.externalUrl && <a href={evidence.externalUrl} target="_blank" rel="noopener noreferrer">Tài liệu bên ngoài</a>)} — {evidence.category}{evidence.sourceType === 'FILE' && <button type="button" className="button button--secondary button--small" onClick={() => void openEvidence(evidence.id)}>Xem/tải xuống</button>}</li>)}
        </ul>
      </section>
    </PageContainer>
  )
}
