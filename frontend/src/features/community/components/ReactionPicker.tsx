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
  const selectedMeta = selected ? reactionMeta[selected] : null

  return (
    <div className="reaction-control">
      <div className="reaction-picker" role="toolbar" aria-label="Chọn cảm xúc">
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
              data-label={meta.label}
              onClick={() => onSelect(isSelected ? null : type)}
            >
              <span aria-hidden="true">{meta.emoji}</span>
            </button>
          )
        })}
      </div>
      <button
        className={`post-action-link reaction-trigger${selected ? ' reaction-trigger--active' : ''}`}
        type="button"
        disabled={disabled}
        aria-label={selectedMeta ? `Bỏ cảm xúc hiện tại: ${selectedMeta.label}` : 'Thích nhanh'}
        aria-pressed={Boolean(selected)}
        onClick={() => onSelect(selected ? null : 'LIKE')}
      >
        {selectedMeta ? (
          <span className="reaction-trigger__emoji" aria-hidden="true">{selectedMeta.emoji}</span>
        ) : (
          <svg className="post-action-icon" viewBox="0 0 24 24" aria-hidden="true">
            <path d="M7.8 10.1 11.5 3a1.9 1.9 0 0 1 1.7 2.7l-.9 3.5h5.3a2.4 2.4 0 0 1 2.3 3l-1.4 6a2.4 2.4 0 0 1-2.3 1.8H7.8m0-9.9V20H4.1a1 1 0 0 1-1-1v-7.9a1 1 0 0 1 1-1h3.7Z" />
          </svg>
        )}
        <span>{selectedMeta?.label ?? 'Thích'}</span>
      </button>
    </div>
  )
}
