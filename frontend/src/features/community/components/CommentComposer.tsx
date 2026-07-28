import { useState } from 'react'

import { commentSchema } from '../schemas/commentSchemas'

interface CommentComposerProps {
  label: string
  placeholder?: string
  submitLabel?: string
  isSubmitting?: boolean
  autoFocus?: boolean
  onCancel?: () => void
  onSubmit: (body: string) => Promise<void>
}

export function CommentComposer({
  label,
  placeholder = 'Viết bình luận...',
  submitLabel = 'Gửi',
  isSubmitting,
  autoFocus,
  onCancel,
  onSubmit,
}: CommentComposerProps) {
  const [body, setBody] = useState('')
  const [error, setError] = useState<string>()

  const submit = async () => {
    if (isSubmitting) return
    const result = commentSchema.safeParse({ body })
    if (!result.success) {
      setError(result.error.issues[0]?.message)
      return
    }

    setError(undefined)
    try {
      await onSubmit(result.data.body)
      setBody('')
    } catch (submitError) {
      setError(submitError instanceof Error
        ? submitError.message
        : 'Không thể gửi bình luận.')
    }
  }

  return (
    <div className="comment-composer">
      <label>
        <span className="sr-only">{label}</span>
        <textarea
          value={body}
          rows={2}
          maxLength={2_000}
          autoFocus={autoFocus}
          placeholder={placeholder}
          aria-invalid={Boolean(error)}
          onChange={(event) => setBody(event.target.value)}
        />
      </label>
      <div className="comment-composer__footer">
        <small>{body.length}/2000</small>
        {onCancel && (
          <button
            className="button button--secondary"
            type="button"
            disabled={isSubmitting}
            onClick={onCancel}
          >
            Hủy
          </button>
        )}
        <button
          className="button"
          type="button"
          disabled={isSubmitting || body.trim().length === 0}
          onClick={() => void submit()}
        >
          {isSubmitting ? 'Đang gửi...' : submitLabel}
        </button>
      </div>
      {error && <span className="form-field__error" role="alert">{error}</span>}
    </div>
  )
}
