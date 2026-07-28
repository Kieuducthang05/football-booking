import {
  reactionTypes,
  type ReactionType,
} from '../types/community'
import { reactionMeta } from './communityFormatters'

interface ReactionPickerProps {
  selected?: ReactionType | null
  disabled?: boolean
  onSelect: (reaction: ReactionType | null) => void
}

export function ReactionPicker({
  selected,
  disabled,
  onSelect,
}: ReactionPickerProps) {
  return (
    <div className="reaction-picker" role="group" aria-label="Chọn cảm xúc">
      {reactionTypes.map((type) => {
        const meta = reactionMeta[type]
        const isSelected = selected === type
        return (
          <button
            className={isSelected ? 'reaction-picker__item reaction-picker__item--active' : 'reaction-picker__item'}
            type="button"
            key={type}
            disabled={disabled}
            aria-pressed={isSelected}
            aria-label={isSelected ? `Bỏ ${meta.label}` : meta.label}
            title={meta.label}
            onClick={() => onSelect(isSelected ? null : type)}
          >
            <span aria-hidden="true">{meta.emoji}</span>
            <span>{meta.label}</span>
          </button>
        )
      })}
    </div>
  )
}
