import type { CreateSlotPlanRequest } from './types/ownerSlotPlan'

export function validateSlotPlan(plan: CreateSlotPlanRequest) {
  const errors: string[] = []
  if (!plan.name.trim()) errors.push('Nhập tên lịch ca.')
  if (plan.durationMinutes < 30 || plan.durationMinutes > 240
      || plan.durationMinutes % 15 !== 0) {
    errors.push('Thời lượng ca phải từ 30–240 phút và chia hết cho 15.')
  }
  if (plan.breakMinutes < 0 || plan.breakMinutes > 60
      || plan.breakMinutes % 5 !== 0) {
    errors.push('Thời gian nghỉ phải từ 0–60 phút và chia hết cho 5.')
  }
  if (plan.windowStartTime >= plan.windowEndTime) {
    errors.push('Giờ bắt đầu phải trước giờ kết thúc.')
  }
  if (!plan.effectiveFrom) errors.push('Chọn ngày bắt đầu áp dụng.')
  if (plan.effectiveTo && plan.effectiveTo < plan.effectiveFrom) {
    errors.push('Ngày kết thúc không được trước ngày bắt đầu.')
  }
  if (plan.days.length === 0) errors.push('Chọn ít nhất một ngày áp dụng.')
  if (plan.slots.length === 0) errors.push('Hãy tạo ít nhất một ca.')
  if (plan.slots.some((slot) => slot.priceAmount < 0)) {
    errors.push('Giá ca không được âm.')
  }
  const sortedSlots = [...plan.slots].sort(
    (left, right) => left.startTime.localeCompare(right.startTime),
  )
  for (let index = 0; index < sortedSlots.length; index += 1) {
    const slot = sortedSlots[index]
    const endTime = addMinutes(slot.startTime, plan.durationMinutes)
    if (slot.startTime < plan.windowStartTime || endTime > plan.windowEndTime) {
      errors.push('Mỗi ca phải nằm trọn trong khung giờ của plan.')
      break
    }
    const next = sortedSlots[index + 1]
    if (next && endTime > next.startTime) {
      errors.push('Các ca không được chồng lấn thời gian.')
      break
    }
  }
  return errors
}

export function addMinutes(time: string, minutes: number) {
  const [hours, minute] = time.slice(0, 5).split(':').map(Number)
  const total = hours * 60 + minute + minutes
  const normalized = ((total % 1440) + 1440) % 1440
  return `${String(Math.floor(normalized / 60)).padStart(2, '0')}:${String(
    normalized % 60,
  ).padStart(2, '0')}`
}
