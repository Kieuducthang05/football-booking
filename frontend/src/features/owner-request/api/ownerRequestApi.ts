import { apiClient } from '../../../api/apiClient'
import { ApiError } from '../../../api/apiError'
import type {
  CreateOwnerRequestRequest,
  OwnerRequestResponse,
  EvidenceCategory,
  UploadOwnerEvidenceResponse,
} from '../types/ownerRequestTypes'

export async function createOwnerRequest(
  payload: CreateOwnerRequestRequest,
): Promise<OwnerRequestResponse> {
  const response = await apiClient.post<OwnerRequestResponse>(
    '/api/owner-requests',
    payload,
  )
  return response.data
}

export async function getMyOwnerRequest(): Promise<OwnerRequestResponse | null> {
  try {
    const response = await apiClient.get<OwnerRequestResponse>(
      '/api/owner-requests/me',
    )
    return response.data
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) {
      return null
    }
    throw error
  }
}

export async function cancelMyOwnerRequest(): Promise<OwnerRequestResponse> {
  const response = await apiClient.patch<OwnerRequestResponse>(
    '/api/owner-requests/me/cancel',
  )
  return response.data
}

export async function uploadOwnerEvidence(
  file: File,
  category: EvidenceCategory,
  title?: string,
): Promise<UploadOwnerEvidenceResponse> {
  const formData = new FormData()
  formData.append('file', file)
  formData.append('category', category)
  if (title?.trim()) formData.append('title', title.trim())
  const response = await apiClient.post<UploadOwnerEvidenceResponse>(
    '/api/owner-request-files',
    formData,
  )
  return response.data
}

export async function deleteOwnerEvidence(evidenceId: number) {
  await apiClient.delete(`/api/owner-request-files/${evidenceId}`)
}

export function ownerEvidenceContentUrl(evidenceId: number) {
  return `/api/owner-request-files/${evidenceId}/content`
}
