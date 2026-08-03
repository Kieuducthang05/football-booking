import { useState } from 'react'

import { EvidenceLinkForm } from './EvidenceLinkForm'
import { EvidenceList } from './EvidenceList'
import { EvidenceUploader } from './EvidenceUploader'
import { evidenceCategories, evidenceCategoryLabels } from './stadiumEvidenceLabels'
import type { EvidenceCategory, StadiumApplicationEvidence } from '../types/stadiumApplicationTypes'

interface StadiumEvidenceStepProps {
  items: StadiumApplicationEvidence[]
  deletingId?: number
  uploading?: boolean
  error?: string
  onChange: (items: StadiumApplicationEvidence[]) => void
  onRemove: (item: StadiumApplicationEvidence) => void
  onUpload: (file: File, category: EvidenceCategory, title?: string) => Promise<StadiumApplicationEvidence>
}

export function StadiumEvidenceStep({
  items,
  deletingId,
  uploading,
  error,
  onChange,
  onRemove,
  onUpload,
}: StadiumEvidenceStepProps) {
  const [sourceType, setSourceType] = useState<'FILE' | 'LINK'>('FILE')
  const [category, setCategory] = useState<EvidenceCategory>('BUSINESS_LICENSE')
  const [title, setTitle] = useState('')
  const reachedLimit = items.length >= 10

  const addUpload = async (file: File, selectedCategory: EvidenceCategory, evidenceTitle?: string) => {
    const item = await onUpload(file, selectedCategory, evidenceTitle)
    onChange([...items, item])
    setTitle('')
    return item
  }

  return (
    <section className="owner-registration-step" aria-labelledby="owner-evidence-step">
      <div className="owner-registration-step__heading">
        <span className="owner-registration-step__number" aria-hidden="true">3</span>
        <div>
          <h2 id="owner-evidence-step">Tài liệu minh chứng</h2>
          <p>Thêm từ 1 đến 10 tài liệu để quản trị viên xác minh cơ sở.</p>
        </div>
      </div>

      <div className="evidence-source-tabs" role="tablist" aria-label="Nguồn minh chứng">
        <button
          type="button"
          role="tab"
          aria-selected={sourceType === 'FILE'}
          className={sourceType === 'FILE' ? 'is-active' : ''}
          onClick={() => setSourceType('FILE')}
        >
          Tải tệp từ thiết bị
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={sourceType === 'LINK'}
          className={sourceType === 'LINK' ? 'is-active' : ''}
          onClick={() => setSourceType('LINK')}
        >
          Thêm bằng đường dẫn
        </button>
      </div>

      {sourceType === 'FILE' ? (
        <div className="evidence-file-form" role="tabpanel">
          <div className="owner-registration-grid">
            <div className="form-field">
              <label htmlFor="evidenceFileCategory">Loại minh chứng</label>
              <select
                id="evidenceFileCategory"
                value={category}
                disabled={reachedLimit || uploading}
                onChange={(event) => setCategory(event.target.value as EvidenceCategory)}
              >
                {evidenceCategories.map((item) => (
                  <option key={item} value={item}>{evidenceCategoryLabels[item]}</option>
                ))}
              </select>
            </div>
            <div className="form-field">
              <label htmlFor="evidenceFileTitle">Tên tài liệu</label>
              <input
                id="evidenceFileTitle"
                value={title}
                maxLength={150}
                disabled={reachedLimit || uploading}
                placeholder="Ví dụ: Giấy phép kinh doanh"
                onChange={(event) => setTitle(event.target.value)}
              />
            </div>
          </div>
          <EvidenceUploader
            category={category}
            title={title.trim() || evidenceCategoryLabels[category]}
            disabled={reachedLimit}
            onUpload={addUpload}
          />
        </div>
      ) : (
        <div role="tabpanel">
          <EvidenceLinkForm
            disabled={reachedLimit}
            existingUrls={items.flatMap((item) => item.externalUrl ? [item.externalUrl] : [])}
            onAdd={(item) => onChange([...items, item])}
          />
        </div>
      )}

      {reachedLimit && (
        <p className="owner-registration-note">Bạn đã thêm tối đa 10 minh chứng.</p>
      )}
      {error && <span className="form-field__error" role="alert">{error}</span>}

      <div className="evidence-list-heading">
        <h3>Danh sách minh chứng</h3>
        <span>{items.length}/10 tài liệu</span>
      </div>
      <EvidenceList items={items} deletingId={deletingId} onRemove={onRemove} />
      <p className="evidence-external-warning">
        Tài liệu qua đường dẫn bên ngoài có thể bị thay đổi hoặc xóa sau khi gửi.
      </p>
    </section>
  )
}
