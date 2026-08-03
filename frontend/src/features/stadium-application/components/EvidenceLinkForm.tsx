import { useState } from 'react'

import { evidenceCategories, evidenceCategoryLabels } from './stadiumEvidenceLabels'
import type { EvidenceCategory, StadiumApplicationEvidence } from '../types/stadiumApplicationTypes'

interface EvidenceLinkFormProps {
  existingUrls: string[]
  disabled?: boolean
  onAdd: (item: StadiumApplicationEvidence) => void
}

export function EvidenceLinkForm({ existingUrls, disabled, onAdd }: EvidenceLinkFormProps) {
  const [category, setCategory] = useState<EvidenceCategory>('OTHER')
  const [title, setTitle] = useState('')
  const [url, setUrl] = useState('')
  const [error, setError] = useState<string>()

  const add = () => {
    const normalizedUrl = url.trim()
    try {
      const parsed = new URL(normalizedUrl)
      if (parsed.protocol !== 'https:' || !parsed.hostname) {
        throw new Error('invalid')
      }
      if (existingUrls.includes(parsed.toString())) {
        setError('Đường dẫn này đã có trong danh sách minh chứng.')
        return
      }
      onAdd({
        sourceType: 'LINK',
        category,
        title: title.trim() || evidenceCategoryLabels[category],
        externalUrl: parsed.toString(),
        uploadState: 'UPLOADED',
      })
      setTitle('')
      setUrl('')
      setError(undefined)
    } catch {
      setError('Đường dẫn phải là URL HTTPS đầy đủ và hợp lệ.')
    }
  }

  return (
    <div className="evidence-link-form">
      <div className="owner-registration-grid">
        <div className="form-field">
          <label htmlFor="evidenceLinkCategory">Loại minh chứng</label>
          <select
            id="evidenceLinkCategory"
            value={category}
            disabled={disabled}
            onChange={(event) => setCategory(event.target.value as EvidenceCategory)}
          >
            {evidenceCategories.map((item) => (
              <option key={item} value={item}>{evidenceCategoryLabels[item]}</option>
            ))}
          </select>
        </div>
        <div className="form-field">
          <label htmlFor="evidenceLinkTitle">Tên tài liệu</label>
          <input
            id="evidenceLinkTitle"
            value={title}
            disabled={disabled}
            maxLength={150}
            placeholder="Ví dụ: Album ảnh sân"
            onChange={(event) => setTitle(event.target.value)}
          />
        </div>
        <div className="form-field owner-registration-grid__full">
          <label htmlFor="evidenceLinkUrl">Đường dẫn HTTPS</label>
          <input
            id="evidenceLinkUrl"
            type="url"
            value={url}
            disabled={disabled}
            placeholder="https://drive.google.com/..."
            aria-invalid={Boolean(error)}
            onChange={(event) => setUrl(event.target.value)}
          />
          <small>Đảm bảo quản trị viên có quyền truy cập tài liệu qua liên kết này.</small>
          {error && <span className="form-field__error" role="alert">{error}</span>}
        </div>
      </div>
      <button
        type="button"
        className="button button--secondary"
        disabled={disabled || !url.trim()}
        onClick={add}
      >
        Thêm đường dẫn
      </button>
    </div>
  )
}
