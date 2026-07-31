import { useEffect, useState } from 'react'

import { PageContainer } from '../../../components/layout'
import {
  EmptyState,
  ErrorMessage,
  LoadingSpinner,
  Modal,
} from '../../../components/ui'
import { OperatingHoursForm } from '../components/OperatingHoursForm'
import { SlotOverrideManager } from '../components/SlotOverrideManager'
import { SlotPlanList } from '../components/SlotPlanList'
import { SlotPlanWizard } from '../components/SlotPlanWizard'
import {
  useOwnerOperatingHours,
  useSaveOwnerOperatingHours,
} from '../hooks/useOwnerOperatingHours'
import {
  useOwnerFields,
  useOwnerStadiums,
} from '../hooks/useOwnerStadiums'
import { useSlotPlan } from '../hooks/useOwnerSlotPlans'
import type { UpdateOperatingHoursRequest } from '../types/ownerOperatingHours'

export function OwnerSchedulesPage() {
  const stadiumsQuery = useOwnerStadiums()
  const [stadiumId, setStadiumId] = useState<number>()
  const fieldsQuery = useOwnerFields(stadiumId)
  const [fieldId, setFieldId] = useState<number>()
  const operatingHoursQuery = useOwnerOperatingHours(stadiumId)
  const saveHoursMutation = useSaveOwnerOperatingHours(stadiumId ?? 0)
  const [wizardOpen, setWizardOpen] = useState(false)
  const [editingPlanId, setEditingPlanId] = useState<number>()
  const editingPlanQuery = useSlotPlan(fieldId, editingPlanId)

  const closeWizard = (force = false) => {
    if (!force && wizardOpen
        && !window.confirm('Rời wizard? Các thay đổi chưa lưu sẽ bị mất.')) {
      return
    }
    setWizardOpen(false)
    setEditingPlanId(undefined)
  }

  useEffect(() => {
    const stadiums = stadiumsQuery.data
    if (!stadiums?.length) {
      setStadiumId(undefined)
      return
    }
    setStadiumId((current) => (
      current && stadiums.some((stadium) => stadium.id === current)
        ? current
        : stadiums[0].id
    ))
  }, [stadiumsQuery.data])

  useEffect(() => {
    const fields = fieldsQuery.data
    if (!fields?.length) {
      setFieldId(undefined)
      return
    }
    setFieldId((current) => (
      current && fields.some((field) => field.id === current)
        ? current
        : fields[0].id
    ))
  }, [fieldsQuery.data])

  if (stadiumsQuery.isPending) {
    return (
      <PageContainer className="owner-schedules-page">
        <LoadingSpinner label="Đang tải địa điểm..." size="large" />
      </PageContainer>
    )
  }

  if (stadiumsQuery.isError || !stadiumsQuery.data) {
    return (
      <PageContainer className="owner-schedules-page">
        <ErrorMessage
          title="Chưa thể tải địa điểm"
          message={stadiumsQuery.error instanceof Error
            ? stadiumsQuery.error.message
            : 'Không thể tải các địa điểm của bạn.'}
          onRetry={() => void stadiumsQuery.refetch()}
        />
      </PageContainer>
    )
  }

  if (stadiumsQuery.data.length === 0) {
    return (
      <PageContainer className="owner-schedules-page">
        <header className="owner-entity-page-header">
          <div>
            <p className="page-eyebrow">Vận hành & lịch ca</p>
            <h1>Giờ hoạt động và ca cố định</h1>
          </div>
        </header>
        <section className="owner-entity-panel">
          <EmptyState
            title="Bạn chưa có địa điểm"
            description="Hãy tạo địa điểm và sân trước khi cấu hình giờ hoạt động, lịch ca."
          />
        </section>
      </PageContainer>
    )
  }

  const selectedStadium = stadiumsQuery.data.find(
    (stadium) => stadium.id === stadiumId,
  )
  const selectedField = fieldsQuery.data?.find((field) => field.id === fieldId)

  const saveOperatingHours = async (payload: UpdateOperatingHoursRequest) => {
    await saveHoursMutation.mutateAsync(payload)
  }

  return (
    <PageContainer className="owner-schedules-page">
      <header className="owner-schedules-header">
        <div>
          <p className="page-eyebrow">Vận hành & lịch ca</p>
          <h1>Giờ hoạt động và ca cố định</h1>
          <p>Cấu hình lịch tuần, plan ca, giá từng ca và ngoại lệ theo ngày.</p>
        </div>
        <label className="owner-context-select">
          <span>Địa điểm</span>
          <select
            value={stadiumId ?? ''}
            onChange={(event) => {
              setFieldId(undefined)
              setStadiumId(Number(event.target.value))
              closeWizard(true)
            }}
          >
            {stadiumsQuery.data.map((stadium) => (
              <option key={stadium.id} value={stadium.id}>
                {stadium.name}
              </option>
            ))}
          </select>
        </label>
      </header>

      <section className="owner-entity-panel owner-schedules-section">
        <div className="owner-section-heading">
          <div>
            <h2>Giờ hoạt động</h2>
            <p>Lịch 7 ngày của {selectedStadium?.name ?? 'địa điểm đã chọn'}.</p>
          </div>
        </div>
        <div className="owner-schedules-section__body">
          {operatingHoursQuery.isPending ? (
            <LoadingSpinner label="Đang tải giờ hoạt động..." />
          ) : operatingHoursQuery.isError || !operatingHoursQuery.data ? (
            <ErrorMessage
              title="Chưa thể tải giờ hoạt động"
              message={operatingHoursQuery.error instanceof Error
                ? operatingHoursQuery.error.message
                : 'Không thể tải giờ hoạt động.'}
              onRetry={() => void operatingHoursQuery.refetch()}
            />
          ) : (
            <OperatingHoursForm
              key={stadiumId}
              hours={operatingHoursQuery.data}
              isSaving={saveHoursMutation.isPending}
              onSave={saveOperatingHours}
            />
          )}
        </div>
      </section>

      <section className="owner-entity-panel owner-schedules-section">
        <div className="owner-section-heading owner-schedules-heading">
          <div>
            <h2>Plan ca cố định</h2>
            <p>Mỗi sân chỉ dùng plan đã publish trong khoảng hiệu lực.</p>
          </div>
          <div className="owner-schedules-heading__actions">
            <label className="owner-context-select owner-context-select--compact">
              <span>Sân</span>
              <select
                value={fieldId ?? ''}
                disabled={fieldsQuery.isPending || !fieldsQuery.data?.length}
                onChange={(event) => {
                  setFieldId(Number(event.target.value))
                  closeWizard(true)
                }}
              >
                {fieldsQuery.data?.map((field) => (
                  <option key={field.id} value={field.id}>{field.name}</option>
                ))}
              </select>
            </label>
            <button
              className="button"
              type="button"
              disabled={!fieldId}
              onClick={() => {
                setEditingPlanId(undefined)
                setWizardOpen(true)
              }}
            >
              Tạo lịch ca
            </button>
          </div>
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
            description="Thêm sân trước khi tạo lịch ca."
          />
        ) : fieldId ? (
          <>
            <p className="owner-selected-field">
              Đang quản lý: <strong>{selectedField?.name}</strong>
            </p>
            <SlotPlanList
              fieldId={fieldId}
              onCreate={() => {
                setEditingPlanId(undefined)
                setWizardOpen(true)
              }}
              onEdit={(planId) => {
                setEditingPlanId(planId)
                setWizardOpen(true)
              }}
            />
          </>
        ) : null}
      </section>

      {fieldId && (
        <section className="owner-entity-panel owner-schedules-section">
          <div className="owner-section-heading">
            <div>
              <h2>Ngoại lệ theo ngày hoặc ca</h2>
              <p>Khóa bảo trì, mở lại ca hoặc đặt giá riêng cho một ngày cụ thể.</p>
            </div>
          </div>
          <div className="owner-schedules-section__body">
            <SlotOverrideManager fieldId={fieldId} />
          </div>
        </section>
      )}

      <Modal
        isOpen={wizardOpen && fieldId !== undefined}
        title={editingPlanId ? 'Chỉnh sửa plan ca' : 'Tạo plan ca cố định'}
        onClose={() => closeWizard()}
      >
        {editingPlanId && editingPlanQuery.isPending ? (
          <LoadingSpinner label="Đang tải plan..." />
        ) : editingPlanId && (editingPlanQuery.isError || !editingPlanQuery.data) ? (
          <ErrorMessage
            title="Chưa thể tải plan"
            message={editingPlanQuery.error instanceof Error
              ? editingPlanQuery.error.message
              : 'Không thể tải dữ liệu plan.'}
            onRetry={() => void editingPlanQuery.refetch()}
          />
        ) : fieldId && (
          <SlotPlanWizard
            key={`${fieldId}-${editingPlanId ?? 'create'}`}
            fieldId={fieldId}
            fieldName={selectedField?.name}
            initialPlan={editingPlanQuery.data}
            onCancel={() => closeWizard()}
            onSaved={() => closeWizard(true)}
          />
        )}
      </Modal>
    </PageContainer>
  )
}
