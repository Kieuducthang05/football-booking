import { apiClient } from '../../../api/apiClient'
import { ApiError } from '../../../api/apiError'
import type {
  CreateOwnerRequestRequest,
  OwnerRequestResponse,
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
