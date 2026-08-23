import { fieldTypeLabels } from '../../stadiums/components/stadiumFormatters'
import type { AvailableFieldSlot } from '../types/booking'
import { formatBookingPrice } from './bookingFormatters'

interface AvailableFieldGridProps {
  fields: AvailableFieldSlot[]
  selectedField: AvailableFieldSlot | null
  disabled?: boolean
  onSelect: (field: AvailableFieldSlot) => void
}

export function AvailableFieldGrid({
  fields,
  selectedField,
  disabled = false,
  onSelect,
}: AvailableFieldGridProps) {
  return (
    <div className="booking-field-grid" role="radiogroup" aria-label="Các sân còn trống trong ca">
      {fields.map((field) => {
        const isSelected = selectedField?.fieldId === field.fieldId
          && selectedField.slotTemplateId === field.slotTemplateId

        return (
          <button
            className={[
              'booking-field-option',
              isSelected ? 'booking-field-option--selected' : '',
            ].join(' ')}
            key={`${field.fieldId}-${field.slotTemplateId}`}
            type="button"
            role="radio"
            aria-checked={isSelected}
            disabled={disabled}
            onClick={() => onSelect(field)}
          >
            <span>
              <strong>{field.fieldName}</strong>
              <small>{fieldTypeLabels[field.fieldType]}</small>
            </span>
            <b>{formatBookingPrice(field.priceAmount)}</b>
          </button>
        )
      })}
    </div>
  )
}
