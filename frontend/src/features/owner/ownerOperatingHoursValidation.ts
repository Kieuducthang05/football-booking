import type {
  OperatingHours,
  UpdateOperatingHoursRequest,
  WeekDay,
} from './types/ownerOperatingHours'
import { weekDays } from './types/ownerOperatingHours'

export const weekDayLabels: Record<WeekDay, string> = {
  MONDAY: 'Thứ Hai',
  TUESDAY: 'Thứ Ba',
  WEDNESDAY: 'Thứ Tư',
  THURSDAY: 'Thứ Năm',
  FRIDAY: 'Thứ Sáu',
  SATURDAY: 'Thứ Bảy',
  SUNDAY: 'Chủ Nhật',
}

export interface OperatingHoursFormRow {
  dayOfWeek: WeekDay
  openTime: string
  closeTime: string
  closed: boolean
}

export type OperatingHoursErrors = Partial<Record<WeekDay, string>>

export function toOperatingHoursFormRows(
  hours: OperatingHours[],
): OperatingHoursFormRow[] {
  const hoursByDay = new Map(hours.map((item) => [item.dayOfWeek, item]))

  return weekDays.map((dayOfWeek) => {
    const item = hoursByDay.get(dayOfWeek)
    return {
      dayOfWeek,
      openTime: item?.openTime?.slice(0, 5) ?? '',
      closeTime: item?.closeTime?.slice(0, 5) ?? '',
      closed: item?.closed ?? true,
    }
  })
}

export function validateOperatingHours(
  rows: OperatingHoursFormRow[],
): OperatingHoursErrors {
  const errors: OperatingHoursErrors = {}

  for (const row of rows) {
    if (row.closed) continue

    if (!row.openTime || !row.closeTime) {
      errors[row.dayOfWeek] = 'Vui lòng nhập đủ giờ mở cửa và đóng cửa.'
    } else if (row.openTime >= row.closeTime) {
      errors[row.dayOfWeek] = 'Giờ mở cửa phải trước giờ đóng cửa.'
    }
  }

  return errors
}

export function toOperatingHoursRequest(
  rows: OperatingHoursFormRow[],
): UpdateOperatingHoursRequest {
  return {
    hours: rows.map((row) => (
      row.closed
        ? { dayOfWeek: row.dayOfWeek, closed: true }
        : {
            dayOfWeek: row.dayOfWeek,
            openTime: row.openTime,
            closeTime: row.closeTime,
            closed: false,
          }
    )),
  }
}
