interface PresenceBadgeProps {
  online: boolean
  showLabel?: boolean
}

export function PresenceBadge({ online, showLabel = true }: PresenceBadgeProps) {
  return (
    <span
      className={`presence-badge ${online ? 'presence-badge--online' : ''}`}
      aria-label={online ? 'Đang hoạt động' : 'Ngoại tuyến'}
    >
      <span aria-hidden="true" />
      {showLabel && (online ? 'Đang hoạt động' : 'Ngoại tuyến')}
    </span>
  )
}
