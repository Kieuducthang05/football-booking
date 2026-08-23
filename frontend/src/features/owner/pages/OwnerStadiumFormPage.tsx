import { Link, useNavigate, useParams } from 'react-router-dom'

import { PageContainer } from '../../../components/layout'
import { ErrorMessage, LoadingSpinner } from '../../../components/ui'
import { StadiumForm } from '../components/StadiumForm'
import { StadiumCoverImageUploader } from '../components/StadiumCoverImageUploader'
import { StadiumDiagramUploader } from '../components/StadiumDiagramUploader'
import {
  useOwnerStadium,
  useUpdateOwnerStadium,
} from '../hooks/useOwnerStadiums'
import {
  toStadiumFormValues,
  toUpdateOwnerStadiumRequest,
  type StadiumFormValues,
} from '../ownerStadiumSchemas'

function parseStadiumId(value: string | undefined) {
  if (value === undefined) return null
  const stadiumId = Number(value)
  return Number.isSafeInteger(stadiumId) && stadiumId > 0
    ? stadiumId
    : null
}

export function OwnerStadiumFormPage() {
  const navigate = useNavigate()
  const { stadiumId: stadiumIdParam } = useParams()
  const stadiumId = parseStadiumId(stadiumIdParam)
  const stadiumQuery = useOwnerStadium(stadiumId ?? undefined)
  const updateMutation = useUpdateOwnerStadium(stadiumId ?? 0)

  if (stadiumId === null) {
    return (
      <PageContainer className="owner-stadium-page">
        <ErrorMessage message="Mã địa điểm không hợp lệ." />
        <Link className="owner-back-link" to="/owner/stadiums">
          ← Về danh sách địa điểm
        </Link>
      </PageContainer>
    )
  }

  if (stadiumQuery.isPending) {
    return (
      <PageContainer className="owner-stadium-page">
        <LoadingSpinner label="Đang tải thông tin địa điểm..." size="large" />
      </PageContainer>
    )
  }

  if (stadiumQuery.isError || !stadiumQuery.data) {
    return (
      <PageContainer className="owner-stadium-page">
        <ErrorMessage
          title="Chưa thể tải địa điểm"
          message={stadiumQuery.error instanceof Error
            ? stadiumQuery.error.message
            : 'Không tìm thấy địa điểm cần chỉnh sửa.'}
          onRetry={() => void stadiumQuery.refetch()}
        />
        <Link className="owner-back-link" to="/owner/stadiums">
          ← Về danh sách địa điểm
        </Link>
      </PageContainer>
    )
  }

  const submit = async (values: StadiumFormValues) => {
    const updated = await updateMutation.mutateAsync(
      toUpdateOwnerStadiumRequest(values),
    )
    navigate(`/owner/stadiums/${updated.id}`, { replace: true })
  }

  const cancelPath = `/owner/stadiums/${stadiumId}`

  return (
    <PageContainer className="owner-stadium-page">
      <Link className="owner-back-link" to={cancelPath}>
        ← Về chi tiết địa điểm
      </Link>
      <header className="owner-form-page-header">
        <p className="page-eyebrow">Quản lý địa điểm</p>
        <h1>Chỉnh sửa địa điểm</h1>
        <p>
		  Cập nhật thông tin vận hành của địa điểm.
        </p>
      </header>
      <section className="owner-form-card">
        <StadiumCoverImageUploader stadium={stadiumQuery.data} />
        <StadiumDiagramUploader stadium={stadiumQuery.data} />
        <StadiumForm
          mode="edit"
          initialValues={stadiumQuery.data
            ? toStadiumFormValues(stadiumQuery.data)
            : undefined}
          onCancel={() => navigate(cancelPath)}
          onSubmit={submit}
        />
      </section>
    </PageContainer>
  )
}
