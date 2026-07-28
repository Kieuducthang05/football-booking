import type { AxiosProgressEvent } from 'axios'

import { apiClient } from '../../../api/apiClient'
import type { StoredFile } from '../types/community'

export async function uploadPostMedia(
  file: File,
  onProgress?: (percent: number) => void,
) {
  const formData = new FormData()
  formData.append('file', file)

  const response = await apiClient.post<StoredFile>(
    '/api/files',
    formData,
    {
      params: { purpose: 'POST_MEDIA' },
      headers: { 'Content-Type': 'multipart/form-data' },
      onUploadProgress: (event: AxiosProgressEvent) => {
        if (!event.total || !onProgress) return
        onProgress(Math.min(100, Math.round((event.loaded / event.total) * 100)))
      },
    },
  )
  return response.data
}

export async function deleteTemporaryFile(fileId: number) {
  await apiClient.delete(`/api/files/${fileId}`)
}

export async function getAuthenticatedFileBlob(fileId: number) {
  const response = await apiClient.get<Blob>(`/api/files/${fileId}/content`, {
    responseType: 'blob',
  })
  return response.data
}
