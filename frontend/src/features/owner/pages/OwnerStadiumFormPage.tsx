import { Link, useNavigate, useParams } from 'react-router-dom'

import { PageContainer } from '../../../components/layout'
import { ErrorMessage, LoadingSpinner } from '../../../components/ui'
import { StadiumApplicationForm } from '../components/StadiumApplicationForm'
import { StadiumForm } from '../components/StadiumForm'
import {
  useCreateOwnerStadium,
  useOwnerStadium,
  useUpdateOwnerStadium,
} from '../hooks/useOwnerStadiums'
import {
  toStadiumFormValues,
  toUpdateOwnerStadiumRequest,
  type StadiumFormValues,
} from '../ownerStadiumSchemas'
import type { CreateOwnerStadiumRequest } from '../types/ownerStadium'

function parseStadiumId(value: string | undefined) {
  if (value === undefined) return undefined
  const stadiumId = Number(value)
  return Number.isSafeInteger(stadiumId) && stadiumId > 0
    ? stadiumId
    : null
}

export function OwnerStadiumFormPage() {
  const navigate = useNavigate()
  const { stadiumId: stadiumIdParam } = useParams()
  const parsedStadiumId = parseStadiumId(stadiumIdParam)
  const isEditing = parsedStadiumId !== undefined
  const stadiumId = typeof parsedStadiumId === 'number'
    ? parsedStadiumId
    : undefined
  const stadiumQuery = useOwnerStadium(stadiumId)
  const createMutation = useCreateOwnerStadium()
  const updateMutation = useUpdateOwnerStadium(stadiumId ?? 0)

  if (parsedStadiumId === null) {
    return (
      <PageContainer className="owner-stadium-page">
        <ErrorMessage message="Mã địa điểm không hợp lệ." />
        <Link className="owner-back-link" to="/owner/stadiums">
          ← Về danh sách địa điểm
        </Link>
      </PageContainer>
    )
  }

  if (!isEditing) {
    const submitApplication = async (payload: CreateOwnerStadiumRequest) => {
      const created = await createMutation.mutateAsync(payload)
      navigate(`/owner/stadiums/${created.id}`, { replace: true })
    }

    return (
      <PageContainer className="owner-stadium-page">
        <Link className="owner-back-link" to="/owner/stadiums">
          ← Về danh sách địa điểm
        </Link>
        <header className="owner-form-page-header">
          <p className="page-eyebrow">Hồ sơ địa điểm</p>
          <h1>Thêm địa điểm</h1>
          <p>
            Cung cấp thông tin và tài liệu xác minh. Địa điểm sẽ ở trạng thái
            chờ duyệt cho đến khi quản trị viên phê duyệt.
          </p>
        </header>
        <section className="owner-form-card">
          <StadiumApplicationForm
            onCancel={() => navigate('/owner/stadiums')}
            onSubmit={submitApplication}
          />
        </section>
      </PageContainer>
    )
  }

  if (isEditing && stadiumQuery.isPending) {
    return (
      <PageContainer className="owner-stadium-page">
        <LoadingSpinner label="Đang tải thông tin địa điểm..." size="large" />
      </PageContainer>
    )
  }

  if (isEditing && (stadiumQuery.isError || !stadiumQuery.data)) {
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

  const cancelPath = stadiumId === undefined
    ? '/owner/stadiums'
    : `/owner/stadiums/${stadiumId}`

  return (
    <PageContainer className="owner-stadium-page">
      <Link className="owner-back-link" to={cancelPath}>
        ← {stadiumId === undefined ? 'Về danh sách địa điểm' : 'Về chi tiết địa điểm'}
      </Link>
      <header className="owner-form-page-header">
        <p className="page-eyebrow">Quản lý địa điểm</p>
        <h1>{stadiumId === undefined ? 'Tạo địa điểm' : 'Chỉnh sửa địa điểm'}</h1>
        <p>
		  Cập nhật thông tin vận hành của địa điểm.
        </p>
      </header>
      <section className="owner-form-card">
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
