import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'

import { PageContainer } from '../../../components/layout'
import {
  ConfirmDialog,
  EmptyState,
  ErrorMessage,
  LoadingSpinner,
  Modal,
  StatusBadge,
  type StatusTone,
} from '../../../components/ui'
import { FieldForm } from '../components/FieldForm'
import {
  fieldTypeLabels,
  formatStadiumAddress,
  stadiumStatusLabels,
} from '../components/ownerStadiumFormatters'
import { StadiumStatusActionButton } from '../components/StadiumStatusActionButton'
import {
  useChangeOwnerFieldStatus,
  useCreateOwnerField,
  useDeactivateOwnerField,
  useOwnerFields,
  useOwnerStadium,
  useUpdateOwnerField,
} from '../hooks/useOwnerStadiums'
import {
  toFieldFormValues,
  toUpsertOwnerFieldRequest,
  type FieldFormValues,
} from '../ownerStadiumSchemas'
import type {
  OwnerField,
  OwnerStadiumStatus,
} from '../types/ownerStadium'

const stadiumStatusTones: Record<OwnerStadiumStatus, StatusTone> = {
  DRAFT: 'neutral',
  PENDING_APPROVAL: 'warning',
  ACTIVE: 'success',
  INACTIVE: 'error',
  REJECTED: 'error',
}

function parseStadiumId(value: string | undefined) {
  const stadiumId = Number(value)
  return Number.isSafeInteger(stadiumId) && stadiumId > 0
    ? stadiumId
    : undefined
}

export function OwnerStadiumDetailPage() {
  const { stadiumId: stadiumIdParam } = useParams()
  const stadiumId = parseStadiumId(stadiumIdParam)
  const stadiumQuery = useOwnerStadium(stadiumId)
  const fieldsQuery = useOwnerFields(stadiumId)
  const createFieldMutation = useCreateOwnerField(stadiumId ?? 0)
  const updateFieldMutation = useUpdateOwnerField()
  const changeFieldStatusMutation = useChangeOwnerFieldStatus()
  const deactivateFieldMutation = useDeactivateOwnerField()
  const [isCreatingField, setIsCreatingField] = useState(false)
  const [editingField, setEditingField] = useState<OwnerField | null>(null)
  const [confirmingField, setConfirmingField] = useState<OwnerField | null>(null)
  const [actionError, setActionError] = useState<string | null>(null)

  if (stadiumId === undefined) {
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
        <LoadingSpinner label="Đang tải chi tiết địa điểm..." size="large" />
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
            : 'Không tìm thấy địa điểm.'}
          onRetry={() => void stadiumQuery.refetch()}
        />
        <Link className="owner-back-link" to="/owner/stadiums">
          ← Về danh sách địa điểm
        </Link>
      </PageContainer>
    )
  }

  const stadium = stadiumQuery.data
  const fieldModalOpen = isCreatingField || editingField !== null
  const fieldMutationPending = changeFieldStatusMutation.isPending
    || deactivateFieldMutation.isPending

  const closeFieldForm = () => {
    setIsCreatingField(false)
    setEditingField(null)
  }

  const submitField = async (values: FieldFormValues) => {
    const payload = toUpsertOwnerFieldRequest(values)

    if (editingField) {
      await updateFieldMutation.mutateAsync({
        fieldId: editingField.id,
        payload,
      })
    } else {
      await createFieldMutation.mutateAsync(payload)
    }
    closeFieldForm()
  }

  const confirmFieldStatus = async () => {
    if (!confirmingField) return

    try {
      if (confirmingField.status === 'ACTIVE') {
        await deactivateFieldMutation.mutateAsync(confirmingField.id)
      } else {
        await changeFieldStatusMutation.mutateAsync({
          fieldId: confirmingField.id,
          status: 'ACTIVE',
        })
      }
      setConfirmingField(null)
    } catch (error) {
      setConfirmingField(null)
      setActionError(
        error instanceof Error
          ? error.message
          : 'Không thể thay đổi trạng thái sân.',
      )
    }
  }

  return (
    <PageContainer className="owner-stadium-page">
      <Link className="owner-back-link" to="/owner/stadiums">
        ← Về danh sách địa điểm
      </Link>

      <header className="owner-stadium-detail-header">
        <div>
          <p className="page-eyebrow">Địa điểm #{stadium.id}</p>
          <h1>{stadium.name}</h1>
          <p>{formatStadiumAddress(stadium)}</p>
        </div>
        <StatusBadge
          status={stadium.status}
          label={stadiumStatusLabels[stadium.status]}
          tone={stadiumStatusTones[stadium.status]}
        />
      </header>

      {actionError && (
        <div className="owner-action-error">
          <ErrorMessage title="Thao tác chưa thành công" message={actionError} />
        </div>
      )}

      <section className="owner-entity-panel">
        <div className="owner-section-heading">
          <div>
            <h2>Thông tin địa điểm</h2>
            <p>Thông tin liên hệ và tọa độ đang được lưu trên hệ thống.</p>
          </div>
          <div className="owner-entity-actions">
            <Link
              className="button button--secondary"
              to={`/owner/stadiums/${stadium.id}/edit`}
            >
              Chỉnh sửa
            </Link>
            <StadiumStatusActionButton
              stadium={stadium}
              onError={setActionError}
            />
          </div>
        </div>
        <dl className="owner-stadium-detail-grid">
          <div><dt>Điện thoại</dt><dd>{stadium.phone}</dd></div>
		  <div><dt>Người đại diện</dt><dd>{stadium.representativeName || 'Chưa cập nhật'}</dd></div>
		  <div><dt>Email liên hệ</dt><dd>{stadium.contactEmail || 'Chưa cập nhật'}</dd></div>
		  <div><dt>Vĩ độ</dt><dd>{stadium.latitude ?? 'Chưa cập nhật'}</dd></div>
		  <div><dt>Kinh độ</dt><dd>{stadium.longitude ?? 'Chưa cập nhật'}</dd></div>
		  {stadium.googleMapsUrl && (
			<div className="owner-stadium-detail-grid__wide">
			  <dt>Vị trí</dt>
			  <dd><a href={stadium.googleMapsUrl} target="_blank" rel="noopener noreferrer">Mở Google Maps</a></dd>
			</div>
		  )}
		  {stadium.rejectionReason && (
			<div className="owner-stadium-detail-grid__wide">
			  <dt>Lý do từ chối</dt><dd>{stadium.rejectionReason}</dd>
			</div>
		  )}
          <div className="owner-stadium-detail-grid__wide">
            <dt>Mô tả</dt>
            <dd>{stadium.description || 'Chưa có mô tả.'}</dd>
          </div>
        </dl>
      </section>

      <section className="owner-entity-panel owner-field-section">
        <div className="owner-section-heading">
          <div>
            <h2>Các sân trực thuộc</h2>
            <p>Danh sách sân của riêng địa điểm này.</p>
          </div>
          <button
            className="button"
            type="button"
            onClick={() => {
              setEditingField(null)
              setIsCreatingField(true)
            }}
          >
            Thêm sân
          </button>
        </div>

        {fieldsQuery.isPending ? (
          <LoadingSpinner label="Đang tải danh sách sân..." />
        ) : fieldsQuery.isError || !fieldsQuery.data ? (
          <div className="owner-panel-state">
            <ErrorMessage
              title="Chưa thể tải danh sách sân"
              message={fieldsQuery.error instanceof Error
                ? fieldsQuery.error.message
                : 'Không thể tải danh sách sân.'}
              onRetry={() => void fieldsQuery.refetch()}
            />
          </div>
        ) : fieldsQuery.data.length === 0 ? (
          <EmptyState
            title="Địa điểm chưa có sân"
            description="Thêm sân đầu tiên để hoàn thiện địa điểm."
            action={(
              <button
                className="button"
                type="button"
                onClick={() => setIsCreatingField(true)}
              >
                Thêm sân
              </button>
            )}
          />
        ) : (
          <div className="owner-field-table-wrap">
            <table className="owner-field-table">
              <thead>
                <tr>
                  <th>Tên sân</th>
                  <th>Loại sân</th>
                  <th>Mặt sân</th>
                  <th>Trạng thái</th>
                  <th>Thao tác</th>
                </tr>
              </thead>
              <tbody>
                {fieldsQuery.data.map((field) => (
                  <tr key={field.id}>
                    <td data-label="Tên sân">
                      <strong>{field.name}</strong>
                      {field.description && <span>{field.description}</span>}
                    </td>
                    <td data-label="Loại sân">{fieldTypeLabels[field.fieldType]}</td>
                    <td data-label="Mặt sân">{field.surfaceType || '—'}</td>
                    <td data-label="Trạng thái">
                      <StatusBadge
                        status={field.status}
                        label={field.status === 'ACTIVE'
                          ? 'Đang hoạt động'
                          : 'Ngừng hoạt động'}
                      />
                    </td>
                    <td data-label="Thao tác">
                      <div className="owner-table-actions">
                        <button
                          className="button button--secondary"
                          type="button"
                          onClick={() => {
                            setIsCreatingField(false)
                            setEditingField(field)
                          }}
                        >
                          Sửa
                        </button>
                        <button
                          className={field.status === 'ACTIVE'
                            ? 'button button--danger-outline'
                            : 'button button--secondary'}
                          type="button"
                          onClick={() => setConfirmingField(field)}
                        >
                          {field.status === 'ACTIVE' ? 'Vô hiệu hóa' : 'Kích hoạt'}
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      <Modal
        isOpen={fieldModalOpen}
        title={editingField ? `Chỉnh sửa ${editingField.name}` : 'Thêm sân'}
        onClose={closeFieldForm}
      >
        <FieldForm
          key={editingField?.id ?? 'create'}
          mode={editingField ? 'edit' : 'create'}
          initialValues={editingField
            ? toFieldFormValues(editingField)
            : undefined}
          onCancel={closeFieldForm}
          onSubmit={submitField}
        />
      </Modal>

      <ConfirmDialog
        isOpen={confirmingField !== null}
        title={confirmingField?.status === 'ACTIVE'
          ? 'Vô hiệu hóa sân?'
          : 'Kích hoạt sân?'}
        message={confirmingField?.status === 'ACTIVE'
          ? `“${confirmingField.name}” sẽ ngừng hoạt động. Dữ liệu sân không bị xóa.`
          : `“${confirmingField?.name ?? ''}” sẽ hoạt động trở lại.`}
        confirmLabel={confirmingField?.status === 'ACTIVE'
          ? 'Vô hiệu hóa'
          : 'Kích hoạt'}
        isDangerous={confirmingField?.status === 'ACTIVE'}
        isLoading={fieldMutationPending}
        onCancel={() => setConfirmingField(null)}
        onConfirm={() => void confirmFieldStatus()}
      />
    </PageContainer>
  )
}
