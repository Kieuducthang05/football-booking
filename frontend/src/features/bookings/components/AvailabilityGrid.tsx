import type { AvailabilitySlot } from '../types/booking'
import { formatBookingPrice, formatBookingTime } from './bookingFormatters'

interface AvailabilityGridProps {
  slots: AvailabilitySlot[]
  selectedSlot: AvailabilitySlot | null
  disabled?: boolean
  onSelect: (slot: AvailabilitySlot) => void
}

function slotKey(slot: AvailabilitySlot) {
  return `${slot.bookingDate}-${slot.slotTemplateId}`
}

const statusLabels = {
  AVAILABLE: 'Còn trống',
  BOOKED: 'Đã đặt',
  BLOCKED: 'Tạm khóa',
  MAINTENANCE: 'Bảo trì',
  CLOSED: 'Đóng cửa',
  UNAVAILABLE: 'Không khả dụng',
} as const

export function AvailabilityGrid({
  slots,
  selectedSlot,
  disabled = false,
  onSelect,
}: AvailabilityGridProps) {
  const selectedKey = selectedSlot ? slotKey(selectedSlot) : null

  return (
    <div className="availability-grid" role="group" aria-label="Các ca trong ngày">
      {slots.map((slot) => {
        const isSelected = selectedKey === slotKey(slot)
        const isAvailable = slot.status === 'AVAILABLE'

        return (
          <button
            className={[
              'availability-slot',
              `availability-slot--${slot.status.toLowerCase()}`,
              isSelected ? 'availability-slot--selected' : '',
            ].join(' ')}
            key={slotKey(slot)}
            type="button"
            aria-pressed={isSelected}
            aria-label={`${formatBookingTime(slot.startTime)} – ${formatBookingTime(slot.endTime)}, ${statusLabels[slot.status]}, ${formatBookingPrice(slot.priceAmount)}`}
            disabled={disabled || !isAvailable}
            onClick={() => onSelect(slot)}
          >
            <strong>{formatBookingTime(slot.startTime)} – {formatBookingTime(slot.endTime)}</strong>
            <span>{formatBookingPrice(slot.priceAmount)}</span>
            <small>{statusLabels[slot.status]}</small>
          </button>
        )
      })}
    </div>
  )
}
