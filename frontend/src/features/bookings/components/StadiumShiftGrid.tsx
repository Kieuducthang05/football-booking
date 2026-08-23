import type { StadiumAvailabilitySlot } from '../types/booking'
import { formatBookingPrice, formatBookingTime } from './bookingFormatters'

interface StadiumShiftGridProps {
  slots: StadiumAvailabilitySlot[]
  selectedSlot: StadiumAvailabilitySlot | null
  disabled?: boolean
  onSelect: (slot: StadiumAvailabilitySlot) => void
}

export function stadiumShiftKey(slot: StadiumAvailabilitySlot) {
  return `${slot.bookingDate}-${slot.startTime}-${slot.endTime}-${slot.durationMinutes}`
}

function formatPriceRange(slot: StadiumAvailabilitySlot) {
  if (slot.minPrice == null) return 'Không còn sân trống'
  if (slot.maxPrice == null || slot.minPrice === slot.maxPrice) {
    return formatBookingPrice(slot.minPrice)
  }
  return `${formatBookingPrice(slot.minPrice)} – ${formatBookingPrice(slot.maxPrice)}`
}

export function StadiumShiftGrid({
  slots,
  selectedSlot,
  disabled = false,
  onSelect,
}: StadiumShiftGridProps) {
  const selectedKey = selectedSlot ? stadiumShiftKey(selectedSlot) : null

  return (
    <div className="availability-grid" role="group" aria-label="Các ca của cụm sân">
      {slots.map((slot) => {
        const key = stadiumShiftKey(slot)
        const availableCount = slot.availableFields.length
        const isSelected = selectedKey === key

        return (
          <button
            className={[
              'availability-slot',
              availableCount === 0 ? 'availability-slot--booked' : '',
              isSelected ? 'availability-slot--selected' : '',
            ].join(' ')}
            key={key}
            type="button"
            aria-pressed={isSelected}
            aria-label={`${formatBookingTime(slot.startTime)} – ${formatBookingTime(slot.endTime)}, ${availableCount} sân còn trống, ${formatPriceRange(slot)}`}
            disabled={disabled || availableCount === 0}
            onClick={() => onSelect(slot)}
          >
            <strong>{formatBookingTime(slot.startTime)} – {formatBookingTime(slot.endTime)}</strong>
            <span>{formatPriceRange(slot)}</span>
            <small>{availableCount > 0 ? `${availableCount} sân còn trống` : 'Đã hết sân'}</small>
          </button>
        )
      })}
    </div>
  )
}
