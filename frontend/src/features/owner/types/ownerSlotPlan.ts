import type { WeekDay } from './ownerOperatingHours'

export type SlotPlanStatus = 'DRAFT' | 'PUBLISHED' | 'INACTIVE'
export type SlotAvailabilityStatus =
  | 'AVAILABLE'
  | 'BLOCKED'
  | 'BOOKED'
  | 'MAINTENANCE'
  | 'CLOSED'
  | 'UNAVAILABLE'
export type SlotOverrideScope = 'FULL_DAY' | 'SLOT'

export interface SlotTemplateInput {
  startTime: string
  priceAmount: number
  bookable: boolean
  displayOrder: number
}

export interface SlotTemplate extends SlotTemplateInput {
  id: number
  endTime: string
  durationMinutes: number
  version: number
}

export interface SlotPlanPreview {
  slots: Array<SlotTemplateInput & {
    endTime: string
    durationMinutes: number
  }>
  remainingMinutes: number
  warnings: string[]
}

export interface GenerateSlotPreviewRequest {
  windowStartTime: string
  windowEndTime: string
  durationMinutes: number
  breakMinutes: number
  defaultPrice: number
}

export interface CreateSlotPlanRequest {
  name: string
  durationMinutes: number
  breakMinutes: number
  windowStartTime: string
  windowEndTime: string
  effectiveFrom: string
  effectiveTo?: string
  days: WeekDay[]
  slots: SlotTemplateInput[]
}

export interface UpdateSlotPlanRequest extends CreateSlotPlanRequest {
  version: number
}

export interface SlotPlanSummary {
  id: number
  fieldId: number
  name: string
  durationMinutes: number
  breakMinutes: number
  effectiveFrom: string
  effectiveTo?: string | null
  status: SlotPlanStatus
  days: WeekDay[]
  slotCount: number
  minPrice?: number | null
  maxPrice?: number | null
  version: number
}

export interface SlotPlanDetail extends SlotPlanSummary {
  sourcePlanId?: number | null
  windowStartTime: string
  windowEndTime: string
  slots: SlotTemplate[]
  createdAt: string
  updatedAt: string
}

export interface SlotOverride {
  id: number
  fieldId: number
  specificDate: string
  scope: SlotOverrideScope
  slotTemplateId?: number | null
  availabilityStatus: SlotAvailabilityStatus
  overridePrice?: number | null
  reason?: string | null
  version: number
}

export interface UpsertSlotOverrideRequest {
  specificDate: string
  scope: SlotOverrideScope
  slotTemplateId?: number
  availabilityStatus: SlotAvailabilityStatus
  overridePrice?: number
  reason?: string
}
