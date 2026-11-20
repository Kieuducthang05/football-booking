import { useParams } from 'react-router-dom'

import { PageContainer } from '../../../components/layout'
import { ErrorMessage, LoadingSpinner, StatusBadge } from '../../../components/ui'
import { getEvidenceUrl, getGoogleMapsUrl } from '../../stadium-application/stadiumApplicationUrls'
import { AdminEvidenceDownloadButton } from '../components/AdminEvidenceDownloadButton'
import { AdminPageHeader } from '../components/AdminPageHeader'
import { useAdminStadiumApplication } from '../hooks/useAdmin'

export function AdminStadiumApplicationDetailPage() {
  const applicationId = Number(useParams().id)
  const query = useAdminStadiumApplication(applicationId)
  if (query.isPending) return <PageContainer className="admin-page"><LoadingSpinner label="Đang tải hồ sơ địa điểm..." size="large" /></PageContainer>
  if (query.isError || !query.data) return <PageContainer className="admin-page"><ErrorMessage message="Không thể tải hồ sơ địa điểm." onRetry={() => void query.refetch()} /></PageContainer>
  const application = query.data
  const mapUrl = getGoogleMapsUrl(application.googleMapsUrl)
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
        {mapUrl && <p><a href={mapUrl} target="_blank" rel="noopener noreferrer">Mở Google Maps</a></p>}
        <h2>Minh chứng</h2>
        <ul>
          {(application.evidences ?? []).map((evidence) => {
            const evidenceUrl = evidence.sourceType === 'LINK' ? getEvidenceUrl(evidence.externalUrl) : null
            const label = evidence.title || evidence.originalFileName || `Minh chứng #${evidence.id}`

            return (
              <li key={evidence.id}>
                {evidenceUrl ? (
                  <a href={evidenceUrl} target="_blank" rel="noopener noreferrer">{label}</a>
                ) : label}
                {' — '}{evidence.category}
                {evidence.sourceType === 'FILE' && (
                  <AdminEvidenceDownloadButton
                    evidenceId={evidence.id}
                    fileName={evidence.originalFileName}
                    label="Tải xuống"
                  />
                )}
              </li>
            )
          })}
        </ul>
      </section>
    </PageContainer>
  )
}
