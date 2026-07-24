export const weekDays = [
  'MONDAY',
  'TUESDAY',
  'WEDNESDAY',
  'THURSDAY',
  'FRIDAY',
  'SATURDAY',
  'SUNDAY',
] as const

export type WeekDay = (typeof weekDays)[number]
export type FieldPriceStatus = 'ACTIVE' | 'INACTIVE'

export interface OperatingHours {
  stadiumId: number
  dayOfWeek: WeekDay
  openTime?: string | null
  closeTime?: string | null
  closed: boolean
}

export interface OperatingHoursItemRequest {
  dayOfWeek: WeekDay
  openTime?: string
  closeTime?: string
  closed: boolean
}

export interface UpdateOperatingHoursRequest {
  hours: OperatingHoursItemRequest[]
}

export interface FieldPriceRule {
  id: number
  fieldId: number
  dayOfWeek: WeekDay
  startTime: string
  endTime: string
  pricePerHour: number
  effectiveFrom: string
  effectiveTo?: string | null
  status: FieldPriceStatus
  createdAt: string
  updatedAt: string
}

export interface UpsertFieldPriceRequest {
  dayOfWeek: WeekDay
  startTime: string
  endTime: string
  pricePerHour: number
  effectiveFrom: string
  effectiveTo?: string
  status: FieldPriceStatus
}
