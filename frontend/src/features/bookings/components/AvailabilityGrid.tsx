import type { AvailabilitySlot } from '../types/booking'
import { formatBookingPrice, formatBookingTime } from './bookingFormatters'

interface AvailabilityGridProps {
  slots: AvailabilitySlot[]
  selectedSlot: AvailabilitySlot | null
  disabled?: boolean
  onSelect: (slot: AvailabilitySlot) => void
}

function slotKey(slot: AvailabilitySlot) {
  return `${slot.startTime}-${slot.endTime}`
}

export function AvailabilityGrid({
  slots,
  selectedSlot,
  disabled = false,
  onSelect,
}: AvailabilityGridProps) {
  const selectedKey = selectedSlot ? slotKey(selectedSlot) : null

  return (
    <div className="availability-grid" role="group" aria-label="Khung giờ còn trống">
      {slots.map((slot) => {
        const isSelected = selectedKey === slotKey(slot)

        return (
          <button
            className={`availability-slot ${isSelected ? 'availability-slot--selected' : ''}`}
            key={slotKey(slot)}
            type="button"
            aria-pressed={isSelected}
            disabled={disabled}
            onClick={() => onSelect(slot)}
          >
            <strong>{formatBookingTime(slot.startTime)} – {formatBookingTime(slot.endTime)}</strong>
            <span>{formatBookingPrice(slot.totalPrice)}</span>
          </button>
        )
      })}
    </div>
  )
}
