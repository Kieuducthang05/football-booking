import { apiClient } from '../../api/apiClient'
import type {
  ChangePasswordRequest,
  Profile,
  UpdateProfileRequest,
} from './types'

export async function getProfile() {
  const response = await apiClient.get<Profile>('/api/users/me')

  return response.data
}

export async function updateProfile(request: UpdateProfileRequest) {
  const response = await apiClient.patch<Profile>('/api/users/me', request)

  return response.data
}

export async function changePassword(request: ChangePasswordRequest) {
  await apiClient.patch('/api/users/me/password', request)
}
