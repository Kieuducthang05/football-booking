import { StatusBadge } from '../../../components/ui'
import type { SlotPlanStatus } from '../types/ownerSlotPlan'

const labels: Record<SlotPlanStatus, string> = {
  DRAFT: 'Bản nháp',
  PUBLISHED: 'Đang áp dụng',
  INACTIVE: 'Đã ngưng',
}

export function SlotPlanStatusBadge({ status }: { status: SlotPlanStatus }) {
  return (
    <StatusBadge
      status={status}
      label={labels[status]}
      tone={status === 'PUBLISHED'
        ? 'success'
        : status === 'DRAFT' ? 'warning' : 'neutral'}
    />
  )
}
