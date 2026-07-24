import { useId } from 'react'

import { Modal } from '../../../components/ui'

interface AdminActionModalProps {
  isOpen: boolean
  title: string
  description: string
  confirmLabel: string
  isPending: boolean
  error?: string
  reason?: string
  reasonLabel?: string
  reasonRequired?: boolean
  reasonMaxLength?: number
  isDangerous?: boolean
  onReasonChange?: (reason: string) => void
  onCancel: () => void
  onConfirm: () => void
}

export function AdminActionModal({
  isOpen,
  title,
  description,
  confirmLabel,
  isPending,
  error,
  reason = '',
  reasonLabel,
  reasonRequired = false,
  reasonMaxLength = 1000,
  isDangerous = false,
  onReasonChange,
  onCancel,
  onConfirm,
}: AdminActionModalProps) {
  const isReasonInvalid = reasonRequired && !reason.trim()
  const reasonId = useId()
  const reasonCountId = `${reasonId}-count`

  return (
    <Modal
      isOpen={isOpen}
      title={title}
      onClose={() => !isPending && onCancel()}
      footer={(
        <>
          <button
            className="button button--secondary"
            type="button"
            disabled={isPending}
            onClick={onCancel}
          >
            Hủy
          </button>
          <button
            className={`button ${isDangerous ? 'button--danger' : ''}`}
            type="button"
            disabled={isPending || isReasonInvalid}
            onClick={onConfirm}
          >
            {isPending ? 'Đang xử lý…' : confirmLabel}
          </button>
        </>
      )}
    >
      <div className="admin-action-modal">
        <p>{description}</p>
        {reasonLabel && onReasonChange && (
          <div className="admin-action-modal__reason">
            <label htmlFor={reasonId}>
              {reasonLabel}
              {reasonRequired && <span aria-hidden="true"> *</span>}
            </label>
            <textarea
              id={reasonId}
              rows={4}
              maxLength={reasonMaxLength}
              value={reason}
              disabled={isPending}
              required={reasonRequired}
              aria-describedby={reasonCountId}
              onChange={(event) => onReasonChange(event.target.value)}
            />
            <small id={reasonCountId}>{reason.length}/{reasonMaxLength} ký tự</small>
          </div>
        )}
        {error && <p className="admin-action-modal__error" role="alert">{error}</p>}
      </div>
    </Modal>
  )
}
