import { useEffect, useRef, useState } from 'react'

import { resolveApiAssetUrl } from '../../../api/assetUrl'
import { ErrorMessage } from '../../../components/ui'
import {
  useRemoveOwnerStadiumCoverImage,
  useReplaceOwnerStadiumCoverImage,
} from '../hooks/useOwnerStadiums'
import type { OwnerStadium } from '../types/ownerStadium'

const MAX_IMAGE_SIZE = 5 * 1024 * 1024
const ALLOWED_IMAGE_TYPES = new Set(['image/jpeg', 'image/png', 'image/webp'])

interface StadiumCoverImageUploaderProps {
  stadium: OwnerStadium
}

export function StadiumCoverImageUploader({ stadium }: StadiumCoverImageUploaderProps) {
  const inputRef = useRef<HTMLInputElement>(null)
  const [previewUrl, setPreviewUrl] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const replaceMutation = useReplaceOwnerStadiumCoverImage(stadium.id)
  const removeMutation = useRemoveOwnerStadiumCoverImage(stadium.id)
  const isPending = replaceMutation.isPending || removeMutation.isPending
  const currentImageUrl = previewUrl
    ?? (stadium.coverImageUrl ? resolveApiAssetUrl(stadium.coverImageUrl) : null)

  useEffect(() => () => {
    if (previewUrl) URL.revokeObjectURL(previewUrl)
  }, [previewUrl])

  const chooseImage = async (file: File | undefined) => {
    if (!file) return
    setError(null)

    if (!ALLOWED_IMAGE_TYPES.has(file.type)) {
      setError('Chỉ chấp nhận ảnh JPEG, PNG hoặc WEBP.')
      if (inputRef.current) inputRef.current.value = ''
      return
    }
    if (file.size < 1 || file.size > MAX_IMAGE_SIZE) {
      setError('Ảnh phải có dung lượng từ 1 byte đến 5 MB.')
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
        : 'Không thể tải ảnh đại diện lên.')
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
        : 'Không thể xóa ảnh đại diện.')
    }
  }

  return (
    <section className="stadium-cover-uploader" aria-labelledby="stadium-cover-title">
      <div className="stadium-cover-uploader__heading">
        <div>
          <h2 id="stadium-cover-title">Ảnh đại diện</h2>
          <p>Ảnh này được hiển thị trong mục Tìm sân và trang chi tiết sân.</p>
        </div>
      </div>

      <div className="stadium-cover-uploader__content">
        <div className="stadium-cover-uploader__preview">
          {currentImageUrl
            ? <img src={currentImageUrl} alt={`Ảnh đại diện ${stadium.name}`} />
            : <span aria-hidden="true">FB</span>}
        </div>
        <div className="stadium-cover-uploader__controls">
          <p>JPEG, PNG hoặc WEBP · tối đa 5 MB.</p>
          <div className="owner-entity-actions">
            <button
              className="button button--secondary"
              type="button"
              disabled={isPending}
              onClick={() => inputRef.current?.click()}
            >
              {replaceMutation.isPending
                ? 'Đang tải ảnh...'
                : stadium.coverImageUrl ? 'Thay ảnh' : 'Chọn ảnh'}
            </button>
            {stadium.coverImageUrl && (
              <button
                className="button button--danger-outline"
                type="button"
                disabled={isPending}
                onClick={() => void removeImage()}
              >
                {removeMutation.isPending ? 'Đang xóa...' : 'Xóa ảnh'}
              </button>
            )}
          </div>
          <input
            ref={inputRef}
            className="visually-hidden"
            type="file"
            accept="image/jpeg,image/png,image/webp,.jpg,.jpeg,.png,.webp"
            aria-label="Chọn ảnh đại diện sân"
            disabled={isPending}
            onChange={(event) => void chooseImage(event.target.files?.[0])}
          />
        </div>
      </div>
      {error && <ErrorMessage title="Chưa thể cập nhật ảnh" message={error} />}
    </section>
  )
}
