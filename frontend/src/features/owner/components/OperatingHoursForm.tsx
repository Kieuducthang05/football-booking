import { useEffect, useState } from 'react'

import { ErrorMessage } from '../../../components/ui'
import {
  toOperatingHoursFormRows,
  toOperatingHoursRequest,
  validateOperatingHours,
  type OperatingHoursErrors,
  type OperatingHoursFormRow,
} from '../ownerOperatingHoursValidation'
import type {
  OperatingHours,
  UpdateOperatingHoursRequest,
  WeekDay,
} from '../types/ownerOperatingHours'
import { WeeklyScheduleTable } from './WeeklyScheduleTable'

interface OperatingHoursFormProps {
  hours: OperatingHours[]
  isSaving: boolean
  onSave: (payload: UpdateOperatingHoursRequest) => Promise<unknown>
}

export function OperatingHoursForm({
  hours,
  isSaving,
  onSave,
}: OperatingHoursFormProps) {
  const [rows, setRows] = useState(() => toOperatingHoursFormRows(hours))
  const [errors, setErrors] = useState<OperatingHoursErrors>({})
  const [submissionError, setSubmissionError] = useState<string | null>(null)
  const [saved, setSaved] = useState(false)

  useEffect(() => {
    setRows(toOperatingHoursFormRows(hours))
  }, [hours])

  const updateRow = (
    dayOfWeek: WeekDay,
    changes: Partial<OperatingHoursFormRow>,
  ) => {
    setSaved(false)
    setErrors((current) => ({ ...current, [dayOfWeek]: undefined }))
    setRows((current) => current.map((row) => (
      row.dayOfWeek === dayOfWeek ? { ...row, ...changes } : row
    )))
  }

  const submit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    setSubmissionError(null)
    setSaved(false)

    const validationErrors = validateOperatingHours(rows)
    setErrors(validationErrors)
    if (Object.keys(validationErrors).length > 0) return

    try {
      await onSave(toOperatingHoursRequest(rows))
      setSaved(true)
    } catch (error) {
      setSubmissionError(
        error instanceof Error
          ? error.message
          : 'Không thể lưu giờ hoạt động vào lúc này.',
      )
    }
  }

  return (
    <form className="operating-hours-form" noValidate onSubmit={submit}>
      {hours.length === 0 && (
        <p className="owner-form-note">
          Địa điểm chưa có lịch hoạt động. Hãy mở các ngày cần phục vụ rồi lưu.
        </p>
      )}
      {submissionError && (
        <ErrorMessage
          title="Chưa thể lưu giờ hoạt động"
          message={submissionError}
        />
      )}
      {saved && (
        <p className="owner-save-success" role="status">
          Đã lưu và tải lại giờ hoạt động.
        </p>
      )}

      <WeeklyScheduleTable
        rows={rows}
        errors={errors}
        disabled={isSaving}
        onChange={updateRow}
      />

      <div className="owner-form-actions">
        <button className="button" type="submit" disabled={isSaving}>
          {isSaving ? 'Đang lưu...' : 'Lưu giờ hoạt động'}
        </button>
      </div>
    </form>
  )
}
