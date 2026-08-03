import { useRef, useState } from 'react'

import type { EvidenceCategory, StadiumApplicationEvidence } from '../types/stadiumApplicationTypes'

interface EvidenceUploaderProps {
  category: EvidenceCategory
  title?: string
  disabled?: boolean
  onUpload: (file: File, category: EvidenceCategory, title?: string) => Promise<StadiumApplicationEvidence>
}

const allowedExtensions = ['pdf', 'jpg', 'jpeg', 'png']
const allowedMimeTypes = ['application/pdf', 'image/jpeg', 'image/png']

export function EvidenceUploader({
  category,
  title,
  disabled,
  onUpload,
}: EvidenceUploaderProps) {
  const inputRef = useRef<HTMLInputElement>(null)
  const [error, setError] = useState<string>()
  const [uploading, setUploading] = useState(false)

  const selectFile = async (file?: File) => {
    if (!file) return

    const extension = file.name.split('.').pop()?.toLowerCase() ?? ''
    if (!allowedExtensions.includes(extension) || (file.type && !allowedMimeTypes.includes(file.type))) {
      setError('Chỉ chấp nhận tệp PDF, JPG, JPEG hoặc PNG.')
      return
    }
    if (file.size > 5 * 1024 * 1024) {
      setError('Dung lượng tệp không được vượt quá 5 MB.')
      return
    }
    if (file.size === 0) {
      setError('Tệp đã chọn không có nội dung.')
      return
    }

    setError(undefined)
    setUploading(true)
    try {
      await onUpload(file, category, title)
    } catch (uploadError) {
      setError(uploadError instanceof Error
        ? uploadError.message
        : 'Không thể tải tệp lên. Vui lòng thử lại.')
    } finally {
      setUploading(false)
      if (inputRef.current) inputRef.current.value = ''
    }
  }

  return (
    <div className="evidence-upload">
      <label
        className={`evidence-upload__dropzone${uploading ? ' evidence-upload__dropzone--busy' : ''}`}
      >
        <span className="evidence-upload__icon" aria-hidden="true">↑</span>
        <strong>{uploading ? 'Đang tải tệp lên...' : 'Chọn tệp từ thiết bị'}</strong>
        <small>PDF, JPG, JPEG hoặc PNG · Tối đa 5 MB</small>
        <input
          ref={inputRef}
          type="file"
          accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png"
          disabled={disabled || uploading}
          onChange={(event) => void selectFile(event.target.files?.[0])}
        />
      </label>
      {uploading && <span className="evidence-upload__status" role="status">Đang tải và kiểm tra tệp...</span>}
      {error && <span className="form-field__error" role="alert">{error}</span>}
    </div>
  )
}
