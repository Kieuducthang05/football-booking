import { useEffect, useRef, useState } from 'react'

import { getAdminEvidenceBlob } from '../api/adminApi'

interface AdminEvidenceDownloadButtonProps {
  evidenceId: number
  fileName?: string | null
  label: string
}

export function AdminEvidenceDownloadButton({
  evidenceId,
  fileName,
  label,
}: AdminEvidenceDownloadButtonProps) {
  const request = useRef<AbortController | null>(null)
  const [isDownloading, setIsDownloading] = useState(false)
  const [error, setError] = useState<string>()

  useEffect(() => () => request.current?.abort(), [])

  const download = async () => {
    if (request.current) return

    const controller = new AbortController()
    request.current = controller
    setIsDownloading(true)
    setError(undefined)

    try {
      const blob = await getAdminEvidenceBlob(evidenceId, controller.signal)
      if (controller.signal.aborted) return

      const url = URL.createObjectURL(blob)
      try {
        const anchor = document.createElement('a')
        anchor.href = url
        anchor.download = fileName || `minh-chung-${evidenceId}`
        anchor.click()
      } finally {
        window.setTimeout(URL.revokeObjectURL.bind(URL, url), 1000)
      }
    } catch {
      if (!controller.signal.aborted) setError('Không thể tải minh chứng. Vui lòng thử lại.')
    } finally {
      request.current = null
      if (!controller.signal.aborted) setIsDownloading(false)
    }
  }

  return (
    <>
      <button
        type="button"
        className="button button--secondary button--small"
        disabled={isDownloading}
        onClick={() => void download()}
      >
        {isDownloading ? 'Đang tải...' : label}
      </button>
      {error && <small className="form-field__error" role="alert">{error}</small>}
    </>
  )
}
