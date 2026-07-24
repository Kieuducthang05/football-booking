import { useEffect, useState } from 'react'

import { ApiError } from '../../../api/apiError'
import { ErrorMessage, FormField } from '../../../components/ui'
import {
  emptyPriceRuleFormValues,
  toPriceRuleFormValues,
  toUpsertFieldPriceRequest,
  validatePriceRule,
  weekDayLabels,
  type PriceRuleFormErrors,
  type PriceRuleFormValues,
} from '../ownerPricingValidation'
import type {
  FieldPriceRule,
  UpsertFieldPriceRequest,
} from '../types/ownerPricing'
import { weekDays } from '../types/ownerPricing'
import { SelectField } from './OwnerFormControls'
import { OverlapWarning } from './OverlapWarning'

interface PriceRuleFormProps {
  rule?: FieldPriceRule
  onSubmit: (payload: UpsertFieldPriceRequest) => Promise<unknown>
  onCancel: () => void
}

export function PriceRuleForm({
  rule,
  onSubmit,
  onCancel,
}: PriceRuleFormProps) {
  const [values, setValues] = useState<PriceRuleFormValues>(
    rule ? toPriceRuleFormValues(rule) : emptyPriceRuleFormValues,
  )
  const [errors, setErrors] = useState<PriceRuleFormErrors>({})
  const [submissionError, setSubmissionError] = useState<string | null>(null)
  const [hasOverlap, setHasOverlap] = useState(false)
  const [isSubmitting, setIsSubmitting] = useState(false)

  useEffect(() => {
    setValues(rule ? toPriceRuleFormValues(rule) : emptyPriceRuleFormValues)
    setErrors({})
    setSubmissionError(null)
    setHasOverlap(false)
  }, [rule])

  const updateValue = <Key extends keyof PriceRuleFormValues>(
    field: Key,
    value: PriceRuleFormValues[Key],
  ) => {
    setHasOverlap(false)
    setSubmissionError(null)
    setErrors((current) => ({ ...current, [field]: undefined }))
    setValues((current) => ({ ...current, [field]: value }))
  }

  const submit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    setSubmissionError(null)
    setHasOverlap(false)

    const validationErrors = validatePriceRule(values)
    setErrors(validationErrors)
    if (Object.keys(validationErrors).length > 0) return

    setIsSubmitting(true)
    try {
      await onSubmit(toUpsertFieldPriceRequest(values))
    } catch (error) {
      if (error instanceof ApiError && error.code === 'FIELD_PRICE_OVERLAP') {
        setHasOverlap(true)
      } else {
        setSubmissionError(
          error instanceof Error
            ? error.message
            : 'Không thể lưu bảng giá vào lúc này.',
        )
      }
    } finally {
      setIsSubmitting(false)
    }
  }

  return (
    <form className="owner-entity-form" noValidate onSubmit={submit}>
      {hasOverlap && <OverlapWarning />}
      {submissionError && (
        <ErrorMessage title="Chưa thể lưu bảng giá" message={submissionError} />
      )}

      <div className="owner-form-grid price-rule-form-grid">
        <SelectField
          label="Ngày trong tuần"
          name="dayOfWeek"
          required
          options={weekDays.map((day) => ({
            value: day,
            label: weekDayLabels[day],
          }))}
          value={values.dayOfWeek}
          onChange={(event) => updateValue(
            'dayOfWeek',
            event.target.value as PriceRuleFormValues['dayOfWeek'],
          )}
        />
        <SelectField
          label="Trạng thái"
          name="status"
          required
          options={[
            { value: 'ACTIVE', label: 'Đang áp dụng' },
            { value: 'INACTIVE', label: 'Tạm ngưng' },
          ]}
          value={values.status}
          onChange={(event) => updateValue(
            'status',
            event.target.value as PriceRuleFormValues['status'],
          )}
        />
        <FormField
          label="Giờ bắt đầu"
          name="startTime"
          type="time"
          required
          value={values.startTime}
          error={errors.startTime}
          onChange={(event) => updateValue('startTime', event.target.value)}
        />
        <FormField
          label="Giờ kết thúc"
          name="endTime"
          type="time"
          required
          value={values.endTime}
          error={errors.endTime}
          onChange={(event) => updateValue('endTime', event.target.value)}
        />
        <FormField
          label="Giá mỗi giờ (VND)"
          name="pricePerHour"
          type="number"
          min={0}
          step="0.01"
          inputMode="decimal"
          required
          value={values.pricePerHour}
          error={errors.pricePerHour}
          onChange={(event) => updateValue('pricePerHour', event.target.value)}
        />
        <FormField
          label="Áp dụng từ ngày"
          name="effectiveFrom"
          type="date"
          required
          value={values.effectiveFrom}
          error={errors.effectiveFrom}
          onChange={(event) => updateValue('effectiveFrom', event.target.value)}
        />
        <FormField
          label="Áp dụng đến ngày"
          name="effectiveTo"
          type="date"
          description="Để trống nếu không có ngày kết thúc."
          min={values.effectiveFrom || undefined}
          value={values.effectiveTo}
          error={errors.effectiveTo}
          onChange={(event) => updateValue('effectiveTo', event.target.value)}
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
            : rule
              ? 'Lưu thay đổi'
              : 'Tạo bảng giá'}
        </button>
      </div>
    </form>
  )
}
