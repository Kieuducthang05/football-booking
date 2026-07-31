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
