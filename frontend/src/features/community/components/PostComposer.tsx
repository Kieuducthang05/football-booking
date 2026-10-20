import {
  useEffect,
  useRef,
  useState,
  type ChangeEvent,
  type FormEvent,
} from 'react'

import {
  deleteTemporaryFile,
  uploadPostMedia,
} from '../api/communityFileApi'
import { useCreatePost } from '../hooks/useCreatePost'
import {
  createPostSchema,
  POST_BODY_MAX_LENGTH,
  POST_MEDIA_MAX_COUNT,
  validatePostMedia,
} from '../schemas/postSchemas'
import type { CommunityPost } from '../types/community'
import { COMMUNITY_POST_DRAFT_KEY as DRAFT_KEY } from '../../auth/authStorage'

type UploadStatus = 'uploading' | 'uploaded' | 'failed'

interface PendingMedia {
  localId: string
  file: File
  previewUrl: string
  progress: number
  status: UploadStatus
  fileId?: number
  error?: string
}

interface PostComposerProps {
  onCreated?: (post: CommunityPost) => void
}

function makeLocalId() {
  return typeof crypto.randomUUID === 'function'
    ? crypto.randomUUID()
    : `${Date.now()}-${Math.random()}`
}

function readDraft() {
  try {
    return sessionStorage.getItem(DRAFT_KEY) ?? ''
  } catch {
    return ''
  }
}

export function PostComposer({ onCreated }: PostComposerProps) {
  const [body, setBody] = useState(readDraft)
  const [media, setMedia] = useState<PendingMedia[]>([])
  const [error, setError] = useState<string>()
  const inputRef = useRef<HTMLInputElement>(null)
  const mediaRef = useRef(media)
  const removedIdsRef = useRef(new Set<string>())
  const createPostMutation = useCreatePost()

  useEffect(() => {
    mediaRef.current = media
  }, [media])

  useEffect(() => () => {
    mediaRef.current.forEach((item) => URL.revokeObjectURL(item.previewUrl))
  }, [])

  useEffect(() => {
    try {
      if (body) sessionStorage.setItem(DRAFT_KEY, body)
      else sessionStorage.removeItem(DRAFT_KEY)
    } catch {
      // Draft persistence is an enhancement; private browsing may disable storage.
    }
  }, [body])

  const upload = async (item: PendingMedia) => {
    removedIdsRef.current.delete(item.localId)
    setMedia((current) => current.map((candidate) => (
      candidate.localId === item.localId
        ? { ...candidate, status: 'uploading', progress: 0, error: undefined }
        : candidate
    )))

    try {
      const storedFile = await uploadPostMedia(item.file, (progress) => {
        setMedia((current) => current.map((candidate) => (
          candidate.localId === item.localId
            ? { ...candidate, progress }
            : candidate
        )))
      })

      if (removedIdsRef.current.has(item.localId)) {
        await deleteTemporaryFile(storedFile.id).catch(() => undefined)
        return
      }

      setMedia((current) => current.map((candidate) => (
        candidate.localId === item.localId
          ? {
              ...candidate,
              status: 'uploaded',
              progress: 100,
              fileId: storedFile.id,
            }
          : candidate
      )))
    } catch (uploadError) {
      if (removedIdsRef.current.has(item.localId)) return
      setMedia((current) => current.map((candidate) => (
        candidate.localId === item.localId
          ? {
              ...candidate,
              status: 'failed',
              error: uploadError instanceof Error
                ? uploadError.message
                : 'Tải ảnh lên không thành công.',
            }
          : candidate
      )))
    }
  }

  const selectFiles = (event: ChangeEvent<HTMLInputElement>) => {
    const selectedFiles = Array.from(event.target.files ?? [])
    event.target.value = ''
    if (selectedFiles.length === 0) return

    const remainingSlots = POST_MEDIA_MAX_COUNT - mediaRef.current.length
    if (selectedFiles.length > remainingSlots) {
      setError(`Mỗi bài viết chỉ được có tối đa ${POST_MEDIA_MAX_COUNT} ảnh.`)
    }

    const accepted: PendingMedia[] = []
    for (const file of selectedFiles.slice(0, remainingSlots)) {
      const validationError = validatePostMedia(file)
      if (validationError) {
        setError(`${file.name}: ${validationError}`)
        continue
      }

      accepted.push({
        localId: makeLocalId(),
        file,
        previewUrl: URL.createObjectURL(file),
        progress: 0,
        status: 'uploading',
      })
    }

    if (accepted.length === 0) return
    setError(undefined)
    setMedia((current) => [...current, ...accepted])
    accepted.forEach((item) => void upload(item))
  }

  const removeMedia = (item: PendingMedia) => {
    removedIdsRef.current.add(item.localId)
    URL.revokeObjectURL(item.previewUrl)
    setMedia((current) => current.filter((candidate) => candidate.localId !== item.localId))
    if (item.fileId) void deleteTemporaryFile(item.fileId).catch(() => undefined)
  }

  const submit = async (event: FormEvent) => {
    event.preventDefault()
    if (createPostMutation.isPending) return

    if (media.some((item) => item.status === 'uploading')) {
      setError('Hãy chờ tất cả ảnh tải lên xong.')
      return
    }
    if (media.some((item) => item.status === 'failed')) {
      setError('Hãy thử tải lại hoặc xóa các ảnh bị lỗi.')
      return
    }

    const result = createPostSchema.safeParse({
      body,
      mediaFileIds: media.flatMap((item) => item.fileId ? [item.fileId] : []),
    })
    if (!result.success) {
      setError(result.error.issues[0]?.message)
      return
    }

    setError(undefined)
    try {
      const post = await createPostMutation.mutateAsync({
        body: result.data.body || null,
        mediaFileIds: result.data.mediaFileIds,
      })
      media.forEach((item) => URL.revokeObjectURL(item.previewUrl))
      setBody('')
      setMedia([])
      sessionStorage.removeItem(DRAFT_KEY)
      onCreated?.(post)
    } catch (submitError) {
      setError(submitError instanceof Error
        ? submitError.message
        : 'Không thể đăng bài. Bản nháp của bạn vẫn được giữ lại.')
    }
  }

  const isUploading = media.some((item) => item.status === 'uploading')
  const canSubmit = body.trim().length > 0 || media.some((item) => item.status === 'uploaded')

  return (
    <form className="post-composer" onSubmit={(event) => void submit(event)}>
      <div className="post-composer__heading">
        <div>
          <p className="page-eyebrow">Chia sẻ cùng cộng đồng</p>
          <h2>Tạo bài viết</h2>
        </div>
        <span>{body.length}/{POST_BODY_MAX_LENGTH}</span>
      </div>

      <label className="post-composer__body">
        <span className="sr-only">Nội dung bài viết</span>
        <textarea
          value={body}
          rows={3}
          maxLength={POST_BODY_MAX_LENGTH}
          placeholder="Bạn muốn chia sẻ điều gì với cộng đồng bóng đá?"
          onChange={(event) => {
            setBody(event.target.value)
            event.currentTarget.style.height = 'auto'
            event.currentTarget.style.height = `${event.currentTarget.scrollHeight}px`
          }}
        />
      </label>

      {media.length > 0 && (
        <div className="post-composer__previews" aria-label="Ảnh đã chọn">
          {media.map((item) => (
            <figure className="post-composer__preview" key={item.localId}>
              <img src={item.previewUrl} alt={`Xem trước ${item.file.name}`} />
              <figcaption>
                <span title={item.file.name}>{item.file.name}</span>
                {item.status === 'uploading' && (
                  <progress value={item.progress} max={100}>
                    {item.progress}%
                  </progress>
                )}
                {item.status === 'uploaded' && <small>Đã tải lên</small>}
                {item.status === 'failed' && (
                  <>
                    <small className="form-field__error">{item.error}</small>
                    <button
                      className="button button--secondary"
                      type="button"
                      onClick={() => void upload(item)}
                    >
                      Thử lại
                    </button>
                  </>
                )}
              </figcaption>
              <button
                className="icon-button post-composer__remove"
                type="button"
                aria-label={`Xóa ảnh ${item.file.name}`}
                onClick={() => removeMedia(item)}
              >
                ×
              </button>
            </figure>
          ))}
        </div>
      )}

      <div className="post-composer__footer">
        <div>
          <button
            className="button button--secondary"
            type="button"
            disabled={media.length >= POST_MEDIA_MAX_COUNT}
            onClick={() => inputRef.current?.click()}
          >
            Thêm ảnh
          </button>
          <input
            ref={inputRef}
            className="sr-only"
            type="file"
            aria-label="Chọn ảnh cho bài viết"
            multiple
            accept="image/jpeg,image/png,image/webp,.jpg,.jpeg,.png,.webp"
            onChange={selectFiles}
          />
          <small>JPEG, PNG, WEBP · tối đa 10 ảnh · 5 MB/ảnh</small>
        </div>
        <button
          className="button"
          type="submit"
          disabled={!canSubmit || isUploading || createPostMutation.isPending}
        >
          {createPostMutation.isPending ? 'Đang đăng...' : 'Đăng bài'}
        </button>
      </div>

      {error && <p className="form-field__error" role="alert">{error}</p>}
    </form>
  )
}
