import type {
  OperatingHoursErrors,
  OperatingHoursFormRow,
} from '../ownerOperatingHoursValidation'
import { weekDayLabels } from '../ownerOperatingHoursValidation'
import type { WeekDay } from '../types/ownerOperatingHours'

interface WeeklyScheduleTableProps {
  rows: OperatingHoursFormRow[]
  errors: OperatingHoursErrors
  disabled?: boolean
  onChange: (
    dayOfWeek: WeekDay,
    changes: Partial<OperatingHoursFormRow>,
  ) => void
}

export function WeeklyScheduleTable({
  rows,
  errors,
  disabled = false,
  onChange,
}: WeeklyScheduleTableProps) {
  return (
    <div className="weekly-schedule" role="table" aria-label="Lịch hoạt động 7 ngày">
      <div className="weekly-schedule__header" role="row">
        <span role="columnheader">Ngày</span>
        <span role="columnheader">Trạng thái</span>
        <span role="columnheader">Mở cửa</span>
        <span role="columnheader">Đóng cửa</span>
      </div>

      {rows.map((row) => {
        const dayLabel = weekDayLabels[row.dayOfWeek]
        const errorId = errors[row.dayOfWeek]
          ? `operating-hours-${row.dayOfWeek}-error`
          : undefined

        return (
          <div
            className="weekly-schedule__row"
            role="row"
            key={row.dayOfWeek}
          >
            <strong role="cell">{dayLabel}</strong>
            <label className="owner-closed-toggle" role="cell">
              <input
                type="checkbox"
                aria-label={`${dayLabel}: đóng cửa`}
                checked={row.closed}
                disabled={disabled}
                onChange={(event) => {
                  const closed = event.target.checked
                  onChange(row.dayOfWeek, {
                    closed,
                    openTime: closed ? '' : row.openTime || '06:00',
                    closeTime: closed ? '' : row.closeTime || '22:00',
                  })
                }}
              />
              <span>{row.closed ? 'Đóng cửa' : 'Mở cửa'}</span>
            </label>
            <label className="weekly-schedule__time" role="cell">
              <span>Mở cửa</span>
              <input
                type="time"
                aria-label={`Giờ mở cửa ${dayLabel}`}
                aria-invalid={Boolean(errors[row.dayOfWeek])}
                aria-describedby={errorId}
                value={row.openTime}
                disabled={disabled || row.closed}
                onChange={(event) => onChange(row.dayOfWeek, {
                  openTime: event.target.value,
                })}
              />
            </label>
            <label className="weekly-schedule__time" role="cell">
              <span>Đóng cửa</span>
              <input
                type="time"
                aria-label={`Giờ đóng cửa ${dayLabel}`}
                aria-invalid={Boolean(errors[row.dayOfWeek])}
                aria-describedby={errorId}
                value={row.closeTime}
                disabled={disabled || row.closed}
                onChange={(event) => onChange(row.dayOfWeek, {
                  closeTime: event.target.value,
                })}
              />
            </label>
            {errors[row.dayOfWeek] && (
              <span
                className="weekly-schedule__error"
                id={errorId}
                role="alert"
              >
                {errors[row.dayOfWeek]}
              </span>
            )}
          </div>
        )
      })}
    </div>
  )
}
