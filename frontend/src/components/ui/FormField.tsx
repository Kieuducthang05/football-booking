import { useId, type InputHTMLAttributes } from 'react'

interface FormFieldProps extends Omit<InputHTMLAttributes<HTMLInputElement>, 'id'> {
  label: string
  name: string
  description?: string
  error?: string
}

export function FormField({ label, name, description, error, className, ...inputProps }: FormFieldProps) {
  const generatedId = useId()
  const inputId = `${name}-${generatedId}`
  const descriptionId = description ? `${inputId}-description` : undefined
  const errorId = error ? `${inputId}-error` : undefined
  const describedBy = [descriptionId, errorId].filter(Boolean).join(' ') || undefined

  return (
    <div className="form-field">
      <label htmlFor={inputId}>{label}{inputProps.required && <span aria-hidden="true"> *</span>}</label>
      <input id={inputId} name={name} className={className} aria-invalid={Boolean(error)} aria-describedby={describedBy} {...inputProps} />
      {description && <small id={descriptionId}>{description}</small>}
      {error && <span className="form-field__error" id={errorId} role="alert">{error}</span>}
    </div>
  )
}
