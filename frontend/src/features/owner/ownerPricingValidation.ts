import type {
  FieldPriceRule,
  OperatingHours,
  UpdateOperatingHoursRequest,
  UpsertFieldPriceRequest,
  WeekDay,
} from './types/ownerPricing'
import { weekDays } from './types/ownerPricing'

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

export interface PriceRuleFormValues {
  dayOfWeek: WeekDay
  startTime: string
  endTime: string
  pricePerHour: string
  effectiveFrom: string
  effectiveTo: string
  status: 'ACTIVE' | 'INACTIVE'
}

export type PriceRuleFormErrors = Partial<
  Record<keyof PriceRuleFormValues, string>
>

export const emptyPriceRuleFormValues: PriceRuleFormValues = {
  dayOfWeek: 'MONDAY',
  startTime: '',
  endTime: '',
  pricePerHour: '',
  effectiveFrom: '',
  effectiveTo: '',
  status: 'ACTIVE',
}

export function toPriceRuleFormValues(
  rule: FieldPriceRule,
): PriceRuleFormValues {
  return {
    dayOfWeek: rule.dayOfWeek,
    startTime: rule.startTime.slice(0, 5),
    endTime: rule.endTime.slice(0, 5),
    pricePerHour: String(rule.pricePerHour),
    effectiveFrom: rule.effectiveFrom,
    effectiveTo: rule.effectiveTo ?? '',
    status: rule.status,
  }
}

export function validatePriceRule(
  values: PriceRuleFormValues,
): PriceRuleFormErrors {
  const errors: PriceRuleFormErrors = {}
  const price = Number(values.pricePerHour)

  if (!values.startTime) {
    errors.startTime = 'Vui lòng chọn giờ bắt đầu.'
  }
  if (!values.endTime) {
    errors.endTime = 'Vui lòng chọn giờ kết thúc.'
  }
  if (values.startTime && values.endTime && values.startTime >= values.endTime) {
    errors.endTime = 'Giờ bắt đầu phải trước giờ kết thúc.'
  }
  if (!values.pricePerHour.trim()) {
    errors.pricePerHour = 'Vui lòng nhập giá theo giờ.'
  } else if (!Number.isFinite(price)) {
    errors.pricePerHour = 'Giá theo giờ phải là một số hợp lệ.'
  } else if (price < 0) {
    errors.pricePerHour = 'Giá theo giờ phải lớn hơn hoặc bằng 0.'
  }
  if (!values.effectiveFrom) {
    errors.effectiveFrom = 'Vui lòng chọn ngày bắt đầu áp dụng.'
  }
  if (
    values.effectiveFrom
    && values.effectiveTo
    && values.effectiveFrom > values.effectiveTo
  ) {
    errors.effectiveTo = 'Ngày kết thúc không được trước ngày bắt đầu.'
  }

  return errors
}

export function toUpsertFieldPriceRequest(
  values: PriceRuleFormValues,
): UpsertFieldPriceRequest {
  return {
    dayOfWeek: values.dayOfWeek,
    startTime: values.startTime,
    endTime: values.endTime,
    pricePerHour: Number(values.pricePerHour),
    effectiveFrom: values.effectiveFrom,
    effectiveTo: values.effectiveTo || undefined,
    status: values.status,
  }
}
