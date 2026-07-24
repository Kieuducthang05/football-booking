import { zodResolver } from '@hookform/resolvers/zod'
import { useEffect, useState } from 'react'
import { useForm } from 'react-hook-form'

import { ApiError } from '../../../api/apiError'
import { ErrorMessage, FormField } from '../../../components/ui'
import {
  stadiumFormSchema,
  type StadiumFormValues,
} from '../ownerStadiumSchemas'
import { SelectField, TextareaField } from './OwnerFormControls'

const emptyValues: StadiumFormValues = {
  name: '',
  description: '',
  address: '',
  ward: '',
  district: '',
  city: '',
  latitude: '',
  longitude: '',
  phone: '',
  status: 'DRAFT',
}

const stadiumFields = new Set<keyof StadiumFormValues>([
  'name',
  'description',
  'address',
  'ward',
  'district',
  'city',
  'latitude',
  'longitude',
  'phone',
  'status',
])

function isStadiumField(field: string): field is keyof StadiumFormValues {
  return stadiumFields.has(field as keyof StadiumFormValues)
}

interface StadiumFormProps {
  mode: 'create' | 'edit'
  initialValues?: StadiumFormValues
  onSubmit: (values: StadiumFormValues) => Promise<void>
  onCancel: () => void
}

export function StadiumForm({
  mode,
  initialValues,
  onSubmit,
  onCancel,
}: StadiumFormProps) {
  const [submissionError, setSubmissionError] = useState<string | null>(null)
  const {
    formState: { errors, isSubmitting },
    handleSubmit,
    register,
    reset,
    setError,
  } = useForm<StadiumFormValues>({
    resolver: zodResolver(stadiumFormSchema),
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
          if (isStadiumField(field)) {
            setError(field, { type: 'server', message })
          }
        }
      }

      setSubmissionError(
        error instanceof Error
          ? error.message
          : 'Không thể lưu địa điểm vào lúc này.',
      )
    }
  })

  return (
    <form className="owner-entity-form" noValidate onSubmit={submitForm}>
      {submissionError && (
        <ErrorMessage title="Chưa thể lưu địa điểm" message={submissionError} />
      )}

      <div className="owner-form-grid">
        <FormField
          label="Tên địa điểm"
          required
          error={errors.name?.message}
          {...register('name')}
        />
        <FormField
          label="Số điện thoại"
          type="tel"
          autoComplete="tel"
          required
          error={errors.phone?.message}
          {...register('phone')}
        />
        <FormField
          label="Địa chỉ"
          autoComplete="street-address"
          required
          error={errors.address?.message}
          {...register('address')}
        />
        <FormField
          label="Phường/xã"
          error={errors.ward?.message}
          {...register('ward')}
        />
        <FormField
          label="Quận/huyện"
          required
          error={errors.district?.message}
          {...register('district')}
        />
        <FormField
          label="Tỉnh/thành phố"
          required
          error={errors.city?.message}
          {...register('city')}
        />
        <FormField
          label="Vĩ độ"
          type="number"
          inputMode="decimal"
          step="any"
          min={-90}
          max={90}
          required
          error={errors.latitude?.message}
          {...register('latitude')}
        />
        <FormField
          label="Kinh độ"
          type="number"
          inputMode="decimal"
          step="any"
          min={-180}
          max={180}
          required
          error={errors.longitude?.message}
          {...register('longitude')}
        />
        {mode === 'create' && (
          <SelectField
            label="Trạng thái ban đầu"
            options={[
              { value: 'DRAFT', label: 'Bản nháp' },
              { value: 'PENDING_APPROVAL', label: 'Gửi duyệt ngay' },
            ]}
            description="Bạn có thể lưu nháp rồi gửi duyệt sau."
            error={errors.status?.message}
            {...register('status')}
          />
        )}
        <TextareaField
          className="owner-form-grid__wide"
          label="Mô tả"
          rows={5}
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
              ? 'Tạo địa điểm'
              : 'Lưu thay đổi'}
        </button>
      </div>
    </form>
  )
}
