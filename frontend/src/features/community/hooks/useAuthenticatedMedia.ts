import { useEffect, useState } from 'react'

import { getAuthenticatedFileBlob } from '../api/communityFileApi'

export function useAuthenticatedMedia(fileId: number, enabled = true) {
  const [source, setSource] = useState<string>()
  const [error, setError] = useState<Error>()
  const [isLoading, setIsLoading] = useState(enabled)

  useEffect(() => {
    if (!enabled || !Number.isSafeInteger(fileId) || fileId < 1) {
      setSource(undefined)
      setIsLoading(false)
      return
    }

    let disposed = false
    let objectUrl: string | undefined
    setError(undefined)
    setIsLoading(true)

    void getAuthenticatedFileBlob(fileId)
      .then((blob) => {
        if (disposed) return
        objectUrl = URL.createObjectURL(blob)
        setSource(objectUrl)
      })
      .catch((loadError: unknown) => {
        if (disposed) return
        setError(loadError instanceof Error
          ? loadError
          : new Error('Không thể tải ảnh.'))
      })
      .finally(() => {
        if (!disposed) setIsLoading(false)
      })

    return () => {
      disposed = true
      if (objectUrl) URL.revokeObjectURL(objectUrl)
    }
  }, [enabled, fileId])

  return { source, error, isLoading }
}
