import type { PublicField } from '../../stadiums/types/stadium'

interface FieldSelectorProps {
  fields: PublicField[]
  selectedFieldId: number | null
  disabled?: boolean
  onChange: (fieldId: number) => void
}

export function FieldSelector({
  fields,
  selectedFieldId,
  disabled = false,
  onChange,
}: FieldSelectorProps) {
  return (
    <label className="booking-control">
      <span>Chọn sân</span>
      <select
        aria-label="Chọn sân"
        value={selectedFieldId ?? ''}
        disabled={disabled || fields.length === 0}
        onChange={(event) => onChange(Number(event.target.value))}
      >
        {fields.length === 0 && <option value="">Không có sân khả dụng</option>}
        {fields.map((field) => (
          <option key={field.id} value={field.id}>{field.name}</option>
        ))}
      </select>
    </label>
  )
}
