import { useState } from 'react'

import { EmptyState, ErrorMessage, LoadingSpinner } from '../../../components/ui'
import {
  useCreateSlotOverride,
  useDeleteSlotOverride,
  useSlotOverrides,
} from '../hooks/useOwnerSlotPlans'
import type {
  SlotOverrideScope,
  UpsertSlotOverrideRequest,
} from '../types/ownerSlotPlan'

function isoDate(offsetDays = 0) {
  const date = new Date()
  date.setDate(date.getDate() + offsetDays)
  return date.toISOString().slice(0, 10)
}

export function SlotOverrideManager({ fieldId }: { fieldId: number }) {
  const [from, setFrom] = useState(isoDate())
  const [to, setTo] = useState(isoDate(30))
  const [specificDate, setSpecificDate] = useState(isoDate())
  const [scope, setScope] = useState<SlotOverrideScope>('FULL_DAY')
  const [slotTemplateId, setSlotTemplateId] = useState('')
  const [blocked, setBlocked] = useState(true)
  const [overridePrice, setOverridePrice] = useState('')
  const [reason, setReason] = useState('')
  const [formError, setFormError] = useState<string | null>(null)
  const query = useSlotOverrides(fieldId, from, to)
  const create = useCreateSlotOverride(fieldId, from, to)
  const remove = useDeleteSlotOverride(fieldId, from, to)

  const submit = async (event: React.FormEvent) => {
    event.preventDefault()
    setFormError(null)
    if (scope === 'SLOT' && !slotTemplateId) {
      setFormError('Nhập ID ca khi chọn phạm vi một ca.')
      return
    }
    const payload: UpsertSlotOverrideRequest = {
      specificDate,
      scope,
      availabilityStatus: blocked ? 'BLOCKED' : 'AVAILABLE',
      ...(scope === 'SLOT'
        ? { slotTemplateId: Number(slotTemplateId) }
        : {}),
      ...(overridePrice ? { overridePrice: Number(overridePrice) } : {}),
      ...(reason.trim() ? { reason: reason.trim() } : {}),
    }
    try {
      await create.mutateAsync(payload)
      setReason('')
      setOverridePrice('')
    } catch (error) {
      setFormError(error instanceof Error ? error.message : 'Không thể lưu ngoại lệ.')
    }
  }

  return (
    <div className="slot-override-manager">
      <form className="slot-override-form" onSubmit={(event) => void submit(event)}>
        <label>
          <span>Ngày *</span>
          <input
            type="date"
            value={specificDate}
            onChange={(event) => setSpecificDate(event.target.value)}
          />
        </label>
        <label>
          <span>Phạm vi</span>
          <select
            value={scope}
            onChange={(event) => setScope(event.target.value as SlotOverrideScope)}
          >
            <option value="FULL_DAY">Cả ngày</option>
            <option value="SLOT">Một ca</option>
          </select>
        </label>
        {scope === 'SLOT' && (
          <label>
            <span>ID ca *</span>
            <input
              type="number"
              min="1"
              value={slotTemplateId}
              onChange={(event) => setSlotTemplateId(event.target.value)}
            />
          </label>
        )}
        <label>
          <span>Trạng thái</span>
          <select
            value={blocked ? 'BLOCKED' : 'AVAILABLE'}
            onChange={(event) => setBlocked(event.target.value === 'BLOCKED')}
          >
            <option value="BLOCKED">Khóa</option>
            <option value="AVAILABLE">Mở đặt</option>
          </select>
        </label>
        <label>
          <span>Giá riêng (VND)</span>
          <input
            type="number"
            min="0"
            step="1000"
            value={overridePrice}
            onChange={(event) => setOverridePrice(event.target.value)}
          />
        </label>
        <label>
          <span>Lý do</span>
          <input value={reason} onChange={(event) => setReason(event.target.value)} />
        </label>
        <button className="button" type="submit" disabled={create.isPending}>
          {create.isPending ? 'Đang lưu...' : 'Thêm ngoại lệ'}
        </button>
      </form>
      {formError && <ErrorMessage title="Dữ liệu chưa hợp lệ" message={formError} />}

      <div className="slot-override-range">
        <strong>Danh sách ngoại lệ</strong>
        <label>
          Từ
          <input type="date" value={from} onChange={(event) => setFrom(event.target.value)} />
        </label>
        <label>
          Đến
          <input type="date" min={from} value={to} onChange={(event) => setTo(event.target.value)} />
        </label>
      </div>
      {query.isPending ? (
        <LoadingSpinner label="Đang tải ngoại lệ..." />
      ) : query.isError || !query.data ? (
        <ErrorMessage
          title="Chưa thể tải ngoại lệ"
          message={query.error instanceof Error ? query.error.message : 'Không thể tải dữ liệu.'}
          onRetry={() => void query.refetch()}
        />
      ) : query.data.length === 0 ? (
        <EmptyState
          title="Chưa có ngoại lệ"
          description="Bạn có thể khóa ngày bảo trì, khóa một ca hoặc đặt giá riêng."
        />
      ) : (
        <div className="slot-override-list">
          {query.data.map((override) => (
            <article key={override.id}>
              <div>
                <strong>{override.specificDate}</strong>
                <span>
                  {override.scope === 'FULL_DAY'
                    ? 'Cả ngày'
                    : `Ca #${override.slotTemplateId}`}
                  {' · '}
                  {override.availabilityStatus === 'BLOCKED' ? 'Khóa' : 'Mở đặt'}
                  {override.overridePrice != null
                    ? ` · ${override.overridePrice.toLocaleString('vi-VN')} ₫`
                    : ''}
                </span>
                {override.reason && <small>{override.reason}</small>}
              </div>
              <button
                className="button button--danger-outline"
                type="button"
                disabled={remove.isPending}
                onClick={() => void remove.mutateAsync(override.id)}
              >
                Xóa
              </button>
            </article>
          ))}
        </div>
      )}
    </div>
  )
}
