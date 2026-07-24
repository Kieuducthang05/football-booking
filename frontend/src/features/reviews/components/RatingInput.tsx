interface RatingInputProps {
  value: number
  disabled?: boolean
  onChange: (rating: number) => void
}

export function RatingInput({ value, disabled, onChange }: RatingInputProps) {
  return (
    <fieldset className="rating-input" disabled={disabled}>
      <legend>Điểm đánh giá</legend>
      <div>
        {[1, 2, 3, 4, 5].map((rating) => (
          <label key={rating}>
            <input
              type="radio"
              name="rating"
              value={rating}
              checked={value === rating}
              aria-label={`${rating} sao`}
              onChange={() => onChange(rating)}
            />
            <span aria-hidden="true">★</span>
          </label>
        ))}
      </div>
    </fieldset>
  )
}
