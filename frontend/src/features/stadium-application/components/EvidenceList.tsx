import { getEvidenceUrl } from '../stadiumApplicationUrls'
import { evidenceCategoryLabels } from './stadiumEvidenceLabels'
import type { StadiumApplicationEvidence } from '../types/stadiumApplicationTypes'

interface EvidenceListProps {
  items: StadiumApplicationEvidence[]
  deletingId?: number
  onRemove: (item: StadiumApplicationEvidence) => void
}

function formatFileSize(bytes?: number | null) {
  if (!bytes) return null
  if (bytes < 1024 * 1024) return `${Math.ceil(bytes / 1024)} KB`
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}

export function EvidenceList({ items, deletingId, onRemove }: EvidenceListProps) {
  if (items.length === 0) {
    return (
      <div className="evidence-empty">
        <span aria-hidden="true">◇</span>
        <strong>Chưa có minh chứng</strong>
        <p>Hãy tải tệp lên hoặc thêm một đường dẫn HTTPS.</p>
      </div>
    )
  }

  return (
    <ul aria-label="Danh sách minh chứng" className="evidence-list">
      {items.map((item, index) => {
        const displayName = item.title
          || item.originalFileName
          || `Minh chứng ${index + 1}`
        const fileSize = formatFileSize(item.fileSize)
        const evidenceUrl = item.sourceType === 'LINK' ? getEvidenceUrl(item.externalUrl) : null
        const isDeleting = item.id !== undefined && deletingId === item.id

        return (
          <li key={`${item.id ?? item.externalUrl}-${item.category}`}>
            <span className="evidence-list__type" aria-hidden="true">
              {item.sourceType === 'FILE' ? 'TỆP' : 'LINK'}
            </span>
            <div className="evidence-list__content">
              <strong>{displayName}</strong>
              <span>
                {evidenceCategoryLabels[item.category]}
                {fileSize ? ` · ${fileSize}` : ''}
              </span>
              {evidenceUrl && (
                <a href={evidenceUrl} target="_blank" rel="noopener noreferrer">
                  Mở đường dẫn
                </a>
              )}
            </div>
            <button
              type="button"
              className="button button--secondary button--small"
              disabled={isDeleting}
              aria-label={`Xóa ${displayName}`}
              onClick={() => onRemove(item)}
            >
              {isDeleting ? 'Đang xóa...' : 'Xóa'}
            </button>
          </li>
        )
      })}
    </ul>
  )
}
