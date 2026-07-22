import type { ReactNode } from 'react'

interface EmptyStateProps {
  title?: string
  description: string
  action?: ReactNode
}

export function EmptyState({ title = 'Chưa có dữ liệu', description, action }: EmptyStateProps) {
  return (
    <div className="empty-state">
      <span className="empty-state__icon" aria-hidden="true">○</span>
      <h2>{title}</h2>
      <p>{description}</p>
      {action && <div className="empty-state__action">{action}</div>}
    </div>
  )
}
