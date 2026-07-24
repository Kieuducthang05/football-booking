interface DatePickerProps {
  value: string
  min: string
  disabled?: boolean
  onChange: (date: string) => void
}

export function DatePicker({
  value,
  min,
  disabled = false,
  onChange,
}: DatePickerProps) {
  return (
    <label className="booking-control">
      <span>Ngày đặt sân</span>
      <input
        aria-label="Ngày đặt sân"
        type="date"
        value={value}
        min={min}
        disabled={disabled}
        onChange={(event) => onChange(event.target.value)}
      />
    </label>
  )
}
