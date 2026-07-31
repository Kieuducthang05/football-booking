import {
  EmptyState,
  ErrorMessage,
  LoadingSpinner,
} from '../../../components/ui'
import {
  useCopySlotPlan,
  useCreateSlotPlanVersion,
  useDeactivateSlotPlan,
  useDeleteSlotPlan,
  usePublishSlotPlan,
  useSlotPlans,
} from '../hooks/useOwnerSlotPlans'
import type { SlotPlanSummary } from '../types/ownerSlotPlan'
import { SlotPlanStatusBadge } from './SlotPlanStatusBadge'

const money = new Intl.NumberFormat('vi-VN', {
  style: 'currency',
  currency: 'VND',
  maximumFractionDigits: 0,
})
const date = new Intl.DateTimeFormat('vi-VN')

function formatDate(value: string) {
  return date.format(new Date(`${value}T00:00:00`))
}

function nextVersionDate(plan: SlotPlanSummary) {
  const tomorrow = new Date()
  tomorrow.setDate(tomorrow.getDate() + 1)
  const afterSourceStarts = new Date(`${plan.effectiveFrom}T00:00:00`)
  afterSourceStarts.setDate(afterSourceStarts.getDate() + 1)
  const value = afterSourceStarts > tomorrow ? afterSourceStarts : tomorrow
  return value.toISOString().slice(0, 10)
}

interface SlotPlanListProps {
  fieldId: number
  onCreate: () => void
  onEdit: (planId: number) => void
}

export function SlotPlanList({ fieldId, onCreate, onEdit }: SlotPlanListProps) {
  const query = useSlotPlans(fieldId)
  const publish = usePublishSlotPlan(fieldId)
  const deactivate = useDeactivateSlotPlan(fieldId)
  const remove = useDeleteSlotPlan(fieldId)
  const version = useCreateSlotPlanVersion(fieldId)
  const copy = useCopySlotPlan(fieldId)
  const busy = publish.isPending || deactivate.isPending
    || remove.isPending || version.isPending || copy.isPending

  const run = async (
    plan: SlotPlanSummary,
    action: 'publish' | 'deactivate' | 'delete' | 'version' | 'copy',
  ) => {
    if (action === 'publish') await publish.mutateAsync(plan.id)
    if (action === 'deactivate') {
      await deactivate.mutateAsync({ planId: plan.id, version: plan.version })
    }
    if (action === 'delete'
        && window.confirm(`Xóa bản nháp “${plan.name}”?`)) {
      await remove.mutateAsync(plan.id)
    }
    if (action === 'version') {
      await version.mutateAsync({
        planId: plan.id,
        name: `${plan.name} – phiên bản mới`,
        effectiveFrom: nextVersionDate(plan),
      })
    }
    if (action === 'copy') {
      await copy.mutateAsync({
        planId: plan.id,
        name: `${plan.name} – bản sao`,
        effectiveFrom: nextVersionDate(plan),
      })
    }
  }

  if (query.isPending) {
    return <LoadingSpinner label="Đang tải lịch ca..." />
  }
  if (query.isError || !query.data) {
    return (
      <ErrorMessage
        title="Chưa thể tải lịch ca"
        message={query.error instanceof Error
          ? query.error.message
          : 'Không thể tải lịch ca của sân.'}
        onRetry={() => void query.refetch()}
      />
    )
  }
  if (query.data.length === 0) {
    return (
      <EmptyState
        title="Sân chưa có lịch ca"
        description="Tạo plan đầu tiên để khách đặt đúng ca và đúng giá."
        action={(
          <button className="button" type="button" onClick={onCreate}>
            Tạo lịch ca
          </button>
        )}
      />
    )
  }

  return (
    <div className="slot-plan-list" aria-label="Danh sách lịch ca">
      {query.data.map((plan) => (
        <article className="slot-plan-card" key={plan.id}>
          <div className="slot-plan-card__heading">
            <div>
              <h3>{plan.name}</h3>
              <p>
                {plan.durationMinutes} phút/ca
                {plan.breakMinutes > 0 ? ` · nghỉ ${plan.breakMinutes} phút` : ''}
              </p>
            </div>
            <SlotPlanStatusBadge status={plan.status} />
          </div>
          <dl>
            <div>
              <dt>Hiệu lực</dt>
              <dd>
                {formatDate(plan.effectiveFrom)} –{' '}
                {plan.effectiveTo ? formatDate(plan.effectiveTo) : 'không giới hạn'}
              </dd>
            </div>
            <div>
              <dt>Số ca</dt>
              <dd>{plan.slotCount}</dd>
            </div>
            <div>
              <dt>Khoảng giá</dt>
              <dd>
                {plan.minPrice == null
                  ? 'Chưa có'
                  : plan.minPrice === plan.maxPrice
                    ? money.format(plan.minPrice)
                    : `${money.format(plan.minPrice)} – ${money.format(plan.maxPrice ?? 0)}`}
              </dd>
            </div>
          </dl>
          <div className="owner-table-actions">
            {plan.status === 'DRAFT' && (
              <>
                <button
                  className="button button--secondary"
                  type="button"
                  disabled={busy}
                  onClick={() => onEdit(plan.id)}
                >
                  Sửa
                </button>
                <button
                  className="button"
                  type="button"
                  disabled={busy}
                  onClick={() => void run(plan, 'publish')}
                >
                  Publish
                </button>
                <button
                  className="button button--danger-outline"
                  type="button"
                  disabled={busy}
                  onClick={() => void run(plan, 'delete')}
                >
                  Xóa
                </button>
              </>
            )}
            {plan.status === 'PUBLISHED' && (
              <>
                <button
                  className="button button--secondary"
                  type="button"
                  disabled={busy}
                  onClick={() => void run(plan, 'version')}
                >
                  Tạo phiên bản mới
                </button>
                <button
                  className="button button--danger-outline"
                  type="button"
                  disabled={busy}
                  onClick={() => void run(plan, 'deactivate')}
                >
                  Ngưng áp dụng
                </button>
              </>
            )}
            <button
              className="button button--secondary"
              type="button"
              disabled={busy}
              onClick={() => void run(plan, 'copy')}
            >
              Sao chép
            </button>
          </div>
        </article>
      ))}
    </div>
  )
}
