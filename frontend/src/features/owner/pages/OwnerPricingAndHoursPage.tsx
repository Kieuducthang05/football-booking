import { useEffect, useState } from 'react'

import { PageContainer } from '../../../components/layout'
import {
  ConfirmDialog,
  EmptyState,
  ErrorMessage,
  LoadingSpinner,
  Modal,
} from '../../../components/ui'
import { OperatingHoursForm } from '../components/OperatingHoursForm'
import { PriceRuleForm } from '../components/PriceRuleForm'
import { PriceRuleList } from '../components/PriceRuleList'
import {
  useCreateFieldPrice,
  useDeleteFieldPrice,
  useFieldPrices,
  useOwnerOperatingHours,
  useSaveOwnerOperatingHours,
  useUpdateFieldPrice,
} from '../hooks/useOwnerPricing'
import {
  useOwnerFields,
  useOwnerStadiums,
} from '../hooks/useOwnerStadiums'
import type {
  FieldPriceRule,
  UpdateOperatingHoursRequest,
  UpsertFieldPriceRequest,
} from '../types/ownerPricing'

export function OwnerPricingAndHoursPage() {
  const stadiumsQuery = useOwnerStadiums()
  const [stadiumId, setStadiumId] = useState<number>()
  const fieldsQuery = useOwnerFields(stadiumId)
  const [fieldId, setFieldId] = useState<number>()
  const operatingHoursQuery = useOwnerOperatingHours(stadiumId)
  const fieldPricesQuery = useFieldPrices(fieldId)
  const saveHoursMutation = useSaveOwnerOperatingHours(stadiumId ?? 0)
  const createPriceMutation = useCreateFieldPrice(fieldId ?? 0)
  const updatePriceMutation = useUpdateFieldPrice(fieldId ?? 0)
  const deletePriceMutation = useDeleteFieldPrice(fieldId ?? 0)
  const [isCreatingRule, setIsCreatingRule] = useState(false)
  const [editingRule, setEditingRule] = useState<FieldPriceRule | null>(null)
  const [deletingRule, setDeletingRule] = useState<FieldPriceRule | null>(null)
  const [actionError, setActionError] = useState<string | null>(null)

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
      <PageContainer className="owner-pricing-page">
        <LoadingSpinner label="Đang tải địa điểm..." size="large" />
      </PageContainer>
    )
  }

  if (stadiumsQuery.isError || !stadiumsQuery.data) {
    return (
      <PageContainer className="owner-pricing-page">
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
      <PageContainer className="owner-pricing-page">
        <header className="owner-entity-page-header">
          <div>
            <p className="page-eyebrow">Vận hành & bảng giá</p>
            <h1>Giờ hoạt động và giá sân</h1>
          </div>
        </header>
        <section className="owner-entity-panel">
          <EmptyState
            title="Bạn chưa có địa điểm"
            description="Hãy tạo địa điểm và sân trước khi cấu hình giờ hoạt động, bảng giá."
          />
        </section>
      </PageContainer>
    )
  }

  const selectedStadium = stadiumsQuery.data.find(
    (stadium) => stadium.id === stadiumId,
  )
  const selectedField = fieldsQuery.data?.find((field) => field.id === fieldId)
  const ruleModalOpen = isCreatingRule || editingRule !== null

  const closeRuleForm = () => {
    setIsCreatingRule(false)
    setEditingRule(null)
  }

  const saveOperatingHours = async (
    payload: UpdateOperatingHoursRequest,
  ) => {
    await saveHoursMutation.mutateAsync(payload)
  }

  const savePriceRule = async (payload: UpsertFieldPriceRequest) => {
    if (editingRule) {
      await updatePriceMutation.mutateAsync({
        priceId: editingRule.id,
        payload,
      })
    } else {
      await createPriceMutation.mutateAsync(payload)
    }
    closeRuleForm()
  }

  const confirmDeleteRule = async () => {
    if (!deletingRule) return
    setActionError(null)

    try {
      await deletePriceMutation.mutateAsync(deletingRule.id)
      setDeletingRule(null)
    } catch (error) {
      setDeletingRule(null)
      setActionError(
        error instanceof Error
          ? error.message
          : 'Không thể xóa bảng giá vào lúc này.',
      )
    }
  }

  return (
    <PageContainer className="owner-pricing-page">
      <header className="owner-pricing-header">
        <div>
          <p className="page-eyebrow">Vận hành & bảng giá</p>
          <h1>Giờ hoạt động và giá sân</h1>
          <p>Cấu hình lịch tuần cho địa điểm và bảng giá cho từng sân.</p>
        </div>
        <label className="owner-context-select">
          <span>Địa điểm</span>
          <select
            value={stadiumId ?? ''}
            onChange={(event) => {
              setActionError(null)
              setFieldId(undefined)
              setStadiumId(Number(event.target.value))
              closeRuleForm()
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

      {actionError && (
        <div className="owner-action-error">
          <ErrorMessage title="Thao tác chưa thành công" message={actionError} />
        </div>
      )}

      <section className="owner-entity-panel owner-pricing-section">
        <div className="owner-section-heading">
          <div>
            <h2>Giờ hoạt động</h2>
            <p>
              Lịch 7 ngày của {selectedStadium?.name ?? 'địa điểm đã chọn'}.
            </p>
          </div>
        </div>
        <div className="owner-pricing-section__body">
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

      <section className="owner-entity-panel owner-pricing-section">
        <div className="owner-section-heading owner-pricing-heading">
          <div>
            <h2>Bảng giá sân</h2>
            <p>
              Rule chỉ được tải và lưu cho đúng sân đang chọn.
            </p>
          </div>
          <div className="owner-pricing-heading__actions">
            <label className="owner-context-select owner-context-select--compact">
              <span>Sân</span>
              <select
                value={fieldId ?? ''}
                disabled={fieldsQuery.isPending || !fieldsQuery.data?.length}
                onChange={(event) => {
                  setActionError(null)
                  setFieldId(Number(event.target.value))
                  closeRuleForm()
                }}
              >
                {fieldsQuery.data?.map((field) => (
                  <option key={field.id} value={field.id}>
                    {field.name}
                  </option>
                ))}
              </select>
            </label>
            <button
              className="button"
              type="button"
              disabled={!fieldId}
              onClick={() => {
                setEditingRule(null)
                setIsCreatingRule(true)
              }}
            >
              Tạo bảng giá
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
            description="Thêm sân trước khi tạo bảng giá."
          />
        ) : (
          <>
            <p className="owner-selected-field">
              Đang xem bảng giá: <strong>{selectedField?.name}</strong>
            </p>
            <PriceRuleList
              rules={fieldPricesQuery.data}
              isLoading={fieldPricesQuery.isPending}
              error={fieldPricesQuery.error instanceof Error
                ? fieldPricesQuery.error
                : null}
              isDeleting={deletePriceMutation.isPending}
              onRetry={() => void fieldPricesQuery.refetch()}
              onCreate={() => {
                setEditingRule(null)
                setIsCreatingRule(true)
              }}
              onEdit={(rule) => {
                setIsCreatingRule(false)
                setEditingRule(rule)
              }}
              onDelete={setDeletingRule}
            />
          </>
        )}
      </section>

      <Modal
        isOpen={ruleModalOpen}
        title={editingRule ? 'Chỉnh sửa bảng giá' : 'Tạo bảng giá'}
        onClose={closeRuleForm}
      >
        <PriceRuleForm
          key={editingRule?.id ?? 'create'}
          rule={editingRule ?? undefined}
          onCancel={closeRuleForm}
          onSubmit={savePriceRule}
        />
      </Modal>

      <ConfirmDialog
        isOpen={deletingRule !== null}
        title="Xóa bảng giá?"
        message={deletingRule
          ? `Rule ${deletingRule.startTime.slice(0, 5)}–${deletingRule.endTime.slice(0, 5)} sẽ bị xóa khỏi sân ${selectedField?.name ?? ''}.`
          : ''}
        confirmLabel="Xóa bảng giá"
        isDangerous
        isLoading={deletePriceMutation.isPending}
        onCancel={() => setDeletingRule(null)}
        onConfirm={() => void confirmDeleteRule()}
      />
    </PageContainer>
  )
}
