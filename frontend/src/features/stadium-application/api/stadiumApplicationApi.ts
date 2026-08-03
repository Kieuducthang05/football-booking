import { apiClient } from '../../../api/apiClient'
import { ApiError } from '../../../api/apiError'
import type {
  CreateStadiumApplicationRequest,
  StadiumApplicationResponse,
  EvidenceCategory,
  UploadStadiumApplicationEvidenceResponse,
} from '../types/stadiumApplicationTypes'

export async function createStadiumApplication(
  payload: CreateStadiumApplicationRequest,
): Promise<StadiumApplicationResponse> {
  const response = await apiClient.post<StadiumApplicationResponse>(
    '/api/stadium-applications',
    payload,
  )
  return response.data
}

export async function getMyStadiumApplication(): Promise<StadiumApplicationResponse | null> {
  try {
    const response = await apiClient.get<StadiumApplicationResponse>(
      '/api/stadium-applications/me',
    )
    return response.data
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) {
      return null
    }
    throw error
  }
}

export async function cancelMyStadiumApplication(): Promise<StadiumApplicationResponse> {
  const response = await apiClient.patch<StadiumApplicationResponse>(
    '/api/stadium-applications/me/cancel',
  )
  return response.data
}

export async function uploadStadiumApplicationEvidence(
  file: File,
  category: EvidenceCategory,
  title?: string,
): Promise<UploadStadiumApplicationEvidenceResponse> {
  const formData = new FormData()
  formData.append('file', file)
  formData.append('category', category)
  if (title?.trim()) formData.append('title', title.trim())
  const response = await apiClient.post<UploadStadiumApplicationEvidenceResponse>(
    '/api/stadium-application-files',
    formData,
  )
  return response.data
}

export async function deleteStadiumApplicationEvidence(evidenceId: number) {
  await apiClient.delete(`/api/stadium-application-files/${evidenceId}`)
}

export function stadiumApplicationEvidenceContentUrl(evidenceId: number) {
  return `/api/stadium-application-files/${evidenceId}/content`
}
