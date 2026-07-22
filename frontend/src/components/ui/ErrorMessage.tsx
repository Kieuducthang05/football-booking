interface ErrorMessageProps {
  title?: string
  message: string
  onRetry?: () => void
}

export function ErrorMessage({ title = 'Đã có lỗi xảy ra', message, onRetry }: ErrorMessageProps) {
  return (
    <div className="state-message state-message--error" role="alert">
      <span className="state-message__icon" aria-hidden="true">!</span>
      <div>
        <strong>{title}</strong>
        <p>{message}</p>
      </div>
      {onRetry && <button className="button button--danger-outline" type="button" onClick={onRetry}>Thử lại</button>}
    </div>
  )
}
