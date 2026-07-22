interface LoadingSpinnerProps {
  label?: string
  size?: 'small' | 'medium' | 'large'
}

export function LoadingSpinner({ label = 'Đang tải dữ liệu', size = 'medium' }: LoadingSpinnerProps) {
  return (
    <div className="loading-state" role="status" aria-live="polite">
      <span className={`spinner spinner--${size}`} aria-hidden="true" />
      <span>{label}</span>
    </div>
  )
}
