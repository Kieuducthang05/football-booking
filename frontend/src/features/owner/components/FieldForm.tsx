import { zodResolver } from '@hookform/resolvers/zod'
import { useEffect, useState } from 'react'
import { useForm } from 'react-hook-form'

import { ApiError } from '../../../api/apiError'
import { ErrorMessage, FormField } from '../../../components/ui'
import {
  fieldFormSchema,
  type FieldFormValues,
} from '../ownerStadiumSchemas'
import { SelectField, TextareaField } from './OwnerFormControls'

const emptyValues: FieldFormValues = {
  name: '',
  fieldType: 'FIVE_A_SIDE',
  surfaceType: '',
  capacity: '',
  description: '',
}

const fieldNames = new Set<keyof FieldFormValues>([
  'name',
  'fieldType',
  'surfaceType',
  'capacity',
  'description',
])

function isFieldName(field: string): field is keyof FieldFormValues {
  return fieldNames.has(field as keyof FieldFormValues)
}

interface FieldFormProps {
  mode: 'create' | 'edit'
  initialValues?: FieldFormValues
  onSubmit: (values: FieldFormValues) => Promise<void>
  onCancel: () => void
}

export function FieldForm({
  mode,
  initialValues,
  onSubmit,
  onCancel,
}: FieldFormProps) {
  const [submissionError, setSubmissionError] = useState<string | null>(null)
  const {
    formState: { errors, isSubmitting },
    handleSubmit,
    register,
    reset,
    setError,
  } = useForm<FieldFormValues>({
    resolver: zodResolver(fieldFormSchema),
    defaultValues: initialValues ?? emptyValues,
  })

  useEffect(() => {
    reset(initialValues ?? emptyValues)
  }, [initialValues, reset])

  const submitForm = handleSubmit(async (values) => {
    setSubmissionError(null)

    try {
      await onSubmit(values)
    } catch (error) {
      if (error instanceof ApiError) {
        for (const [field, message] of Object.entries(error.validationErrors ?? {})) {
          if (isFieldName(field)) {
            setError(field, { type: 'server', message })
          }
        }

        if (error.code === 'FIELD_NAME_ALREADY_EXISTS') {
          setError('name', {
            type: 'server',
            message: 'Tên sân đã tồn tại trong địa điểm này.',
          })
        }
      }

      setSubmissionError(
        error instanceof ApiError && error.code === 'FIELD_NAME_ALREADY_EXISTS'
          ? 'Vui lòng chọn tên sân khác.'
          : error instanceof Error
            ? error.message
            : 'Không thể lưu sân vào lúc này.',
      )
    }
  })

  return (
    <form className="owner-entity-form" noValidate onSubmit={submitForm}>
      {submissionError && (
        <ErrorMessage title="Chưa thể lưu sân" message={submissionError} />
      )}

      <div className="owner-form-grid">
        <FormField
          label="Tên sân"
          required
          error={errors.name?.message}
          {...register('name')}
        />
        <SelectField
          label="Loại sân"
          required
          options={[
            { value: 'FIVE_A_SIDE', label: 'Sân 5 người' },
            { value: 'SEVEN_A_SIDE', label: 'Sân 7 người' },
            { value: 'ELEVEN_A_SIDE', label: 'Sân 11 người' },
          ]}
          error={errors.fieldType?.message}
          {...register('fieldType')}
        />
        <FormField
          label="Loại mặt sân"
          placeholder="Ví dụ: Cỏ nhân tạo"
          error={errors.surfaceType?.message}
          {...register('surfaceType')}
        />
        <FormField
          label="Sức chứa"
          type="number"
          inputMode="numeric"
          min={1}
          step={1}
          error={errors.capacity?.message}
          {...register('capacity')}
        />
        <TextareaField
          className="owner-form-grid__wide"
          label="Mô tả"
          rows={4}
          error={errors.description?.message}
          {...register('description')}
        />
      </div>

      <div className="owner-form-actions">
        <button
          className="button button--secondary"
          type="button"
          disabled={isSubmitting}
          onClick={onCancel}
        >
          Hủy
        </button>
        <button className="button" type="submit" disabled={isSubmitting}>
          {isSubmitting
            ? 'Đang lưu...'
            : mode === 'create'
              ? 'Tạo sân'
              : 'Lưu thay đổi'}
        </button>
      </div>
    </form>
  )
}
