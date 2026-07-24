import {
  EmptyState,
  ErrorMessage,
  LoadingSpinner,
  StatusBadge,
} from '../../../components/ui'
import { weekDayLabels } from '../ownerPricingValidation'
import type { FieldPriceRule } from '../types/ownerPricing'

const currencyFormatter = new Intl.NumberFormat('vi-VN', {
  style: 'currency',
  currency: 'VND',
  maximumFractionDigits: 2,
})

const dateFormatter = new Intl.DateTimeFormat('vi-VN')

function formatDate(value: string) {
  return dateFormatter.format(new Date(`${value}T00:00:00`))
}

interface PriceRuleListProps {
  rules?: FieldPriceRule[]
  isLoading: boolean
  error?: Error | null
  isDeleting: boolean
  onRetry: () => void
  onCreate: () => void
  onEdit: (rule: FieldPriceRule) => void
  onDelete: (rule: FieldPriceRule) => void
}

export function PriceRuleList({
  rules,
  isLoading,
  error,
  isDeleting,
  onRetry,
  onCreate,
  onEdit,
  onDelete,
}: PriceRuleListProps) {
  if (isLoading) {
    return <LoadingSpinner label="Đang tải bảng giá..." />
  }

  if (error || !rules) {
    return (
      <div className="owner-panel-state">
        <ErrorMessage
          title="Chưa thể tải bảng giá"
          message={error?.message ?? 'Không thể tải bảng giá của sân.'}
          onRetry={onRetry}
        />
      </div>
    )
  }

  if (rules.length === 0) {
    return (
      <EmptyState
        title="Sân chưa có bảng giá"
        description="Tạo rule đầu tiên cho ngày và khung giờ cần áp dụng."
        action={(
          <button className="button" type="button" onClick={onCreate}>
            Tạo bảng giá
          </button>
        )}
      />
    )
  }

  return (
    <div className="price-rule-list" aria-label="Danh sách bảng giá">
      {rules.map((rule) => (
        <article className="price-rule-card" key={rule.id}>
          <div className="price-rule-card__heading">
            <div>
              <p>{weekDayLabels[rule.dayOfWeek]}</p>
              <h3>{rule.startTime.slice(0, 5)}–{rule.endTime.slice(0, 5)}</h3>
            </div>
            <StatusBadge
              status={rule.status}
              label={rule.status === 'ACTIVE' ? 'Đang áp dụng' : 'Tạm ngưng'}
              tone={rule.status === 'ACTIVE' ? 'success' : 'neutral'}
            />
          </div>
          <strong className="price-rule-card__price">
            {currencyFormatter.format(rule.pricePerHour)}
            <span>/ giờ</span>
          </strong>
          <dl>
            <div>
              <dt>Hiệu lực từ</dt>
              <dd>{formatDate(rule.effectiveFrom)}</dd>
            </div>
            <div>
              <dt>Hiệu lực đến</dt>
              <dd>{rule.effectiveTo ? formatDate(rule.effectiveTo) : 'Không giới hạn'}</dd>
            </div>
          </dl>
          <div className="owner-table-actions">
            <button
              className="button button--secondary"
              type="button"
              disabled={isDeleting}
              onClick={() => onEdit(rule)}
            >
              Sửa
            </button>
            <button
              className="button button--danger-outline"
              type="button"
              disabled={isDeleting}
              onClick={() => onDelete(rule)}
            >
              Xóa
            </button>
          </div>
        </article>
      ))}
    </div>
  )
}
