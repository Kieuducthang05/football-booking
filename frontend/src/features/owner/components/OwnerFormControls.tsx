import {
  useId,
  type SelectHTMLAttributes,
  type TextareaHTMLAttributes,
} from 'react'

interface TextareaFieldProps extends Omit<
  TextareaHTMLAttributes<HTMLTextAreaElement>,
  'id'
> {
  label: string
  name: string
  description?: string
  error?: string
}

export function TextareaField({
  label,
  name,
  description,
  error,
  ...textareaProps
}: TextareaFieldProps) {
  const generatedId = useId()
  const inputId = `${name}-${generatedId}`
  const descriptionId = description ? `${inputId}-description` : undefined
  const errorId = error ? `${inputId}-error` : undefined
  const describedBy = [descriptionId, errorId].filter(Boolean).join(' ') || undefined

  return (
    <div className="form-field">
      <label htmlFor={inputId}>
        {label}
        {textareaProps.required && <span aria-hidden="true"> *</span>}
      </label>
      <textarea
        id={inputId}
        name={name}
        aria-invalid={Boolean(error)}
        aria-describedby={describedBy}
        {...textareaProps}
      />
      {description && <small id={descriptionId}>{description}</small>}
      {error && (
        <span className="form-field__error" id={errorId} role="alert">
          {error}
        </span>
      )}
    </div>
  )
}

interface SelectOption {
  label: string
  value: string
}

interface SelectFieldProps extends Omit<
  SelectHTMLAttributes<HTMLSelectElement>,
  'id'
> {
  label: string
  name: string
  options: SelectOption[]
  description?: string
  error?: string
}

export function SelectField({
  label,
  name,
  options,
  description,
  error,
  ...selectProps
}: SelectFieldProps) {
  const generatedId = useId()
  const inputId = `${name}-${generatedId}`
  const descriptionId = description ? `${inputId}-description` : undefined
  const errorId = error ? `${inputId}-error` : undefined
  const describedBy = [descriptionId, errorId].filter(Boolean).join(' ') || undefined

  return (
    <div className="form-field">
      <label htmlFor={inputId}>
        {label}
        {selectProps.required && <span aria-hidden="true"> *</span>}
      </label>
      <select
        id={inputId}
        name={name}
        aria-invalid={Boolean(error)}
        aria-describedby={describedBy}
        {...selectProps}
      >
        {options.map((option) => (
          <option key={option.value} value={option.value}>{option.label}</option>
        ))}
      </select>
      {description && <small id={descriptionId}>{description}</small>}
      {error && (
        <span className="form-field__error" id={errorId} role="alert">
          {error}
        </span>
      )}
    </div>
  )
}
