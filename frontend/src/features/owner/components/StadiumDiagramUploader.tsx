import { useEffect, useRef, useState } from 'react'

import { resolveApiAssetUrl } from '../../../api/assetUrl'
import { ErrorMessage } from '../../../components/ui'
import {
  useRemoveOwnerStadiumDiagram,
  useReplaceOwnerStadiumDiagram,
} from '../hooks/useOwnerStadiums'
import type { OwnerStadium } from '../types/ownerStadium'

const MAX_IMAGE_SIZE = 5 * 1024 * 1024
const ALLOWED_IMAGE_TYPES = new Set(['image/jpeg', 'image/png', 'image/webp'])

interface StadiumDiagramUploaderProps {
  stadium: OwnerStadium
}

export function StadiumDiagramUploader({ stadium }: StadiumDiagramUploaderProps) {
  const inputRef = useRef<HTMLInputElement>(null)
  const [previewUrl, setPreviewUrl] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const replaceMutation = useReplaceOwnerStadiumDiagram(stadium.id)
  const removeMutation = useRemoveOwnerStadiumDiagram(stadium.id)
  const isPending = replaceMutation.isPending || removeMutation.isPending
  const currentImageUrl = previewUrl
    ?? (stadium.diagramImageUrl ? resolveApiAssetUrl(stadium.diagramImageUrl) : null)

  useEffect(() => () => {
    if (previewUrl) URL.revokeObjectURL(previewUrl)
  }, [previewUrl])

  const chooseImage = async (file: File | undefined) => {
    if (!file) return
    setError(null)

    if (!ALLOWED_IMAGE_TYPES.has(file.type)) {
      setError('Chỉ chấp nhận sơ đồ dạng JPEG, PNG hoặc WEBP.')
      if (inputRef.current) inputRef.current.value = ''
      return
    }
    if (file.size < 1 || file.size > MAX_IMAGE_SIZE) {
      setError('Sơ đồ phải có dung lượng từ 1 byte đến 5 MB.')
      if (inputRef.current) inputRef.current.value = ''
      return
    }

    const objectUrl = URL.createObjectURL(file)
    setPreviewUrl(objectUrl)
    try {
      await replaceMutation.mutateAsync(file)
      setPreviewUrl(null)
    } catch (uploadError) {
      setPreviewUrl(null)
      setError(uploadError instanceof Error
        ? uploadError.message
        : 'Không thể tải sơ đồ sân lên.')
    } finally {
      if (inputRef.current) inputRef.current.value = ''
    }
  }

  const removeImage = async () => {
    setError(null)
    try {
      await removeMutation.mutateAsync()
    } catch (removeError) {
      setError(removeError instanceof Error
        ? removeError.message
        : 'Không thể xóa sơ đồ sân.')
    }
  }

  return (
    <section className="stadium-cover-uploader" aria-labelledby="stadium-diagram-title">
      <div className="stadium-cover-uploader__heading">
        <div>
          <h2 id="stadium-diagram-title">Sơ đồ sân đấu</h2>
          <p>Sơ đồ được hiển thị khi khách chọn sân còn trống trong một ca.</p>
        </div>
      </div>

      <div className="stadium-cover-uploader__content">
        <div className="stadium-cover-uploader__preview stadium-cover-uploader__preview--diagram">
          {currentImageUrl
            ? <img src={currentImageUrl} alt={`Sơ đồ sân ${stadium.name}`} />
            : <span aria-hidden="true">SƠ ĐỒ</span>}
        </div>
        <div className="stadium-cover-uploader__controls">
          <p>JPEG, PNG hoặc WEBP · tối đa 5 MB. Nên dùng ảnh nhìn từ trên xuống và ghi rõ tên từng sân.</p>
          <div className="owner-entity-actions">
            <button
              className="button button--secondary"
              type="button"
              disabled={isPending}
              onClick={() => inputRef.current?.click()}
            >
              {replaceMutation.isPending
                ? 'Đang tải sơ đồ...'
                : stadium.diagramImageUrl ? 'Thay sơ đồ' : 'Chọn sơ đồ'}
            </button>
            {stadium.diagramImageUrl && (
              <button
                className="button button--danger-outline"
                type="button"
                disabled={isPending}
                onClick={() => void removeImage()}
              >
                {removeMutation.isPending ? 'Đang xóa...' : 'Xóa sơ đồ'}
              </button>
            )}
          </div>
          <input
            ref={inputRef}
            className="visually-hidden"
            type="file"
            accept="image/jpeg,image/png,image/webp,.jpg,.jpeg,.png,.webp"
            aria-label="Chọn sơ đồ sân đấu"
            disabled={isPending}
            onChange={(event) => void chooseImage(event.target.files?.[0])}
          />
        </div>
      </div>
      {error && <ErrorMessage title="Chưa thể cập nhật sơ đồ" message={error} />}
    </section>
  )
}
