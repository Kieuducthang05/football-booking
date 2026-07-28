import { reactionTypes, type ReactionSummary as ReactionSummaryData } from '../types/community'
import { reactionMeta } from './communityFormatters'

interface ReactionSummaryProps {
  summary: ReactionSummaryData
}

export function ReactionSummary({ summary }: ReactionSummaryProps) {
  const activeTypes = reactionTypes.filter((type) => summary[type] > 0)
  if (summary.total === 0) return <span>Chưa có cảm xúc</span>

  return (
    <span
      className="reaction-summary"
      title={activeTypes
        .map((type) => `${reactionMeta[type].label}: ${summary[type]}`)
        .join(', ')}
    >
      <span aria-hidden="true">
        {activeTypes.slice(0, 3).map((type) => reactionMeta[type].emoji).join('')}
      </span>
      <span>{summary.total.toLocaleString('vi-VN')}</span>
    </span>
  )
}
