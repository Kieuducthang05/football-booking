export type StatusTone = 'neutral' | 'info' | 'success' | 'warning' | 'error'

const statusToneMap: Record<string, StatusTone> = {
  ACTIVE: 'success', APPROVED: 'success', COMPLETED: 'success', PAID: 'success', SUCCESS: 'success',
  PENDING: 'warning', PROCESSING: 'warning', WAITING: 'warning',
  CANCELLED: 'error', CANCELED: 'error', REJECTED: 'error', FAILED: 'error', INACTIVE: 'error',
  CONFIRMED: 'info', UPCOMING: 'info',
}

interface StatusBadgeProps<TStatus extends string> {
  status: TStatus
  label?: string
  tone?: StatusTone
}

export function StatusBadge<TStatus extends string>({ status, label, tone }: StatusBadgeProps<TStatus>) {
  const normalizedStatus = status.toUpperCase()
  const resolvedTone = tone ?? statusToneMap[normalizedStatus] ?? 'neutral'

  return <span className={`status-badge status-badge--${resolvedTone}`}>{label ?? status}</span>
}
