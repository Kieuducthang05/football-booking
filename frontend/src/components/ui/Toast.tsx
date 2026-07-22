export type ToastVariant = 'info' | 'success' | 'warning' | 'error'

export interface ToastItem {
  id: string
  message: string
  title?: string
  variant?: ToastVariant
}

interface ToastProps extends ToastItem {
  onDismiss: (id: string) => void
}

export function Toast({ id, title, message, variant = 'info', onDismiss }: ToastProps) {
  return (
    <div className={`toast toast--${variant}`} role={variant === 'error' ? 'alert' : 'status'}>
      <div><strong>{title}</strong><p>{message}</p></div>
      <button className="icon-button" type="button" aria-label="Đóng thông báo" onClick={() => onDismiss(id)}>×</button>
    </div>
  )
}

interface ToastViewportProps {
  toasts: ToastItem[]
  onDismiss: (id: string) => void
}

export function ToastViewport({ toasts, onDismiss }: ToastViewportProps) {
  return (
    <div className="toast-viewport" aria-label="Thông báo">
      {toasts.map((toast) => <Toast key={toast.id} {...toast} onDismiss={onDismiss} />)}
    </div>
  )
}
