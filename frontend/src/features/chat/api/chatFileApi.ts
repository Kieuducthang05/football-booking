import type { AxiosProgressEvent } from 'axios'

import { apiClient } from '../../../api/apiClient'
import type { StoredChatFile } from '../types/chat'

export async function uploadChatAttachment(
  file: File,
  onProgress?: (percent: number) => void,
) {
  const formData = new FormData()
  formData.append('file', file)
  const response = await apiClient.post<StoredChatFile>(
    '/api/files',
    formData,
    {
      params: { purpose: 'CHAT_ATTACHMENT' },
      headers: { 'Content-Type': 'multipart/form-data' },
      onUploadProgress: (event: AxiosProgressEvent) => {
        if (!event.total || !onProgress) return
        onProgress(Math.min(100, Math.round((event.loaded / event.total) * 100)))
      },
    },
  )
  return response.data
}

export async function deleteTemporaryChatFile(fileId: number) {
  await apiClient.delete(`/api/files/${fileId}`)
}

export async function getChatAttachmentBlob(fileId: number) {
  const response = await apiClient.get<Blob>(`/api/files/${fileId}/content`, {
    responseType: 'blob',
  })
  return response.data
}
